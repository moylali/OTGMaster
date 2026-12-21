package me.jahnen.libaums.core.uas

import android.util.Log
import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.scsi.TransportGaveUp
import me.jahnen.libaums.core.driver.scsi.commands.CommandBlockWrapper
import me.jahnen.libaums.core.driver.scsi.commands.ScsiInquiry
import me.jahnen.libaums.core.driver.scsi.commands.ScsiInquiryResponse
import me.jahnen.libaums.core.driver.scsi.commands.ScsiRead10
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadCapacity
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadCapacity16
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadCapacity16Response
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadCapacityResponse
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadWrite16
import me.jahnen.libaums.core.driver.scsi.commands.ScsiTestUnitReady
import me.jahnen.libaums.core.driver.scsi.commands.ScsiWrite10
import me.jahnen.libaums.core.driver.scsi.commands.sense.InitRequired
import me.jahnen.libaums.core.driver.scsi.commands.sense.NotReadyTryAgain
import me.jahnen.libaums.core.driver.scsi.commands.sense.ScsiRequestSenseResponse
import me.jahnen.libaums.core.driver.scsi.commands.sense.UnitAttention
import me.jahnen.libaums.core.usb.UsbDiagnostics
import java.io.IOException
import java.nio.ByteBuffer

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): a SCSI block device over USB Attached SCSI.
 *
 * Issue #304: a Kingston XS1000 on a Retroid Pocket 6 answers no Bulk-Only command once
 * Android's own uas driver has used it, which Android does at every plug-in, and only a
 * USB reset clears that, after which the uas driver binds again at once. So the drive is
 * opened in the mode Android left it in. The SCSI side (INQUIRY, TEST UNIT READY, READ
 * CAPACITY, READ/WRITE 10 and 16) is the same as ScsiBlockDevice's and reuses its command
 * classes; only the transport differs: a Command IU on the command pipe, the data on the
 * data pipes and a Sense IU on the status pipe, each command on its own stream.
 *
 * Errors: a CHECK CONDITION's sense data goes through ScsiRequestSenseResponse, so it
 * throws the same SenseException types as Bulk-Only. A stall is cleared and the command
 * retried; a timeout is retried with a new tag. After [MAX_ATTEMPTS] the command throws
 * TransportGaveUp with the message ScsiBlockDevice uses, so the app's handling of a drive
 * that stopped answering is the same for both transports.
 */
class UasBlockDevice(private val transport: UasTransport, private val lun: Byte) : BlockDeviceDriver {

    override var blockSize: Int = 0
        private set
    override var blocks: Long = 0
        private set

    /**
     * Attempts per command while [init] runs, or null for [MAX_ATTEMPTS]. The opener lowers
     * it when UAS is tried before Bulk-Only, so a failure reaches Bulk-Only in about 10 s.
     */
    @Volatile
    var initTransferAttempts: Int? = null
    private var initializing = false

    private val status = ByteArray(STATUS_BUFFER)
    private var lastTag = 0
    private val maxTag = transport.streams.coerceIn(1, MAX_TAGS)

    private val read10 = ScsiRead10(lun = lun)
    private val write10 = ScsiWrite10(lun = lun)
    private val read16 = ScsiReadWrite16(write = false, lun = lun)
    private val write16 = ScsiReadWrite16(write = true, lun = lun)

    @Synchronized
    @Throws(IOException::class)
    override fun init() {
        initializing = true
        try {
            initWithRetries()
        } finally {
            initializing = false
        }
    }

    private fun initWithRetries() {
        var last: Exception? = null
        for (i in 0 until MAX_ATTEMPTS) {
            try {
                initAttempt()
                return
            } catch (e: NotReadyTryAgain) {
                last = e
            } catch (e: InitRequired) {
                last = e
            } catch (e: UnitAttention) {
                // The first command after a claim, a reset or a new medium reports a unit
                // attention once (as in ScsiBlockDevice, V10). Here it is expected after
                // Android's uas driver let go of the drive, so any of them is retried.
                last = e
            }
            Log.i(TAG, "init: ${last?.message}, retrying")
            Thread.sleep(100)
        }
        throw IOException("UAS: the drive did not become ready", last)
    }

    private fun initAttempt() {
        val inquiry = ByteBuffer.allocate(36)
        transferCommand(ScsiInquiry(36, lun), inquiry)
        inquiry.clear()
        val response = ScsiInquiryResponse.read(inquiry)
        if (response.peripheralQualifier.toInt() != 0 || response.peripheralDeviceType.toInt() != 0) {
            throw IOException("unsupported PeripheralQualifier or PeripheralDeviceType")
        }
        transferCommand(ScsiTestUnitReady(lun), ByteBuffer.allocate(0))

        val capacity = ByteBuffer.allocate(8)
        transferCommand(ScsiReadCapacity(lun), capacity)
        capacity.clear()
        val c10 = ScsiReadCapacityResponse.read(capacity)
        if ((c10.logicalBlockAddress.toLong() and 0xffff_ffffL) == 0xffff_ffffL) {
            val buffer16 = ByteBuffer.allocate(ScsiReadCapacity16.RESPONSE_LENGTH)
            transferCommand(ScsiReadCapacity16(lun), buffer16)
            buffer16.clear()
            val c16 = ScsiReadCapacity16Response.read(buffer16)
            blockSize = c16.blockLength
            blocks = c16.blockCount
        } else {
            blockSize = c10.blockLength
            blocks = c10.blockCount
        }
        Log.i(TAG, "UAS: $blocks blocks of $blockSize B")
    }

    @Synchronized
    @Throws(IOException::class)
    override fun read(deviceOffset: Long, buffer: ByteBuffer) {
        require(buffer.remaining() % blockSize == 0) { "buffer.remaining() must be multiple of blockSize!" }
        val command = if (needs16(deviceOffset, buffer.remaining())) {
            read16.apply { init(deviceOffset, buffer.remaining(), blockSize) }
        } else {
            read10.apply { init(deviceOffset.toInt(), buffer.remaining(), blockSize) }
        }
        transferCommand(command, buffer, fullLength = true)
        buffer.position(buffer.limit())
    }

    @Synchronized
    @Throws(IOException::class)
    override fun write(deviceOffset: Long, buffer: ByteBuffer) {
        require(buffer.remaining() % blockSize == 0) { "buffer.remaining() must be multiple of blockSize!" }
        val command = if (needs16(deviceOffset, buffer.remaining())) {
            write16.apply { init(deviceOffset, buffer.remaining(), blockSize) }
        } else {
            write10.apply { init(deviceOffset.toInt(), buffer.remaining(), blockSize) }
        }
        transferCommand(command, buffer, fullLength = true)
        buffer.position(buffer.limit())
    }

    private fun needs16(deviceOffset: Long, bytes: Int): Boolean {
        require(deviceOffset >= 0) { "negative block address $deviceOffset" }
        return deviceOffset + bytes / blockSize - 1 > 0xffff_ffffL
    }

    /**
     * Sends [command] with [buffer]'s remaining bytes as its data phase, retrying stalls,
     * timeouts and a busy drive. [fullLength]: a short data phase is an error (READ and
     * WRITE); INQUIRY and the like may return less than they were allowed.
     */
    private fun transferCommand(command: CommandBlockWrapper, buffer: ByteBuffer, fullLength: Boolean = false) {
        val length = command.dCbwDataTransferLength
        val dataIn = command.direction == CommandBlockWrapper.Direction.IN
        require(length <= buffer.remaining()) { "$command needs $length bytes, the buffer has ${buffer.remaining()}" }
        val direct = buffer.hasArray()
        val array = if (length == 0) null else if (direct) buffer.array() else ByteArray(length)
        val offset = if (direct) buffer.arrayOffset() + buffer.position() else 0
        if (array != null && !direct && !dataIn) buffer.duplicate().get(array, 0, length)

        val failures = mutableListOf<String>()
        var last: IOException? = null
        val attempts = initTransferAttempts?.takeIf { initializing }?.coerceIn(1, MAX_ATTEMPTS) ?: MAX_ATTEMPTS
        for (attempt in 0 until attempts) {
            val tag = lastTag % maxTag + 1
            lastTag = tag
            try {
                val result = transport.exchange(
                    tag, UasIu.command(tag, lun.toInt(), command),
                    array, offset, length, dataIn, status, TIMEOUT_MS)
                val st = UasIu.status(status, result.statusLength)
                if (st.tag != tag) throw IOException("UAS: status for tag ${st.tag}, expected $tag")
                when (st.scsiStatus) {
                    UasIu.STATUS_GOOD -> {
                        if (fullLength && result.dataLength != length) {
                            throw IOException("UAS: $command moved ${result.dataLength} of $length bytes")
                        }
                        if (array != null && !direct && dataIn) buffer.duplicate().put(array, 0, result.dataLength)
                        if (failures.isNotEmpty()) UsbDiagnostics.report("libaums: UAS $command recovered after ${summary(failures)}")
                        return
                    }
                    UasIu.STATUS_CHECK_CONDITION -> {
                        try {
                            checkSense(st.sense)
                            // NO SENSE or RECOVERED ERROR: the command completed.
                            if (array != null && !direct && dataIn) buffer.duplicate().put(array, 0, result.dataLength)
                            return
                        } catch (e: NotReadyTryAgain) {
                            failures += "${e.javaClass.simpleName}: ${e.message}"
                            Thread.sleep(100)
                            continue
                        }
                    }
                    UasIu.STATUS_BUSY, UasIu.STATUS_TASK_SET_FULL -> {
                        failures += "SCSI status 0x%02x".format(st.scsiStatus)
                        Thread.sleep(100)
                        continue
                    }
                    else -> throw IOException("UAS: $command returned SCSI status 0x%02x".format(st.scsiStatus))
                }
            } catch (e: UasStall) {
                failures += "${e.message}"
                last = e
                try { transport.clearHalt(e.endpointAddress) } catch (c: IOException) { failures += "clear halt: ${c.message}" }
            } catch (e: UasTimeout) {
                failures += "${e.message}"
                last = e
            }
        }
        UsbDiagnostics.report("libaums: UAS $command gave up after ${summary(failures)}")
        throw TransportGaveUp(
            "MAX_RECOVERY_ATTEMPTS Exceeded while trying to transfer command to device, please reattach device and try again",
            last)
    }

    private fun summary(failures: List<String>) = "${failures.size} failed attempt(s): " +
        failures.groupingBy { it }.eachCount().entries.joinToString("; ") { (m, n) -> if (n > 1) "$m (x$n)" else m }

    companion object {
        private const val TAG = "UasBlockDevice"
        const val MAX_ATTEMPTS = 6
        const val TIMEOUT_MS = 5000
        /** At most this many tags (and so streams) in rotation; one command runs at a time. */
        const val MAX_TAGS = 16
        /** One SuperSpeed packet; a Sense IU is at most 16 + 252 bytes. */
        const val STATUS_BUFFER = 1024

        /**
         * Throws the SenseException [sense] describes, or returns for NO SENSE and
         * RECOVERED ERROR. Descriptor-format sense (0x72/0x73) is turned into the fixed
         * format ScsiRequestSenseResponse reads; the key and codes are what it uses.
         */
        fun checkSense(sense: ByteArray) {
            if (sense.isEmpty()) throw IOException("UAS: CHECK CONDITION without sense data")
            val fixed = ByteArray(18)
            when (sense[0].toInt() and 0x7F) {
                0x72, 0x73 -> {
                    fixed[0] = 0x70
                    if (sense.size > 1) fixed[2] = sense[1]
                    if (sense.size > 2) fixed[12] = sense[2]
                    if (sense.size > 3) fixed[13] = sense[3]
                }
                else -> System.arraycopy(sense, 0, fixed, 0, minOf(sense.size, 18))
            }
            // checkResponseForError ends in a generic throw even for these two keys.
            val key = fixed[2].toInt() and 0x0F
            if (key == ScsiRequestSenseResponse.NO_SENSE || key == ScsiRequestSenseResponse.RECOVERED_ERROR) return
            ScsiRequestSenseResponse.read(ByteBuffer.wrap(fixed)).checkResponseForError()
        }
    }
}

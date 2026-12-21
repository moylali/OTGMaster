package me.jahnen.libaums.core.uas

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbCommunication.Companion.TRANSFER_TIMEOUT
import me.jahnen.libaums.core.usb.UsbDiagnostics
import java.io.IOException
import java.nio.ByteBuffer

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): a connection to a drive's UAS setting.
 *
 * Opening it claims the interface (taking it from Android's uas driver, which claimed it
 * at plug-in), selects the UAS alternate setting with SET_INTERFACE, and allocates
 * streams on the status and data pipes. Nothing resets the drive: Android left it in UAS
 * mode, and that is the mode used here.
 *
 * It is also a UsbCommunication, so LibaumsRawBlockDevice can hold it like the Bulk-Only
 * one, for its port reset and close. The bulk transfer methods are Bulk-Only's and are
 * not used over UAS.
 */
class UasCommunication(
    private val usbManager: UsbManager,
    private val usbDevice: UsbDevice,
    override val usbInterface: UsbInterface,
    private val pipes: UasPipes,
) : UsbCommunication, UasTransport {

    private var connection: UsbDeviceConnection? = null
    private var closed = false
    private val streamEndpoints = intArrayOf(pipes.status, pipes.dataIn, pipes.dataOut)
    private val result = IntArray(7)

    override var streams: Int = 0
        private set

    override val inEndpoint: UsbEndpoint = endpoint(pipes.dataIn)
    override val outEndpoint: UsbEndpoint = endpoint(pipes.dataOut)

    init {
        require(usbInterface.alternateSetting == pipes.alternateSetting && usbInterface.id == pipes.interfaceNumber) {
            "interface ${usbInterface.id} setting ${usbInterface.alternateSetting} is not the UAS one"
        }
        try {
            setUp()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    private fun endpoint(address: Int): UsbEndpoint =
        (0 until usbInterface.endpointCount).map { usbInterface.getEndpoint(it) }.firstOrNull { it.address == address }
            ?: throw IOException("UAS: no endpoint 0x%02x on interface ${usbInterface.id}".format(address))

    private fun setUp() {
        val c = connection ?: (usbManager.openDevice(usbDevice) ?: throw IOException("UAS: openDevice returned null"))
            .also { connection = it }
        if (!c.claimInterface(usbInterface, true)) throw IOException("UAS: could not claim interface ${usbInterface.id}")
        if (!c.setInterface(usbInterface)) {
            throw IOException("UAS: SET_INTERFACE to setting ${usbInterface.alternateSetting} failed")
        }
        if (pipes.maxStreams <= 0) throw IOException("UAS: the drive offers no streams (not at SuperSpeed)")
        val wanted = minOf(pipes.maxStreams, UasBlockDevice.MAX_TAGS)
        val got = UasNative.allocStreams(c.fileDescriptor, wanted, streamEndpoints)
        if (got < 0) throw IOException("UAS: allocating $wanted streams failed, errno ${-got}")
        // The allocation can be smaller than asked for; tags must stay within it.
        streams = got
        UsbDiagnostics.report("libaums: UAS: interface ${usbInterface.id} setting ${usbInterface.alternateSetting}, " +
            "pipes cmd 0x%02x status 0x%02x in 0x%02x out 0x%02x, %d streams".format(
                pipes.command, pipes.status, pipes.dataIn, pipes.dataOut, got))
    }

    private fun fd(): Int {
        check(!closed) { "device is closed" }
        return connection!!.fileDescriptor
    }

    override fun exchange(
        tag: Int, commandIu: ByteArray,
        data: ByteArray?, dataOffset: Int, dataLength: Int, dataIn: Boolean,
        status: ByteArray, timeoutMs: Int,
    ): UasTransport.Result {
        require(tag in 1..streams) { "tag $tag outside the $streams streams allocated" }
        val dataEndpoint = if (dataIn) pipes.dataIn else pipes.dataOut
        val ret = UasNative.exchange(fd(), pipes.command, commandIu, pipes.status, status,
            dataEndpoint, data, dataOffset, dataLength, tag, timeoutMs, result)
        if (ret == -UasNative.ETIMEDOUT) {
            throw UasTimeout("UAS: no answer in $timeoutMs ms (tag $tag; ${urbStates(dataLength)})")
        }
        if (ret < 0) {
            val stage = when (result[6]) { 0 -> "status"; 1 -> "data"; 2 -> "command"; else -> "reap" }
            throw IOException("UAS: $stage URB failed, errno ${-ret}")
        }
        // A URB's own status: 0, or a negative errno; -EPIPE is a stall on that pipe.
        val failed = listOf(
            "command" to (result[4] to pipes.command),
            "data" to (result[2] to dataEndpoint),
            "status" to (result[0] to pipes.status),
        ).firstOrNull { (name, s) -> s.first != 0 && !(name == "data" && dataLength == 0) }
        if (failed != null) {
            val (name, s) = failed
            if (s.first == -UasNative.EPIPE) throw UasStall(s.second, "UAS: $name pipe stalled (tag $tag)")
            throw IOException("UAS: $name transfer failed, status ${s.first} (tag $tag)")
        }
        return UasTransport.Result(statusLength = result[1], dataLength = result[3])
    }

    /**
     * How each URB of the last exchange ended, for the log: 0 is a completed transfer;
     * a URB discarded at the timeout ends with -104 (ECONNRESET) or -2 (ENOENT). So
     * "command 0/32 B" with the others discarded means the drive took the Command IU and
     * never answered it, and a discarded command means it did not even take that.
     */
    private fun urbStates(dataLength: Int): String =
        "command ${result[4]}/${result[5]} B, status ${result[0]}/${result[1]} B" +
            if (dataLength > 0) ", data ${result[2]}/${result[3]} B" else ""

    override fun clearHalt(endpointAddress: Int) {
        val r = UasNative.clearHalt(fd(), endpointAddress)
        if (r < 0) throw IOException("UAS: clear halt on 0x%02x failed, errno ${-r}".format(endpointAddress))
    }

    override fun clearFeatureHalt(endpoint: UsbEndpoint) = clearHalt(endpoint.address)

    override fun controlTransfer(requestType: Int, request: Int, value: Int, index: Int, buffer: ByteArray, length: Int): Int =
        connection!!.controlTransfer(requestType, request, value, index, buffer, length, TRANSFER_TIMEOUT)

    /**
     * USBDEVFS_RESET, then the claim, the setting and the streams again. Android's uas
     * driver binds the interface again during the reset (usbfs has no reset hooks) and
     * talks UAS to the drive, which leaves it in the mode this class uses.
     */
    override fun resetDevice() {
        val r = UasNative.resetDevice(fd())
        UsbDiagnostics.report("libaums: UAS port reset: USBDEVFS_RESET " + if (r == 0) "ok" else "failed, errno ${-r}")
        setUp()
    }

    override fun bulkOutTransfer(src: ByteBuffer): Int = throw UnsupportedOperationException("Bulk-Only transfer on a UAS connection")
    override fun bulkInTransfer(dest: ByteBuffer): Int = throw UnsupportedOperationException("Bulk-Only transfer on a UAS connection")

    override fun close() {
        if (closed) return
        closed = true
        val c = connection ?: return
        if (streams > 0) UasNative.freeStreams(c.fileDescriptor, streamEndpoints)
        c.releaseInterface(usbInterface)
        c.close()
        connection = null
    }
}

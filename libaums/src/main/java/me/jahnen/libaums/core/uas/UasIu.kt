package me.jahnen.libaums.core.uas

import me.jahnen.libaums.core.driver.scsi.commands.CommandBlockWrapper
import java.io.IOException
import java.nio.ByteBuffer

/**
 * LOCAL PATCH (docs/VENDOR_FIXES.md V32): the UAS information units libaums sends and
 * reads (UAS 1.0 / T10 UAS-2, section 6.2). Layouts as in Linux's include/linux/usb/uas.h.
 */
object UasIu {
    const val COMMAND = 0x01
    const val SENSE = 0x03
    const val RESPONSE = 0x04
    const val COMMAND_IU_LENGTH = 32

    /** SCSI status codes in a Sense IU (SAM-5). */
    const val STATUS_GOOD = 0x00
    const val STATUS_CHECK_CONDITION = 0x02
    const val STATUS_BUSY = 0x08
    const val STATUS_TASK_SET_FULL = 0x28

    /**
     * A Command IU for [command]. The CDB is the one the Bulk-Only wrapper would send:
     * CommandBlockWrapper.serialize writes the 15-byte CBW header and then the CDB, so
     * every existing SCSI command class is reused as it is.
     */
    fun command(tag: Int, lun: Int, command: CommandBlockWrapper): ByteArray {
        val cbw = ByteBuffer.allocate(31)
        command.serialize(cbw)
        val cdbLength = command.bCbwcbLength.toInt()
        require(cdbLength in 6..16) { "CDB length $cdbLength" }
        require(tag in 1..0xFFFF) { "tag $tag" }
        require(lun in 0..255) { "LUN $lun" }
        val iu = ByteArray(COMMAND_IU_LENGTH)
        iu[0] = COMMAND.toByte()
        iu[2] = (tag shr 8).toByte()
        iu[3] = tag.toByte()
        iu[4] = 0                                  // task attribute: SIMPLE
        iu[6] = 0                                  // no additional CDB bytes
        iu[9] = lun.toByte()                       // single-level LUN, peripheral addressing
        System.arraycopy(cbw.array(), 15, iu, 16, cdbLength)
        return iu
    }

    /** What a Sense IU says. [sense] is the sense data, empty when there is none. */
    class Status(val tag: Int, val scsiStatus: Int, val sense: ByteArray)

    /**
     * Reads the IU the status pipe returned for a command. Throws IOException for
     * anything other than a Sense IU, or one too short to read.
     */
    fun status(buffer: ByteArray, length: Int): Status {
        if (length < 4) throw IOException("UAS: status IU of $length bytes")
        val id = buffer[0].toInt() and 0xFF
        val tag = ((buffer[2].toInt() and 0xFF) shl 8) or (buffer[3].toInt() and 0xFF)
        when (id) {
            SENSE -> {
                if (length < 16) throw IOException("UAS: Sense IU of $length bytes")
                val status = buffer[6].toInt() and 0xFF
                val senseLength = ((buffer[14].toInt() and 0xFF) shl 8) or (buffer[15].toInt() and 0xFF)
                val n = minOf(senseLength, length - 16).coerceAtLeast(0)
                return Status(tag, status, buffer.copyOfRange(16, 16 + n))
            }
            RESPONSE -> {
                val code = if (length > 6) buffer[6].toInt() and 0xFF else -1
                throw IOException("UAS: Response IU for tag $tag, response code 0x%02x".format(code))
            }
            else -> throw IOException("UAS: unexpected IU 0x%02x on the status pipe".format(id))
        }
    }
}

package app.fayaz.otgmaster.usb

import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import me.jahnen.libaums.core.driver.scsi.ScsiBlockDevice
import me.jahnen.libaums.core.driver.scsi.commands.ScsiInquiry
import me.jahnen.libaums.core.driver.scsi.commands.ScsiReadCapacity
import me.jahnen.libaums.core.driver.scsi.commands.ScsiTestUnitReady
import me.jahnen.libaums.core.driver.scsi.commands.sense.ScsiRequestSense
import me.jahnen.libaums.core.usb.UsbCommunication
import me.jahnen.libaums.core.usb.UsbDiagnostics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer

/**
 * The app's log names the SCSI command that failed (docs/VENDOR_FIXES.md V32).
 *
 * Issue #304's report said "libaums: S3.c@1078802 gave up after 6 failed attempt(s)": the
 * release build renames classes, and INQUIRY, TEST UNIT READY, READ CAPACITY(10) and
 * REQUEST SENSE had no toString of their own. Only the 0.5.5 mapping file showed that S3.c
 * was ScsiInquiry. On the old code each assertion below fails: the inherited toString is
 * the class name and a hash code.
 */
class ScsiCommandNamesTest {

    @After
    fun clearSink() {
        UsbDiagnostics.sink = null
    }

    @Test
    fun eachCommandWithoutADataTransferNameHasOne() {
        assertEquals("INQUIRY (allocation length 36)", ScsiInquiry(36, 0).toString())
        assertEquals("INQUIRY (allocation length 255)", ScsiInquiry(0xFF.toByte(), 0).toString())
        assertEquals("TEST UNIT READY", ScsiTestUnitReady(0).toString())
        assertEquals("READ CAPACITY(10)", ScsiReadCapacity(0).toString())
        assertEquals("REQUEST SENSE (allocation length 18)", ScsiRequestSense(18, 0).toString())
    }

    /** #304's case: a drive that answers nothing, so the first command, INQUIRY, gives up. */
    @Test
    fun aDriveThatNeverAnswersIsReportedAsInquiryGivingUp() {
        val lines = mutableListOf<String>()
        UsbDiagnostics.sink = { lines += it }
        val error = runCatching { ScsiBlockDevice(Silent(), 0).init() }.exceptionOrNull()
        assertTrue("init must fail: $error", error is IOException)
        val gaveUp = lines.single { it.contains("gave up") }
        assertTrue(gaveUp, gaveUp.startsWith("libaums: INQUIRY (allocation length "))
        assertTrue(gaveUp, '@' !in gaveUp)
    }

    /** Takes every command and never answers one, like #304's drive. */
    private class Silent : UsbCommunication {
        override val inEndpoint: UsbEndpoint = stub()
        override val outEndpoint: UsbEndpoint = stub()
        override val usbInterface: UsbInterface = stub()

        override fun bulkOutTransfer(src: ByteBuffer): Int = src.remaining().also { src.position(src.limit()) }
        override fun bulkInTransfer(dest: ByteBuffer): Int =
            throw IOException("Could not read from device, result == -1 errno 0 null")
        override fun controlTransfer(requestType: Int, request: Int, value: Int, index: Int,
                                     buffer: ByteArray, length: Int): Int = 0
        override fun resetDevice() {}
        override fun clearFeatureHalt(endpoint: UsbEndpoint) {}
        override fun close() {}

        companion object {
            private inline fun <reified T> stub(): T =
                T::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        }
    }
}

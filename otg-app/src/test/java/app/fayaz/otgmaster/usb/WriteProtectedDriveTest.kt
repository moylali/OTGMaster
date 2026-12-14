package app.fayaz.otgmaster.usb

import me.jahnen.libaums.core.driver.BlockDeviceDriver
import me.jahnen.libaums.core.driver.scsi.commands.sense.DataProtect
import me.jahnen.libaums.core.usb.UsbCommunication
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer

/**
 * #239: a SanDisk that answers every write with SCSI DATA PROTECT. The old code took the
 * refusal for a transient failure: it waited, asked whether the drive answered, retried at
 * the same size and again smaller, then failed Format with the raw sense text.
 */
class WriteProtectedDriveTest {

    private class ProtectedDriver : BlockDeviceDriver {
        override val blockSize = 512
        override val blocks = 977_829_888L
        var writes = 0
        var reads = 0
        override fun init() {}
        override fun read(deviceOffset: Long, buffer: ByteBuffer) {
            reads++
            buffer.position(buffer.limit())
        }
        override fun write(deviceOffset: Long, buffer: ByteBuffer) {
            writes++
            throw DataProtect(null)
        }
    }

    private class NoUsb : UsbCommunication {
        override val inEndpoint get() = throw NotImplementedError()
        override val outEndpoint get() = throw NotImplementedError()
        override val usbInterface get() = throw NotImplementedError()
        override fun bulkOutTransfer(src: ByteBuffer) = throw NotImplementedError()
        override fun bulkInTransfer(dest: ByteBuffer) = throw NotImplementedError()
        override fun controlTransfer(requestType: Int, request: Int, value: Int, index: Int,
                                     buffer: ByteArray, length: Int) = throw NotImplementedError()
        override fun resetDevice() = throw NotImplementedError()
        override fun clearFeatureHalt(endpoint: android.hardware.usb.UsbEndpoint) = throw NotImplementedError()
        override fun close() {}
    }

    @Test
    fun `a write-protected drive fails the first write, once, with its own exception`() {
        val driver = ProtectedDriver()
        val device = LibaumsRawBlockDevice(driver, NoUsb())
        val started = System.nanoTime()
        try {
            device.writeBlocks(2048, ByteArray(512))
            fail("expected DriveWriteProtectedException")
        } catch (e: DriveWriteProtectedException) {
            assertEquals(DataProtect::class.java, e.cause!!.javaClass)
        }
        assertEquals("one write, no retries", 1, driver.writes)
        assertEquals("no one-block read to ask whether the drive answers", 0, driver.reads)
        // recover() waits a second before its first question; it must not run at all.
        assertEquals(true, System.nanoTime() - started < 900_000_000L)
    }
}

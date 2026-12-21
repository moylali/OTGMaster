package app.fayaz.otgmaster.usb

import me.jahnen.libaums.core.driver.scsi.TransportGaveUp
import me.jahnen.libaums.core.driver.scsi.commands.ScsiInquiry
import me.jahnen.libaums.core.driver.scsi.commands.ScsiTestUnitReady
import me.jahnen.libaums.core.driver.scsi.commands.sense.MediumError
import me.jahnen.libaums.core.uas.UasBlockDevice
import me.jahnen.libaums.core.uas.UasDescriptors
import me.jahnen.libaums.core.uas.UasIu
import me.jahnen.libaums.core.uas.UasStall
import me.jahnen.libaums.core.uas.UasTimeout
import me.jahnen.libaums.core.uas.UasTransport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * USB Attached SCSI (libaums V32), for issue #304: a Kingston XS1000 that Android's uas
 * driver leaves in UAS mode, where it answers no Bulk-Only command.
 */
class UasTest {

    // ── Descriptors ──────────────────────────────────────────────────────────────

    private fun iface(number: Int, alt: Int, endpoints: Int, protocol: Int) =
        byteArrayOf(9, 4, number.toByte(), alt.toByte(), endpoints.toByte(), 8, 6, protocol.toByte(), 0)
    private fun ep(address: Int) = byteArrayOf(7, 5, address.toByte(), 2, 0, 4, 0)
    private fun companion(streamsLog2: Int) = byteArrayOf(6, 0x30, 15, streamsLog2.toByte(), 0, 0)
    private fun pipe(id: Int) = byteArrayOf(4, 0x24, id.toByte(), 0)

    /**
     * The XS1000's layout from `lsusb -v` on Linux: interface 0, setting 0 Bulk-Only on
     * 0x01/0x82, setting 1 UAS on 0x01/0x82/0x03/0x84. The pipe IDs are illustrative:
     * lsusb did not print them, and the device log will.
     */
    private fun xs1000(streamsLog2: Int = 5): ByteArray {
        val device = ByteArray(18).also { it[0] = 18; it[1] = 1 }
        val config = byteArrayOf(9, 2, 0, 0, 1, 1, 0, 0x80.toByte(), 112)
        val parts = listOf(
            device, config,
            iface(0, 0, 2, 0x50), ep(0x01), companion(0), ep(0x82), companion(0),
            iface(0, 1, 4, 0x62),
            ep(0x01), companion(0), pipe(1),
            ep(0x82), companion(streamsLog2), pipe(2),
            ep(0x03), companion(streamsLog2), pipe(4),
            ep(0x84), companion(streamsLog2), pipe(3),
        )
        return parts.fold(ByteArray(0)) { a, b -> a + b }
    }

    @Test
    fun `the UAS pipes and streams are read from the XS1000's descriptors`() {
        val p = UasDescriptors.parse(xs1000(), 0)!!
        assertEquals(1, p.alternateSetting)
        assertEquals(0x01, p.command)
        assertEquals(0x82, p.status)
        assertEquals(0x84, p.dataIn)
        assertEquals(0x03, p.dataOut)
        assertEquals(32, p.maxStreams)
    }

    @Test
    fun `below SuperSpeed there are no companion descriptors, so no streams`() {
        val withoutCompanions = xs1000().let { raw ->
            // Drop every SuperSpeed companion descriptor, as a High-Speed link reports.
            val out = mutableListOf<Byte>()
            var i = 0
            while (i < raw.size) {
                val len = raw[i].toInt(); val type = raw[i + 1].toInt() and 0xFF
                if (type != 0x30) out += raw.copyOfRange(i, i + len).toList()
                i += len
            }
            out.toByteArray()
        }
        assertEquals(0, UasDescriptors.parse(withoutCompanions, 0)!!.maxStreams)
    }

    @Test
    fun `a Bulk-Only drive has no UAS setting`() {
        val raw = ByteArray(18).also { it[0] = 18; it[1] = 1 } + iface(0, 0, 2, 0x50) + ep(0x01) + ep(0x82)
        var why = ""
        assertNull(UasDescriptors.parse(raw, 0) { why = it })
        assertEquals("no UAS setting on interface 0", why)
    }

    @Test
    fun `a UAS setting without all four pipe IDs is refused`() {
        val raw = iface(0, 1, 2, 0x62) + ep(0x01) + pipe(1) + ep(0x82) + pipe(2)
        var why = ""
        assertNull(UasDescriptors.parse(raw, 0) { why = it })
        assertTrue(why, why.contains("not all of 1 to 4"))
    }

    // ── Information units ────────────────────────────────────────────────────────

    @Test
    fun `a Command IU carries the tag, the LUN and the CDB the Bulk-Only wrapper sends`() {
        val iu = UasIu.command(0x1234, 0, ScsiInquiry(36, 0))
        assertEquals(32, iu.size)
        assertEquals(0x01, iu[0].toInt())
        assertEquals(0x12, iu[2].toInt()); assertEquals(0x34, iu[3].toInt())
        assertArrayEquals(byteArrayOf(0x12, 0, 0, 0, 36, 0), iu.copyOfRange(16, 22))
        assertArrayEquals(ByteArray(10), iu.copyOfRange(22, 32))
    }

    @Test
    fun `a Sense IU gives its tag, status and sense data`() {
        val buf = ByteArray(64)
        buf[0] = 3; buf[3] = 7; buf[6] = 2; buf[15] = 18
        buf[16] = 0x70; buf[18] = 3; buf[28] = 0x11
        val st = UasIu.status(buf, 34)
        assertEquals(7, st.tag)
        assertEquals(2, st.scsiStatus)
        assertEquals(18, st.sense.size)
        assertEquals(0x11, st.sense[12].toInt())
    }

    @Test
    fun `a Response IU on the status pipe is an error`() {
        val buf = byteArrayOf(4, 0, 0, 1, 0, 0, 0x05, 0)
        try { UasIu.status(buf, 8); fail() } catch (e: IOException) {
            assertTrue(e.message!!, e.message!!.contains("Response IU"))
        }
    }

    // ── The block device, against a fake UAS drive ──────────────────────────────

    /** A 1,953,525,168-block drive like the XS1000; sectors read back their LBA. */
    private class FakeUasDrive(override val streams: Int = 16) : UasTransport {
        val opcodes = mutableListOf<Int>()
        val tags = mutableListOf<Int>()
        /** Queued failures, consumed one per exchange before the drive answers normally. */
        val faults = ArrayDeque<String>()
        val cleared = mutableListOf<Int>()
        val written = HashMap<Long, ByteArray>()
        var unitAttentionOnce = true

        override fun exchange(
            tag: Int, commandIu: ByteArray, data: ByteArray?, dataOffset: Int, dataLength: Int,
            dataIn: Boolean, status: ByteArray, timeoutMs: Int,
        ): UasTransport.Result {
            val cdb = commandIu.copyOfRange(16, 32)
            val op = cdb[0].toInt() and 0xFF
            opcodes += op; tags += tag
            assertEquals("the IU's tag is the stream", tag, ((commandIu[2].toInt() and 0xFF) shl 8) or (commandIu[3].toInt() and 0xFF))
            when (faults.removeFirstOrNull()) {
                "timeout" -> throw UasTimeout("UAS: no answer in $timeoutMs ms (tag $tag)")
                "stall" -> throw UasStall(0x84, "UAS: data pipe stalled (tag $tag)")
                "medium" -> return sense(status, tag, key = 3, asc = 0x11)
                "busy" -> return sense(status, tag, key = -1, asc = 0, scsiStatus = 0x08)
                "wrongtag" -> return good(status, tag + 1, 0)
            }
            if (op == 0x00 && unitAttentionOnce) {                         // power on / reset occurred
                unitAttentionOnce = false
                return sense(status, tag, key = 6, asc = 0x29)
            }
            val moved = when (op) {
                0x12 -> { java.util.Arrays.fill(data!!, dataOffset, dataOffset + dataLength, 0); dataLength }
                0x00 -> 0
                0x25 -> {
                    ByteBuffer.wrap(data!!, dataOffset, 8).order(ByteOrder.BIG_ENDIAN).putInt(1953525167).putInt(512)
                    8
                }
                0x28, 0x2A -> {
                    val lba = ByteBuffer.wrap(cdb, 2, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xffff_ffffL
                    val n = ByteBuffer.wrap(cdb, 7, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                    assertEquals(n * 512, dataLength)
                    for (b in 0 until n) {
                        val at = dataOffset + b * 512
                        if (op == 0x2A) {
                            written[lba + b] = data!!.copyOfRange(at, at + 512)
                        } else {
                            val sector = written[lba + b] ?: ByteArray(512).also {
                                ByteBuffer.wrap(it).putLong(lba + b)
                            }
                            System.arraycopy(sector, 0, data!!, at, 512)
                        }
                    }
                    dataLength
                }
                else -> return sense(status, tag, key = 5, asc = 0x20)       // invalid command
            }
            return good(status, tag, moved)
        }

        private fun good(status: ByteArray, tag: Int, moved: Int): UasTransport.Result {
            java.util.Arrays.fill(status, 0)
            status[0] = 3; status[2] = (tag shr 8).toByte(); status[3] = tag.toByte()
            return UasTransport.Result(16, moved)
        }

        private fun sense(status: ByteArray, tag: Int, key: Int, asc: Int, scsiStatus: Int = 2): UasTransport.Result {
            good(status, tag, 0)
            status[6] = scsiStatus.toByte()
            if (key < 0) return UasTransport.Result(16, 0)
            status[15] = 18
            status[16] = 0x70; status[18] = key.toByte(); status[23] = 10; status[28] = asc.toByte()
            return UasTransport.Result(34, 0)
        }

        override fun clearHalt(endpointAddress: Int) { cleared += endpointAddress }
    }

    private fun opened(drive: FakeUasDrive = FakeUasDrive()) = UasBlockDevice(drive, 0).also { it.init() }

    @Test
    fun `init reads the size after the unit attention a new claim reports`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        assertEquals(1953525168L, dev.blocks)
        assertEquals(512, dev.blockSize)
        assertEquals("INQUIRY, TUR (reset occurred, asked again), READ CAPACITY",
            listOf(0x12, 0x00, 0x00, 0x25), drive.opcodes)
    }

    @Test
    fun `reads and writes go through the data pipes and come back`() {
        val dev = opened()
        val buf = ByteBuffer.allocate(4 * 512)
        dev.read(1000, buf)
        assertEquals(1000L, ByteBuffer.wrap(buf.array(), 0, 8).long)
        assertEquals(1003L, ByteBuffer.wrap(buf.array(), 3 * 512, 8).long)

        val out = ByteArray(1024) { (it % 251).toByte() }
        dev.write(5, ByteBuffer.wrap(out))
        val back = ByteBuffer.allocate(1024)
        dev.read(5, back)
        assertArrayEquals(out, back.array())
    }

    @Test
    fun `a read into a slice of a larger array lands at the slice's offset`() {
        // LibaumsRawBlockDevice reads into views of its own buffers.
        val dev = opened()
        val big = ByteArray(3 * 512)
        dev.read(7, ByteBuffer.wrap(big, 512, 512).slice())
        assertEquals(0L, ByteBuffer.wrap(big, 0, 8).long)
        assertEquals(7L, ByteBuffer.wrap(big, 512, 8).long)
    }

    @Test
    fun `tags rotate within the streams allocated`() {
        val drive = FakeUasDrive(streams = 3)
        val dev = opened(drive)
        repeat(5) { dev.read(0, ByteBuffer.allocate(512)) }
        assertTrue(drive.tags.toString(), drive.tags.all { it in 1..3 })
        assertEquals(listOf(1, 2, 3, 1, 2), drive.tags.take(5))
    }

    @Test
    fun `a timeout and a stall are retried, the stall after clearing its halt`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        drive.faults += listOf("timeout", "stall")
        val buf = ByteBuffer.allocate(512)
        dev.read(42, buf)
        assertEquals(42L, ByteBuffer.wrap(buf.array(), 0, 8).long)
        assertEquals(listOf(0x84), drive.cleared)
    }

    @Test
    fun `a busy drive is asked again`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        drive.faults += "busy"
        dev.read(1, ByteBuffer.allocate(512))
    }

    @Test
    fun `a drive that never answers gives up with the Bulk-Only message`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        repeat(UasBlockDevice.MAX_ATTEMPTS) { drive.faults += "timeout" }
        try {
            dev.read(0, ByteBuffer.allocate(512))
            fail()
        } catch (e: TransportGaveUp) {
            assertTrue(e.message!!.startsWith("MAX_RECOVERY_ATTEMPTS Exceeded while trying to transfer command"))
            assertTrue(e.cause is UasTimeout)
        }
    }

    @Test
    fun `a medium error throws the same sense exception as Bulk-Only`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        drive.faults += "medium"
        try { dev.read(0, ByteBuffer.allocate(512)); fail() } catch (e: MediumError) { }
    }

    @Test
    fun `a status for another tag is an error, not someone else's answer`() {
        val drive = FakeUasDrive()
        val dev = opened(drive)
        drive.faults += "wrongtag"
        try { dev.read(0, ByteBuffer.allocate(512)); fail() } catch (e: IOException) {
            assertTrue(e.message!!, e.message!!.contains("status for tag"))
        }
    }

    @Test
    fun `NO SENSE and RECOVERED ERROR do not throw, other keys do`() {
        fun fixed(key: Int) = ByteArray(18).also { it[0] = 0x70; it[2] = key.toByte() }
        UasBlockDevice.checkSense(fixed(0))
        UasBlockDevice.checkSense(fixed(1))
        try { UasBlockDevice.checkSense(fixed(3)); fail() } catch (e: MediumError) { }
        // Descriptor format: key 3 in byte 1.
        try { UasBlockDevice.checkSense(byteArrayOf(0x72, 3, 0x11, 0)); fail() } catch (e: MediumError) { }
    }

    @Test
    fun `a command without a data phase sends none`() {
        val drive = FakeUasDrive()
        drive.unitAttentionOnce = false
        val dev = UasBlockDevice(drive, 0)
        dev.init()
        assertEquals(listOf(0x12, 0x00, 0x25), drive.opcodes)
        assertEquals(6, ScsiTestUnitReady(0).bCbwcbLength.toInt())
    }
}

package app.fayaz.otgmaster.usb

import me.jahnen.libaums.core.driver.scsi.commands.sense.MediaNotInserted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * Multi-slot card readers (#166, #255, #259): every slot is a LUN, and the card can be in
 * any of them. Each slot below is either empty, broken (its init throws something other
 * than "no media"), unreadable (opens, reads nothing) or a working card.
 */
class MultiLunCardReaderTest {

    private sealed interface Slot
    private object Empty : Slot
    private class Broken(val message: String) : Slot
    private object Unreadable : Slot
    private object Card : Slot

    private class Opened(val lun: Int, val readable: Boolean)

    private val log = mutableListOf<String>()

    private fun pick(vararg slots: Slot): Opened = pickLun(
        slots.size,
        open = { lun ->
            when (val s = slots[lun]) {
                Empty -> throw MediaNotInserted(null)
                is Broken -> throw IOException(s.message)
                Unreadable -> Opened(lun, readable = false)
                Card -> Opened(lun, readable = true)
            }
        },
        reads = { it.readable },
        log = { log += it },
    )

    @Test
    fun `a card behind a slot that fails to open is still found`() {
        // #166 and #255: the empty first slot failed INQUIRY with MAX_RECOVERY_ATTEMPTS,
        // and the opener gave up on the whole reader. On the old loop this throws.
        val unit = pick(Broken("MAX_RECOVERY_ATTEMPTS Exceeded"), Card)
        assertEquals(1, unit.lun)
        assertTrue(log.single(), log.single().startsWith("USB: LUN 0 of 2 could not be opened: MAX_RECOVERY_ATTEMPTS"))
    }

    @Test
    fun `a slot that opens but cannot read is passed over for one that can`() {
        // #259: an empty slot gave a size and then failed every read at block 0.
        val unit = pick(Unreadable, Card)
        assertEquals(1, unit.lun)
    }

    @Test
    fun `an empty slot is skipped, as before`() {
        assertEquals(2, pick(Empty, Empty, Card).lun)
        assertEquals(listOf("USB: LUN 0 of 3: no card in this slot", "USB: LUN 1 of 3: no card in this slot"), log)
    }

    @Test
    fun `when no slot reads, the first that opened is still offered`() {
        // A drive that refuses the probe's size can still be read a block at a time,
        // so it is offered rather than refused, as a single-unit drive always was.
        val unit = pick(Empty, Unreadable, Unreadable)
        assertEquals(1, unit.lun)
        assertEquals("USB: no other LUN could be read; using LUN 1", log.last())
    }

    @Test
    fun `a single-unit drive that fails throws its own error unchanged`() {
        val error = IOException("Could not read from device")
        try {
            pickLun(1, open = { throw error }, reads = { _: Opened -> true }, log = { log += it })
            fail("expected the drive's own error")
        } catch (e: IOException) {
            assertSame(error, e)
        }
        assertTrue(log.isEmpty())
    }

    @Test
    fun `a single-unit drive that cannot read is offered without a word, as before`() {
        assertEquals(0, pick(Unreadable).lun)
        assertTrue(log.isEmpty())
    }

    @Test
    fun `every slot failing names each one`() {
        try {
            pick(Broken("first"), Empty, Broken("third"))
            fail("expected an error")
        } catch (e: IOException) {
            assertEquals("no logical unit could be opened: LUN 0: first; LUN 2: third", e.message)
        }
    }

    @Test
    fun `no card anywhere says so`() {
        try {
            pick(Empty, Empty)
            fail("expected an error")
        } catch (e: IOException) {
            assertEquals("no media inserted in any logical unit", e.message)
        }
    }
}

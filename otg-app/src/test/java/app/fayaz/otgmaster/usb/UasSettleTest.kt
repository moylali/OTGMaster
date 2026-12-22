package app.fayaz.otgmaster.usb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wait before claiming a drive Android's uas driver has (#304), against a fake clock. The
 * timelines are the Retroid Pocket 6's dmesg with the Kingston XS1000, in ms after a plug-in
 * at [P] (0 means "none" to UasSettle, as elapsedRealtime never is that early).
 */
class UasSettleTest {

    /** A clock that starts [start] ms after the plug-in; [driverAt] takes the same offsets. */
    private class Run(start: Long, private val driverAt: (Long) -> String?) {
        var t = P + start
        val offset get() = t - P
        fun await(pluggedInAt: Long, releasedAt: Long = 0L) = UasSettle.await(
            pluggedInAt, releasedAt, now = { t }, sleep = { t += it }, driver = { driverAt(t - P) })
    }

    private companion object { const val P = 1_000_000L }

    private val alwaysUas: (Long) -> String? = { "uas" }

    @Test
    fun `nothing to wait for without a recent plug-in or release`() {
        assertNull(Run(start = 60_000, driverAt = alwaysUas).await(pluggedInAt = 0))
        assertNull(Run(start = 60_000, driverAt = alwaysUas).await(pluggedInAt = P + 50_000))
        assertNull(Run(start = 60_000, driverAt = alwaysUas).await(pluggedInAt = 0, releasedAt = P + 58_000))
    }

    @Test
    fun `an open right after a plug-in waits 7 s from the plug-in`() {
        // 757.611 uas bound, 757.643 the app claimed: 32 ms.
        val run = Run(start = 32, driverAt = alwaysUas)
        val outcome = run.await(pluggedInAt = P)!!
        assertEquals(UasSettle.AFTER_PLUG_IN_MS, run.offset)
        assertEquals(UasSettle.AFTER_PLUG_IN_MS - 32, outcome.waitedMs)
        assertEquals(0, outcome.rebinds)
        assertFalse(outcome.hitLimit)
    }

    @Test
    fun `a reset at plug-in ends the wait 1 s after uas binds again`() {
        // 830.314 uas bound; reset requested ~830.56, uas held on until pre_reset timed out at
        // 835.563, unbound, reset, bound again at 835.789. Relative: unbound 5.25 to 5.48 s.
        val run = Run(start = 30) { t -> if (t in 5_250 until 5_480) null else "uas" }
        val outcome = run.await(pluggedInAt = P)!!
        assertEquals(1, outcome.rebinds)
        assertTrue("claimed at ${run.offset}", run.offset in 6_480..6_480 + UasSettle.POLL_MS)
        assertFalse(outcome.hitLimit)
    }

    @Test
    fun `a rebind close to the deadline still gets its 1 s`() {
        val run = Run(start = 30) { t -> if (t in 6_700 until 6_800) null else "uas" }
        val outcome = run.await(pluggedInAt = P)!!
        assertEquals(1, outcome.rebinds)
        assertTrue("claimed at ${run.offset}", run.offset >= 6_800 + UasSettle.AFTER_REBIND_MS)
    }

    @Test
    fun `uas not bound at the deadline makes the wait go on, up to the limit`() {
        val run = Run(start = 30) { t -> if (t >= 6_000) null else "uas" }
        val outcome = run.await(pluggedInAt = P)!!
        assertEquals(UasSettle.AFTER_PLUG_IN_MS + UasSettle.LONGEST_EXTRA_MS, run.offset)
        assertTrue(outcome.hitLimit)
        assertFalse(outcome.uasBound)
    }

    @Test
    fun `an open after the app's own release waits 1,5 s from it`() {
        val run = Run(start = 100_200, driverAt = alwaysUas)
        run.await(pluggedInAt = P, releasedAt = P + 100_000)!!
        assertEquals(100_000 + UasSettle.AFTER_RELEASE_MS, run.offset)
    }

    @Test
    fun `an open long after plug-in is not held up by it`() {
        val run = Run(start = 20_000, driverAt = alwaysUas)
        assertNull(run.await(pluggedInAt = P))
        assertEquals(20_000, run.offset)
    }
}

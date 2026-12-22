package app.fayaz.otgmaster.usb

/**
 * When the app may claim a drive that Android's uas driver has (#304).
 *
 * Claiming the interface disconnects uas (UsbDeviceConnection.claimInterface with force), and
 * uas then drops whatever command it has open (`uas_zap_pending ... inflight: CMD` in dmesg).
 * A Kingston XS1000 on a Retroid Pocket 6 answered no command from the app after that: the
 * app's INQUIRY was taken (its Command IU completed) and no status came back. dmesg showed the
 * app claiming 30 to 50 ms after uas bound, because it opens a drive as soon as it is plugged
 * in, and once 7 ms after its own release had let uas bind again.
 *
 * So the claim waits until uas is likely idle:
 * - [AFTER_PLUG_IN_MS] after a plug-in. At some plug-ins Android's UsbService gets -71 reading
 *   the drive's strings and uas's first command sticks; the kernel then waits 5 s for it
 *   (`uas_pre_reset: timed out`), resets the drive and binds uas again, about 5.5 s after
 *   plug-in. A wait shorter than that claims in the middle of it, and the reset still to come
 *   takes the claim away.
 * - [AFTER_RELEASE_MS] after the app released a UAS drive itself, since uas binds again at once
 *   and scans the drive.
 * - [AFTER_REBIND_MS] after uas is seen binding again during the wait, for its scan, whether
 *   that ends the wait sooner or later than the deadline.
 * The claim also waits while uas is not bound (between the unbind and the rebind of a reset),
 * and never longer than [LONGEST_EXTRA_MS] past the first deadline.
 *
 * The times are SystemClock.elapsedRealtime, recorded in this process. [await] takes the clock,
 * the sleep and the driver query as parameters, so it is tested without a device.
 */
internal object UasSettle {
    const val UAS = "uas"
    const val AFTER_PLUG_IN_MS = 7_000L
    const val AFTER_RELEASE_MS = 1_500L
    const val AFTER_REBIND_MS = 1_000L
    const val LONGEST_EXTRA_MS = 5_000L
    const val POLL_MS = 50L

    /** The last USB plug-in this process heard of, or 0. Any device: plug-ins are rare. */
    @Volatile
    var pluggedInAt = 0L
        private set

    /** When this process last released a drive it had opened over UAS, or 0. */
    @Volatile
    var releasedAt = 0L
        private set

    fun pluggedIn(now: Long = android.os.SystemClock.elapsedRealtime()) { pluggedInAt = now }

    fun released(now: Long = android.os.SystemClock.elapsedRealtime()) { releasedAt = now }

    /** How a wait ended, for the log. */
    data class Outcome(val waitedMs: Long, val rebinds: Int, val uasBound: Boolean, val hitLimit: Boolean)

    /**
     * Waits until the drive may be claimed, polling [driver] (the kernel driver on the drive's
     * interface, or null) every [POLL_MS]. Returns null when there was nothing to wait for.
     */
    fun await(
        pluggedInAt: Long,
        releasedAt: Long,
        now: () -> Long,
        sleep: (Long) -> Unit,
        driver: () -> String?,
    ): Outcome? {
        val start = now()
        var deadline = maxOf(
            if (pluggedInAt > 0) pluggedInAt + AFTER_PLUG_IN_MS else 0L,
            if (releasedAt > 0) releasedAt + AFTER_RELEASE_MS else 0L,
        )
        if (deadline <= start) return null
        val limit = deadline + LONGEST_EXTRA_MS
        var bound = driver() == UAS
        var rebinds = 0
        while (true) {
            val t = now()
            if (t >= limit) return Outcome(t - start, rebinds, bound, hitLimit = true)
            if (t >= deadline && bound) return Outcome(t - start, rebinds, bound, hitLimit = false)
            sleep(minOf(POLL_MS, maxOf(1L, (if (bound) deadline else limit) - t)))
            val isUas = driver() == UAS
            if (isUas && !bound) {
                rebinds++
                deadline = now() + AFTER_REBIND_MS
            }
            bound = isUas
        }
    }
}

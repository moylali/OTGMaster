package app.fayaz.otgmaster.usb

import app.fayaz.otgmaster.reasonOf
import me.jahnen.libaums.core.driver.scsi.commands.sense.MediaNotInserted
import java.io.IOException

/**
 * Which logical unit of a USB mass-storage device to open: on a multi-slot card reader,
 * each slot is its own LUN, and the card can be in any of them.
 *
 * [open] initialises LUN n and throws [MediaNotInserted] for an empty slot. [reads] says
 * whether the opened unit could read its first block. The first unit that opens and reads
 * is returned. A unit that opens but reads nothing is kept as a fallback, in case no other
 * unit does better, since a drive that will not take the probe's size can still be read one
 * block at a time.
 *
 * Up to 0.5.4 the opener stopped at the first error that was not "no media": an empty slot
 * that failed INQUIRY or READ CAPACITY some other way ended the whole reader, and a card in
 * a later slot was never looked at. #166 (Pixel 9, a multi-slot reader, LUKS card) and #255
 * (Pixel 9, Lexar RW470, a two-slot reader) both failed in exactly that step.
 *
 * Each skipped unit leaves one line in the app's log, so a report says which slot held what.
 * A device with a single unit keeps its old behaviour exactly: its error is thrown as it was.
 */
internal fun <T> pickLun(
    lunCount: Int,
    open: (lun: Int) -> T,
    reads: (T) -> Boolean,
    log: (String) -> Unit,
): T {
    require(lunCount >= 1) { "a device has at least one logical unit" }
    var fallback: Pair<Int, T>? = null
    var firstError: Exception? = null
    val errors = mutableListOf<String>()
    for (lun in 0 until lunCount) {
        val unit = try {
            open(lun)
        } catch (e: MediaNotInserted) {
            if (lunCount > 1) log("USB: LUN $lun of $lunCount: no card in this slot")
            continue
        } catch (e: Exception) {
            if (lunCount == 1) throw e
            log("USB: LUN $lun of $lunCount could not be opened: ${reasonOf(e)}; trying the next one")
            errors += "LUN $lun: ${reasonOf(e)}"
            if (firstError == null) firstError = e
            continue
        }
        if (reads(unit) || lunCount == 1) return unit
        log("USB: LUN $lun of $lunCount opened, but its first block could not be read; trying the next one")
        if (fallback == null) fallback = lun to unit
    }
    fallback?.let { (lun, unit) ->
        log("USB: no other LUN could be read; using LUN $lun")
        return unit
    }
    throw IOException(
        if (errors.isEmpty()) "no media inserted in any logical unit"
        else "no logical unit could be opened: ${errors.joinToString("; ")}",
        firstError,
    )
}

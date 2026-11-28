package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.recovery.DeletedFile
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the recovery dialog gets from the engine through the door (slice 5a) survives the crossing. */
class RecoveryJsonTest {
    @Test
    fun `files round trip, with and without a modified time`() {
        val files = listOf(
            DeletedFile("DCIM/Camera/IMG_0001.jpg", 2_345_678L, 4242L, DeletedFile.State.RECOVERABLE, 1_795_000_000_000L, true),
            DeletedFile("notes/ü ñ.txt", 0L, 0L, DeletedFile.State.OVERWRITTEN, null, false),
            DeletedFile("a/b", 1L, 7L, DeletedFile.State.PARTLY_OVERWRITTEN, 0L),
        )
        assertEquals(files, RecoveryJson.files(RecoveryJson.files(files)))
        assertEquals(emptyList<DeletedFile>(), RecoveryJson.files(RecoveryJson.files(emptyList())))
    }

    @Test
    fun `state round trips while scanning, failed and after a copy`() {
        listOf(
            RecoveryJobs.State(folders = 12, found = 3),
            RecoveryJobs.State(error = "IOException: gone", stopped = false),
            RecoveryJobs.State(scanned = true, found = 9, stopped = true),
            RecoveryJobs.State(scanned = true, copying = true, copyIndex = 2, copyTotal = 5),
            RecoveryJobs.State(scanned = true, copied = RecoveryJobs.Copied(4, 5, "Recovered 2026-11-28 05.40")),
        ).forEach { assertEquals(it, RecoveryJson.state(RecoveryJson.state(it))) }
    }
}

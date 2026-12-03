package app.fayaz.otgmaster.engine

import app.fayaz.otgmaster.backup.BackupExecutor
import app.fayaz.otgmaster.backup.BackupJob
import app.fayaz.otgmaster.backup.BackupPrompts
import app.fayaz.otgmaster.backup.Endpoint
import app.fayaz.otgmaster.backup.JobType
import app.fayaz.otgmaster.backup.PendingConfirmation
import app.fayaz.otgmaster.backup.RunRecord
import app.fayaz.otgmaster.backup.RunStats
import app.fayaz.otgmaster.backup.RunStatus
import app.fayaz.otgmaster.backup.Schedule
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

/** What Manage backups and the backup dialogs get from the engine through the door (slice 5b) survives the crossing. */
class BackupJsonTest {
    private val job = BackupJob(
        id = "6f1c-job", name = "Phone photos", type = JobType.INCREMENTAL,
        source = Endpoint("content://com.android.externalstorage.documents/tree/primary%3ADCIM", "Phone", "internal", mapOf("path" to "/DCIM")),
        destination = Endpoint("content://app.fayaz.otgmaster.documents/tree/d1%3A%2F", "PNY · Partition 10 (exFAT)", "otg",
            mapOf("drive_id" to "d1", "serial" to "EF450", "filesystem" to "exFAT")),
        destinationFolder = "Phone photos", schedule = Schedule(intervalHours = 168), createdAt = 1_795_000_000_000L,
        lastSuccessAt = 1_795_000_100_000L, lastStatus = "SUCCESS", lastMessage = "12 files",
        pendingConfirmation = PendingConfirmation(10, 5, 100, 20, "low space", 1_795_000_200_000L),
        corruptedAt = 1_795_000_300_000L, corruptedReason = "pack 3f… is missing",
    )

    @Test
    fun `an empty state round trips`() {
        val s = BackupDoor.State()
        assertEquals(s, BackupJson.state(BackupJson.state(s)))
    }

    @Test
    fun `a state with a job, a run, the prompts and a mounted backup round trips`() {
        val plain = job.copy(id = "plain-2", name = "Docs", type = JobType.ONE_TIME_COPY, pendingConfirmation = null, corruptedAt = null, corruptedReason = null)
        val s = BackupDoor.State(
            jobs = listOf(job, plain), revision = 42, busy = setOf(job.id),
            runs = mapOf(
                job.id to BackupExecutor.RunState(job.id, "Backing up Phone photos", "3 of 12 files · 4 MB", 0.25f, waiting = false),
                plain.id to BackupExecutor.RunState(plain.id, "Docs", finished = true, failed = true, message = "Destination not connected"),
            ),
            due = BackupPrompts.Due("PNY", listOf(job.id, plain.id), laterFirst = true),
            progress = job.id, corrupted = plain.id,
            snapshots = mapOf(job.id to BackupDoor.Snapshots(3, "a1b2c3", 1_795_000_100_000L), plain.id to BackupDoor.Snapshots(0, null, null)),
            missingPassword = setOf(job.id), justMountedId = "bk6f1cjob", justMountedName = "Phone photos",
        )
        assertEquals(s, BackupJson.state(BackupJson.state(s)))
    }

    @Test
    fun `history round trips`() {
        val runs = listOf(
            RunRecord(id = "r2", jobId = job.id, kind = "backup", reason = "manual", startedAt = 20, finishedAt = 30, status = RunStatus.SUCCESS,
                snapshotId = "a1b2c3", stats = RunStats(files = 12, totalBytes = 4096), errors = listOf("one unreadable")),
            RunRecord(id = "r1", jobId = job.id, kind = "restore", reason = "switch", startedAt = 10, finishedAt = 11, status = RunStatus.CANCELLED),
        )
        assertEquals(runs, BackupJson.history(JSONArray(runs.map { it.toJson() }).toString()))
    }
}

package app.fayaz.otgmaster.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import app.fayaz.otgmaster.OtgMasterState
import app.fayaz.otgmaster.R
import app.fayaz.otgmaster.backup.BackupDelays
import app.fayaz.otgmaster.backup.BackupExecutor
import app.fayaz.otgmaster.backup.BackupJob
import app.fayaz.otgmaster.backup.BackupMounts
import app.fayaz.otgmaster.backup.BackupPrompts
import app.fayaz.otgmaster.backup.BackupRunner
import app.fayaz.otgmaster.backup.BackupScheduler
import app.fayaz.otgmaster.backup.BackupSecrets
import app.fayaz.otgmaster.backup.BackupTargets
import app.fayaz.otgmaster.backup.Endpoint
import app.fayaz.otgmaster.backup.Format
import app.fayaz.otgmaster.backup.JobStore
import app.fayaz.otgmaster.backup.JobType
import app.fayaz.otgmaster.backup.Retention
import app.fayaz.otgmaster.backup.RunRecord
import app.fayaz.otgmaster.backup.Schedule
import app.fayaz.otgmaster.backup.SafFileTree
import app.fayaz.otgmaster.backup.SubTree
import app.fayaz.otgmaster.backup.VolumeInfo
import app.fayaz.otgmaster.backup.restic.FileTreeBackend
import app.fayaz.otgmaster.backup.restic.ResticRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backups through the engine's door (2b step 2, slice 5b). The jobs, their runs, their passwords
 * and the prompts a run raises stay in the engine (JobStore, BackupExecutor, BackupSecrets,
 * BackupPrompts, BackupMounts). The screens read a [State] copy again whenever [changes] fires,
 * and act by job id through [handle]. What reads a drive or a repository (a mount, a password
 * check, the checks before a backup is created) runs here too, on the caller's thread: the
 * screens call those off their main thread.
 *
 * A password crosses as a char array, cleared here once used ([K_PASSWORD]).
 */
object BackupDoor {
    /** How many snapshots a job has, and its newest, from the snapshot cache. */
    data class Snapshots(val count: Int, val latestId: String?, val latestTime: Long?)

    data class State(
        val jobs: List<BackupJob> = emptyList(),
        /** Bumped when a run's history or a snapshot cache changes. */
        val revision: Long = 0,
        val busy: Set<String> = emptySet(),
        val runs: Map<String, BackupExecutor.RunState> = emptyMap(),
        val due: BackupPrompts.Due? = null,
        val progress: String? = null,
        val corrupted: String? = null,
        val snapshots: Map<String, Snapshots> = emptyMap(),
        /** Incremental jobs whose password this phone does not have. */
        val missingPassword: Set<String> = emptySet(),
        /** A backup just mounted, for the main screen to toast and highlight once: its drive id and name. */
        val justMountedId: String? = null,
        val justMountedName: String? = null,
    ) {
        fun job(id: String): BackupJob? = jobs.firstOrNull { it.id == id }
    }

    /** Fires when anything a [State] holds may have changed. */
    fun changes(context: Context): Flow<Unit> {
        val store = JobStore.get(context)
        return merge(
            store.jobs.drop(1).map { }, store.revision.drop(1).map { }, BackupExecutor.busy.drop(1).map { },
            BackupExecutor.runs.drop(1).map { }, BackupPrompts.due.drop(1).map { }, BackupPrompts.progress.drop(1).map { },
            BackupPrompts.corrupted.drop(1).map { }, BackupSecrets.changes.drop(1).map { }, BackupMounts.justMounted.drop(1).map { },
        )
    }

    // Both read files (the snapshot caches, the encrypted password store), and a run's progress
    // asks for a new State each second, so each is worked out again only when what it depends on changes.
    private var snapshotsKey: Any? = null
    private var snapshotsValue: Map<String, Snapshots> = emptyMap()
    private var passwordsKey: Any? = null
    private var passwordsValue: Set<String> = emptySet()

    @Synchronized
    fun state(context: Context): State {
        val store = JobStore.get(context)
        val jobs = store.jobs.value
        val revision = store.revision.value
        val sKey = revision to jobs.map { it.id }
        if (sKey != snapshotsKey) {
            snapshotsValue = jobs.associate { j ->
                val list = store.snapshots(j.id)
                j.id to Snapshots(list.size, list.lastOrNull()?.id, list.lastOrNull()?.time)
            }
            snapshotsKey = sKey
        }
        val pKey = BackupSecrets.changes.value to jobs.map { it.id to it.type }
        if (pKey != passwordsKey) {
            val incremental = jobs.filter { it.type == JobType.INCREMENTAL }
            passwordsValue = if (incremental.isEmpty()) emptySet() else BackupSecrets(context).let { s ->
                incremental.filter { s.password(it.id) == null }.map { it.id }.toSet()
            }
            passwordsKey = pKey
        }
        val just = BackupMounts.justMounted.value
        return State(
            jobs = jobs, revision = revision, busy = BackupExecutor.busy.value, runs = BackupExecutor.runs.value,
            due = BackupPrompts.due.value, progress = BackupPrompts.progress.value, corrupted = BackupPrompts.corrupted.value,
            snapshots = snapshotsValue, missingPassword = passwordsValue, justMountedId = just?.id, justMountedName = just?.name,
        )
    }

    /** Every run of every job, newest first. */
    fun history(context: Context): List<RunRecord> {
        val store = JobStore.get(context)
        return store.jobs.value.flatMap { store.history(it.id) }.sortedByDescending { it.startedAt }
    }

    // --- The calls -------------------------------------------------------------------------

    const val M_STATE = "backupState"; const val M_HISTORY = "backupHistory"
    const val M_SET_INTERVAL = "backupSetInterval"; const val M_START = "backupStart"
    const val M_RESTORE_LATEST = "backupRestoreLatest"; const val M_CANCEL = "backupCancel"
    const val M_CLEAR_RESULT = "backupClearResult"; const val M_SHOW_PROGRESS = "backupShowProgress"
    const val M_ASK_RECREATE = "backupAskRecreate"; const val M_ASK_DUE = "backupAskDue"
    const val M_ANSWERED = "backupAnswered"; const val M_DELAY = "backupDelay"; const val M_SNOOZE = "backupSnooze"
    const val M_REACHABLE = "backupReachable"; const val M_MISSING_ENDS = "backupMissingEnds"
    const val M_RELINK = "backupRelink"; const val M_REMOVE = "backupRemove"
    const val M_PASSWORD = "backupPassword"; const val M_ENTER_PASSWORD = "backupEnterPassword"
    const val M_MOUNT = "backupMount"; const val M_FIND_EXISTING = "backupFindExisting"
    const val M_OPENS_EXISTING = "backupOpensExisting"; const val M_CREATE = "backupCreate"
    const val M_HOLDS_BACKUP = "backupHolds"; const val M_MOUNT_FOLDER = "backupMountFolder"
    const val M_ANNOUNCED = "backupAnnounced"; const val M_MAIN_VISIBLE = "backupMainVisible"
    const val M_NOTIFICATION_TAP = "backupNotificationTap"; const val M_ENSURE_PERIODIC = "backupEnsurePeriodic"

    const val K_STATE = "state"; const val K_HISTORY = "history"; const val K_JOB = "job"; const val K_JOBS = "jobs"
    const val K_HOURS = "hours"; const val K_OP = "op"; const val K_REASON = "reason"; const val K_READ_DATA = "readData"
    const val K_SHOW = "show"; const val K_URI = "uri"; const val K_MINUTES = "minutes"; const val K_DUE = "due"
    const val K_PASSWORD = "password"; const val K_RESULT = "result"; const val K_ERROR = "error"; const val K_DAMAGED = "damaged"
    const val K_NAME = "name"; const val K_KIND = "kind"; const val K_INTO = "into"; const val K_FOLDER = "folder"
    const val K_SOURCE = "source"; const val K_TARGET = "target"; const val K_SOURCE_TITLE = "sourceTitle"
    const val K_TARGET_TITLE = "targetTitle"; const val K_INCREMENTAL = "incremental"; const val K_VISIBLE = "visible"
    const val K_LATER = "later"; const val K_PROGRESS_JOB = "progressJob"; const val K_CORRUPT_JOB = "corruptJob"

    const val OP_BACKUP = "backup"; const val OP_CHECK = "check"; const val OP_RECREATE = "recreate"

    /** Handles [method] if it is a backup call, into [out]. False if it is not one. */
    fun handle(context: Context, method: String, arg: String?, extras: Bundle?, out: Bundle): Boolean {
        val b = extras ?: Bundle()
        when (method) {
            M_STATE -> out.putString(K_STATE, BackupJson.state(state(context)))
            M_HISTORY -> out.putString(K_HISTORY, JSONArray(history(context).map { it.toJson() }).toString())
            M_SET_INTERVAL -> JobStore.get(context).update(arg!!) {
                it.copy(schedule = it.schedule.copy(intervalHours = b.getInt(K_HOURS), autoRun = true))
            }
            M_START -> out.putBoolean(K_RESULT, onMain { start(context, arg!!, b) })
            M_RESTORE_LATEST -> out.putBoolean(K_RESULT, onMain { restoreLatest(context, arg!!, Uri.parse(b.getString(K_URI)!!)) })
            M_CANCEL -> BackupExecutor.cancel(arg!!)
            M_CLEAR_RESULT -> BackupExecutor.clearResult(arg!!)
            M_SHOW_PROGRESS -> BackupPrompts.showProgress(arg)
            M_ASK_RECREATE -> BackupPrompts.askRecreate(arg)
            M_ASK_DUE -> BackupPrompts.ask(BackupJson.due(JSONObject(b.getString(K_DUE)!!)))
            M_ANSWERED -> BackupPrompts.answered()
            M_DELAY -> onMain { b.getStringArrayList(K_JOBS).orEmpty().forEach { BackupDelays.schedule(context, it, b.getInt(K_MINUTES)) } }
            M_SNOOZE -> onMain { b.getStringArrayList(K_JOBS).orEmpty().forEach { BackupScheduler.snooze(context, it) } }
            M_REACHABLE -> {
                val store = JobStore.get(context)
                out.putStringArrayList(K_JOBS, ArrayList(b.getStringArrayList(K_JOBS).orEmpty()
                    .filter { id -> store.job(id)?.let { BackupScheduler.reachable(context, it) } == true }))
            }
            M_MISSING_ENDS -> out.putString(K_RESULT, JobStore.get(context).job(arg!!)?.let { BackupScheduler.missingEnds(context, it) }.orEmpty())
            M_RELINK -> relink(context, arg!!, Uri.parse(b.getString(K_URI)!!))
            M_REMOVE -> onMain { remove(context, arg!!) }
            M_PASSWORD -> out.putCharArray(K_PASSWORD, BackupSecrets(context).password(arg!!)?.toCharArray())
            M_ENTER_PASSWORD -> withPassword(b) { out.putString(K_ERROR, enterPassword(context, arg!!, it)) }
            M_MOUNT -> mount(context, arg!!, out)
            M_FIND_EXISTING -> findExisting(context, Uri.parse(b.getString(K_INTO)!!), Uri.parse(arg!!), out)
            M_OPENS_EXISTING -> withPassword(b) { pw ->
                out.putBoolean(K_RESULT, runCatching {
                    BackupTargets.opensExisting(context, Uri.parse(b.getString(K_INTO)!!), arg!!, pw)
                }.onFailure {
                    OtgMasterState.logFailure("backup-existing", "Could not open the backup \"$arg\"", it)
                }.getOrDefault(false))
            }
            M_CREATE -> withPassword(b) { out.putString(K_ERROR, create(context, b, it)) }
            M_HOLDS_BACKUP -> out.putBoolean(K_RESULT, BackupMounts.holdsBackup(context, Uri.parse(arg!!)))
            M_MOUNT_FOLDER -> mountFolder(context, Uri.parse(arg!!), b, out)
            M_ANNOUNCED -> BackupMounts.announced()
            M_MAIN_VISIBLE -> BackupPrompts.mainVisible = b.getBoolean(K_VISIBLE)
            M_NOTIFICATION_TAP -> notificationTap(context, b)
            M_ENSURE_PERIODIC -> runCatching { BackupScheduler.ensurePeriodic(context) }
                .onFailure { OtgMasterState.logFailure("backup-scheduler", "Could not schedule the hourly backup check", it) }
            else -> return false
        }
        return true
    }

    /** The password in [b] as a String for the restic and keystore code, which take one; the array is cleared after. */
    private inline fun withPassword(b: Bundle, use: (String) -> Unit) {
        val chars = b.getCharArray(K_PASSWORD) ?: CharArray(0)
        try { use(String(chars)) } finally { chars.fill('\u0000') }
    }

    private fun start(context: Context, jobId: String, b: Bundle): Boolean {
        val op = when (b.getString(K_OP)) {
            OP_CHECK -> BackupExecutor.Op.Check(readData = b.getBoolean(K_READ_DATA))
            OP_RECREATE -> BackupExecutor.Op.Recreate
            else -> BackupExecutor.Op.Backup(b.getString(K_REASON) ?: "manual")
        }
        val started = BackupExecutor.start(context, jobId, op)
        if (b.getBoolean(K_SHOW)) BackupPrompts.showProgress(jobId)
        return started
    }

    /** Restores the newest snapshot into a new folder in [target]. False when there is none yet. */
    private fun restoreLatest(context: Context, jobId: String, target: Uri): Boolean {
        val store = JobStore.get(context)
        val job = store.job(jobId) ?: return false
        val snap = store.snapshots(jobId).maxByOrNull { it.time }
        if (snap == null) {
            OtgMasterState.log("Restore \"${job.name}\": no snapshot yet")
            return false
        }
        BackupExecutor.start(context, jobId, BackupExecutor.Op.Restore(snap.id, "", target,
            "${job.name} ${Format.dateTime(snap.time).replace(':', '.')}", safety = false))
        BackupPrompts.showProgress(jobId)
        return true
    }

    private fun grantLost(context: Context, end: Endpoint): Boolean = end.kind != VolumeInfo.KIND_OTG &&
        context.contentResolver.persistedUriPermissions.none { it.uri.toString() == end.uri }

    /** Choose folder again: the end whose grant was lost, the target first, now names [uri]. */
    private fun relink(context: Context, jobId: String, uri: Uri) {
        val job = JobStore.get(context).update(jobId) { j ->
            val end = { e: Endpoint -> e.copy(uri = uri.toString(), info = VolumeInfo.capture(context, uri, withFreeSpace = false)) }
            if (grantLost(context, j.destination)) j.copy(destination = end(j.destination)) else j.copy(source = end(j.source))
        } ?: return
        OtgMasterState.log("Backup \"${job.name}\": folder set to ${VolumeInfo.displayPath(context, uri)}")
    }

    /** Forgets a job: its notifications, its waiting start, its password, and the folder grants nothing else uses. The backups on the drive stay. */
    private fun remove(context: Context, jobId: String) {
        val store = JobStore.get(context)
        val job = store.job(jobId) ?: return
        BackupScheduler.forget(context, job.id)
        store.delete(job.id)
        BackupSecrets(context).forget(job.id)
        val stillUsed = store.jobs.value.flatMap { listOf(it.source.uri, it.destination.uri) }.toSet()
        listOf(job.source.uri, job.destination.uri).distinct().filterNot { it in stillUsed }.forEach { uri ->
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                .recoverCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        OtgMasterState.log("Backup \"${job.name}\" removed (the backups on the drive were kept)")
    }

    /** A password for a backup this phone has none for: saved once it opens the repository. Returns what went wrong, or null. */
    private fun enterPassword(context: Context, jobId: String, password: String): String? {
        val job = JobStore.get(context).job(jobId) ?: return null
        val dst = Uri.parse(job.destination.uri)
        val problem = if (!VolumeInfo.isAvailable(context, dst)) context.getString(R.string.backups_mount_connect, VolumeInfo.summary(job.destination.info))
        else runCatching {
            val tree = SubTree(SafFileTree(context.contentResolver, dst), job.destinationFolder)
            if (ResticRepository.open(FileTreeBackend(tree), password.toByteArray()) == null) context.getString(R.string.backups_browse_wrong) else null
        }.getOrElse {
            OtgMasterState.logFailure("backup-password", "Could not check the password of \"${job.name}\"", it)
            context.getString(R.string.backups_mount_failed, job.name, it.message ?: it.javaClass.simpleName)
        }
        if (problem != null) {
            OtgMasterState.log("Backup \"${job.name}\": password not saved: $problem")
            return problem
        }
        BackupSecrets(context).setPassword(job.id, password)
        OtgMasterState.log("Backup \"${job.name}\": password saved on this phone")
        return null
    }

    /**
     * Mounts the job's repository with its saved password. [K_RESULT] true when it is mounted; else
     * [K_DAMAGED] when the repository is damaged (the job is marked so and the offer to recreate it
     * is raised), or [K_ERROR] for the dialog.
     */
    private fun mount(context: Context, jobId: String, out: Bundle) {
        val job = JobStore.get(context).job(jobId) ?: return
        runCatching { BackupMounts.mount(context, job) }.onSuccess { out.putBoolean(K_RESULT, true) }.onFailure {
            OtgMasterState.logFailure("backup-mount", "Could not mount the backup \"${job.name}\"", it)
            if (BackupRunner.isDamage(it)) {
                BackupRunner(context).markCorrupted(job, it.message ?: "the backup is damaged")
                JobStore.get(context).job(job.id)?.let { j -> BackupPrompts.corruptionFound(context, j) }
                out.putBoolean(K_DAMAGED, true)
            } else out.putString(K_ERROR, context.getString(R.string.backups_mount_failed, job.name, it.message ?: it.javaClass.simpleName))
        }
    }

    /** Select existing: [K_KIND] is found (with [K_NAME]), outside, none, or unreadable. */
    private fun findExisting(context: Context, into: Uri, chosen: Uri, out: Bundle) {
        val found = runCatching { BackupTargets.findExisting(context, into, chosen) }.onFailure {
            OtgMasterState.logFailure("backup-existing", "Could not read the chosen folder", it)
        }.getOrNull()
        when (found) {
            is BackupTargets.Existing.Found -> { out.putString(K_KIND, "found"); out.putString(K_NAME, found.name) }
            BackupTargets.Existing.NotInTarget -> out.putString(K_KIND, "outside")
            BackupTargets.Existing.NoBackup -> out.putString(K_KIND, "none")
            null -> out.putString(K_KIND, "unreadable")
        }
    }

    /** A new backup from the setup form: checked against the target and the other jobs, saved, and started. Returns why not, or null. */
    private fun create(context: Context, b: Bundle, password: String): String? {
        val src = Uri.parse(b.getString(K_SOURCE)!!)
        val dst = Uri.parse(b.getString(K_TARGET)!!)
        val name = b.getString(K_NAME)!!.trim()
        val folderName = name.replace('/', '-')
        val incremental = b.getBoolean(K_INCREMENTAL)
        val intervalHours = b.getInt(K_HOURS)
        val store = JobStore.get(context)
        val problem = if (src == dst) context.getString(R.string.backup_same_folder) else runCatching {
            BackupTargets.refusal(context, store.jobs.value, dst, folderName, incremental, password)
        }.getOrElse {
            OtgMasterState.logFailure("backup-target", "Could not check the chosen target", it)
            context.getString(R.string.backup_target_unreadable, it.message ?: it.javaClass.simpleName)
        }
        if (problem != null) {
            OtgMasterState.log("Backup \"$name\" not created: $problem")
            return problem
        }
        return runCatching {
            val job = BackupJob(
                name = name,
                type = if (incremental) JobType.INCREMENTAL else JobType.ONE_TIME_COPY,
                source = Endpoint(src.toString(), b.getString(K_SOURCE_TITLE).orEmpty(), VolumeInfo.kindOf(src), VolumeInfo.capture(context, src, withFreeSpace = false)),
                destination = Endpoint(dst.toString(), b.getString(K_TARGET_TITLE).orEmpty(), VolumeInfo.kindOf(dst), VolumeInfo.capture(context, dst, withFreeSpace = false)),
                destinationFolder = folderName,
                schedule = Schedule(intervalHours = intervalHours, autoRun = intervalHours > 0, remindAfterHours = 0),
                retention = if (incremental) Retention(keepLast = 3, keepDaily = 7, keepWeekly = 4, keepMonthly = 12) else Retention(),
            )
            if (incremental) BackupSecrets(context).setPassword(job.id, password)
            store.upsert(job)
            onMain {
                BackupExecutor.start(context, job.id, BackupExecutor.Op.Backup("first"))
                BackupPrompts.showProgress(job.id)
            }
            OtgMasterState.log("Backup \"${job.name}\" created: ${VolumeInfo.displayPath(context, src)} → " +
                "${VolumeInfo.displayPath(context, dst)}/${job.destinationFolder} (${if (incremental) "incremental" else "plain"})")
        }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
    }

    /**
     * Mount backup on the main screen, for a folder the user picked. With no [K_PASSWORD], one of
     * this phone's backups with its saved password; [K_RESULT] false then means the password has
     * to be asked. With one, [K_RESULT] false means it does not open the backup. [K_ERROR] when the
     * mount failed, already logged.
     */
    private fun mountFolder(context: Context, folder: Uri, b: Bundle, out: Bundle) {
        val result = if (b.containsKey(K_PASSWORD)) {
            var r: Result<Any?> = Result.success(null)
            withPassword(b) { pw -> r = runCatching { BackupMounts.mountFolder(context, folder, pw) } }
            r
        } else runCatching { BackupMounts.mountAsJob(context, folder) }
        result.onSuccess { out.putBoolean(K_RESULT, it != null) }.onFailure {
            val name = VolumeInfo.displayPath(context, folder)
            OtgMasterState.logFailure("backup-browse", "Could not mount the backup at $name", it)
            out.putString(K_ERROR, context.getString(R.string.backups_mount_failed, name, it.message ?: it.javaClass.simpleName))
        }
    }

    /** What a tap on one of the backup notifications asked for (BackupNotifications' extras, read by the screen). */
    private fun notificationTap(context: Context, b: Bundle) {
        b.getString(K_PROGRESS_JOB)?.let { BackupPrompts.showProgress(it) }
        b.getString(K_CORRUPT_JOB)?.let { BackupPrompts.askRecreate(it) }
        val dueJob = b.getString(K_JOB) ?: return
        val job = JobStore.get(context).job(dueJob) ?: return
        BackupPrompts.ask(BackupPrompts.Due(BackupScheduler.driveNames(job), listOf(job.id), laterFirst = b.getBoolean(K_LATER)))
    }
}

/** [BackupDoor.State] as JSON, both ways; the jobs and runs use their own codecs. */
object BackupJson {
    fun state(s: BackupDoor.State): String = JSONObject()
        .put("jobs", JSONArray(s.jobs.map { it.toJson() }))
        .put("revision", s.revision)
        .put("busy", JSONArray(s.busy.toList()))
        .put("runs", JSONArray(s.runs.values.map(::run)))
        .put("due", s.due?.let(::due) ?: JSONObject.NULL)
        .put("progress", s.progress ?: JSONObject.NULL)
        .put("corrupted", s.corrupted ?: JSONObject.NULL)
        .put("snapshots", JSONObject().apply {
            s.snapshots.forEach { (id, n) ->
                put(id, JSONObject().put("count", n.count).put("latestId", n.latestId ?: JSONObject.NULL).put("latestTime", n.latestTime ?: JSONObject.NULL))
            }
        })
        .put("missingPassword", JSONArray(s.missingPassword.toList()))
        .put("justMountedId", s.justMountedId ?: JSONObject.NULL)
        .put("justMountedName", s.justMountedName ?: JSONObject.NULL)
        .toString()

    fun state(text: String): BackupDoor.State {
        val o = JSONObject(text)
        fun str(k: String) = if (o.isNull(k)) null else o.getString(k)
        fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
        val jobs = o.getJSONArray("jobs").let { a -> (0 until a.length()).map { BackupJob.fromJson(a.getJSONObject(it)) } }
        val runs = o.getJSONArray("runs").let { a -> (0 until a.length()).map { run(a.getJSONObject(it)) } }
        val snaps = o.getJSONObject("snapshots").let { m ->
            m.keys().asSequence().associateWith { k ->
                val n = m.getJSONObject(k)
                BackupDoor.Snapshots(n.getInt("count"), if (n.isNull("latestId")) null else n.getString("latestId"),
                    if (n.isNull("latestTime")) null else n.getLong("latestTime"))
            }
        }
        return BackupDoor.State(
            jobs = jobs, revision = o.getLong("revision"), busy = strings(o.getJSONArray("busy")).toSet(),
            runs = runs.associateBy { it.jobId }, due = if (o.isNull("due")) null else due(o.getJSONObject("due")),
            progress = str("progress"), corrupted = str("corrupted"), snapshots = snaps,
            missingPassword = strings(o.getJSONArray("missingPassword")).toSet(),
            justMountedId = str("justMountedId"), justMountedName = str("justMountedName"),
        )
    }

    fun run(r: BackupExecutor.RunState): JSONObject = JSONObject().put("jobId", r.jobId).put("title", r.title).put("phase", r.phase)
        .put("fraction", r.fraction?.toDouble() ?: JSONObject.NULL).put("waiting", r.waiting).put("finished", r.finished)
        .put("failed", r.failed).put("message", r.message ?: JSONObject.NULL)

    fun run(o: JSONObject) = BackupExecutor.RunState(
        jobId = o.getString("jobId"), title = o.getString("title"), phase = o.getString("phase"),
        fraction = if (o.isNull("fraction")) null else o.getDouble("fraction").toFloat(),
        waiting = o.getBoolean("waiting"), finished = o.getBoolean("finished"), failed = o.getBoolean("failed"),
        message = if (o.isNull("message")) null else o.getString("message"),
    )

    fun due(d: BackupPrompts.Due): JSONObject = JSONObject().put("driveName", d.driveName)
        .put("jobIds", JSONArray(d.jobIds)).put("laterFirst", d.laterFirst)

    fun due(o: JSONObject) = BackupPrompts.Due(o.getString("driveName"),
        o.getJSONArray("jobIds").let { a -> (0 until a.length()).map { a.getString(it) } }, o.getBoolean("laterFirst"))

    fun history(text: String): List<RunRecord> = JSONArray(text).let { a -> (0 until a.length()).map { RunRecord.fromJson(a.getJSONObject(it)) } }
}

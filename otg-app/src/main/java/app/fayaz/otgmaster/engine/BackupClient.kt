package app.fayaz.otgmaster.engine

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import app.fayaz.otgmaster.backup.RunRecord
import app.fayaz.otgmaster.engine.BackupDoor as D
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The screens' view of the backups through the engine's door (slice 5b). [state] is a copy, read
 * again whenever the engine announces a change on [OtgEngineProvider.backupsUri]; everything else
 * is a call by job id. The calls that read a drive or a repository block: call them off the main
 * thread. A password goes over as a char array, cleared once the engine has it.
 */
class BackupClient private constructor(context: Context) {
    private val ctx = context.applicationContext
    private val uri = Uri.parse("content://${OtgEngineProvider.authority(ctx)}")

    private fun call(method: String, arg: String? = null, extras: Bundle? = null): Bundle =
        ctx.contentResolver.call(uri, method, arg, extras) ?: Bundle()

    private fun read(): D.State = call(D.M_STATE).getString(D.K_STATE)?.let(BackupJson::state) ?: D.State()

    private val _state = MutableStateFlow(read())
    val state: StateFlow<D.State> = _state

    // Read on a thread of its own: the engine may open the snapshot caches or the password store to answer.
    private val reader = Handler(HandlerThread("otg-backup-state").apply { start() }.looper)

    init {
        ctx.contentResolver.registerContentObserver(OtgEngineProvider.backupsUri(ctx), false, object : ContentObserver(reader) {
            override fun onChange(selfChange: Boolean) { _state.value = read() }
        })
    }

    /** Reads the state again now, for a screen that has just changed something and shows the result. */
    fun refresh() { reader.post { _state.value = read() } }

    fun history(): List<RunRecord> = call(D.M_HISTORY).getString(D.K_HISTORY)?.let(BackupJson::history).orEmpty()

    fun setInterval(jobId: String, hours: Int) { call(D.M_SET_INTERVAL, jobId, Bundle().apply { putInt(D.K_HOURS, hours) }) }

    /** Back up now ([reason]), with its progress dialog up when [show]. */
    fun backup(jobId: String, reason: String, show: Boolean = true) =
        call(D.M_START, jobId, Bundle().apply { putString(D.K_OP, D.OP_BACKUP); putString(D.K_REASON, reason); putBoolean(D.K_SHOW, show) })
            .getBoolean(D.K_RESULT)

    fun verify(jobId: String) {
        call(D.M_START, jobId, Bundle().apply { putString(D.K_OP, D.OP_CHECK); putBoolean(D.K_READ_DATA, true); putBoolean(D.K_SHOW, true) })
    }

    fun recreate(jobId: String) { call(D.M_START, jobId, Bundle().apply { putString(D.K_OP, D.OP_RECREATE); putBoolean(D.K_SHOW, true) }) }

    fun restoreLatest(jobId: String, target: Uri) { call(D.M_RESTORE_LATEST, jobId, Bundle().apply { putString(D.K_URI, target.toString()) }) }

    fun cancel(jobId: String) { call(D.M_CANCEL, jobId) }
    fun clearResult(jobId: String) { call(D.M_CLEAR_RESULT, jobId) }
    fun showProgress(jobId: String?) { call(D.M_SHOW_PROGRESS, jobId) }
    fun askRecreate(jobId: String?) { call(D.M_ASK_RECREATE, jobId) }
    fun askDue(due: app.fayaz.otgmaster.backup.BackupPrompts.Due) {
        call(D.M_ASK_DUE, null, Bundle().apply { putString(D.K_DUE, BackupJson.due(due).toString()) })
    }
    fun answered() { call(D.M_ANSWERED) }

    fun delay(jobIds: List<String>, minutes: Int) {
        call(D.M_DELAY, null, Bundle().apply { putStringArrayList(D.K_JOBS, ArrayList(jobIds)); putInt(D.K_MINUTES, minutes) })
    }

    fun snooze(jobIds: List<String>) { call(D.M_SNOOZE, null, Bundle().apply { putStringArrayList(D.K_JOBS, ArrayList(jobIds)) }) }

    /** Which of [jobIds] can reach both ends now. Reads the providers: off the main thread. */
    fun reachable(jobIds: List<String>): Set<String> =
        call(D.M_REACHABLE, null, Bundle().apply { putStringArrayList(D.K_JOBS, ArrayList(jobIds)) })
            .getStringArrayList(D.K_JOBS).orEmpty().toSet()

    fun missingEnds(jobId: String): String = call(D.M_MISSING_ENDS, jobId).getString(D.K_RESULT).orEmpty()

    fun relink(jobId: String, folder: Uri) { call(D.M_RELINK, jobId, Bundle().apply { putString(D.K_URI, folder.toString()) }) }

    fun remove(jobId: String) { call(D.M_REMOVE, jobId) }

    /** The saved password, for the screen to show once the device unlock has passed. The caller clears it. */
    fun password(jobId: String): CharArray? = call(D.M_PASSWORD, jobId).getCharArray(D.K_PASSWORD)

    private fun withPassword(password: CharArray, extras: Bundle = Bundle(), send: (Bundle) -> Bundle): Bundle =
        try { send(extras.apply { putCharArray(D.K_PASSWORD, password) }) } finally { password.fill('\u0000') }

    /** Checks [password] against the job's backup and saves it if it opens it. What went wrong, or null. Off the main thread. */
    fun enterPassword(jobId: String, password: CharArray): String? =
        withPassword(password) { call(D.M_ENTER_PASSWORD, jobId, it) }.getString(D.K_ERROR)

    sealed class MountResult {
        object Mounted : MountResult()
        object Damaged : MountResult()
        data class Failed(val message: String) : MountResult()
    }

    /** Mounts the job's backup. Off the main thread. */
    fun mount(jobId: String): MountResult {
        val b = call(D.M_MOUNT, jobId)
        return when {
            b.getBoolean(D.K_RESULT) -> MountResult.Mounted
            b.getBoolean(D.K_DAMAGED) -> MountResult.Damaged
            else -> MountResult.Failed(b.getString(D.K_ERROR).orEmpty())
        }
    }

    sealed class Existing {
        data class Found(val name: String) : Existing()
        object NotInTarget : Existing()
        object NoBackup : Existing()
        object Unreadable : Existing()
    }

    /** Select existing: whether [chosen], inside [into], holds a backup. Off the main thread. */
    fun findExisting(into: Uri, chosen: Uri): Existing {
        val b = call(D.M_FIND_EXISTING, chosen.toString(), Bundle().apply { putString(D.K_INTO, into.toString()) })
        return when (b.getString(D.K_KIND)) {
            "found" -> Existing.Found(b.getString(D.K_NAME)!!)
            "outside" -> Existing.NotInTarget
            "none" -> Existing.NoBackup
            else -> Existing.Unreadable
        }
    }

    /** Whether [password] opens the backup [folder] in [into]. Off the main thread. */
    fun opensExisting(into: Uri, folder: String, password: CharArray): Boolean =
        withPassword(password, Bundle().apply { putString(D.K_INTO, into.toString()) }) { call(D.M_OPENS_EXISTING, folder, it) }
            .getBoolean(D.K_RESULT)

    /** A new backup from the setup form; it starts at once. Why it was not created, or null. Off the main thread. */
    fun create(
        source: Uri, sourceTitle: String, target: Uri, targetTitle: String, name: String,
        incremental: Boolean, intervalHours: Int, password: CharArray,
    ): String? = withPassword(password, Bundle().apply {
        putString(D.K_SOURCE, source.toString()); putString(D.K_SOURCE_TITLE, sourceTitle)
        putString(D.K_TARGET, target.toString()); putString(D.K_TARGET_TITLE, targetTitle)
        putString(D.K_NAME, name); putBoolean(D.K_INCREMENTAL, incremental); putInt(D.K_HOURS, intervalHours)
    }) { call(D.M_CREATE, null, it) }.getString(D.K_ERROR)

    /** Whether [folder] holds a backup. Off the main thread. */
    fun holdsBackup(folder: Uri): Boolean = call(D.M_HOLDS_BACKUP, folder.toString()).getBoolean(D.K_RESULT)

    sealed class FolderMount {
        object Mounted : FolderMount()
        /** Without a password: none saved for it. With one: it does not open the backup. */
        object NeedsPassword : FolderMount()
        data class Failed(val message: String) : FolderMount()
    }

    /** Mounts the backup in [folder], with the saved password when [password] is null. Off the main thread. */
    fun mountFolder(folder: Uri, password: CharArray?): FolderMount {
        val b = if (password == null) call(D.M_MOUNT_FOLDER, folder.toString())
        else withPassword(password) { call(D.M_MOUNT_FOLDER, folder.toString(), it) }
        return when {
            b.containsKey(D.K_ERROR) -> FolderMount.Failed(b.getString(D.K_ERROR).orEmpty())
            b.getBoolean(D.K_RESULT) -> FolderMount.Mounted
            else -> FolderMount.NeedsPassword
        }
    }

    fun announced() { call(D.M_ANNOUNCED) }
    fun setMainVisible(visible: Boolean) { call(D.M_MAIN_VISIBLE, null, Bundle().apply { putBoolean(D.K_VISIBLE, visible) }) }
    fun ensurePeriodic() { call(D.M_ENSURE_PERIODIC) }

    /** A tap on a backup notification: what it asked for. */
    fun notificationTap(progressJob: String?, corruptJob: String?, dueJob: String?, later: Boolean) {
        call(D.M_NOTIFICATION_TAP, null, Bundle().apply {
            putString(D.K_PROGRESS_JOB, progressJob); putString(D.K_CORRUPT_JOB, corruptJob)
            putString(D.K_JOB, dueJob); putBoolean(D.K_LATER, later)
        })
    }

    companion object {
        @Volatile private var instance: BackupClient? = null
        fun get(context: Context): BackupClient = instance ?: synchronized(this) {
            instance ?: BackupClient(context).also { instance = it }
        }
    }
}

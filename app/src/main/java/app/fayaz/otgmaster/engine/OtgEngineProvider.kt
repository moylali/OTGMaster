package app.fayaz.otgmaster.engine

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import app.fayaz.otgmaster.OtgMasterState
import app.fayaz.otgmaster.veracrypt.VeraCryptUnlocker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The engine's door for the screens (architecture proposal, Milestone 2b step 2, slice 4), as
 * Container Master's EngineProvider is: a non-exported provider whose `call()` returns copies of
 * the engine's state and, slice by slice, takes its commands. It runs in the default process
 * with the drives; the screens call it from there now, and from ":ui" once they move (slice 6),
 * so the switch to the door is tested apart from the process move.
 *
 * Every change to the mounted list is announced on [stateUri] for the screen to read again.
 */
class OtgEngineProvider : ContentProvider() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        scope.launch {
            OtgMasterState.drivesVersion.drop(1).collect { ctx.contentResolver.notifyChange(stateUri(ctx), null) }
        }
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val out = Bundle()
        when (method) {
            M_DRIVES -> out.putString(K_DRIVES,
                SnapshotJson.drives(OtgMasterState.mountedDrives.toList().map { DriveSnapshot.of(it) }))
            M_DEVICES -> out.putString(K_DEVICES,
                SnapshotJson.devices(MountCoordinator.deviceCandidates.value.map { DeviceSnapshot.of(it) }))
            // Commands (slice 4c). The engine's state is the main thread's.
            M_UNMOUNT -> out.putBoolean(K_WAITING, onMain { MountCoordinator.requestUnmount(arg!!) })
            M_CANCEL_UNMOUNT -> onMain { MountCoordinator.cancelUnmount(arg!!) }
            M_KEEP_WAITING_UNMOUNT -> onMain { MountCoordinator.keepWaitingUnmount(arg!!) }
            M_EJECT -> out.putBoolean(K_WAITING, onMain { MountCoordinator.requestEject(arg!!) })
            M_UNLOCK -> unlock(extras!!, out)
            M_CANCEL_EJECT -> onMain { MountCoordinator.cancelEject(arg!!) }
            M_KEEP_WAITING_EJECT -> onMain { MountCoordinator.keepWaitingEject(arg!!) }
            else -> throw IllegalArgumentException("unknown method $method")
        }
        return out
    }

    /** Slice 4d: unlock and mount; blocks for the unlock, so never on the main thread. */
    private fun unlock(b: Bundle, out: Bundle) {
        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) { "unlock blocks: call it off the main thread" }
        val password = b.getCharArray(K_PASSWORD) ?: CharArray(0)
        val hiddenPassword = b.getCharArray(K_HIDDEN_PASSWORD)
        try {
            val cipher = { n: String? -> app.fayaz.otgmaster.veracrypt.VeraCryptCipher.valueOf(n!!) }
            val hash = { n: String? -> app.fayaz.otgmaster.veracrypt.VeraCryptHash.valueOf(n!!) }
            val uris = { k: String -> b.getStringArrayList(k).orEmpty().map(Uri::parse) }
            val r = MountCoordinator.ScreenUnlock(
                deviceName = b.getString(K_DEVICE)!!,
                candidate = SnapshotJson.candidate(org.json.JSONObject(b.getString(K_CANDIDATE)!!)),
                password = String(password),
                pim = if (b.containsKey(K_PIM)) b.getInt(K_PIM) else null,
                keyfiles = uris(K_KEYFILES),
                cipher = cipher(b.getString(K_CIPHER)), hash = hash(b.getString(K_HASH)),
                fromCache = b.getBoolean(K_FROM_CACHE), readOnly = b.getBoolean(K_READ_ONLY),
                saveCredentials = b.getBoolean(K_SAVE),
                protectHidden = hiddenPassword?.let {
                    app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials(it.copyOf(),
                        if (b.containsKey(K_HIDDEN_PIM)) b.getInt(K_HIDDEN_PIM) else null, uris(K_HIDDEN_KEYFILES),
                        cipher(b.getString(K_HIDDEN_CIPHER)), hash(b.getString(K_HIDDEN_HASH)))
                },
                veraCryptHeaders = VeraCryptUnlocker.Headers.valueOf(b.getString(K_HEADERS)!!),
                useBackupHeader = b.getBoolean(K_BACKUP_HEADER),
            )
            when (val result = kotlinx.coroutines.runBlocking { MountCoordinator.unlockForScreen(r) }) {
                is MountCoordinator.ScreenUnlockResult.Mounted -> {
                    out.putString(K_RESULT, R_MOUNTED); out.putString(K_ID, result.driveId)
                    out.putString(K_NAME, result.displayName); out.putBoolean(K_PROTECTED, result.protectedHidden)
                }
                is MountCoordinator.ScreenUnlockResult.Failed -> { out.putString(K_RESULT, R_FAILED); out.putString(K_MESSAGE, result.message) }
                MountCoordinator.ScreenUnlockResult.NotMounted -> out.putString(K_RESULT, R_NOT_MOUNTED)
            }
        } finally {
            password.fill('\u0000'); hiddenPassword?.fill('\u0000')
        }
    }

    /** Runs [block] on the main thread and returns its result: directly when called there. */
    private fun <T> onMain(block: () -> T): T {
        val main = android.os.Looper.getMainLooper()
        if (android.os.Looper.myLooper() == main) return block()
        val result = java.util.concurrent.atomic.AtomicReference<Result<T>>()
        val done = java.util.concurrent.CountDownLatch(1)
        android.os.Handler(main).post { result.set(runCatching(block)); done.countDown() }
        done.await()
        return result.get().getOrThrow()
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /** `${applicationId}.engine`, so the debug, minified and benchmark builds each have their own. */
        fun authority(ctx: Context) = "${ctx.packageName}.engine"
        fun stateUri(ctx: Context): Uri = Uri.parse("content://${authority(ctx)}/state")
        const val M_DRIVES = "drives"
        const val K_DRIVES = "drives"
        const val M_DEVICES = "devices"
        const val K_DEVICES = "devices"
        const val M_UNMOUNT = "unmount"
        const val M_CANCEL_UNMOUNT = "cancelUnmount"
        const val M_KEEP_WAITING_UNMOUNT = "keepWaitingUnmount"
        const val M_EJECT = "eject"
        const val M_CANCEL_EJECT = "cancelEject"
        const val M_KEEP_WAITING_EJECT = "keepWaitingEject"
        const val M_UNLOCK = "unlock"
        const val K_DEVICE = "device"; const val K_CANDIDATE = "candidate"; const val K_PASSWORD = "password"
        const val K_PIM = "pim"; const val K_KEYFILES = "keyfiles"; const val K_CIPHER = "cipher"; const val K_HASH = "hash"
        const val K_FROM_CACHE = "fromCache"; const val K_READ_ONLY = "readOnly"; const val K_SAVE = "save"
        const val K_HIDDEN_PASSWORD = "hiddenPassword"; const val K_HIDDEN_PIM = "hiddenPim"
        const val K_HIDDEN_KEYFILES = "hiddenKeyfiles"; const val K_HIDDEN_CIPHER = "hiddenCipher"; const val K_HIDDEN_HASH = "hiddenHash"
        const val K_HEADERS = "headers"; const val K_BACKUP_HEADER = "backupHeader"
        const val K_RESULT = "result"; const val K_ID = "id"; const val K_NAME = "name"; const val K_PROTECTED = "protected"
        const val K_MESSAGE = "message"
        const val R_MOUNTED = "mounted"; const val R_FAILED = "failed"; const val R_NOT_MOUNTED = "notMounted"
        /** True when an Unmount or Eject waits for a transfer instead of running now. */
        const val K_WAITING = "waiting"
    }
}

/**
 * The screen's view of the engine through [OtgEngineProvider]. Nothing here holds an engine
 * object: the screen gets copies and, slice by slice, sends commands. A call is a synchronous
 * IPC once the screen is in ":ui"; in one process it is a direct call.
 */
class OtgEngineClient(context: Context) {
    private val ctx = context.applicationContext
    private val uri = Uri.parse("content://${OtgEngineProvider.authority(ctx)}")

    private fun call(method: String, arg: String? = null, extras: Bundle? = null): Bundle =
        ctx.contentResolver.call(uri, method, arg, extras) ?: Bundle()

    /** The mounted drives, in mount order. */
    fun drives(): List<DriveSnapshot> =
        call(OtgEngineProvider.M_DRIVES).getString(OtgEngineProvider.K_DRIVES)?.let(SnapshotJson::drives).orEmpty()

    /** Unmount of drive [id]; true when it waits for a transfer, and the screen shows its dialog. */
    fun unmount(id: String): Boolean = call(OtgEngineProvider.M_UNMOUNT, id).getBoolean(OtgEngineProvider.K_WAITING)
    fun cancelUnmount(id: String) { call(OtgEngineProvider.M_CANCEL_UNMOUNT, id) }
    fun keepWaitingUnmount(id: String) { call(OtgEngineProvider.M_KEEP_WAITING_UNMOUNT, id) }

    /** Eject of USB device [key]; true when it waits for a transfer. */
    fun eject(key: String): Boolean = call(OtgEngineProvider.M_EJECT, key).getBoolean(OtgEngineProvider.K_WAITING)
    fun cancelEject(key: String) { call(OtgEngineProvider.M_CANCEL_EJECT, key) }
    fun keepWaitingEject(key: String) { call(OtgEngineProvider.M_KEEP_WAITING_EJECT, key) }

    /**
     * Unlocks and mounts [r]; blocks for the unlock, so call it off the main thread. The password
     * crosses as characters and is cleared here once sent.
     */
    fun unlock(r: MountCoordinator.ScreenUnlock): MountCoordinator.ScreenUnlockResult {
        val password = r.password.toCharArray()
        val hiddenPassword = r.protectHidden?.password?.copyOf()
        val extras = Bundle().apply {
            putString(OtgEngineProvider.K_DEVICE, r.deviceName)
            putString(OtgEngineProvider.K_CANDIDATE, SnapshotJson.candidate(r.candidate).toString())
            putCharArray(OtgEngineProvider.K_PASSWORD, password)
            r.pim?.let { putInt(OtgEngineProvider.K_PIM, it) }
            putStringArrayList(OtgEngineProvider.K_KEYFILES, ArrayList(r.keyfiles.map { it.toString() }))
            putString(OtgEngineProvider.K_CIPHER, r.cipher.name); putString(OtgEngineProvider.K_HASH, r.hash.name)
            putBoolean(OtgEngineProvider.K_FROM_CACHE, r.fromCache); putBoolean(OtgEngineProvider.K_READ_ONLY, r.readOnly)
            putBoolean(OtgEngineProvider.K_SAVE, r.saveCredentials)
            r.protectHidden?.let { h ->
                putCharArray(OtgEngineProvider.K_HIDDEN_PASSWORD, hiddenPassword)
                h.pim?.let { putInt(OtgEngineProvider.K_HIDDEN_PIM, it) }
                putStringArrayList(OtgEngineProvider.K_HIDDEN_KEYFILES, ArrayList(h.keyfiles.map { it.toString() }))
                putString(OtgEngineProvider.K_HIDDEN_CIPHER, h.cipher.name); putString(OtgEngineProvider.K_HIDDEN_HASH, h.hash.name)
            }
            putString(OtgEngineProvider.K_HEADERS, r.veraCryptHeaders.name)
            putBoolean(OtgEngineProvider.K_BACKUP_HEADER, r.useBackupHeader)
        }
        try {
            val b = call(OtgEngineProvider.M_UNLOCK, extras = extras)
            return when (b.getString(OtgEngineProvider.K_RESULT)) {
                OtgEngineProvider.R_MOUNTED -> MountCoordinator.ScreenUnlockResult.Mounted(
                    b.getString(OtgEngineProvider.K_ID)!!, b.getString(OtgEngineProvider.K_NAME)!!, b.getBoolean(OtgEngineProvider.K_PROTECTED))
                OtgEngineProvider.R_FAILED -> MountCoordinator.ScreenUnlockResult.Failed(b.getString(OtgEngineProvider.K_MESSAGE) ?: "Unknown error")
                else -> MountCoordinator.ScreenUnlockResult.NotMounted
            }
        } finally {
            password.fill('\u0000'); hiddenPassword?.fill('\u0000')
            extras.getCharArray(OtgEngineProvider.K_PASSWORD)?.fill('\u0000')
            extras.getCharArray(OtgEngineProvider.K_HIDDEN_PASSWORD)?.fill('\u0000')
        }
    }

    /** The drives the unlock form offers, with the partitions each can unlock. */
    fun devices(): List<DeviceSnapshot> =
        call(OtgEngineProvider.M_DEVICES).getString(OtgEngineProvider.K_DEVICES)?.let(SnapshotJson::devices).orEmpty()
}

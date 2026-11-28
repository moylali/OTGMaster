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
        // What else the main screen watches (5c): unlocking, the hint, operations, waits, disconnects.
        scope.launch {
            ScreenStateDoor.changes(scope).collect { ctx.contentResolver.notifyChange(screenStateUri(ctx), null) }
        }
        // Backups (slice 5b): any change to the jobs, a run or a prompt, for the screens to read again.
        scope.launch {
            BackupDoor.changes(ctx).collect { ctx.contentResolver.notifyChange(backupsUri(ctx), null) }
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
            // Saved credentials (slice 4e).
            M_HAS_SAVED -> out.putBoolean(K_RESULT,
                MountCoordinator.hasSaved(arg!!, extras?.takeIf { it.containsKey(K_START) }?.getLong(K_START)))
            M_CLEAR_SAVED -> onMain { if (arg == null) MountCoordinator.clearSavedCredentials() else MountCoordinator.clearSavedCredentials(arg) }
            M_FORGET_PARTITION -> onMain { MountCoordinator.forgetPartitionCredentials(arg!!, extras!!.getLong(K_START)) }
            M_SET_EXCLUDED -> out.putStringArrayList(K_EXCLUDED,
                ArrayList(onMain { MountCoordinator.setExcluded(arg!!, extras!!.getBoolean(K_EXCLUDED)) }))
            M_EXCLUDED -> out.putStringArrayList(K_EXCLUDED, ArrayList(MountCoordinator.excludedKeys()))
            M_UNLOCK_SAVED -> unlockSaved(extras!!, out)
            M_CANCEL_EJECT -> onMain { MountCoordinator.cancelEject(arg!!) }
            M_KEEP_WAITING_EJECT -> onMain { MountCoordinator.keepWaitingEject(arg!!) }
            // Scan (slice 4f): the engine opens, probes and mounts or offers; the screen asks.
            M_SCAN -> onMain {
                MountCoordinator.scan(extras?.getBoolean(K_USER_SCAN) == true,
                    app.fayaz.otgmaster.usb.UsbAccessMode.fromPref(arg))
            }
            M_PROBE -> onMain { MountCoordinator.probeAttached(quietIfNone = extras?.getBoolean(K_QUIET) == true) }
            M_RESTORE_DEFERRED -> onMain { MountCoordinator.restoreDeferred() }
            // Format and Encrypt (slice 4g): engine jobs; the screen shows driveOperation.
            M_FORMAT -> out.putBoolean(K_RESULT, onMain {
                MountCoordinator.startFormat(arg!!, app.fayaz.otgmaster.ui.FormatRequest(
                    app.fayaz.otgmaster.format.DriveFormatter.Filesystem.valueOf(extras!!.getString(K_FILESYSTEM)!!),
                    extras.getString(K_LABEL).orEmpty(), extras.getBoolean(K_FULL)))
            })
            M_ENCRYPT -> encrypt(arg!!, extras!!, out)
            M_DISMISS_OPERATION -> onMain { MountCoordinator.dismissOperation() }
            M_REPAIR_JOURNAL -> out.putBoolean(K_RESULT, onMain { MountCoordinator.startJournalRepair(arg!!) })
            // The live screen (slice 4h): what the engine tells it is queued in ScreenRelay.
            M_ATTACH_SCREEN -> onMain { ScreenRelay.attach(arg!!, extras?.getBoolean(K_RESUMED) == true) }
            M_DETACH_SCREEN -> onMain { ScreenRelay.detach(arg!!) }
            M_SCREEN_RESUMED -> ScreenRelay.setResumed(arg!!, extras?.getBoolean(K_RESUMED) == true)
            M_SCREEN_STARTED -> ScreenRelay.setStarted(arg!!, extras?.getBoolean(K_RESUMED) == true)
            M_USB_LAUNCH -> ScreenRelay.usbLaunch()
            M_SCREEN_EVENTS -> out.putString(K_EVENTS, ScreenEvent.encode(ScreenRelay.take(arg!!)))
            M_LOG -> OtgMasterState.log(arg!!)
            // The settings the engine reads (5d): written in its process.
            // This session's credentials for one device, for the form to pre-fill (5e). The
            // password crosses as a char array made for the call, which the screen clears (in one
            // process it is this same array).
            M_SESSION_CREDENTIALS -> onMain { MountCoordinator.sessionPlaintextCreds[arg!!] }?.let { c ->
                out.putCharArray(K_PASSWORD, c.password.toCharArray())
                out.putString(K_PIM, c.pim); out.putStringArrayList(K_KEYFILES, ArrayList(c.keyfileUris.map { it.toString() }))
                out.putString(K_CIPHER, c.cipherName); out.putString(K_HASH, c.hashName)
                out.putLong(K_START, c.candidateStartBlock); out.putString(K_CONTAINER, c.containerType.name)
            }
            // Report issue (5g): the drives and the log are the engine's.
            M_FEEDBACK -> {
                val drives = OtgMasterState.mountedDrives.toList()
                out.putString(K_USB_MAKE, drives.firstOrNull()?.sourceDeviceDisplayName.orEmpty())
                out.putString(K_VOLUMES, org.json.JSONArray(drives.map { d ->
                    org.json.JSONObject().put("capacity", runCatching { d.fileSystem.capacity }.getOrNull() ?: org.json.JSONObject.NULL)
                        .put("fileSystem", d.filesystemName).put("encryption", feedbackEncryption(d))
                }).toString())
                out.putStringArrayList(K_LOGS, ArrayList(OtgMasterState.recentLogs()))
                out.putStringArrayList(K_USB_EVENTS, ArrayList(OtgMasterState.usbEvents()))
            }
            M_SETTINGS -> {
                out.putBoolean(K_AUTO_MOUNT, MountCoordinator.autoMountOn())
                out.putBoolean(K_READ_ONLY, MountCoordinator.readOnlyDefault())
                out.putStringArrayList(K_CHOICES, ArrayList(MountCoordinator.readOnlyChoices()))
            }
            M_SET_AUTO_MOUNT -> MountCoordinator.setAutoMount(extras!!.getBoolean(K_AUTO_MOUNT))
            M_SET_READ_ONLY_DEFAULT -> MountCoordinator.setReadOnlyDefault(extras!!.getBoolean(K_READ_ONLY))
            M_SET_READ_ONLY_CHOICE -> MountCoordinator.setReadOnlyChoice(arg!!, extras!!.getLong(K_START), extras.getBoolean(K_READ_ONLY))
            M_LOG_FAILURE -> OtgMasterState.logFailure(extras!!.getString(K_KIND)!!, arg!!, extras.getString(K_REASON)!!)
            M_ANDROID_HOLDS_USB -> out.putBoolean(K_RESULT, MountCoordinator.androidHoldsUsb())
            M_CLEAR_LOG -> OtgMasterState.clearLogHistory()
            // Recovering deleted files (slice 5a): the engine reads the drive; the dialog asks.
            M_RECOVERY_START -> out.putString(K_TOKEN, RecoveryJobs.start(arg!!))
            M_RECOVERY_STATE -> out.putString(K_STATE, RecoveryJobs.state(arg!!)?.let(RecoveryJson::state))
            M_RECOVERY_FILES -> out.putString(K_FILES, RecoveryJobs.files(arg!!)?.let(RecoveryJson::files))
            M_RECOVERY_CANCEL -> RecoveryJobs.cancel(arg!!)
            M_RECOVERY_CLOSE -> RecoveryJobs.close(arg!!)
            M_RECOVERY_THUMB -> out.putByteArray(K_BYTES, RecoveryJobs.thumbnail(context!!, arg!!, extras!!.getString(K_PATH)!!))
            M_RECOVERY_COPY -> out.putBoolean(K_RESULT, RecoveryJobs.recover(context!!, arg!!,
                extras!!.getStringArrayList(K_PATHS).orEmpty(), Uri.parse(extras.getString(K_TARGET)!!)))
            // The rest of the screen's direct reads (5c). Space and the label read the drive: the
            // screen asks off its main thread. The service and the idle connections are the engine's.
            M_SPACE -> OtgMasterState.getDrive(arg!!)?.takeUnless { it.fileSystem is app.fayaz.otgmaster.backup.restic.ResticFileSystem }?.let {
                out.putLong(K_CAPACITY, it.fileSystem.capacity); out.putLong(K_FREE, it.fileSystem.freeSpace)
            }
            M_SUGGESTED_LABEL -> out.putString(K_LABEL, OtgMasterState.getDrive(arg!!)?.let { app.fayaz.otgmaster.suggestedVolumeLabel(it) })
            M_ENSURE_SERVICE -> onMain { MountCoordinator.ensureService() }
            M_SCREEN_STATE -> out.putString(K_STATE, ScreenStateJson.encode(onMain { ScreenStateDoor.current() }))
            // A new screen takes over from any before it: the connections to drives not mounted
            // are released, so it probes them again (which is what runs auto mount after a
            // relaunch), the previous screen's work is forgotten, and a waiting Unmount or Eject
            // is followed. The saved-credential store is opened here, as the screen did (its first
            // use moves any from the old store).
            M_SCREEN_TAKEOVER -> onMain {
                MountCoordinator.releaseIdleConnections()
                MountCoordinator.forgetScreenWork()
                MountCoordinator.credentialStore
                MountCoordinator.resumePendingWaits()
            }
            // A USB device attached, as the screen heard it: the wait for Android starts again,
            // and a device Eject released may be taken again.
            M_USB_ATTACHED -> onMain {
                MountCoordinator.usbWaitSince = 0L
                if (extras?.getBoolean(K_FROM_INTENT) == true) {
                    MountCoordinator.forgetEjected(androidx.core.os.BundleCompat.getParcelable(extras, K_DEVICE, android.hardware.usb.UsbDevice::class.java))
                }
            }
            M_CLEAR_EJECTED -> OtgMasterState.ejectedDevices.clear()
            M_DISMISS_DISCONNECTED -> onMain { OtgMasterState.dismissDisconnected(arg!!) }
            M_RELEASE_IDLE -> onMain { MountCoordinator.releaseIdleConnections() }
            else -> if (!BackupDoor.handle(context!!, method, arg, extras, out)) throw IllegalArgumentException("unknown method $method")
        }
        return out
    }

    private fun hidden(b: Bundle): app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials? =
        b.getCharArray(K_HIDDEN_PASSWORD)?.let {
            app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials(it.copyOf(),
                if (b.containsKey(K_HIDDEN_PIM)) b.getInt(K_HIDDEN_PIM) else null,
                b.getStringArrayList(K_HIDDEN_KEYFILES).orEmpty().map(Uri::parse),
                app.fayaz.otgmaster.veracrypt.VeraCryptCipher.valueOf(b.getString(K_HIDDEN_CIPHER)!!),
                app.fayaz.otgmaster.veracrypt.VeraCryptHash.valueOf(b.getString(K_HIDDEN_HASH)!!))
        }

    private fun putResult(result: MountCoordinator.ScreenUnlockResult, out: Bundle) {
        when (result) {
            is MountCoordinator.ScreenUnlockResult.Mounted -> {
                out.putString(K_RESULT, R_MOUNTED); out.putString(K_ID, result.driveId)
                out.putString(K_NAME, result.displayName); out.putBoolean(K_PROTECTED, result.protectedHidden)
            }
            is MountCoordinator.ScreenUnlockResult.Failed -> { out.putString(K_RESULT, R_FAILED); out.putString(K_MESSAGE, result.message) }
            MountCoordinator.ScreenUnlockResult.NotMounted -> out.putString(K_RESULT, R_NOT_MOUNTED)
        }
    }

    /** Slice 4e: unlock with the saved credentials, after the screen's prompt; blocks, so never on the main thread. */
    private fun unlockSaved(b: Bundle, out: Bundle) {
        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) { "unlockSaved blocks: call it off the main thread" }
        val hiddenPassword = b.getCharArray(K_HIDDEN_PASSWORD)
        try {
            putResult(kotlinx.coroutines.runBlocking {
                MountCoordinator.unlockSaved(b.getString(K_DEVICE)!!,
                    SnapshotJson.candidate(org.json.JSONObject(b.getString(K_CANDIDATE)!!)),
                    b.getBoolean(K_READ_ONLY), b.getBoolean(K_SAVE), hidden(b), b.getBoolean(K_AUTO_MOUNT))
            }, out)
        } finally {
            hiddenPassword?.fill('\u0000')
        }
    }

    /**
     * Slice 4g: starts an Encrypt. The engine keeps its own copy of the password and clears it
     * when the job ends; the Bundle's is cleared here.
     */
    private fun encrypt(driveId: String, b: Bundle, out: Bundle) {
        val password = b.getCharArray(K_PASSWORD) ?: CharArray(0)
        try {
            val req = app.fayaz.otgmaster.ui.EncryptRequest(
                type = app.fayaz.otgmaster.ui.EncryptionType.valueOf(b.getString(K_TYPE)!!),
                password = password.copyOf(),
                pim = if (b.containsKey(K_PIM)) b.getInt(K_PIM) else null,
                cipher = app.fayaz.otgmaster.veracrypt.VeraCryptCipher.valueOf(b.getString(K_CIPHER)!!),
                hash = app.fayaz.otgmaster.veracrypt.VeraCryptHash.valueOf(b.getString(K_HASH)!!),
                keyfiles = b.getStringArrayList(K_KEYFILES).orEmpty().map(Uri::parse),
                filesystem = app.fayaz.otgmaster.format.DriveFormatter.Filesystem.valueOf(b.getString(K_FILESYSTEM)!!),
                label = b.getString(K_LABEL).orEmpty(),
                full = b.getBoolean(K_FULL),
            )
            out.putBoolean(K_RESULT, onMain { MountCoordinator.startEncrypt(driveId, req) })
        } finally {
            password.fill('\u0000')
        }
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
                protectHidden = hidden(b),
                veraCryptHeaders = VeraCryptUnlocker.Headers.valueOf(b.getString(K_HEADERS)!!),
                useBackupHeader = b.getBoolean(K_BACKUP_HEADER),
            )
            putResult(kotlinx.coroutines.runBlocking { MountCoordinator.unlockForScreen(r) }, out)
        } finally {
            password.fill('\u0000'); hiddenPassword?.fill('\u0000')
        }
    }

    /** Runs [block] on the main thread and returns its result: directly when called there. */

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /** `${applicationId}.engine`, so the debug, minified and benchmark builds each have their own. */
        fun authority(ctx: Context) = "${ctx.packageName}.engine"
        fun stateUri(ctx: Context): Uri = Uri.parse("content://${authority(ctx)}/state")
        /** Changes when events are queued for the live screen (slice 4h). */
        /** Announced when the main screen's [ScreenState] changes (5c). */
        fun screenStateUri(ctx: Context): Uri = Uri.parse("content://${authority(ctx)}/screen")
        /** Announced when anything Manage backups or a backup dialog shows changes (slice 5b). */
        fun backupsUri(ctx: Context): Uri = Uri.parse("content://${authority(ctx)}/backups")
        fun eventsUri(ctx: Context): Uri = Uri.parse("content://${authority(ctx)}/events")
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
        const val M_HAS_SAVED = "hasSaved"; const val M_CLEAR_SAVED = "clearSaved"
        const val M_FORGET_PARTITION = "forgetPartition"; const val M_SET_EXCLUDED = "setExcluded"
        const val M_EXCLUDED = "excluded"; const val M_UNLOCK_SAVED = "unlockSaved"
        const val K_START = "start"; const val K_EXCLUDED = "excluded"; const val K_AUTO_MOUNT = "autoMount"
        /** True when an Unmount or Eject waits for a transfer instead of running now. */
        const val K_WAITING = "waiting"
        const val M_SCAN = "scan"; const val M_PROBE = "probe"; const val M_RESTORE_DEFERRED = "restoreDeferred"
        const val K_USER_SCAN = "userScan"; const val K_QUIET = "quiet"
        const val M_FORMAT = "format"; const val M_ENCRYPT = "encrypt"; const val M_DISMISS_OPERATION = "dismissOperation"
        const val M_REPAIR_JOURNAL = "repairJournal"
        const val M_ATTACH_SCREEN = "attachScreen"; const val M_DETACH_SCREEN = "detachScreen"
        const val M_SCREEN_RESUMED = "screenResumed"; const val M_SCREEN_EVENTS = "screenEvents"
        const val K_RESUMED = "resumed"; const val K_EVENTS = "events"
        const val M_LOG = "log"; const val M_CLEAR_LOG = "clearLog"
        const val M_RECOVERY_START = "recoveryStart"; const val M_RECOVERY_STATE = "recoveryState"
        const val M_RECOVERY_FILES = "recoveryFiles"; const val M_RECOVERY_CANCEL = "recoveryCancel"
        const val M_RECOVERY_CLOSE = "recoveryClose"; const val M_RECOVERY_THUMB = "recoveryThumb"
        const val M_RECOVERY_COPY = "recoveryCopy"
        const val M_SPACE = "space"; const val M_SUGGESTED_LABEL = "suggestedLabel"
        const val M_ENSURE_SERVICE = "ensureService"; const val M_RELEASE_IDLE = "releaseIdle"
        const val M_SCREEN_STARTED = "screenStarted"; const val M_USB_LAUNCH = "usbLaunch"
        const val M_SCREEN_STATE = "screenState"; const val M_SCREEN_TAKEOVER = "screenTakeover"
        const val M_USB_ATTACHED = "usbAttached"; const val M_CLEAR_EJECTED = "clearEjected"
        const val M_DISMISS_DISCONNECTED = "dismissDisconnected"
        const val M_LOG_FAILURE = "logFailure"; const val M_ANDROID_HOLDS_USB = "androidHoldsUsb"
        const val M_FEEDBACK = "feedback"; const val K_USB_MAKE = "usbMake"; const val K_VOLUMES = "volumes"
        const val K_LOGS = "logs"; const val K_USB_EVENTS = "usbEvents"
        const val M_SESSION_CREDENTIALS = "sessionCredentials"; const val K_CONTAINER = "container"
        const val M_SETTINGS = "settings"; const val M_SET_AUTO_MOUNT = "setAutoMount"
        const val M_SET_READ_ONLY_DEFAULT = "setReadOnlyDefault"; const val M_SET_READ_ONLY_CHOICE = "setReadOnlyChoice"
        const val K_CHOICES = "choices"
        const val K_KIND = "kind"; const val K_REASON = "reason"
        const val K_FROM_INTENT = "fromIntent"
        const val K_CAPACITY = "capacity"; const val K_FREE = "free"
        const val K_TOKEN = "token"; const val K_STATE = "state"; const val K_FILES = "files"; const val K_BYTES = "bytes"
        const val K_PATH = "path"; const val K_PATHS = "paths"; const val K_TARGET = "target"
        const val K_FILESYSTEM = "filesystem"; const val K_LABEL = "label"; const val K_FULL = "full"; const val K_TYPE = "type"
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

    /**
     * Looks at what is attached and opens what the USB access setting [mode] allows, or everything
     * for a tap on Scan ([userScan]). Returns at once; the probing runs in the engine.
     */
    fun scan(userScan: Boolean, mode: app.fayaz.otgmaster.usb.UsbAccessMode) {
        call(OtgEngineProvider.M_SCAN, mode.prefValue, Bundle().apply { putBoolean(OtgEngineProvider.K_USER_SCAN, userScan) })
    }

    /** Opens and probes the attached drives not yet open; [quietIfNone] says nothing when there are none. */
    fun probe(quietIfNone: Boolean = false) {
        call(OtgEngineProvider.M_PROBE, null, Bundle().apply { putBoolean(OtgEngineProvider.K_QUIET, quietIfNone) })
    }

    /** Starts a Format of drive [driveId]; false when it is no longer mounted. The engine shows its progress. */
    fun format(driveId: String, req: app.fayaz.otgmaster.ui.FormatRequest): Boolean =
        call(OtgEngineProvider.M_FORMAT, driveId, Bundle().apply {
            putString(OtgEngineProvider.K_FILESYSTEM, req.filesystem.name)
            putString(OtgEngineProvider.K_LABEL, req.label); putBoolean(OtgEngineProvider.K_FULL, req.full)
        }).getBoolean(OtgEngineProvider.K_RESULT)

    /**
     * Starts an Encrypt of drive [driveId]; false when it is no longer mounted. The password
     * crosses as characters and the copy sent is cleared here; [req]'s own stays the caller's.
     */
    fun encrypt(driveId: String, req: app.fayaz.otgmaster.ui.EncryptRequest): Boolean {
        val password = req.password.copyOf()
        val extras = Bundle().apply {
            putString(OtgEngineProvider.K_TYPE, req.type.name)
            putCharArray(OtgEngineProvider.K_PASSWORD, password)
            req.pim?.let { putInt(OtgEngineProvider.K_PIM, it) }
            putString(OtgEngineProvider.K_CIPHER, req.cipher.name); putString(OtgEngineProvider.K_HASH, req.hash.name)
            putStringArrayList(OtgEngineProvider.K_KEYFILES, ArrayList(req.keyfiles.map { it.toString() }))
            putString(OtgEngineProvider.K_FILESYSTEM, req.filesystem.name)
            putString(OtgEngineProvider.K_LABEL, req.label); putBoolean(OtgEngineProvider.K_FULL, req.full)
        }
        try {
            return call(OtgEngineProvider.M_ENCRYPT, driveId, extras).getBoolean(OtgEngineProvider.K_RESULT)
        } finally {
            password.fill('\u0000')
            extras.getCharArray(OtgEngineProvider.K_PASSWORD)?.fill('\u0000')
        }
    }

    /** The screen named [token] is the live one; the engine's events go to it from now on. */
    fun attachScreen(token: String, resumed: Boolean) {
        call(OtgEngineProvider.M_ATTACH_SCREEN, token, Bundle().apply { putBoolean(OtgEngineProvider.K_RESUMED, resumed) })
    }

    /** The screen named [token] went away; a newer one stays attached. */
    fun detachScreen(token: String) { call(OtgEngineProvider.M_DETACH_SCREEN, token) }

    /** Whether the screen named [token] is in front, for the engine's own toasts and notices. */
    fun screenResumed(token: String, resumed: Boolean) {
        call(OtgEngineProvider.M_SCREEN_RESUMED, token, Bundle().apply { putBoolean(OtgEngineProvider.K_RESUMED, resumed) })
    }

    /** The engine's events for the screen named [token] since it last asked, oldest first. */
    fun screenEvents(token: String): List<ScreenEvent> =
        call(OtgEngineProvider.M_SCREEN_EVENTS, token).getString(OtgEngineProvider.K_EVENTS)?.let(ScreenEvent::decode).orEmpty()

    /** A line for the log: recorded for Report issue, and back to the live screen's pane as an event. */
    fun log(line: String) { call(OtgEngineProvider.M_LOG, line) }

    /** A failure for the log, counted per [kind] by the engine so a storm of them stays readable. */
    fun logFailure(kind: String, what: String, e: Throwable) {
        call(OtgEngineProvider.M_LOG_FAILURE, what, Bundle().apply {
            putString(OtgEngineProvider.K_KIND, kind); putString(OtgEngineProvider.K_REASON, app.fayaz.otgmaster.reasonOf(e))
        })
    }

    private fun feedback() = call(OtgEngineProvider.M_FEEDBACK)

    /** Report issue: the USB drive the first volume is on, or "". */
    fun feedbackUsbMake(): String = feedback().getString(OtgEngineProvider.K_USB_MAKE).orEmpty()

    /** Report issue: the open volumes, with no labels, serials or names. Reads each filesystem's capacity. */
    fun feedbackVolumes(): List<app.fayaz.otgmaster.feedback.FeedbackSource.Volume> =
        org.json.JSONArray(feedback().getString(OtgEngineProvider.K_VOLUMES) ?: "[]").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                app.fayaz.otgmaster.feedback.FeedbackSource.Volume(
                    if (o.isNull("capacity")) null else o.getLong("capacity"), o.getString("fileSystem"), o.getString("encryption"))
            }
        }

    /** Report issue: the recent log, oldest first. */
    fun feedbackLogs(): List<String> = feedback().getStringArrayList(OtgEngineProvider.K_LOGS).orEmpty()

    /** Report issue: the USB attach and permission lines kept beyond the log. */
    fun feedbackUsbEvents(): List<String> = feedback().getStringArrayList(OtgEngineProvider.K_USB_EVENTS).orEmpty()

    /**
     * This session's credentials for [deviceKey], for the unlock form to pre-fill, or null. The
     * password comes as a char array and is made the String the form's field holds; the array is cleared.
     */
    fun sessionCredentials(deviceKey: String): app.fayaz.otgmaster.security.CredentialStore.Credentials? {
        val b = call(OtgEngineProvider.M_SESSION_CREDENTIALS, deviceKey)
        val chars = b.getCharArray(OtgEngineProvider.K_PASSWORD) ?: return null
        return try {
            app.fayaz.otgmaster.security.CredentialStore.Credentials(
                String(chars), b.getString(OtgEngineProvider.K_PIM).orEmpty(),
                b.getStringArrayList(OtgEngineProvider.K_KEYFILES).orEmpty().map(Uri::parse),
                b.getString(OtgEngineProvider.K_CIPHER).orEmpty(), b.getString(OtgEngineProvider.K_HASH).orEmpty(),
                b.getLong(OtgEngineProvider.K_START),
                app.fayaz.otgmaster.veracrypt.ContainerType.valueOf(b.getString(OtgEngineProvider.K_CONTAINER)!!),
            )
        } finally { chars.fill('\u0000') }
    }

    /** The settings the engine reads: Auto mount, Read-only mode, and each partition's own read-only choice. */
    class Settings(val autoMount: Boolean, val readOnlyDefault: Boolean, val readOnlyChoices: Map<String, Boolean>)

    fun settings(): Settings = call(OtgEngineProvider.M_SETTINGS).let { b ->
        Settings(b.getBoolean(OtgEngineProvider.K_AUTO_MOUNT), b.getBoolean(OtgEngineProvider.K_READ_ONLY),
            b.getStringArrayList(OtgEngineProvider.K_CHOICES).orEmpty()
                .mapNotNull { e -> e.substringBeforeLast('|', "").takeIf { it.isNotEmpty() }?.let { it to e.endsWith("|1") } }.toMap())
    }

    fun setAutoMount(on: Boolean) { call(OtgEngineProvider.M_SET_AUTO_MOUNT, null, Bundle().apply { putBoolean(OtgEngineProvider.K_AUTO_MOUNT, on) }) }

    fun setReadOnlyDefault(on: Boolean) {
        call(OtgEngineProvider.M_SET_READ_ONLY_DEFAULT, null, Bundle().apply { putBoolean(OtgEngineProvider.K_READ_ONLY, on) })
    }

    fun setReadOnlyChoice(deviceKey: String, startBlock: Long, readOnly: Boolean) {
        call(OtgEngineProvider.M_SET_READ_ONLY_CHOICE, deviceKey, Bundle().apply {
            putLong(OtgEngineProvider.K_START, startBlock); putBoolean(OtgEngineProvider.K_READ_ONLY, readOnly)
        })
    }

    /** Whether Android has mounted a USB drive itself (the engine's preferences remember its volumes). */
    fun androidHoldsUsb(): Boolean = call(OtgEngineProvider.M_ANDROID_HOLDS_USB).getBoolean(OtgEngineProvider.K_RESULT)

    /** Clear in the log pane: the report's history goes too. */
    fun clearLog() { call(OtgEngineProvider.M_CLEAR_LOG) }

    /** Replays drive [driveId]'s ext4 journal; false when it is gone or not ext4. */
    fun repairJournal(driveId: String): Boolean = call(OtgEngineProvider.M_REPAIR_JOURNAL, driveId).getBoolean(OtgEngineProvider.K_RESULT)

    /** The Format or Encrypt result was read: the dialog closes. */
    fun dismissOperation() { call(OtgEngineProvider.M_DISMISS_OPERATION) }

    /** Puts back in the form the drives held for an auto-mount prompt that has ended. */
    fun restoreDeferred() { call(OtgEngineProvider.M_RESTORE_DEFERRED) }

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
            putHidden(r.protectHidden, hiddenPassword)
            putString(OtgEngineProvider.K_HEADERS, r.veraCryptHeaders.name)
            putBoolean(OtgEngineProvider.K_BACKUP_HEADER, r.useBackupHeader)
        }
        try {
            return result(call(OtgEngineProvider.M_UNLOCK, extras = extras))
        } finally {
            password.fill('\u0000'); hiddenPassword?.fill('\u0000')
            extras.getCharArray(OtgEngineProvider.K_PASSWORD)?.fill('\u0000')
            extras.getCharArray(OtgEngineProvider.K_HIDDEN_PASSWORD)?.fill('\u0000')
        }
    }

    private fun Bundle.putHidden(h: app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials?, password: CharArray?) {
        if (h == null) return
        putCharArray(OtgEngineProvider.K_HIDDEN_PASSWORD, password)
        h.pim?.let { putInt(OtgEngineProvider.K_HIDDEN_PIM, it) }
        putStringArrayList(OtgEngineProvider.K_HIDDEN_KEYFILES, ArrayList(h.keyfiles.map { it.toString() }))
        putString(OtgEngineProvider.K_HIDDEN_CIPHER, h.cipher.name); putString(OtgEngineProvider.K_HIDDEN_HASH, h.hash.name)
    }

    private fun result(b: Bundle): MountCoordinator.ScreenUnlockResult = when (b.getString(OtgEngineProvider.K_RESULT)) {
        OtgEngineProvider.R_MOUNTED -> MountCoordinator.ScreenUnlockResult.Mounted(
            b.getString(OtgEngineProvider.K_ID)!!, b.getString(OtgEngineProvider.K_NAME)!!, b.getBoolean(OtgEngineProvider.K_PROTECTED))
        OtgEngineProvider.R_FAILED -> MountCoordinator.ScreenUnlockResult.Failed(b.getString(OtgEngineProvider.K_MESSAGE) ?: "Unknown error")
        else -> MountCoordinator.ScreenUnlockResult.NotMounted
    }

    /** Unlocks with the saved credentials after the screen's prompt; blocks, so call it off the main thread. */
    fun unlockSaved(
        deviceName: String, candidate: app.fayaz.otgmaster.veracrypt.VolumeCandidate, readOnly: Boolean,
        saveCredentials: Boolean, protectHidden: app.fayaz.otgmaster.veracrypt.HiddenVolumeCredentials?, autoMount: Boolean,
    ): MountCoordinator.ScreenUnlockResult {
        val hiddenPassword = protectHidden?.password?.copyOf()
        val extras = Bundle().apply {
            putString(OtgEngineProvider.K_DEVICE, deviceName)
            putString(OtgEngineProvider.K_CANDIDATE, SnapshotJson.candidate(candidate).toString())
            putBoolean(OtgEngineProvider.K_READ_ONLY, readOnly); putBoolean(OtgEngineProvider.K_SAVE, saveCredentials)
            putBoolean(OtgEngineProvider.K_AUTO_MOUNT, autoMount)
            putHidden(protectHidden, hiddenPassword)
        }
        try {
            return result(call(OtgEngineProvider.M_UNLOCK_SAVED, extras = extras))
        } finally {
            hiddenPassword?.fill('\u0000'); extras.getCharArray(OtgEngineProvider.K_HIDDEN_PASSWORD)?.fill('\u0000')
        }
    }

    fun hasSaved(deviceKey: String, startBlock: Long?): Boolean =
        call(OtgEngineProvider.M_HAS_SAVED, deviceKey, startBlock?.let { s -> Bundle().apply { putLong(OtgEngineProvider.K_START, s) } })
            .getBoolean(OtgEngineProvider.K_RESULT)
    /** Every saved password, or ([deviceKey] given) one drive's, and this session's. */
    fun clearSaved(deviceKey: String? = null) { call(OtgEngineProvider.M_CLEAR_SAVED, deviceKey) }
    fun forgetPartition(deviceKey: String, startBlock: Long) {
        call(OtgEngineProvider.M_FORGET_PARTITION, deviceKey, Bundle().apply { putLong(OtgEngineProvider.K_START, startBlock) })
    }
    fun setExcluded(deviceKey: String, excluded: Boolean): Set<String> =
        call(OtgEngineProvider.M_SET_EXCLUDED, deviceKey, Bundle().apply { putBoolean(OtgEngineProvider.K_EXCLUDED, excluded) })
            .getStringArrayList(OtgEngineProvider.K_EXCLUDED).orEmpty().toSet()
    fun excluded(): Set<String> = call(OtgEngineProvider.M_EXCLUDED).getStringArrayList(OtgEngineProvider.K_EXCLUDED).orEmpty().toSet()

    /** Opens a recovery session on drive [driveId] and starts its scan; null when it is not mounted. */
    fun recoveryStart(driveId: String): String? = call(OtgEngineProvider.M_RECOVERY_START, driveId).getString(OtgEngineProvider.K_TOKEN)
    /** Where session [token] has got to; null once it is gone. */
    fun recoveryState(token: String): RecoveryJobs.State? =
        call(OtgEngineProvider.M_RECOVERY_STATE, token).getString(OtgEngineProvider.K_STATE)?.let(RecoveryJson::state)
    /** The deleted files the scan found, once it has finished. */
    fun recoveryFiles(token: String): List<app.fayaz.otgmaster.recovery.DeletedFile>? =
        call(OtgEngineProvider.M_RECOVERY_FILES, token).getString(OtgEngineProvider.K_FILES)?.let(RecoveryJson::files)
    fun recoveryCancel(token: String) { call(OtgEngineProvider.M_RECOVERY_CANCEL, token) }
    fun recoveryClose(token: String) { call(OtgEngineProvider.M_RECOVERY_CLOSE, token) }
    /** A preview of the deleted file at [path], PNG; null when there is none. Blocking: call it off the main thread. */
    fun recoveryThumbnail(token: String, path: String): ByteArray? =
        call(OtgEngineProvider.M_RECOVERY_THUMB, token, Bundle().apply { putString(OtgEngineProvider.K_PATH, path) })
            .getByteArray(OtgEngineProvider.K_BYTES)
    /** Copies [paths] into a new folder in the tree [target]; false when the session is gone or a copy runs. */
    fun recoveryCopy(token: String, paths: List<String>, target: Uri): Boolean =
        call(OtgEngineProvider.M_RECOVERY_COPY, token, Bundle().apply {
            putStringArrayList(OtgEngineProvider.K_PATHS, ArrayList(paths)); putString(OtgEngineProvider.K_TARGET, target.toString())
        }).getBoolean(OtgEngineProvider.K_RESULT)

    /** The drives the unlock form offers, with the partitions each can unlock. */
    /** The drive's capacity and free space, read from its filesystem: off the main thread. Null for a backup or a drive gone. */
    fun space(driveId: String): Pair<Long, Long>? = call(OtgEngineProvider.M_SPACE, driveId).let { b ->
        if (b.containsKey(OtgEngineProvider.K_CAPACITY)) b.getLong(OtgEngineProvider.K_CAPACITY) to b.getLong(OtgEngineProvider.K_FREE) else null
    }

    /** The label Format and Encrypt start with (the volume's own, read from the drive): off the main thread. */
    fun suggestedLabel(driveId: String): String? = call(OtgEngineProvider.M_SUGGESTED_LABEL, driveId).getString(OtgEngineProvider.K_LABEL)

    /** This screen is started (visible) or stopped, for the plug-in notice (5f). */
    fun screenStarted(token: String, started: Boolean) {
        call(OtgEngineProvider.M_SCREEN_STARTED, token, Bundle().apply { putBoolean(OtgEngineProvider.K_RESUMED, started) })
    }

    /** Android started this screen for a USB plug-in. */
    fun usbLaunch() { call(OtgEngineProvider.M_USB_LAUNCH) }

    /** A new screen takes over from any before it; see [OtgEngineProvider.M_SCREEN_TAKEOVER]. */
    fun screenTakeover() { call(OtgEngineProvider.M_SCREEN_TAKEOVER) }

    /** A USB device attached; [device] when an attach intent named it (Eject's release ends for it). */
    fun usbAttached(device: android.hardware.usb.UsbDevice?, fromIntent: Boolean) {
        call(OtgEngineProvider.M_USB_ATTACHED, null, Bundle().apply {
            putBoolean(OtgEngineProvider.K_FROM_INTENT, fromIntent); device?.let { putParcelable(OtgEngineProvider.K_DEVICE, it) }
        })
    }

    /** Scan by hand: the devices Eject released may be taken again. */
    fun clearEjected() { call(OtgEngineProvider.M_CLEAR_EJECTED) }

    fun dismissDisconnected(partitionKey: String) { call(OtgEngineProvider.M_DISMISS_DISCONNECTED, partitionKey) }

    /** Starts MountedDriveService if drives are mounted without it (Android refused it earlier). */
    fun ensureService() { call(OtgEngineProvider.M_ENSURE_SERVICE) }

    /** Closes the USB connections nothing uses, as a screen going away with no successor leaves them. */
    fun releaseIdleConnections() { call(OtgEngineProvider.M_RELEASE_IDLE) }

    fun devices(): List<DeviceSnapshot> =
        call(OtgEngineProvider.M_DEVICES).getString(OtgEngineProvider.K_DEVICES)?.let(SnapshotJson::devices).orEmpty()
}

/** Runs [block] on the main thread, where the engine's state is kept, and waits for it. */
internal fun <T> onMain(block: () -> T): T {
    val main = android.os.Looper.getMainLooper()
    if (android.os.Looper.myLooper() == main) return block()
    val result = java.util.concurrent.atomic.AtomicReference<Result<T>>()
    val done = java.util.concurrent.CountDownLatch(1)
    android.os.Handler(main).post { result.set(runCatching(block)); done.countDown() }
    done.await()
    return result.get().getOrThrow()
}

/** Report issue's name for a drive's encryption: lowercase, "none" for a plain partition. */
internal fun feedbackEncryption(d: app.fayaz.otgmaster.MountedDrive): String = when (d.sourceVolumeCandidate?.containerType) {
    app.fayaz.otgmaster.veracrypt.ContainerType.LUKS1 -> "luks1"
    app.fayaz.otgmaster.veracrypt.ContainerType.LUKS2 -> "luks2"
    app.fayaz.otgmaster.veracrypt.ContainerType.VERACRYPT -> "veracrypt"
    app.fayaz.otgmaster.veracrypt.ContainerType.BITLOCKER -> "bitlocker"
    app.fayaz.otgmaster.veracrypt.ContainerType.APFS -> "apfs"
    else -> if (d.isPlain) "none" else "veracrypt"
}

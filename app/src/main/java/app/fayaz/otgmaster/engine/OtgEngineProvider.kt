package app.fayaz.otgmaster.engine

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import app.fayaz.otgmaster.OtgMasterState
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
            M_CANCEL_EJECT -> onMain { MountCoordinator.cancelEject(arg!!) }
            M_KEEP_WAITING_EJECT -> onMain { MountCoordinator.keepWaitingEject(arg!!) }
            else -> throw IllegalArgumentException("unknown method $method")
        }
        return out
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

    /** The drives the unlock form offers, with the partitions each can unlock. */
    fun devices(): List<DeviceSnapshot> =
        call(OtgEngineProvider.M_DEVICES).getString(OtgEngineProvider.K_DEVICES)?.let(SnapshotJson::devices).orEmpty()
}

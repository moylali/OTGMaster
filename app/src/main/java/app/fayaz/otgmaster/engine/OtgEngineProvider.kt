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
            else -> throw IllegalArgumentException("unknown method $method")
        }
        return out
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

    /** The drives the unlock form offers, with the partitions each can unlock. */
    fun devices(): List<DeviceSnapshot> =
        call(OtgEngineProvider.M_DEVICES).getString(OtgEngineProvider.K_DEVICES)?.let(SnapshotJson::devices).orEmpty()
}

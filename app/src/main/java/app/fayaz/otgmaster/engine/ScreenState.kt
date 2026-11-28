package app.fayaz.otgmaster.engine

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import app.fayaz.otgmaster.DisconnectEvent
import app.fayaz.otgmaster.DisconnectedDrive
import app.fayaz.otgmaster.OtgMasterState
import app.fayaz.otgmaster.ui.DriveOperation
import app.fayaz.otgmaster.veracrypt.ContainerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the main screen watches of the engine besides the drives and the backups (5c): which
 * partitions are unlocking, a count that moves when the form's devices change, the USB access
 * hint, a running Format or Encrypt, the Unmounts and Ejects waiting for a transfer, the cards
 * of drives that dropped, and whether a benchmark runs. The screen read these as the engine's
 * own Compose states; from ":ui" (slice 6) it gets this copy instead, read again whenever the
 * engine announces a change on [OtgEngineProvider.screenStateUri].
 */
data class ScreenState(
    val unlockingPartitions: Set<String> = emptySet(),
    val devicesVersion: Long = 0,
    val usbHint: Int? = null,
    val driveOperation: DriveOperation? = null,
    val pendingEjects: Set<String> = emptySet(),
    val pendingUnmounts: Set<String> = emptySet(),
    val disconnectedDrives: List<DisconnectedDrive> = emptyList(),
    val disconnectHistory: Map<String, List<DisconnectEvent>> = emptyMap(),
    val benchmarkRunning: Boolean = false,
    /**
     * Which partition of each device has this session's credentials, by device key: no secret,
     * only where the form pre-fills from and quick unlock can use. The credentials themselves
     * are asked for through the door when the form shows that device (5e).
     */
    val sessionPartitions: Map<String, Long> = emptyMap(),
)

/** The engine's side: the current [ScreenState], and when it changes. */
object ScreenStateDoor {
    private val devicesVersion = MutableStateFlow(0L)
    @Volatile private var started = false

    fun current(): ScreenState = ScreenState(
        unlockingPartitions = MountCoordinator.unlockingPartitions.value,
        devicesVersion = devicesVersion.value,
        usbHint = MountCoordinator.usbHint.value,
        driveOperation = MountCoordinator.driveOperation.value,
        pendingEjects = OtgMasterState.pendingEjects.value.keys,
        pendingUnmounts = OtgMasterState.pendingUnmounts.value.keys,
        disconnectedDrives = OtgMasterState.disconnectedDrives.value,
        disconnectHistory = OtgMasterState.disconnectHistory.value,
        benchmarkRunning = OtgMasterState.benchmarkRunning.value,
        sessionPartitions = MountCoordinator.sessionPlaintextCreds.mapValues { it.value.candidateStartBlock },
    )

    /**
     * Starts following the engine's states in [scope]; fires when any of them changes. The
     * states are Compose states, which tell their readers of a write only once something sends
     * the global snapshot's apply notifications. A screen's composition does that; a process with
     * no screen does not, so the engine does it itself, on the main thread, after each write.
     */
    fun changes(scope: CoroutineScope): Flow<Unit> {
        if (!started) {
            started = true
            // The objects holding the states are created here, outside any snapshot, and the
            // global snapshot is advanced so the flows' snapshots can read them. The provider
            // starts this before Application.onCreate, so the first touch of MountCoordinator
            // used to come from inside snapshotFlow's read-only snapshot: states created there
            // are "created after the snapshot was taken", and reading them threw at process start.
            current()
            Snapshot.sendApplyNotifications()
            val main = Handler(android.os.Looper.getMainLooper())
            val pending = java.util.concurrent.atomic.AtomicBoolean(false)
            Snapshot.registerGlobalWriteObserver {
                if (pending.compareAndSet(false, true)) main.post { pending.set(false); Snapshot.sendApplyNotifications() }
            }
            scope.launch { snapshotFlow { MountCoordinator.deviceCandidates.value }.drop(1).collect { devicesVersion.value++ } }
        }
        return merge(
            snapshotFlow { current() }.drop(1).map { },
            MountCoordinator.unlockingPartitions.drop(1).map { },
            devicesVersion.drop(1).map { },
        )
    }
}

/** [ScreenState] as JSON, both ways. */
object ScreenStateJson {
    fun encode(s: ScreenState): String = JSONObject()
        .put("unlockingPartitions", JSONArray(s.unlockingPartitions.toList()))
        .put("devicesVersion", s.devicesVersion)
        .put("usbHint", s.usbHint ?: JSONObject.NULL)
        .put("driveOperation", s.driveOperation?.let {
            JSONObject().put("title", it.title).put("phase", it.phase).put("fraction", it.fraction?.toDouble() ?: JSONObject.NULL)
                .put("finished", it.finished).put("error", it.error ?: JSONObject.NULL)
        } ?: JSONObject.NULL)
        .put("pendingEjects", JSONArray(s.pendingEjects.toList()))
        .put("pendingUnmounts", JSONArray(s.pendingUnmounts.toList()))
        .put("disconnectedDrives", JSONArray(s.disconnectedDrives.map { d ->
            JSONObject().put("partitionKey", d.partitionKey).put("title", d.title).put("filesystemName", d.filesystemName)
                .put("containerType", d.containerType?.name ?: JSONObject.NULL).put("event", event(d.event))
        }))
        .put("disconnectHistory", JSONObject().apply { s.disconnectHistory.forEach { (k, v) -> put(k, JSONArray(v.map(::event))) } })
        .put("benchmarkRunning", s.benchmarkRunning)
        .put("sessionPartitions", JSONObject().apply { s.sessionPartitions.forEach { (k, v) -> put(k, v) } })
        .toString()

    private fun event(e: DisconnectEvent) = JSONObject().put("atMillis", e.atMillis)
        .put("batteryPercent", e.batteryPercent ?: JSONObject.NULL).put("externalPower", e.externalPower)

    private fun event(o: JSONObject) = DisconnectEvent(o.getLong("atMillis"),
        if (o.isNull("batteryPercent")) null else o.getInt("batteryPercent"), o.getBoolean("externalPower"))

    private fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    fun decode(text: String): ScreenState {
        val o = JSONObject(text)
        return ScreenState(
            unlockingPartitions = strings(o.getJSONArray("unlockingPartitions")).toSet(),
            devicesVersion = o.getLong("devicesVersion"),
            usbHint = if (o.isNull("usbHint")) null else o.getInt("usbHint"),
            driveOperation = if (o.isNull("driveOperation")) null else o.getJSONObject("driveOperation").let {
                DriveOperation(it.getString("title"), it.getString("phase"),
                    if (it.isNull("fraction")) null else it.getDouble("fraction").toFloat(),
                    it.getBoolean("finished"), if (it.isNull("error")) null else it.getString("error"))
            },
            pendingEjects = strings(o.getJSONArray("pendingEjects")).toSet(),
            pendingUnmounts = strings(o.getJSONArray("pendingUnmounts")).toSet(),
            disconnectedDrives = o.getJSONArray("disconnectedDrives").let { a ->
                (0 until a.length()).map { i ->
                    val d = a.getJSONObject(i)
                    DisconnectedDrive(d.getString("partitionKey"), d.getString("title"), d.getString("filesystemName"),
                        if (d.isNull("containerType")) null else ContainerType.valueOf(d.getString("containerType")),
                        event(d.getJSONObject("event")))
                }
            },
            disconnectHistory = o.getJSONObject("disconnectHistory").let { m ->
                m.keys().asSequence().associateWith { k -> m.getJSONArray(k).let { a -> (0 until a.length()).map { event(a.getJSONObject(it)) } } }
            },
            benchmarkRunning = o.getBoolean("benchmarkRunning"),
            sessionPartitions = o.getJSONObject("sessionPartitions").let { m -> m.keys().asSequence().associateWith { m.getLong(it) } },
        )
    }
}

/**
 * The screen's copy of [ScreenState], read again through the door when the engine announces a
 * change. One per process; the reading runs on a thread of its own.
 */
class ScreenStateClient private constructor(context: Context) {
    private val ctx = context.applicationContext
    private val uri = Uri.parse("content://${OtgEngineProvider.authority(ctx)}")

    private fun read(): ScreenState = (ctx.contentResolver.call(uri, OtgEngineProvider.M_SCREEN_STATE, null, null) ?: Bundle())
        .getString(OtgEngineProvider.K_STATE)?.let(ScreenStateJson::decode) ?: ScreenState()

    private val _state = MutableStateFlow(read())
    val state: StateFlow<ScreenState> = _state

    private val reader = Handler(HandlerThread("otg-screen-state").apply { start() }.looper)

    init {
        ctx.contentResolver.registerContentObserver(OtgEngineProvider.screenStateUri(ctx), false, object : ContentObserver(reader) {
            override fun onChange(selfChange: Boolean) { _state.value = read() }
        })
    }

    companion object {
        @Volatile private var instance: ScreenStateClient? = null
        fun get(context: Context): ScreenStateClient = instance ?: synchronized(this) {
            instance ?: ScreenStateClient(context).also { instance = it }
        }
    }
}

package app.fayaz.otgmaster.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The engine's side of the live screen (2b step 2, slice 4h). What MountCoordinator tells the
 * screen ([MountCoordinator.Screen]) is queued here as events. [OtgEngineProvider.eventsUri]
 * announces them, and the screen fetches them through the door's `screenEvents` call and
 * handles each on its main thread. Before, the activity installed itself as the Screen and the
 * engine called it directly, which cannot cross into a ":ui" process; the queue can, and runs
 * the same way in one process, so the switch is tested apart from the process move.
 *
 * One screen at a time, named by a token it makes: a new activity attaches before the old one is
 * destroyed, and the old one's detach then leaves the new one alone, as its handlers' identity
 * checks did. Events queue only while a screen is attached.
 */
object ScreenRelay : MountCoordinator.Screen {
    private lateinit var appContext: Context
    private val lock = Any()
    private var token: String? = null
    private val queue = ArrayList<ScreenEvent>()
    @Volatile private var resumed = false
    @Volatile private var started = false
    /** When Android last started a screen for a USB plug-in (elapsedRealtime, the same clock in every process). */
    @Volatile private var usbLaunchAt = 0L

    fun init(context: Context) { appContext = context.applicationContext }

    /** The screen named [token] takes over, and its state is resumed or not. Main thread. */
    fun attach(token: String, resumed: Boolean) {
        synchronized(lock) {
            this.token = token
            queue.clear()
            this.resumed = resumed
        }
        MountCoordinator.screen = this
        app.fayaz.otgmaster.OtgMasterState.logSink = logSink
    }

    /**
     * Every log line while a screen is attached, the screen's own included (they come through
     * the door's `log`): into the report's history, then to the screen's log pane as an event.
     * One queue for both keeps them in the order they were logged, from whichever thread; before,
     * a line from an IO thread could land after one the screen wrote later ("Unlocked" after
     * "Mounted", OnePlus 7, 6d6995e).
     */
    private val logSink: (String) -> Unit = { line ->
        app.fayaz.otgmaster.OtgMasterState.recordLog(line)
        post(ScreenEvent.Log(line))
    }

    /** The screen named [token] went away; a newer one stays attached. Main thread. */
    fun detach(token: String) {
        synchronized(lock) {
            if (this.token != token) return
            this.token = null
            queue.clear()
            resumed = false
            started = false
        }
        if (MountCoordinator.screen === this) MountCoordinator.screen = null
        if (app.fayaz.otgmaster.OtgMasterState.logSink === logSink) app.fayaz.otgmaster.OtgMasterState.logSink = null
    }

    fun setResumed(token: String, resumed: Boolean) {
        synchronized(lock) { if (this.token == token) this.resumed = resumed }
    }

    /** The attached screen is started (visible) or stopped; it hears plug-ins through the engine's receiver. */
    fun setStarted(token: String, started: Boolean) {
        synchronized(lock) { if (this.token == token) this.started = started }
    }

    /**
     * Android started a screen for a USB plug-in (it is the default app for the drive). Also a
     * plug-in for [app.fayaz.otgmaster.usb.UasSettle]: when this process was started for it, the
     * engine's receiver was not registered yet and did not hear the broadcast.
     */
    fun usbLaunch() {
        usbLaunchAt = android.os.SystemClock.elapsedRealtime()
        app.fayaz.otgmaster.usb.UasSettle.pluggedIn(usbLaunchAt)
    }

    /**
     * Whether a plug-in at [pluggedAt] reached the app: Android started a screen for the drive (the
     * start can come just before the broadcast), or one is on screen. UsbPlugInReceiver posts its
     * notification when neither. The screen's own flags (5f): from ":ui" its statics are another process's.
     */
    fun handledSince(pluggedAt: Long): Boolean = started || usbLaunchAt >= pluggedAt - 5_000

    /** The events queued for [token] since it last asked, oldest first; none for a screen not attached. */
    fun take(token: String): List<ScreenEvent> = synchronized(lock) {
        if (this.token != token) return emptyList()
        val events = queue.toList()
        queue.clear()
        events
    }

    private fun post(e: ScreenEvent) {
        synchronized(lock) {
            if (token == null) return
            queue += e
        }
        appContext.contentResolver.notifyChange(OtgEngineProvider.eventsUri(appContext), null)
    }

    override val isResumed: Boolean get() = resumed
    override fun toast(message: String, ok: Boolean) = post(ScreenEvent.Toast(message, ok))
    override fun drivesChanged() = post(ScreenEvent.DrivesChanged)
    override fun devicesChanged() = post(ScreenEvent.DevicesChanged)
    override fun usbAttached() = post(ScreenEvent.UsbAttached)
    override fun userPresent() = post(ScreenEvent.UserPresent)
    override fun hiddenProtectionTriggered(volumeName: String) = post(ScreenEvent.HiddenProtection(volumeName))
    override fun drivesMounted(ids: List<String>, names: List<String>) = post(ScreenEvent.DrivesMounted(ids, names))
    override fun autoMountWanted(devices: List<DeviceSnapshot>) = post(ScreenEvent.AutoMount(devices))
}

/** One thing the engine tells the screen; see [MountCoordinator.Screen] for what each means. */
sealed class ScreenEvent {
    data class Toast(val message: String, val ok: Boolean) : ScreenEvent()
    object DrivesChanged : ScreenEvent()
    object DevicesChanged : ScreenEvent()
    object UsbAttached : ScreenEvent()
    object UserPresent : ScreenEvent()
    data class HiddenProtection(val volumeName: String) : ScreenEvent()
    data class DrivesMounted(val ids: List<String>, val names: List<String>) : ScreenEvent()
    data class AutoMount(val devices: List<DeviceSnapshot>) : ScreenEvent()
    /** A line for the screen's log pane; the engine has already recorded it for Report issue. */
    data class Log(val line: String) : ScreenEvent()

    companion object {
        private fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

        fun encode(events: List<ScreenEvent>): String = JSONArray(events.map { e ->
            when (e) {
                is Toast -> JSONObject().put("t", "toast").put("message", e.message).put("ok", e.ok)
                DrivesChanged -> JSONObject().put("t", "drivesChanged")
                DevicesChanged -> JSONObject().put("t", "devicesChanged")
                UsbAttached -> JSONObject().put("t", "usbAttached")
                UserPresent -> JSONObject().put("t", "userPresent")
                is HiddenProtection -> JSONObject().put("t", "hidden").put("name", e.volumeName)
                is DrivesMounted -> JSONObject().put("t", "mounted").put("ids", JSONArray(e.ids)).put("names", JSONArray(e.names))
                is AutoMount -> JSONObject().put("t", "autoMount").put("devices", JSONArray(e.devices.map(SnapshotJson::device)))
                is Log -> JSONObject().put("t", "log").put("line", e.line)
            }
        }).toString()

        fun decode(text: String): List<ScreenEvent> {
            val a = JSONArray(text)
            return (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                when (val t = o.getString("t")) {
                    "toast" -> Toast(o.getString("message"), o.getBoolean("ok"))
                    "drivesChanged" -> DrivesChanged
                    "devicesChanged" -> DevicesChanged
                    "usbAttached" -> UsbAttached
                    "userPresent" -> UserPresent
                    "hidden" -> HiddenProtection(o.getString("name"))
                    "mounted" -> DrivesMounted(strings(o.getJSONArray("ids")), strings(o.getJSONArray("names")))
                    "autoMount" -> o.getJSONArray("devices").let { d -> AutoMount((0 until d.length()).map { SnapshotJson.device(d.getJSONObject(it)) }) }
                    "log" -> Log(o.getString("line"))
                    else -> throw IllegalArgumentException("unknown screen event $t")
                }
            }
        }
    }
}

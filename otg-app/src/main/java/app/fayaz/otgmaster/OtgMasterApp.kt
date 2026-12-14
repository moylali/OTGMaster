package app.fayaz.otgmaster

import android.app.Application
import app.fayaz.otgmaster.feedback.Feedback
import app.fayaz.otgmaster.feedback.FeedbackSource
import app.fayaz.otgmaster.engine.OtgEngineClient

/**
 * Process-wide wiring that must exist before any activity: Report issue's source (the screen
 * is shared with Container Master and can be restored by Android without MainActivity).
 */
class OtgMasterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val ui = processName().endsWith(":ui")
        CrashRecord.install(this, if (ui) "screens'" else "engine's")
        Feedback.source = OtgFeedbackSource(this)
        app.fayaz.otgmaster.engine.MountCoordinator.init(this)
        // The screens' process (slice 6): it keeps the engine's process at its own rank while it has a screen.
        if (ui) {
            registerActivityLifecycleCallbacks(app.fayaz.otgmaster.engine.EngineHoldService.Holder(this))
        } else {
            // The engine's log is the one Report issue sends.
            CrashRecord.takeAndLog(this) { OtgMasterState.log(it) }
        }
    }

    private fun processName(): String =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) getProcessName()
        else runCatching { java.io.File("/proc/self/cmdline").readText().substringBefore('\u0000') }.getOrDefault("")
}

/**
 * OTG Master's Report issue: its mounted drives, its log and USB events, its theme. The drives
 * and the log are the engine's, asked for through its door (5g), since Report issue may run in
 * another process (slice 6); the theme is the screens' own preference.
 */
class OtgFeedbackSource(private val app: Application) : FeedbackSource {
    override val appVersion: String get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    private val engine by lazy { OtgEngineClient(app) }

    override fun usbMake(): String = engine.feedbackUsbMake()
    override fun volumes(): List<FeedbackSource.Volume> = engine.feedbackVolumes()
    override fun logs(): List<String> = engine.feedbackLogs()
    override fun usbEvents(): List<String> = engine.feedbackUsbEvents()
    override fun themeMode(): String =
        app.getSharedPreferences("otgmaster_prefs", android.content.Context.MODE_PRIVATE).getString("theme_mode", "SYSTEM") ?: "SYSTEM"
}

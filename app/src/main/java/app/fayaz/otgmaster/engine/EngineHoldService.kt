package app.fayaz.otgmaster.engine

import android.app.Activity
import android.app.Application
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Bundle
import android.os.IBinder

/**
 * Bound by the screens' process (":ui", slice 6) for as long as it has an activity, so the engine's
 * process ranks with the screen. Android ranks a process by what it hosts and who is bound to it.
 * After the split the engine hosts no activity, and a door call holds the provider only for the
 * call. Between calls, then, an unlock, a Format or a backup the screen started could run in a
 * cached process, and Android's freezer stops a cached process: on the OnePlus 7 it froze the
 * engine ten seconds into a LUKS1 key derivation (ENGINE_SPLIT.md, slice 6). It does nothing else.
 */
class EngineHoldService : Service() {
    override fun onBind(intent: Intent?): IBinder = Binder()

    /** The screens' side: binds while any activity of this process exists. Installed by the Application in ":ui". */
    class Holder(private val app: Application) : Application.ActivityLifecycleCallbacks, ServiceConnection {
        private var activities = 0
        private var bound = false

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activities++ == 0 && !bound) {
                // BIND_IMPORTANT: the engine is brought to the foreground level while a screen is.
                bound = app.bindService(Intent(app, EngineHoldService::class.java), this,
                    Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)
            }
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (--activities == 0 && bound) {
                app.unbindService(this)
                bound = false
            }
        }

        override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
        override fun onServiceDisconnected(name: ComponentName?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }
}

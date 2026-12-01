package name.onetrue.supertuxrower.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import name.onetrue.supertuxrower.MainActivity
import name.onetrue.supertuxrower.NAV
import name.onetrue.supertuxrower.R
import name.onetrue.supertuxrower.RowerHub
import name.onetrue.supertuxrower.model.Library
import name.onetrue.supertuxrower.model.ProfileStore
import name.onetrue.supertuxrower.sensor.SimRowerSource
import name.onetrue.supertuxrower.ui.AppTheme
import name.onetrue.supertuxrower.ui.WATCH_METER_DP
import name.onetrue.supertuxrower.ui.WATCH_STRIP_DP
import name.onetrue.supertuxrower.ui.WatchMeter
import name.onetrue.supertuxrower.ui.WatchOverlay
import name.onetrue.supertuxrower.ui.steer
import name.onetrue.supertuxrower.workout.AutoPause
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.VideoCommand
import name.onetrue.supertuxrower.workout.WorkoutRunner
import name.onetrue.supertuxrower.workout.WorkoutView

/** The workout being rowed to a video: run by [WatchService], shown by the app's screens and the overlay. */
object Watching {
    var runner by mutableStateOf<WorkoutRunner?>(null)
    var view by mutableStateOf<WorkoutView?>(null)
    /** You stopped rowing, so the workout clock is waiting for your next pull. */
    var stopped by mutableStateOf(false)
    /** The battery ran flat, so the video is waiting for you to settle back in the band. */
    var videoPaused by mutableStateOf(false)
    /** The power meter's reading, from the workout's [name.onetrue.supertuxrower.workout.Effort]. */
    var meter by mutableStateOf(Meter())
    /** The overlay hides while the app itself is in front. */
    var appInFront by mutableStateOf(true)
    /** Paused from the bar (or by Settings): the video and the clock wait until you resume. */
    var held by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    /** Finish was pressed over the video; the app ends the workout and shows the stats. */
    var finishRequested by mutableStateOf(false)
}

/** What the overlay's buttons do; [WatchService] does them. */
interface WatchActions {
    fun pause()
    fun resume()
    fun openSettings()
    fun saveSettings(smoothing: Double, battery: Double)
    fun end()
    fun keepWatching()
    fun finish()
}

/** What the power meter shows, on the band scale (0–6). */
data class Meter(val average: Float = 0f, val instant: Float = 0f, val battery: Float = 1f, val flat: Boolean = false)

/**
 * Runs a workout while a video app is in front: steps the [WorkoutRunner], pauses the video when
 * you're out of the band, and draws the workout and a power meter over the video. A foreground service, so Android doesn't
 * kill the rower's connection while the app is out of sight.
 */
class WatchService : Service(), WatchActions {
    private val main = Handler(Looper.getMainLooper())
    private var auto = AutoPause()
    private var last = 0L
    private var logged = ""
    private val overlays = mutableListOf<ComposeView>()
    private val owner = OverlayOwner()

    private val tick = object : Runnable {
        override fun run() {
            step()
            main.postDelayed(this, 100)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Rowing to a video", NotificationManager.IMPORTANCE_LOW))
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rowing to a video")
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        showOverlay()
        last = SystemClock.elapsedRealtime()
        main.post(tick)
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        overlays.forEach(getSystemService(WindowManager::class.java)::removeView)
        owner.destroy()
        Watching.stopped = false
        Watching.videoPaused = false
        Watching.held = false
        Watching.settingsOpen = false
        super.onDestroy()
    }

    private fun step() {
        val runner = Watching.runner ?: return stopSelf()
        val now = SystemClock.elapsedRealtime()
        val dt = (now - last) / 1000.0
        last = now
        val s = RowerHub.rower.snapshot(now)
        // Held, the video stays paused whatever the battery does.
        if (!Watching.held) auto.update(dt, s.liveSpeed, runner.effort, runner.phase)?.let(::send)
        runner.paused = auto.stopped || Watching.held
        runner.update(dt, s)
        (RowerHub.source as? SimRowerSource)?.let { steer(it, runner) }
        Watching.stopped = auto.stopped
        Watching.videoPaused = auto.videoPaused
        val e = runner.effort
        Watching.meter = Meter(e.averagePosition.toFloat(), e.instantPosition.toFloat(), e.battery.toFloat(), e.flat)
        Watching.view = runner.view()
        val step = "${runner.phase} ${runner.index + 1}/${runner.workout.pieces.size} ${runner.piece?.band?.name ?: "free"}"
        if (step != logged) {
            logged = step
            Log.i(NAV, "Workout $step")
        }
    }

    /** Media keys go to whichever app last played, which is the video app. */
    private fun send(command: VideoCommand) {
        Log.i(NAV, "Video ${command.name.lowercase()}")
        val code = if (command == VideoCommand.PLAY) KeyEvent.KEYCODE_MEDIA_PLAY else KeyEvent.KEYCODE_MEDIA_PAUSE
        val audio = getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** Two windows: the strip across the top, and the power meter down the left, which touches pass through. */
    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Log.i(NAV, "No permission to draw over other apps")
            return
        }
        owner.start()
        val density = resources.displayMetrics.density
        val strip = (WATCH_STRIP_DP * density).toInt()
        addOverlay(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, 0, touchable = true) {
            WatchOverlay(this)
        }
        val margin = (24 * density).toInt()
        val height = resources.displayMetrics.heightPixels - strip - margin * 2
        addOverlay((WATCH_METER_DP * density).toInt(), height, strip + margin, touchable = false) { WatchMeter() }
    }

    private fun addOverlay(width: Int, height: Int, y: Int, touchable: Boolean, content: @Composable () -> Unit) {
        // Never focusable, so keys and touches outside the window still reach the video app.
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val params = WindowManager.LayoutParams(width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
            .apply {
                gravity = Gravity.TOP or Gravity.START
                this.y = y
            }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { AppTheme { content() } }
        }
        getSystemService(WindowManager::class.java).addView(view, params)
        overlays += view
    }

    override fun pause() {
        Watching.held = true
        send(VideoCommand.PAUSE)
    }

    override fun resume() {
        Watching.held = false
        Watching.settingsOpen = false
        if (!auto.videoPaused && Watching.runner?.phase != Phase.DONE) send(VideoCommand.PLAY)
    }

    override fun openSettings() {
        Watching.settingsOpen = true
        if (!Watching.held) pause()
    }

    override fun saveSettings(smoothing: Double, battery: Double) {
        val runner = Watching.runner ?: return
        val store = ProfileStore(this)
        store.load().firstOrNull { it.id == runner.profile.id }?.let { store.upsert(it.copy(smoothing = smoothing, battery = battery)) }
    }

    /** Ends the workout; the end pauses the video and the overlay shows the stats. */
    override fun end() {
        Watching.held = false
        Watching.settingsOpen = false
        Log.i(NAV, "End")
        Watching.runner?.finish()
    }

    /** After the stats, carry on watching as Just row, with this workout's settings. */
    override fun keepWatching() {
        val done = Watching.runner ?: return
        val justRow = Library.workouts.first { it.name == "Just row" }
        Watching.runner = WorkoutRunner(justRow, done.profile).also {
            it.effort.window = done.effort.window
            it.effort.capacity = done.effort.capacity
            Watching.view = it.view()
        }
        auto = AutoPause()
        send(VideoCommand.PLAY)
    }

    override fun finish() {
        Watching.finishRequested = true
        openApp()
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    /** What a ComposeView needs from its window, which an activity would otherwise provide. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = savedState.savedStateRegistry

        fun start() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    companion object {
        private const val CHANNEL = "watch"
        private const val NOTIFICATION = 1

        /** Video apps to open, best first; any app that opens YouTube links will do otherwise. */
        private val PLAYERS = listOf("app.smarttube.fdroid", "app.smarttube.stable", "com.teamsmart.videomanager.tv", "app.smarttube.beta")

        fun start(context: Context, runner: WorkoutRunner) {
            Watching.runner = runner
            Watching.view = runner.view()
            context.startForegroundService(Intent(context, WatchService::class.java))
            openPlayer(context)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WatchService::class.java))
        }

        fun openPlayer(context: Context) {
            val pm = context.packageManager
            val intent = PLAYERS.firstNotNullOfOrNull(pm::getLaunchIntentForPackage)
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        /** Asks for permission to draw over other apps, if we don't have it. Returns whether we do. */
        fun canOverlay(context: Context): Boolean {
            if (Settings.canDrawOverlays(context)) return true
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
    }
}

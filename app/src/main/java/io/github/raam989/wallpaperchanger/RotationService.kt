package io.github.raam989.wallpaperchanger

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Display
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps running in the background and changes the wallpaper when it is due. */
class RotationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val timer = PausableTimer(SystemClock::elapsedRealtime)
    private val wifi = WifiWatcher(this, ::onWifi)
    private lateinit var power: PowerManager
    private var started = false
    private var timerJob: Job? = null
    private var sleepJob: Job? = null
    private var leaveJob: Job? = null
    private var leftAt: Long? = null
    private var turnJob: Job? = null
    private var screen: Size? = null

    /** False while the screen is only fading, so a cancelled sleep changes nothing. */
    private var wentDark = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onSleep()
                Intent.ACTION_SCREEN_ON -> onWake()
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) = onTurn()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        power = getSystemService(PowerManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A tap on the notification counts as using the app, so the Wi-Fi name stays readable.
        val byUser = intent?.action == ACTION_CHANGE || intent?.getBooleanExtra(EXTRA_FROM_SCREEN, false) == true
        if (!goForeground(byUser)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.config.value.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) start() else wifi.refresh()
        if (intent?.action == ACTION_CHANGE) change("manual")
        return START_STICKY
    }

    private fun start() {
        started = true
        Rotator.setNetwork(Settings.lastPlace, hidden = false)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        displays().registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        screen = WallpaperSetter.screenSize(this)
        wifi.start()

        // Without any Wi-Fi no callback arrives, so assume "away" after a while.
        if (WifiWatcher.readSsid(this) == null) onWifi(Wifi.Disconnected)

        timer.reset(interval())
        if (power.isInteractive) timer.resume()
        scheduleTimer()

        scope.launch {
            Settings.config.map { it.onTimer to it.intervalMinutes }.distinctUntilChanged().drop(1).collect {
                timer.reset(interval())
                scheduleTimer()
            }
        }
        scope.launch {
            Settings.config.map { it.homeNetworks }.distinctUntilChanged().drop(1).collect { wifi.refresh() }
        }
        scope.launch {
            Rotator.status.map { it.changes }.distinctUntilChanged().drop(1).collect {
                timer.reset(interval())
                scheduleTimer()
            }
        }
        scope.launch {
            Rotator.status.collect { notificationManager().notify(NOTIFICATION_ID, notification()) }
        }
    }

    override fun onDestroy() {
        if (started) {
            unregisterReceiver(screenReceiver)
            displays().unregisterDisplayListener(displayListener)
            wifi.stop()
            // Nobody follows the network any more, so do not remember an outdated place.
            Rotator.setNetwork(null, hidden = false)
        }
        scope.cancel()
        super.onDestroy()
    }

    // --- Screen -----------------------------------------------------------

    private fun onSleep() {
        timer.pause()
        timerJob?.cancel()
        wentDark = false
        sleepJob?.cancel()
        sleepJob = scope.launch {
            awake(DARK_WAIT + WORK_LIMIT) {
                waitUntilDark()
                wentDark = true
                if (Settings.config.value.onSleep) change("sleep")
            }
        }
    }

    private suspend fun waitUntilDark() {
        val display = displays().getDisplay(Display.DEFAULT_DISPLAY)
        val giveUpAt = SystemClock.elapsedRealtime() + DARK_WAIT
        // The time limit covers devices that never report the display as off.
        while (display != null && !isDark(display.state) && SystemClock.elapsedRealtime() < giveUpAt) {
            delay(DARK_POLL)
        }
        // Leave time for the last frames of the fade.
        delay(DARK_SETTLE)
    }

    private fun isDark(state: Int) =
        state == Display.STATE_OFF || state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND

    private fun onWake() {
        // Touched again before the screen went off: this was not a real sleep.
        sleepJob?.cancel()
        timer.resume()
        scheduleTimer()
        val away = leftAt
        val moved = away != null && SystemClock.elapsedRealtime() - away >= LEAVE_DELAY && moveTo(Place.AWAY)
        if (!moved && Settings.config.value.onWake && wentDark) change("wake")
    }

    private fun displays() = getSystemService(DisplayManager::class.java)

    /** Every look except "fill" is drawn for one orientation, so draw it again after a turn. */
    private fun onTurn() {
        val now = WallpaperSetter.screenSize(this)
        if (now == screen) return
        screen = now
        turnJob?.cancel()
        turnJob = scope.launch {
            delay(TURN_SETTLE)
            val current = Settings.current.value ?: return@launch
            if (Settings.look(current.folder).of(current.image).fit == Fit.FILL) return@launch
            // A separate job, so another turn cannot cancel it halfway.
            scope.launch { awake(WORK_LIMIT) { Rotator.reapply(this@RotationService, "turn") } }
        }
    }

    // --- Timer ------------------------------------------------------------

    private fun interval() = Settings.config.value.intervalMinutes * 60_000L

    private fun scheduleTimer() {
        timerJob?.cancel()
        if (!Settings.config.value.onTimer || !power.isInteractive) return
        timerJob = scope.launch {
            delay(timer.left())
            // Restart first, so a failed change is retried later and not at once.
            timer.reset(interval())
            change("timer")
            scheduleTimer()
        }
    }

    // --- Wi-Fi ------------------------------------------------------------

    private fun onWifi(state: Wifi) {
        when (state) {
            // Keep the current folder while the network name is unknown.
            Wifi.Hidden -> {
                cancelLeaving()
                Rotator.setNetwork(Settings.lastPlace, hidden = true)
            }
            is Wifi.Connected -> {
                cancelLeaving()
                moveTo(if (state.name in Settings.config.value.homeNetworks) Place.HOME else Place.AWAY)
            }
            Wifi.Disconnected -> if (leaveJob == null) {
                // Short dropouts should not swap the wallpaper back and forth.
                leftAt = SystemClock.elapsedRealtime()
                leaveJob = scope.launch {
                    awake(LEAVE_DELAY + WORK_LIMIT) {
                        delay(LEAVE_DELAY)
                        moveTo(Place.AWAY)
                    }
                }
            }
        }
    }

    private fun cancelLeaving() {
        leaveJob?.cancel()
        leaveJob = null
        leftAt = null
    }

    /** Returns whether this started a change. */
    private fun moveTo(place: Place): Boolean {
        leftAt = null
        val status = Rotator.status.value
        Rotator.setNetwork(place, hidden = false)
        val known = status.place ?: Settings.lastPlace
        val moved = known != place || Settings.lastPlace != place
        if (moved) change("wifi")
        return moved
    }

    // --- Changing ---------------------------------------------------------

    private fun change(reason: String) {
        val place = Rotator.status.value.place ?: Settings.lastPlace ?: return
        scope.launch { awake(WORK_LIMIT) { Rotator.change(this@RotationService, place, reason) } }
    }

    /** Runs [work] while keeping the processor on, even if the screen is off. */
    private suspend fun awake(limit: Long, work: suspend () -> Unit) {
        val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WallpaperChanger:change")
        lock.acquire(limit)
        try {
            work()
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    // --- Notification -----------------------------------------------------

    private fun notificationManager() = getSystemService(NotificationManager::class.java)

    private fun goForeground(byUser: Boolean): Boolean {
        notificationManager().createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        if (Build.VERSION.SDK_INT < 29) {
            startForeground(NOTIFICATION_ID, notification())
            return true
        }
        val special = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        // The location type lets the service read the Wi-Fi name in the background.
        // It may only be used while the app is open or with "always" access.
        val mayUseLocation = granted(Manifest.permission.ACCESS_FINE_LOCATION) &&
            (byUser || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        val types = buildList {
            if (mayUseLocation) add(special or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            add(special)
        }
        for (type in types) {
            try {
                startForeground(NOTIFICATION_ID, notification(), type)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Foreground start refused for type $type", e)
            }
        }
        return false
    }

    private fun granted(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun notification(): Notification {
        val status = Rotator.status.value
        val title = when (status.place) {
            Place.HOME -> R.string.status_home
            Place.AWAY -> R.string.status_away
            null -> R.string.status_waiting
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val change = PendingIntent.getForegroundService(
            this, 1, Intent(this, RotationService::class.java).setAction(ACTION_CHANGE), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(title))
            .setContentText(status.problem?.let { getString(it.text()) } ?: Settings.current.value?.name)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.change_now), change).build())
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    companion object {
        private const val CHANNEL = "rotation"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_CHANGE = "change"
        private const val EXTRA_FROM_SCREEN = "fromScreen"
        private const val LEAVE_DELAY = 30_000L
        private const val WORK_LIMIT = 30_000L
        private const val TURN_SETTLE = 700L
        private const val DARK_WAIT = 15_000L
        private const val DARK_POLL = 100L
        private const val DARK_SETTLE = 300L

        /** Starts, refreshes or stops the service to match the settings. */
        fun sync(context: Context, fromScreen: Boolean) {
            val intent = Intent(context, RotationService::class.java).putExtra(EXTRA_FROM_SCREEN, fromScreen)
            if (Settings.config.value.enabled) {
                try {
                    context.startForegroundService(intent)
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Service start refused", e)
                }
            } else {
                context.stopService(intent)
            }
        }
    }
}

/** The message that belongs to a problem. */
fun Problem.text(): Int = when (this) {
    Problem.NO_FOLDER -> R.string.problem_no_folder
    Problem.FOLDER_LOST -> R.string.problem_folder_lost
    Problem.FOLDER_EMPTY -> R.string.problem_folder_empty
    Problem.NO_TARGET -> R.string.problem_no_target
    Problem.ALL_EXCLUDED -> R.string.problem_all_excluded
    Problem.IMAGE_FAILED -> R.string.problem_image_failed
}

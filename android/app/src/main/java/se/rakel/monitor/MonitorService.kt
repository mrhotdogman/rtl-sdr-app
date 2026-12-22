package se.rakel.monitor

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Delad status mellan tjänsten (skriver) och appens gränssnitt (läser). */
object MonitorBus {
    val state = MutableStateFlow(RakelState())
}

/**
 * Förgrundstjänst som äger mätmotorn. Körs med skärmen släckt och appen stängd,
 * visar en pågående notis (med pluppar, dBm och Now Bar-stöd) och ger en egen
 * varningsnotis med ljud/vibration när nivån stiger.
 */
class MonitorService : Service() {

    companion object {
        const val ACTION_START = "se.rakel.monitor.START"
        const val ACTION_STOP = "se.rakel.monitor.STOP"
        const val EXTRA_TEST = "test"

        /** Startar (eller startar om med nya inställningar). */
        fun start(ctx: Context, test: Boolean) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, MonitorService::class.java).setAction(ACTION_START).putExtra(EXTRA_TEST, test),
            )
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, MonitorService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var nm: NotificationManager
    private var lang = "en"
    private var alertsOn = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val test = intent?.getBooleanExtra(EXTRA_TEST, false) ?: false
        startMonitoring(test)
        return START_NOT_STICKY
    }

    private fun startMonitoring(test: Boolean) {
        val settings = AppSettings.load(getSharedPreferences("rakel", MODE_PRIVATE))
        lang = I18n.resolve(settings.language)
        alertsOn = settings.alerts
        Notifier.createChannels(this, lang)

        val first = RakelState(running = true, testMode = test, message = "msg.connecting")
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, Notifier.ID_LIVE, Notifier.buildLive(this, first, lang), type)
        } catch (e: Exception) {
            MonitorBus.state.value = RakelState(message = "msg.stopped")
            stopSelf()
            return
        }

        // Starta om rent om en körning redan pågår (t.ex. nytt band eller byte till/från testläge).
        job?.cancel()
        NativeEngine.nativeStop()

        acquireWakeLock()
        MonitorBus.state.value = first

        val band = settings.activeBand()
        NativeEngine.nativeConfigure(
            settings.host, settings.port, settings.calOffsetDb.toDouble(),
            DoubleArray(4) { settings.levels[it].toDouble() },
            settings.minSnrDb.toDouble(), band.startMHz, band.stopMHz,
            settings.autoGain, settings.gainDb.toDouble(), band.channelKHz,
        )
        NativeEngine.nativeStart(test)

        job = scope.launch { pollLoop() }
    }

    private suspend fun pollLoop() {
        var lastLevel = 0
        var lastNotifyMs = 0L
        var lastAlertMs = 0L
        var lastWakeMs = SystemClock.elapsedRealtime()
        var shownLevel = -1
        while (scope.isActive) {
            val st = RakelState.fromNative(NativeEngine.nativePoll(), NativeEngine.nativeMessage())
            MonitorBus.state.value = st
            val now = SystemClock.elapsedRealtime()

            // Varning: direkt när nivån stiger, och upprepad var 3:e sekund på nivå 4.
            if (st.level >= 1 && (st.level > lastLevel || (st.level == 4 && now - lastAlertMs > 3000))) {
                lastAlertMs = now
                alert(st)
            }
            if (st.level == 0 && lastLevel > 0) nm.cancel(Notifier.ID_ALERT)
            lastLevel = st.level

            // Pågående notis: omedelbart vid nivåbyte, annars högst 1 gång/s.
            if (st.level != shownLevel || now - lastNotifyMs >= 1000) {
                nm.notify(Notifier.ID_LIVE, Notifier.buildLive(this, st, lang))
                shownLevel = st.level
                lastNotifyMs = now
            }

            if (now - lastWakeMs > 10 * 60 * 1000L) {
                acquireWakeLock()
                lastWakeMs = now
            }
            delay(200)
        }
    }

    private fun alert(st: RakelState) {
        if (!alertsOn) return
        if (nm.areNotificationsEnabled()) {
            nm.cancel(Notifier.ID_ALERT) // så att ljudet spelas om vid upprepning
            nm.notify(Notifier.ID_ALERT, Notifier.buildAlert(this, st.level, st, lang))
        } else {
            buzzFallback(st.level) // notiser blockerade: åtminstone vibration
        }
    }

    @Suppress("DEPRECATION")
    private fun buzzFallback(level: Int) {
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        val ms = 120L * level
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun acquireWakeLock() {
        val wl = wakeLock ?: (getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rakelmonitor:measure")
            .also { it.setReferenceCounted(false); wakeLock = it })
        wl.acquire(30 * 60 * 1000L)
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        NativeEngine.nativeStop()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        nm.cancel(Notifier.ID_ALERT)
        MonitorBus.state.value = RakelState(message = "msg.stopped")
        super.onDestroy()
    }
}

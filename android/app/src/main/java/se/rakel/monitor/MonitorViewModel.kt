package se.rakel.monitor

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitorViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("rakel", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(Settings.load(prefs))
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _state = MutableStateFlow(RakelState())
    val state: StateFlow<RakelState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var lastLevel = 0
    private var lastBuzzMs = 0L

    @Suppress("DEPRECATION")
    private val vibrator = app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val tone: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_ALARM, 80)
    } catch (_: Exception) {
        null
    }

    fun updateSettings(s: Settings) {
        _settings.value = s
        s.save(prefs)
    }

    fun start(testMode: Boolean) {
        val s = _settings.value
        NativeEngine.nativeConfigure(
            s.host, s.port, s.calOffsetDb.toDouble(),
            DoubleArray(4) { s.levels[it].toDouble() },
            s.minSnrDb.toDouble(), s.bandStartMHz, s.bandStopMHz,
            s.autoGain, s.gainDb.toDouble(),
        )
        lastLevel = 0
        NativeEngine.nativeStart(testMode)
        pollJob?.cancel()
        pollJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val st = RakelState.fromNative(NativeEngine.nativePoll(), NativeEngine.nativeMessage())
                _state.value = st
                handleAlerts(st.level)
                delay(100)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        NativeEngine.nativeStop()
        lastLevel = 0
        _state.value = RakelState(message = "Stoppad")
    }

    /** Varje steg uppåt ger en egen, allt mer påträngande varning. Nivå 4 upprepas. */
    private fun handleAlerts(level: Int) {
        val now = SystemClock.elapsedRealtime()
        val rose = level > lastLevel
        val repeat4 = level == 4 && now - lastBuzzMs > 2500
        if (level >= 1 && (rose || repeat4)) {
            lastBuzzMs = now
            val s = _settings.value
            if (s.vibration) buzz(level)
            if (s.sound) beep(level)
        }
        lastLevel = level
    }

    private fun buzz(level: Int) {
        val pattern = when (level) {
            1 -> longArrayOf(0, 120)
            2 -> longArrayOf(0, 150, 100, 150)
            3 -> longArrayOf(0, 200, 80, 200, 80, 200)
            else -> longArrayOf(0, 400, 100, 400, 100, 400)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    private fun beep(level: Int) {
        val (type, ms) = when (level) {
            1 -> ToneGenerator.TONE_PROP_ACK to 150
            2 -> ToneGenerator.TONE_PROP_BEEP to 220
            3 -> ToneGenerator.TONE_PROP_BEEP2 to 350
            else -> ToneGenerator.TONE_PROP_BEEP2 to 700
        }
        tone?.startTone(type, ms)
    }

    override fun onCleared() {
        pollJob?.cancel()
        NativeEngine.nativeStop()
        tone?.release()
        super.onCleared()
    }
}

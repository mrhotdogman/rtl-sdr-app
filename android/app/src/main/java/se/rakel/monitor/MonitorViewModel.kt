package se.rakel.monitor

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Själva mätningen ligger i [MonitorService] så att den överlever att appen stängs.
 * ViewModel:n håller bara inställningarna och startar/stoppar tjänsten.
 */
class MonitorViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("rakel", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(AppSettings.load(prefs))
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val state: StateFlow<RakelState> = MonitorBus.state

    fun updateSettings(s: AppSettings) {
        _settings.value = s
        s.save(prefs)
    }

    /** Startar tjänsten, eller startar om den med aktuella inställningar. */
    fun start(testMode: Boolean) {
        // Spara först så att tjänsten läser samma värden.
        _settings.value.save(prefs)
        MonitorService.start(getApplication<Application>(), testMode)
    }

    fun stop() {
        MonitorService.stop(getApplication<Application>())
    }
}

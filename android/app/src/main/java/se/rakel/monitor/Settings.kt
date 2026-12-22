package se.rakel.monitor

import android.content.SharedPreferences

data class AppSettings(
    val language: String = "auto",
    val regionId: String = "SE",
    val bandId: String = "up",
    val customStartMHz: Float = 380f,
    val customStopMHz: Float = 385f,
    val customChannelKHz: Float = 25f,
    val host: String = "127.0.0.1",
    val port: Int = 1234,
    val calOffsetDb: Float = -30f,
    val levels: List<Float> = listOf(-105f, -95f, -85f, -75f),
    val minSnrDb: Float = 6f,
    val alerts: Boolean = true,      // notisljud + vibration vid nivåökning
    val autoGain: Boolean = true,
    val gainDb: Float = 40.2f,
) {
    /** Bandet som ska övervakas (land+band, eller eget område). */
    fun activeBand(): Band {
        if (regionId == Regions.CUSTOM_ID) {
            val a = customStartMHz.toDouble().coerceIn(24.0, 1766.0)
            val b = customStopMHz.toDouble().coerceIn(a + 0.025, 1766.0)
            return Band("custom", "band_custom_label", a, b, customChannelKHz.toDouble().coerceIn(6.25, 200.0))
        }
        val r = Regions.find(regionId) ?: Regions.all.first()
        return r.bands.firstOrNull { it.id == bandId } ?: r.bands.first()
    }

    fun save(p: SharedPreferences) {
        p.edit()
            .putString("lang", language)
            .putString("region", regionId).putString("band", bandId)
            .putFloat("cstart", customStartMHz).putFloat("cstop", customStopMHz)
            .putFloat("cchan", customChannelKHz)
            .putString("host", host).putInt("port", port)
            .putFloat("cal", calOffsetDb)
            .putFloat("l1", levels[0]).putFloat("l2", levels[1])
            .putFloat("l3", levels[2]).putFloat("l4", levels[3])
            .putFloat("snr", minSnrDb)
            .putBoolean("alerts", alerts)
            .putBoolean("agc", autoGain)
            .putFloat("gain", gainDb)
            .apply()
    }

    companion object {
        fun load(p: SharedPreferences): AppSettings {
            val d = AppSettings()
            return AppSettings(
                language = p.getString("lang", d.language) ?: d.language,
                regionId = p.getString("region", d.regionId) ?: d.regionId,
                bandId = p.getString("band", d.bandId) ?: d.bandId,
                customStartMHz = p.getFloat("cstart", d.customStartMHz),
                customStopMHz = p.getFloat("cstop", d.customStopMHz),
                customChannelKHz = p.getFloat("cchan", d.customChannelKHz),
                host = p.getString("host", d.host) ?: d.host,
                port = p.getInt("port", d.port),
                calOffsetDb = p.getFloat("cal", d.calOffsetDb),
                levels = listOf(
                    p.getFloat("l1", d.levels[0]), p.getFloat("l2", d.levels[1]),
                    p.getFloat("l3", d.levels[2]), p.getFloat("l4", d.levels[3]),
                ),
                minSnrDb = p.getFloat("snr", d.minSnrDb),
                alerts = p.getBoolean("alerts", d.alerts),
                autoGain = p.getBoolean("agc", d.autoGain),
                gainDb = p.getFloat("gain", d.gainDb),
            )
        }
    }
}

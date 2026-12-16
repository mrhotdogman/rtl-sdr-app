package se.rakel.monitor

import android.content.SharedPreferences

data class Settings(
    val host: String = "127.0.0.1",
    val port: Int = 1234,
    val calOffsetDb: Float = -30f,
    val levels: List<Float> = listOf(-105f, -95f, -85f, -75f),
    val minSnrDb: Float = 6f,
    val vibration: Boolean = true,
    val sound: Boolean = true,
    val downlink: Boolean = false,   // false = 380-385 MHz (terminaler), true = 390-395 MHz (basstationer)
    val autoGain: Boolean = true,
    val gainDb: Float = 40.2f,
) {
    val bandStartMHz get() = if (downlink) 390.0 else 380.0
    val bandStopMHz get() = if (downlink) 395.0 else 385.0

    fun save(p: SharedPreferences) {
        p.edit()
            .putString("host", host).putInt("port", port)
            .putFloat("cal", calOffsetDb)
            .putFloat("l1", levels[0]).putFloat("l2", levels[1])
            .putFloat("l3", levels[2]).putFloat("l4", levels[3])
            .putFloat("snr", minSnrDb)
            .putBoolean("vib", vibration).putBoolean("snd", sound)
            .putBoolean("dl", downlink).putBoolean("agc", autoGain)
            .putFloat("gain", gainDb)
            .apply()
    }

    companion object {
        fun load(p: SharedPreferences): Settings {
            val d = Settings()
            return Settings(
                host = p.getString("host", d.host) ?: d.host,
                port = p.getInt("port", d.port),
                calOffsetDb = p.getFloat("cal", d.calOffsetDb),
                levels = listOf(
                    p.getFloat("l1", d.levels[0]), p.getFloat("l2", d.levels[1]),
                    p.getFloat("l3", d.levels[2]), p.getFloat("l4", d.levels[3]),
                ),
                minSnrDb = p.getFloat("snr", d.minSnrDb),
                vibration = p.getBoolean("vib", d.vibration),
                sound = p.getBoolean("snd", d.sound),
                downlink = p.getBoolean("dl", d.downlink),
                autoGain = p.getBoolean("agc", d.autoGain),
                gainDb = p.getFloat("gain", d.gainDb),
            )
        }
    }
}

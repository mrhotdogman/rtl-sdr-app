package se.rakel.monitor

/** Tunn brygga mot C++-kärnan (librakelcore.so). Se jni_bridge.cpp. */
object NativeEngine {
    init {
        System.loadLibrary("rakelcore")
    }

    external fun nativeConfigure(
        host: String, port: Int, calOffsetDb: Double, levels: DoubleArray,
        minSnrDb: Double, bandStartMHz: Double, bandStopMHz: Double,
        autoGain: Boolean, gainDb: Double, channelKHz: Double,
    )

    external fun nativeStart(testMode: Boolean): Boolean
    external fun nativeStop()
    external fun nativePoll(): FloatArray
    external fun nativeMessage(): String
}

/** Ögonblicksbild av motorns status. */
class RakelState(
    val level: Int = 0,               // 0..4 tända pluppar
    val bestDbm: Float = -200f,
    val bestFreqMHz: Double = 0.0,
    val noiseDbm: Float = -200f,
    val snrDb: Float = 0f,
    val trend: Int = 0,               // +1 närmar sig, -1 avlägsnar sig
    val gainDb: Float = 0f,
    val sweeps: Long = 0,
    val connected: Boolean = false,
    val testMode: Boolean = false,
    val simDistanceM: Float = -1f,
    val running: Boolean = false,
    val spectrum: FloatArray = FloatArray(0),
    val message: String = "",
) {
    companion object {
        fun fromNative(a: FloatArray, message: String): RakelState {
            if (a.size < 16) return RakelState(message = message)
            val n = a[12].toInt().coerceIn(0, a.size - 16)
            return RakelState(
                level = a[0].toInt().coerceIn(0, 4),
                bestDbm = a[1],
                bestFreqMHz = a[2].toDouble(),
                noiseDbm = a[3],
                snrDb = a[4],
                trend = a[5].toInt(),
                gainDb = a[6],
                sweeps = a[7].toLong(),
                connected = a[8] > 0.5f,
                testMode = a[9] > 0.5f,
                simDistanceM = a[10],
                running = a[11] > 0.5f,
                spectrum = a.copyOfRange(16, 16 + n),
                message = message,
            )
        }
    }
}

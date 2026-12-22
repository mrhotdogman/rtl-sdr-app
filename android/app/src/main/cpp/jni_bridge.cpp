// JNI-brygga mellan Kotlin (se.rakel.monitor.NativeEngine) och C++-motorn.
#include <jni.h>

#include <vector>

#include "engine.h"

namespace {
rakel::Engine g_engine;
}

extern "C" {

JNIEXPORT void JNICALL
Java_se_rakel_monitor_NativeEngine_nativeConfigure(
    JNIEnv* env, jobject, jstring host, jint port, jdouble calOffsetDb,
    jdoubleArray levels, jdouble minSnrDb, jdouble bandStartMHz, jdouble bandStopMHz,
    jboolean autoGain, jdouble gainDb, jdouble channelKHz) {
    rakel::Config c;
    const char* h = env->GetStringUTFChars(host, nullptr);
    c.host = h;
    env->ReleaseStringUTFChars(host, h);
    c.port = port;
    c.calOffsetDb = calOffsetDb;
    jdouble lv[4];
    env->GetDoubleArrayRegion(levels, 0, 4, lv);
    for (int i = 0; i < 4; ++i) c.levelDbm[i] = lv[i];
    c.minSnrDb = minSnrDb;
    c.bandStartHz = bandStartMHz * 1e6;
    c.bandStopHz = bandStopMHz * 1e6;
    c.channelHz = channelKHz * 1e3;
    c.autoGain = autoGain == JNI_TRUE;
    c.gainDb = gainDb;
    g_engine.configure(c);
}

JNIEXPORT jboolean JNICALL
Java_se_rakel_monitor_NativeEngine_nativeStart(JNIEnv*, jobject, jboolean testMode) {
    return g_engine.start(testMode == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_se_rakel_monitor_NativeEngine_nativeStop(JNIEnv*, jobject) {
    g_engine.stop();
}

// Layout: [0]=nivå [1]=bästa dBm [2]=frekvens MHz [3]=brus dBm [4]=SNR dB [5]=trend
// [6]=förstärkning dB [7]=antal svep [8]=ansluten [9]=testläge [10]=simulerat avstånd m
// [11]=körs [12]=antal kanaler  [16..] = spektrum (dBm per 25 kHz-kanal)
JNIEXPORT jfloatArray JNICALL
Java_se_rakel_monitor_NativeEngine_nativePoll(JNIEnv* env, jobject) {
    rakel::Status s = g_engine.status();
    std::vector<float> out(16 + s.spectrumDbm.size(), 0.f);
    out[0] = (float)s.level;
    out[1] = s.bestDbm;
    out[2] = (float)(s.bestFreqHz / 1e6);
    out[3] = s.noiseDbm;
    out[4] = s.snrDb;
    out[5] = (float)s.trend;
    out[6] = s.gainDb;
    out[7] = (float)s.sweeps;
    out[8] = s.connected ? 1.f : 0.f;
    out[9] = s.testMode ? 1.f : 0.f;
    out[10] = s.simDistanceM;
    out[11] = s.running ? 1.f : 0.f;
    out[12] = (float)s.spectrumDbm.size();
    for (size_t i = 0; i < s.spectrumDbm.size(); ++i) out[16 + i] = s.spectrumDbm[i];
    jfloatArray arr = env->NewFloatArray((jsize)out.size());
    env->SetFloatArrayRegion(arr, 0, (jsize)out.size(), out.data());
    return arr;
}

JNIEXPORT jstring JNICALL
Java_se_rakel_monitor_NativeEngine_nativeMessage(JNIEnv* env, jobject) {
    rakel::Status s = g_engine.status();
    return env->NewStringUTF(s.message.c_str());
}

}  // extern "C"

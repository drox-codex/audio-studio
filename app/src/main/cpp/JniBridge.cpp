#include "AudioEngine.h"

#include <jni.h>
#include <array>
#include <vector>

using audiostudio::AudioEngine;
using audiostudio::BiquadEq;

namespace {
inline AudioEngine *fromHandle(jlong handle) {
    return reinterpret_cast<AudioEngine *>(handle);
}
} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_audio_NativeAudioEngine_nativeCreate(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new AudioEngine());
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeDestroy(JNIEnv *, jobject, jlong handle) {
    delete fromHandle(handle);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeBeginTrackLoad(
    JNIEnv *, jobject, jlong handle, jint sampleRate, jint channels) {
    if (auto *e = fromHandle(handle)) {
        e->beginTrackLoad(sampleRate, channels);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeAppendPcmChunk(
    JNIEnv *env, jobject, jlong handle, jshortArray pcm, jint numFrames) {
    auto *e = fromHandle(handle);
    if (!e || !pcm || numFrames <= 0) return;

    jshort *ptr = env->GetShortArrayElements(pcm, nullptr);
    if (ptr) {
        e->appendPcmChunk(reinterpret_cast<const int16_t *>(ptr), numFrames);
        env->ReleaseShortArrayElements(pcm, ptr, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeFinishTrackLoad(JNIEnv *, jobject, jlong handle) {
    if (auto *e = fromHandle(handle)) {
        e->finishTrackLoad();
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeClearTrack(JNIEnv *, jobject, jlong handle) {
    if (auto *e = fromHandle(handle)) {
        e->clearTrack();
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeTrimRange(
    JNIEnv *, jobject, jlong handle, jlong startFrame, jlong endFrame) {
    auto *e = fromHandle(handle);
    return (e && e->trimRange(startFrame, endFrame)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeCutRange(
    JNIEnv *, jobject, jlong handle, jlong startFrame, jlong endFrame) {
    auto *e = fromHandle(handle);
    return (e && e->cutRange(startFrame, endFrame)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeUndoEdit(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return (e && e->undoEdit()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeCanUndo(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return (e && e->canUndo()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_audio_NativeAudioEngine_nativeComputeWaveformPeaks(
    JNIEnv *env, jobject, jlong handle, jint numBuckets) {
    auto *e = fromHandle(handle);
    if (!e || numBuckets <= 0) return env->NewFloatArray(0);
    std::vector<float> peaks = e->computeWaveformPeaks(numBuckets);
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(peaks.size()));
    if (out && !peaks.empty()) {
        env->SetFloatArrayRegion(out, 0, static_cast<jsize>(peaks.size()), peaks.data());
    }
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativePlay(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return (e && e->play()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativePause(JNIEnv *, jobject, jlong handle) {
    if (auto *e = fromHandle(handle)) e->pause();
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSeekToFrame(
    JNIEnv *, jobject, jlong handle, jlong frame) {
    if (auto *e = fromHandle(handle)) e->seekToFrame(frame);
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeIsPlaying(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return (e && e->isPlaying()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_nativeHasReachedEnd(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return (e && e->hasReachedEnd()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_NativeAudioEngine_nativeGetCurrentFrame(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return e ? static_cast<jlong>(e->getCurrentFrame()) : 0;
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_NativeAudioEngine_nativeGetTotalFrames(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return e ? static_cast<jlong>(e->getTotalFrames()) : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_nativeGetSampleRate(JNIEnv *, jobject, jlong handle) {
    auto *e = fromHandle(handle);
    return e ? static_cast<jint>(e->getSampleRate()) : 44100;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetSpeed(
    JNIEnv *, jobject, jlong handle, jfloat speed) {
    if (auto *e = fromHandle(handle)) e->setSpeed(speed);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetPitchSemitones(
    JNIEnv *, jobject, jlong handle, jfloat semitones) {
    if (auto *e = fromHandle(handle)) e->setPitchSemitones(semitones);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetVarispeed(
    JNIEnv *, jobject, jlong handle, jboolean enabled) {
    if (auto *e = fromHandle(handle)) e->setVarispeed(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetVolume(
    JNIEnv *, jobject, jlong handle, jfloat volume) {
    if (auto *e = fromHandle(handle)) e->setVolume(volume);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetReversed(
    JNIEnv *, jobject, jlong handle, jboolean reversed) {
    if (auto *e = fromHandle(handle)) e->setReversed(reversed == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetAbLoop(
    JNIEnv *, jobject, jlong handle, jboolean enabled, jlong startFrame, jlong endFrame) {
    if (auto *e = fromHandle(handle)) {
        e->setAbLoop(enabled == JNI_TRUE, startFrame, endFrame);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetRepeatOne(
    JNIEnv *, jobject, jlong handle, jboolean repeatOne) {
    if (auto *e = fromHandle(handle)) e->setRepeatOne(repeatOne == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetFadeDurations(
    JNIEnv *, jobject, jlong handle, jfloat fadeInSec, jfloat fadeOutSec) {
    if (auto *e = fromHandle(handle)) e->setFadeDurations(fadeInSec, fadeOutSec);
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeSetEqBandGains(
    JNIEnv *env, jobject, jlong handle, jfloatArray gainsDb) {
    auto *e = fromHandle(handle);
    if (!e || !gainsDb) return;
    jsize len = env->GetArrayLength(gainsDb);
    if (len < BiquadEq::kNumBands) return;

    jfloat buf[BiquadEq::kNumBands];
    env->GetFloatArrayRegion(gainsDb, 0, BiquadEq::kNumBands, buf);
    std::array<float, BiquadEq::kNumBands> arr = {buf[0], buf[1], buf[2], buf[3], buf[4]};
    e->setEqBandGains(arr);
}

JNIEXPORT jlong JNICALL
Java_com_example_audio_NativeAudioEngine_nativeBeginOfflineExport(
    JNIEnv *, jobject, jlong handle, jlong startFrame, jlong endFrame) {
    auto *e = fromHandle(handle);
    return e ? static_cast<jlong>(e->beginOfflineExport(startFrame, endFrame)) : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_nativeReadOfflineExportChunk(
    JNIEnv *env, jobject, jlong handle, jshortArray outStereo, jint maxFrames) {
    auto *e = fromHandle(handle);
    if (!e || !outStereo || maxFrames <= 0) return 0;

    jshort *ptr = env->GetShortArrayElements(outStereo, nullptr);
    if (!ptr) return 0;
    int read = e->readOfflineExportChunk(reinterpret_cast<int16_t *>(ptr), maxFrames);
    env->ReleaseShortArrayElements(outStereo, ptr, 0);
    return read;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_nativeEndOfflineExport(JNIEnv *, jobject, jlong handle) {
    if (auto *e = fromHandle(handle)) e->endOfflineExport();
}

} // extern "C"

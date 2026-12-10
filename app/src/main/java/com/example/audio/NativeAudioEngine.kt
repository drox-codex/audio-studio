package com.example.audio

class NativeAudioEngine : AudioEnginePort {
    private var handle: Long = 0L

    init {
        if (nativeAvailable) {
            handle = nativeCreate()
        }
    }

    override fun beginTrackLoad(sampleRate: Int, channels: Int) {
        if (handle != 0L) nativeBeginTrackLoad(handle, sampleRate, channels)
    }

    override fun appendPcmChunk(pcm: ShortArray, numFrames: Int) {
        if (handle != 0L) nativeAppendPcmChunk(handle, pcm, numFrames)
    }

    override fun finishTrackLoad() {
        if (handle != 0L) nativeFinishTrackLoad(handle)
    }

    override fun clearTrack() {
        if (handle != 0L) nativeClearTrack(handle)
    }

    override fun trimRange(startFrame: Long, endFrame: Long): Boolean =
        handle != 0L && nativeTrimRange(handle, startFrame, endFrame)

    override fun cutRange(startFrame: Long, endFrame: Long): Boolean =
        handle != 0L && nativeCutRange(handle, startFrame, endFrame)

    override fun undoEdit(): Boolean =
        handle != 0L && nativeUndoEdit(handle)

    override fun canUndo(): Boolean =
        handle != 0L && nativeCanUndo(handle)

    override fun computeWaveformPeaks(numBuckets: Int): FloatArray =
        if (handle != 0L) nativeComputeWaveformPeaks(handle, numBuckets) else FloatArray(0)

    override fun play(): Boolean =
        handle != 0L && nativePlay(handle)

    override fun pause() {
        if (handle != 0L) nativePause(handle)
    }

    override fun seekToFrame(frame: Long) {
        if (handle != 0L) nativeSeekToFrame(handle, frame)
    }

    override fun isPlaying(): Boolean =
        handle != 0L && nativeIsPlaying(handle)

    override fun hasReachedEnd(): Boolean =
        handle != 0L && nativeHasReachedEnd(handle)

    override fun getCurrentFrame(): Long =
        if (handle != 0L) nativeGetCurrentFrame(handle) else 0L

    override fun getTotalFrames(): Long =
        if (handle != 0L) nativeGetTotalFrames(handle) else 0L

    override fun getSampleRate(): Int =
        if (handle != 0L) nativeGetSampleRate(handle) else 44100

    override fun setSpeed(speed: Float) {
        if (handle != 0L) nativeSetSpeed(handle, speed)
    }

    override fun setPitchSemitones(semitones: Float) {
        if (handle != 0L) nativeSetPitchSemitones(handle, semitones)
    }

    override fun setVarispeed(enabled: Boolean) {
        if (handle != 0L) nativeSetVarispeed(handle, enabled)
    }

    override fun setVolume(volume: Float) {
        if (handle != 0L) nativeSetVolume(handle, volume)
    }

    override fun setReversed(reversed: Boolean) {
        if (handle != 0L) nativeSetReversed(handle, reversed)
    }

    override fun setAbLoop(enabled: Boolean, startFrame: Long, endFrame: Long) {
        if (handle != 0L) nativeSetAbLoop(handle, enabled, startFrame, endFrame)
    }

    override fun setRepeatOne(repeatOne: Boolean) {
        if (handle != 0L) nativeSetRepeatOne(handle, repeatOne)
    }

    override fun setFadeDurations(fadeInSec: Float, fadeOutSec: Float) {
        if (handle != 0L) nativeSetFadeDurations(handle, fadeInSec, fadeOutSec)
    }

    override fun setEqBandGains(gainsDb: FloatArray) {
        if (handle != 0L) nativeSetEqBandGains(handle, gainsDb)
    }

    override fun beginOfflineExport(startFrame: Long, endFrame: Long): Long =
        if (handle != 0L) nativeBeginOfflineExport(handle, startFrame, endFrame) else 0L

    override fun readOfflineExportChunk(outStereo: ShortArray, maxFrames: Int): Int =
        if (handle != 0L) nativeReadOfflineExportChunk(handle, outStereo, maxFrames) else 0

    override fun endOfflineExport() {
        if (handle != 0L) nativeEndOfflineExport(handle)
    }

    override fun release() {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeBeginTrackLoad(handle: Long, sampleRate: Int, channels: Int)
    private external fun nativeAppendPcmChunk(handle: Long, pcm: ShortArray, numFrames: Int)
    private external fun nativeFinishTrackLoad(handle: Long)
    private external fun nativeClearTrack(handle: Long)
    private external fun nativeTrimRange(handle: Long, startFrame: Long, endFrame: Long): Boolean
    private external fun nativeCutRange(handle: Long, startFrame: Long, endFrame: Long): Boolean
    private external fun nativeUndoEdit(handle: Long): Boolean
    private external fun nativeCanUndo(handle: Long): Boolean
    private external fun nativeComputeWaveformPeaks(handle: Long, numBuckets: Int): FloatArray
    private external fun nativePlay(handle: Long): Boolean
    private external fun nativePause(handle: Long)
    private external fun nativeSeekToFrame(handle: Long, frame: Long)
    private external fun nativeIsPlaying(handle: Long): Boolean
    private external fun nativeHasReachedEnd(handle: Long): Boolean
    private external fun nativeGetCurrentFrame(handle: Long): Long
    private external fun nativeGetTotalFrames(handle: Long): Long
    private external fun nativeGetSampleRate(handle: Long): Int
    private external fun nativeSetSpeed(handle: Long, speed: Float)
    private external fun nativeSetPitchSemitones(handle: Long, semitones: Float)
    private external fun nativeSetVarispeed(handle: Long, enabled: Boolean)
    private external fun nativeSetVolume(handle: Long, volume: Float)
    private external fun nativeSetReversed(handle: Long, reversed: Boolean)
    private external fun nativeSetAbLoop(handle: Long, enabled: Boolean, startFrame: Long, endFrame: Long)
    private external fun nativeSetRepeatOne(handle: Long, repeatOne: Boolean)
    private external fun nativeSetFadeDurations(handle: Long, fadeInSec: Float, fadeOutSec: Float)
    private external fun nativeSetEqBandGains(handle: Long, gainsDb: FloatArray)
    private external fun nativeBeginOfflineExport(handle: Long, startFrame: Long, endFrame: Long): Long
    private external fun nativeReadOfflineExportChunk(handle: Long, outStereo: ShortArray, maxFrames: Int): Int
    private external fun nativeEndOfflineExport(handle: Long)

    companion object {
        val nativeAvailable: Boolean = try {
            System.loadLibrary("audiostudio_engine")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }
}

package com.example.audio

interface AudioEnginePort {
    fun beginTrackLoad(sampleRate: Int, channels: Int)
    fun appendPcmChunk(pcm: ShortArray, numFrames: Int)
    fun finishTrackLoad()
    fun clearTrack()

    fun trimRange(startFrame: Long, endFrame: Long): Boolean
    fun cutRange(startFrame: Long, endFrame: Long): Boolean
    fun undoEdit(): Boolean
    fun canUndo(): Boolean

    fun computeWaveformPeaks(numBuckets: Int): FloatArray

    fun play(): Boolean
    fun pause()
    fun seekToFrame(frame: Long)
    fun isPlaying(): Boolean
    fun hasReachedEnd(): Boolean

    fun getCurrentFrame(): Long
    fun getTotalFrames(): Long
    fun getSampleRate(): Int

    fun setSpeed(speed: Float)
    fun setPitchSemitones(semitones: Float)
    fun setVarispeed(enabled: Boolean)
    fun setVolume(volume: Float)
    fun setReversed(reversed: Boolean)
    fun setAbLoop(enabled: Boolean, startFrame: Long, endFrame: Long)
    fun setRepeatOne(repeatOne: Boolean)
    fun setFadeDurations(fadeInSec: Float, fadeOutSec: Float)
    fun setEqBandGains(gainsDb: FloatArray)

    fun beginOfflineExport(startFrame: Long, endFrame: Long): Long
    fun readOfflineExportChunk(outStereo: ShortArray, maxFrames: Int): Int
    fun endOfflineExport()

    fun release()
}

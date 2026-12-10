package com.example.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

data class DecodedAudioInfo(
    val sampleRate: Int,
    val channels: Int,
    val totalFrames: Long,
    val durationMs: Long
)

class MediaCodecAudioDecoder(private val context: Context) {

    suspend fun decodeToEngine(
        uri: Uri,
        engine: AudioEnginePort
    ): DecodedAudioInfo = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = format
                    break
                }
            }

            require(audioTrackIndex >= 0 && trackFormat != null) {
                "No audio track found in selected file"
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Missing audio MIME type")
            val initialSampleRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val initialChannels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            var sampleRate = initialSampleRate
            var channelCount = initialChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var engineBegun = false
            var totalFramesDecoded = 0L

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inputBuffer = codec.getInputBuffer(inIdx)
                        if (inputBuffer != null) {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            pcmEncoding = outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        if (!engineBegun) {
                            engine.beginTrackLoad(sampleRate, channelCount.coerceAtMost(2))
                            engineBegun = true
                        }
                    }

                    outIdx >= 0 -> {
                        if (!engineBegun) {
                            engine.beginTrackLoad(sampleRate, channelCount.coerceAtMost(2))
                            engineBegun = true
                        }
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val chunk = convertToStereoOrMonoInt16(
                                outBuf,
                                bufferInfo.size,
                                channelCount,
                                pcmEncoding
                            )
                            val outCh = channelCount.coerceAtMost(2).coerceAtLeast(1)
                            val frames = chunk.size / outCh
                            if (frames > 0) {
                                engine.appendPcmChunk(chunk, frames)
                                totalFramesDecoded += frames
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (engineBegun) {
                engine.finishTrackLoad()
            } else {
                engine.beginTrackLoad(initialSampleRate, initialChannels.coerceAtMost(2))
                engine.finishTrackLoad()
            }

            val actualFrames = engine.getTotalFrames()
            val actualRate = engine.getSampleRate().coerceAtLeast(8000)
            val durationMs = (actualFrames * 1000L) / actualRate

            DecodedAudioInfo(
                sampleRate = actualRate,
                channels = channelCount.coerceAtMost(2),
                totalFrames = actualFrames,
                durationMs = durationMs
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun convertToStereoOrMonoInt16(
        buffer: java.nio.ByteBuffer,
        sizeBytes: Int,
        channels: Int,
        pcmEncoding: Int
    ): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val outCh = ch.coerceAtMost(2)

        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatBuf = buffer.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val totalFloats = sizeBytes / 4
            val frames = totalFloats / ch
            val out = ShortArray(frames * outCh)
            for (f in 0 until frames) {
                if (outCh == 1) {
                    val v = (floatBuf.get(f * ch).coerceIn(-1f, 1f) * 32767f).roundToInt()
                    out[f] = v.coerceIn(-32768, 32767).toShort()
                } else {
                    val l = (floatBuf.get(f * ch).coerceIn(-1f, 1f) * 32767f).roundToInt()
                    val r = (floatBuf.get(f * ch + 1).coerceIn(-1f, 1f) * 32767f).roundToInt()
                    out[f * 2] = l.coerceIn(-32768, 32767).toShort()
                    out[f * 2 + 1] = r.coerceIn(-32768, 32767).toShort()
                }
            }
            out
        } else {
            val shortBuf = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val totalShorts = sizeBytes / 2
            val frames = totalShorts / ch
            if (ch <= 2) {
                val out = ShortArray(frames * ch)
                shortBuf.get(out)
                out
            } else {
                val out = ShortArray(frames * 2)
                for (f in 0 until frames) {
                    out[f * 2] = shortBuf.get(f * ch)
                    out[f * 2 + 1] = shortBuf.get(f * ch + 1)
                }
                out
            }
        }
    }

    fun readAudioMetadata(uri: Uri): Map<String, String> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            buildMap {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.let { put("title", it) }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.let { put("artist", it) }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.let { put("album", it) }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.let { put("duration", it) }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.let { put("bitrate", it) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.let { put("sampleRate", it) }
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    ?.let { put("mimeType", it) }
            }
        } catch (_: Exception) {
            emptyMap()
        } finally {
            runCatching { retriever.release() }
        }
    }
}

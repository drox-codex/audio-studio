package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class ExportResult(
    val uri: Uri,
    val displayName: String,
    val format: ExportFormat
)

class AudioExporter(private val context: Context) {

    suspend fun export(
        engine: AudioEnginePort,
        fileNameBase: String,
        format: ExportFormat,
        startFrame: Long,
        endFrame: Long,
        onProgress: (Float) -> Unit
    ): ExportResult = withContext(Dispatchers.IO) {
        val safeBase = fileNameBase
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifEmpty { "AudioStudio_Export" }
        val fileName = "$safeBase.${format.extension}"

        val sampleRate = engine.getSampleRate().coerceAtLeast(8000)
        val expectedFrames = engine.beginOfflineExport(startFrame, endFrame)
        require(expectedFrames > 0L) { "No audio frames available to export" }

        val tempFile = File(context.cacheDir, "export_tmp_${System.currentTimeMillis()}.${format.extension}")
        try {
            when (format) {
                ExportFormat.WAV -> exportToWavFile(
                    engine = engine,
                    outFile = tempFile,
                    sampleRate = sampleRate,
                    expectedFrames = expectedFrames,
                    onProgress = onProgress
                )

                ExportFormat.M4A -> exportToM4aFile(
                    engine = engine,
                    outFile = tempFile,
                    sampleRate = sampleRate,
                    expectedFrames = expectedFrames,
                    onProgress = onProgress
                )
            }

            val publishedUri = publishToDeviceMusic(tempFile, fileName, format)
            onProgress(1f)
            ExportResult(uri = publishedUri, displayName = fileName, format = format)
        } finally {
            engine.endOfflineExport()
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun exportToWavFile(
        engine: AudioEnginePort,
        outFile: File,
        sampleRate: Int,
        expectedFrames: Long,
        onProgress: (Float) -> Unit
    ) {
        val channels = 2
        val bitsPerSample = 16
        val chunkFrames = 2048
        val pcmChunk = ShortArray(chunkFrames * channels)
        val byteChunk = ByteArray(chunkFrames * channels * 2)

        var totalWrittenFrames = 0L
        FileOutputStream(outFile).use { fos ->
            // Write placeholder 44-byte WAV header
            fos.write(ByteArray(44))

            while (true) {
                coroutineContext.ensureActive()
                val readFrames = engine.readOfflineExportChunk(pcmChunk, chunkFrames)
                if (readFrames <= 0) break

                val sampleCount = readFrames * channels
                for (i in 0 until sampleCount) {
                    val s = pcmChunk[i].toInt()
                    byteChunk[i * 2] = (s and 0xFF).toByte()
                    byteChunk[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                }
                fos.write(byteChunk, 0, sampleCount * 2)
                totalWrittenFrames += readFrames
                onProgress((totalWrittenFrames.toFloat() / expectedFrames.toFloat()).coerceIn(0f, 0.96f))
            }
        }

        // Patch RIFF / data sizes in header
        val dataBytes = totalWrittenFrames * channels * (bitsPerSample / 8)
        val riffChunkSize = 36L + dataBytes
        val byteRate = sampleRate.toLong() * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(riffChunkSize.toInt())
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM fmt chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate.toInt())
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes.toInt())
        }.array()

        RandomAccessFile(outFile, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private suspend fun exportToM4aFile(
        engine: AudioEnginePort,
        outFile: File,
        sampleRate: Int,
        expectedFrames: Long,
        onProgress: (Float) -> Unit
    ) {
        val channels = 2
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val chunkFrames = 1024
            val pcmChunk = ShortArray(chunkFrames * channels)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var fedFrames = 0L

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val readFrames = engine.readOfflineExportChunk(pcmChunk, chunkFrames)
                        if (readFrames <= 0) {
                            val ptsUs = (fedFrames * 1_000_000L) / sampleRate
                            codec.queueInputBuffer(
                                inIdx, 0, 0, ptsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else if (inBuf != null) {
                            inBuf.clear()
                            val bytesNeeded = readFrames * channels * 2
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortView = inBuf.asShortBuffer()
                            shortView.put(pcmChunk, 0, readFrames * channels)
                            val ptsUs = (fedFrames * 1_000_000L) / sampleRate
                            fedFrames += readFrames
                            codec.queueInputBuffer(inIdx, 0, bytesNeeded, ptsUs, 0)
                            onProgress((fedFrames.toFloat() / expectedFrames.toFloat()).coerceIn(0f, 0.96f))
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }

                    outIdx >= 0 -> {
                        val encodedData = codec.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun publishToDeviceMusic(
        tempFile: File,
        fileName: String,
        format: ExportFormat
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, format.mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AudioStudio")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore destination")

            resolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("Failed to open MediaStore output stream")

            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "AudioStudio")
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, fileName)
            tempFile.copyTo(dest, overwrite = true)
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                dest
            )
        }
    }
}

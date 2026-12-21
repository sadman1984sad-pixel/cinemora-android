package com.cinemora.app

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

internal data class PlaybackSpeechCaption(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

internal data class PlaybackPcmPacket(
    val bytes: ByteArray,
    val positionMs: Long,
    val sampleRateHz: Int,
    val channelCount: Int,
    val encoding: Int
)


/**
 * Validates the legacy Whisper GGML model header before passing an imported
 * file to native code. GGUF and unrelated large files are intentionally rejected.
 */
internal fun isValidWhisperGgmlModel(file: File): Boolean = runCatching {
    if (!file.isFile || file.length() < 50L * 1024L * 1024L) return@runCatching false
    val header = ByteArray(48)
    DataInputStream(file.inputStream().buffered()).use { it.readFully(header) }
    val values = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
    val magic = values.int
    val vocabulary = values.int
    val audioContext = values.int
    val audioState = values.int
    val audioHeads = values.int
    val audioLayers = values.int
    val textContext = values.int
    val textState = values.int
    val textHeads = values.int
    val textLayers = values.int
    val melBins = values.int
    val fileType = values.int

    magic == 0x67676d6c &&
        vocabulary in 50_000..60_000 &&
        audioContext == 1500 &&
        audioState in setOf(384, 512, 768, 1024, 1280) &&
        audioHeads in setOf(6, 8, 12, 16, 20) &&
        audioLayers in setOf(4, 6, 12, 24, 32) &&
        textContext == 448 &&
        textState == audioState &&
        textHeads == audioHeads &&
        textLayers == audioLayers &&
        melBins in setOf(80, 128) &&
        fileType in 0..32
}.getOrDefault(false)

private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

@OptIn(UnstableApi::class)
internal class PlaybackSpeechAudioCapture : TeeAudioProcessor.AudioBufferSink {
    val packets = Channel<PlaybackPcmPacket>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    @Volatile var enabled: Boolean = false
    @Volatile var playbackPositionMs: Long = 0L

    @Volatile private var sampleRateHz: Int = 0
    @Volatile private var channelCount: Int = 0
    @Volatile private var encoding: Int = C.ENCODING_INVALID

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz
        this.channelCount = channelCount
        this.encoding = encoding
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!enabled) return
        val rate = sampleRateHz
        val channels = channelCount
        val format = encoding
        if (rate <= 0 || channels <= 0) return
        val view = buffer.asReadOnlyBuffer()
        val bytes = ByteArray(view.remaining())
        view.get(bytes)
        if (bytes.isNotEmpty()) {
            packets.trySend(
                PlaybackPcmPacket(
                    bytes = bytes,
                    positionMs = playbackPositionMs,
                    sampleRateHz = rate,
                    channelCount = channels,
                    encoding = format
                )
            )
        }
    }

    fun clearPending() {
        while (packets.tryReceive().isSuccess) Unit
    }
}

internal fun convertPlaybackPcmToMono16(packet: PlaybackPcmPacket): ByteArray {
    val bytesPerSample = when (packet.encoding) {
        C.ENCODING_PCM_16BIT -> 2
        C.ENCODING_PCM_FLOAT -> 4
        else -> return ByteArray(0)
    }
    val frameBytes = bytesPerSample * packet.channelCount
    if (frameBytes <= 0) return ByteArray(0)
    val frameCount = packet.bytes.size / frameBytes
    if (frameCount <= 0) return ByteArray(0)

    val input = ByteBuffer.wrap(packet.bytes).order(ByteOrder.LITTLE_ENDIAN)
    val output = ByteBuffer.allocate(frameCount * 2).order(ByteOrder.LITTLE_ENDIAN)
    repeat(frameCount) {
        var sum = 0.0
        repeat(packet.channelCount) {
            val sample = when (packet.encoding) {
                C.ENCODING_PCM_16BIT -> input.short.toFloat() / 32768.0f
                C.ENCODING_PCM_FLOAT -> input.float
                else -> 0.0f
            }
            sum += sample.coerceIn(-1.0f, 1.0f)
        }
        val mono = (sum / packet.channelCount).toFloat().coerceIn(-1.0f, 1.0f)
        output.putShort((mono * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort())
    }
    return output.array()
}

internal fun resampleMonoPcm16(
    inputPcm16: ByteArray,
    inputSampleRateHz: Int,
    outputSampleRateHz: Int = 16000
): ByteArray {
    if (inputSampleRateHz <= 0 || outputSampleRateHz <= 0 || inputPcm16.size < 4) {
        return ByteArray(0)
    }
    if (inputSampleRateHz == outputSampleRateHz) return inputPcm16
    val inputSamples = inputPcm16.size / 2
    val outputSamples = ((inputSamples.toDouble() * outputSampleRateHz) / inputSampleRateHz)
        .roundToInt().coerceAtLeast(1)
    val input = ByteBuffer.wrap(inputPcm16).order(ByteOrder.LITTLE_ENDIAN)
    val samples = ShortArray(inputSamples) { input.short }
    val output = ByteBuffer.allocate(outputSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
    val scale = inputSampleRateHz.toDouble() / outputSampleRateHz.toDouble()
    repeat(outputSamples) { outputIndex ->
        val sourcePosition = outputIndex * scale
        val leftIndex = sourcePosition.toInt().coerceIn(0, inputSamples - 1)
        val rightIndex = (leftIndex + 1).coerceAtMost(inputSamples - 1)
        val fraction = sourcePosition - leftIndex
        val left = samples[leftIndex].toDouble()
        val right = samples[rightIndex].toDouble()
        val interpolated = (left + (right - left) * fraction)
            .roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        output.putShort(interpolated.toShort())
    }
    return output.array()
}

internal fun writeMonoPcmWav(file: File, pcm16: ByteArray, sampleRateHz: Int) {
    require(sampleRateHz > 0) { "معدل عينات الصوت غير صالح." }
    require(pcm16.isNotEmpty()) { "لا توجد بيانات صوت كافية للتحويل." }
    RandomAccessFile(file, "rw").use { output ->
        output.setLength(0)
        fun writeLe(value: Long, byteCount: Int) {
            repeat(byteCount) { index ->
                output.write(((value ushr (8 * index)) and 0xFF).toInt())
            }
        }
        val dataLength = pcm16.size.toLong()
        output.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeLe(36L + dataLength, 4)
        output.write("WAVE".toByteArray(Charsets.US_ASCII))
        output.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeLe(16, 4)
        writeLe(1, 2) // PCM
        writeLe(1, 2) // mono
        writeLe(sampleRateHz.toLong(), 4)
        writeLe(sampleRateHz.toLong() * 2L, 4)
        writeLe(2, 2)
        writeLe(16, 2)
        output.write("data".toByteArray(Charsets.US_ASCII))
        writeLe(dataLength, 4)
        output.write(pcm16)
    }
}

private const val WHISPER_BASE_SHA256 = "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe"

internal suspend fun ensureWhisperTinyModel(
    context: Context,
    onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit
): File = withContext(Dispatchers.IO) {
    val modelDirectory = File(context.filesDir, "speech-models")
    if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
        error("تعذر إنشاء مجلد نموذج الترجمة.")
    }
    val modelFile = File(modelDirectory, "ggml-base.bin")
    if (isValidWhisperGgmlModel(modelFile) &&
        sha256Hex(modelFile) == WHISPER_BASE_SHA256
    ) return@withContext modelFile
    if (modelFile.exists()) modelFile.delete()

    val partialFile = File(modelDirectory, "ggml-base.bin.download")
    val connection = (URL(
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/0b364b566045a405be7225ee1e415a073e04da77/ggml-base.bin?download=true"
    ).openConnection() as HttpURLConnection).apply {
        connectTimeout = 30000
        readTimeout = 60000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "CINEMORA-Android/0.8.0")
    }
    try {
        connection.connect()
        if (connection.responseCode !in 200..299) {
            error("تعذر تنزيل نموذج التعرف على الكلام (HTTP ${connection.responseCode}).")
        }
        val total = connection.contentLengthLong
        connection.inputStream.buffered().use { input ->
            partialFile.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                var lastReportedBytes = 0L
                var lastReportedAtMs = System.currentTimeMillis()
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    downloaded += count

                    // Avoid dispatching a Compose state update for every 64 KiB
                    // network read. Frequent main-thread callbacks can starve video UI.
                    val now = System.currentTimeMillis()
                    if (downloaded - lastReportedBytes >= 1024L * 1024L ||
                        now - lastReportedAtMs >= 750L
                    ) {
                        onProgress(downloaded, total)
                        lastReportedBytes = downloaded
                        lastReportedAtMs = now
                    }
                }
                output.flush()
                onProgress(downloaded, total)
            }
        }
        if (!isValidWhisperGgmlModel(partialFile)) {
            error("ملف النموذج الذي تم تنزيله ليس نموذج Whisper GGML صالحاً.")
        }
        if (sha256Hex(partialFile) != WHISPER_BASE_SHA256) {
            error("فشل التحقق من سلامة نموذج Whisper (SHA-256 غير مطابق).")
        }
        if (modelFile.exists()) modelFile.delete()
        if (!partialFile.renameTo(modelFile)) {
            partialFile.copyTo(modelFile, overwrite = true)
            partialFile.delete()
        }
        modelFile
    } catch (error: Exception) {
        partialFile.delete()
        throw error
    } finally {
        connection.disconnect()
    }
}

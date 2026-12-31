package com.letmemidd.lightos

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Own offline speech recognition (v1.2.33): sherpa-onnx with the
 * multilingual Whisper base int8 model, forced to Indonesian ("id").
 * The model files are downloaded by the app into filesDir/asr/;
 * audio is recorded and transcribed entirely on-device — no Google
 * speech service and no platform speech pack involved.
 */
object OwnAsr {
    private const val ENC_NAME = "base-encoder.int8.onnx"
    private const val DEC_NAME = "base-decoder.int8.onnx"
    private const val ENC_SIZE = 29120534L
    private const val DEC_SIZE = 130672026L
    private const val BASE_URL =
        "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/"

    private var recognizer: OfflineRecognizer? = null
    private val lock = Any()

    fun dir(ctx: Context): File = File(ctx.filesDir, "asr").apply {
        if (!exists()) mkdirs()
    }

    private fun encoderFile(ctx: Context) = File(dir(ctx), ENC_NAME)
    private fun decoderFile(ctx: Context) = File(dir(ctx), DEC_NAME)

    fun isReady(ctx: Context): Boolean {
        val e = encoderFile(ctx)
        val d = decoderFile(ctx)
        return e.exists() && e.length() == ENC_SIZE &&
            d.exists() && d.length() == DEC_SIZE
    }

    suspend fun download(ctx: Context, onProgress: (Int) -> Unit) {
        withContext(Dispatchers.IO) {
            downloadOne(encoderFile(ctx), BASE_URL + ENC_NAME, ENC_SIZE, onProgress, 0, 18)
            downloadOne(decoderFile(ctx), BASE_URL + DEC_NAME, DEC_SIZE, onProgress, 18, 100)
            synchronized(lock) {
                try { recognizer?.release() } catch (_: Throwable) { }
                recognizer = null
            }
        }
    }

    private fun downloadOne(
        target: File,
        url: String,
        expected: Long,
        onProgress: (Int) -> Unit,
        from: Int,
        to: Int
    ) {
        if (target.exists() && target.length() == expected) {
            onProgress(to)
            return
        }
        val part = File(target.parentFile, target.name + ".part")
        if (part.exists()) part.delete()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 30000
            readTimeout = 120000
        }
        try {
            conn.inputStream.use { input ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                        val pct = (from + ((to - from) * total / expected).toInt())
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (part.length() != expected) {
            val got = part.length()
            part.delete()
            throw IllegalStateException(
                "Unduhan model suara tidak lengkap ($got/$expected). Coba lagi."
            )
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            throw IllegalStateException("Gagal menyimpan model suara.")
        }
        onProgress(to)
    }

    fun delete(ctx: Context) {
        synchronized(lock) {
            try { recognizer?.release() } catch (_: Throwable) { }
            recognizer = null
        }
        encoderFile(ctx).delete()
        decoderFile(ctx).delete()
    }

    private fun ensureRecognizer(ctx: Context): OfflineRecognizer {
        synchronized(lock) {
            recognizer?.let { return it }
            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = encoderFile(ctx).absolutePath,
                        decoder = decoderFile(ctx).absolutePath,
                        language = "id",
                        task = "transcribe"
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            )
            val r = OfflineRecognizer(config = config)
            recognizer = r
            return r
        }
    }

    /** Transcribes 16 kHz mono Float samples (-1..1) to Indonesian text. */
    fun transcribe(ctx: Context, samples: FloatArray): String {
        if (!isReady(ctx)) {
            throw IllegalStateException("Model suara offline belum diunduh.")
        }
        val rec = ensureRecognizer(ctx)
        val stream = rec.createStream()
        try {
            stream.acceptWaveform(samples, 16000)
            rec.decode(stream)
            return rec.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }
}

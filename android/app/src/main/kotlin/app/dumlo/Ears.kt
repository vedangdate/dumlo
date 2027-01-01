package app.dumlo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/**
 * Finds "Dumlo, pause" and the like in sound. It only knows those few phrases: without the word Dumlo in front
 * nothing counts, so the television or someone else in the room can say "pause" freely. All of it happens on the phone.
 */
class Spotter(ctx: Context) {
    private val spotter: KeywordSpotter; private var stream: OnlineStream
    init {
        val list = File(ctx.filesDir, "phrases.txt").apply { writeText(phrases()) }; val dir = File(ctx.filesDir, "ears").apply { mkdirs() }
        fun file(n: String) = File(dir, n).also { f -> val size = ctx.assets.openFd("ears/$n").use { it.length }; if (f.length() != size) ctx.assets.open("ears/$n").use { i -> f.outputStream().use(i::copyTo) } }.path
        spotter = KeywordSpotter(null, KeywordSpotterConfig(FeatureConfig(RATE, 80), OnlineModelConfig(transducer = OnlineTransducerModelConfig(file("encoder.onnx"), file("decoder.onnx"), file("joiner.onnx")), tokens = file("tokens.txt"), numThreads = 1, modelType = "zipformer2"), keywordsFile = list.path, keywordsScore = 2.5f, keywordsThreshold = .15f, numTrailingBlanks = 1))
        stream = spotter.createStream()
    }
    /** Takes the next bit of sound, and returns a command when one has just been said. */
    fun hear(s: FloatArray): Command? {
        stream.acceptWaveform(s, RATE); var got: Command? = null
        while (spotter.isReady(stream)) { spotter.decode(stream); val k = spotter.getResult(stream).keyword; if (k.isNotEmpty()) { got = Command.entries.find { it.name == k }; spotter.reset(stream) } }
        return got
    }
    fun close() { stream.release(); spotter.release() }
    companion object {
        const val RATE = 16_000
        /** "Dumlo", as different people say it. */
        private val NAME = listOf("D AH1 M L OW2", "D AH1 M L OW1", "D AH1 M L OW0", "D AH1 M L UW1", "DH EH1 M L OW1", "DH EH1 M L UW1", "DH AH0 M L OW1", "DH AH0 M L UW1", "d āng l óu")
        fun phrases() = Command.entries.joinToString("") { c -> c.sounds.joinToString("") { s -> NAME.joinToString("") { "$it $s @${c.name}\n" } } }
    }
}

/** Keeps the microphone open during a workout, only when the person has turned that on. Nothing is stored or sent. */
class Ears(private val ctx: Context, private val heard: (Command) -> Unit) {
    private val main = Handler(Looper.getMainLooper()); @Volatile private var on = false; private var thread: Thread? = null
    val listening: Boolean get() = on
    fun start() { if (on || !allowed(ctx)) return; on = true; thread = Thread(::run, "ears").apply { start() } }
    fun stop() { on = false; thread = null }
    @SuppressLint("MissingPermission") private fun run() {
        var mic: AudioRecord? = null; var ears: Spotter? = null; var echo: AcousticEchoCanceler? = null; val me = Thread.currentThread()
        try {
            ears = Spotter(ctx); val block = Spotter.RATE / 10
            mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Spotter.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(AudioRecord.getMinBufferSize(Spotter.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), block * 8))
            if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(mic.audioSessionId)?.apply { enabled = true }
            mic.startRecording(); val b = ShortArray(block)
            while (on && thread === me) { val n = mic.read(b, 0, block); if (n <= 0) break; ears.hear(FloatArray(n) { b[it] / 32768f })?.let { c -> main.post { if (on) heard(c) } } }
        } catch (e: Exception) { if (thread === me) on = false } catch (e: LinkageError) { if (thread === me) on = false }
        finally { echo?.release(); runCatching { mic?.stop() }; mic?.release(); ears?.close(); if (thread === me) on = false }
    }
    companion object { fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
}

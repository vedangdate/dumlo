package app.dumlo

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as PhoneVoice
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.min
import kotlin.math.sin

/** The phone's own voice, and beeps. Both turn music down for a moment instead of stopping it. */
class Voice(private val ctx: Context, private val store: Store) : Speaker {
    private val main = Handler(Looper.getMainLooper()); private val audio = ctx.getSystemService(AudioManager::class.java)
    private val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(how).build()
    private var tts: TextToSpeech? = null; private var ready = false; private var waiting: String? = null; private var n = 0
    /** True when this phone turned out to have no voice, so the screen can say to follow the beeps. */
    @Volatile var silent = false; private set
    private val release = Runnable { audio.abandonAudioFocusRequest(focus) }

    fun warm() { if (tts == null) tts = TextToSpeech(ctx) { code -> main.post { if (code == TextToSpeech.SUCCESS) { ready = true; set(); waiting?.let(::say) } else { silent = true; tts = null }; waiting = null } } }
    private fun set() = tts?.let { t ->
        t.setAudioAttributes(how); val want = store.options.voiceName; val all = voices()
        val v = all.find { it.name == want } ?: all.firstOrNull { it.locale.country == "IN" } ?: all.firstOrNull { it.locale.country == Locale.getDefault().country } ?: all.firstOrNull()
        if (v != null) t.voice = v else silent = t.setLanguage(Locale("en", "IN")) < 0 && t.setLanguage(Locale.US) < 0
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) { silent = false }
            override fun onDone(id: String) = quiet(id); override fun onStop(id: String, cut: Boolean) = quiet(id)
            @Deprecated("Deprecated in Java") override fun onError(id: String) = quiet(id)
            private fun quiet(id: String) { if (id == "$n") main.post { main.postDelayed(release, 250) } }
        })
    }
    /** English voices that work with no connection, the best first. */
    fun voices(): List<PhoneVoice> = runCatching { tts?.voices.orEmpty().filter { it.locale.language == "en" && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }.sortedWith(compareByDescending<PhoneVoice> { it.quality }.thenBy { it.name }) }.getOrDefault(emptyList())
    fun changed() { if (ready) set() }

    override fun say(text: String) {
        if (!store.options.voice) return
        if (!ready) { waiting = text; warm(); return }
        main.removeCallbacks(release); audio.requestAudioFocus(focus); n++
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "$n")
    }
    override fun hush() { waiting = null; if (ready) tts?.stop(); main.post(release) }

    // Beeps, made once as little clips of sound
    private val player = Executors.newSingleThreadExecutor()
    private val clips by lazy { mapOf(Speaker.Beep.COUNT to clip(listOf(740 to 110)), Speaker.Beep.WORK to clip(listOf(1100 to 380)), Speaker.Beep.REST to clip(listOf(620 to 170, 0 to 30, 465 to 280)), Speaker.Beep.SIDES to clip(listOf(880 to 130, 0 to 60, 880 to 130)), Speaker.Beep.END to clip(listOf(523 to 180, 659 to 180, 784 to 180, 1046 to 420))) }
    override fun beep(b: Speaker.Beep) { player.execute { runCatching { play(clips.getValue(b)) } } }
    private fun play(s: ShortArray) {
        val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder(how).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(s.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        t.write(s, 0, s.size); t.play(); Thread.sleep(s.size * 1000L / RATE + 60); t.release()
    }
    companion object {
        private const val RATE = 24_000
        /** Triangle tones (0 is a gap) with soft edges, each given as its pitch and its length in milliseconds. */
        fun clip(notes: List<Pair<Int, Int>>): ShortArray = notes.flatMap { (hz, ms) -> val len = RATE * ms / 1000; List(len) { i -> if (hz == 0) 0 else (asin(sin(2 * PI * hz * i / RATE)) * 2 / PI * min(1.0, min(i, len - i) / 240.0) * 15_000).toInt().toShort() } }.map { it.toShort() }.toShortArray()
    }
}

package app.dumlo

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

class DumloApp : Application() {
    val store by lazy { Store(this) }
    val vault by lazy { Vault(this) }
    val voice by lazy { Voice(this, store) }
    val session by lazy { Session(store, voice, SystemClock::elapsedRealtime) }
    /** Tests put a stand-in here, so they never reach the real Claude. */
    var wire: Wire = Https()
    val desk by lazy { Desk(store, Claude(vault, object : Wire { override fun send(path: String, key: String, body: String?) = wire.send(path, key, body); override fun stop() = wire.stop() })) }
    companion object { fun of(c: Context) = c.applicationContext as DumloApp }
}

/** Keeps a workout going with the screen off: the clock, the voice, the lock screen controls and, if wanted, listening. */
class WorkoutService : Service() {
    private val app get() = DumloApp.of(this); private val session get() = app.session
    private val main = Handler(Looper.getMainLooper()); private lateinit var media: MediaSession; private lateinit var awake: PowerManager.WakeLock; private lateinit var ears: Ears
    private var shown = ""; private var pausedAt = 0L
    private val beat = object : Runnable { override fun run() { session.tick(); if (session.timer != null) main.postDelayed(this, if (session.running) 100 else 1000); if (!session.running && SystemClock.elapsedRealtime() - pausedAt > 20 * 60_000L) { ears.stop(); if (awake.isHeld) awake.release() } } }
    private val changed: () -> Unit = ::refresh
    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Workout running", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false); setSound(null, null) })
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dumlo:workout").apply { setReferenceCounted(false) }
        ears = Ears(this) { session.hear(it) }
        media = MediaSession(this, "Dumlo").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = session.resume(); override fun onPause() = session.pause(); override fun onSkipToNext() = session.skip(); override fun onSkipToPrevious() = session.back(); override fun onStop() = session.finish()
            }, main)
            setSessionActivity(open()); isActive = true
        }
        session.watch(changed)
    }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) { "toggle" -> session.toggle(); "skip" -> session.skip(); "back" -> session.back() }
        if (!front()) return START_NOT_STICKY
        main.removeCallbacks(beat); main.post(beat); refresh(); return START_NOT_STICKY
    }
    private fun front(): Boolean {
        val listen = app.store.options.listen && Ears.allowed(this)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or if (listen && Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0) else startForeground(1, note())
        } catch (e: RuntimeException) { stopSelf(); return false }
        if (listen && session.timer != null) ears.start() else ears.stop(); return true
    }
    private fun refresh() {
        val t = session.timer
        if (t == null) { main.removeCallbacks(beat); ears.stop(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return }
        if (session.running) { pausedAt = 0; if (!awake.isHeld) awake.acquire(4 * 3_600_000L); if (app.store.options.listen) ears.start() } else { if (pausedAt == 0L) pausedAt = SystemClock.elapsedRealtime(); if (awake.isHeld && !ears.listening) awake.release() }
        val key = "${t.index} ${t.paused} ${t.now.seconds}"; if (key == shown) return; shown = key
        val (top, under) = words(t)
        media.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, top).putString(MediaMetadata.METADATA_KEY_ARTIST, under).putLong(MediaMetadata.METADATA_KEY_DURATION, t.now.seconds * 1000L).build())
        media.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(if (t.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING, (t.now.seconds - t.seconds) * 1000L, if (t.paused) 0f else 1f).build())
        getSystemService(NotificationManager::class.java).notify(1, note())
    }
    private fun words(t: WorkoutTimer): Pair<String, String> { val next = t.next(t.index + 1)?.name
        return if (t.now.kind == Period.Kind.WORK) t.now.name to (if (next == null) "Last one" else "Then $next") else (if (t.now.kind == Period.Kind.READY) "Get ready" else if (t.now.pause != null) "Break" else "Rest") to "Next: ${t.next()?.name}" }
    private fun open() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    private fun note(): Notification {
        val t = session.timer; val (top, under) = t?.let(::words) ?: ("Dumlo" to "")
        fun act(a: String, g: Glyph, what: String) = Notification.Action.Builder(Icon.createWithBitmap(stamp(g)), what, PendingIntent.getService(this, a.hashCode(), Intent(this, WorkoutService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)).build()
        return Notification.Builder(this, CHANNEL).setSmallIcon(Icon.createWithBitmap(stamp(Glyph.PLAY))).setContentTitle(top).setContentText(under).setContentIntent(open()).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
            .setColor(Look(true).working.fill).setColorized(true).addAction(act("back", Glyph.BACK, "Back")).addAction(if (t?.paused == true) act("toggle", Glyph.PLAY, "Resume") else act("toggle", Glyph.PAUSE, "Pause")).addAction(act("skip", Glyph.NEXT, "Skip"))
            .setStyle(Notification.MediaStyle().setMediaSession(media.sessionToken).setShowActionsInCompactView(0, 1, 2)).apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }
    private fun stamp(g: Glyph): Bitmap { val s = (24 * resources.displayMetrics.density).toInt(); return Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { b -> GlyphDrawable(g, Color.WHITE, s).apply { setBounds(0, 0, s, s) }.draw(Canvas(b)) } }
    override fun onDestroy() { session.unwatch(changed); main.removeCallbacks(beat); ears.stop(); media.release(); if (awake.isHeld) awake.release(); super.onDestroy() }
    companion object {
        private const val CHANNEL = "workout"
        fun start(c: Context) { val i = Intent(c, WorkoutService::class.java); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) }
    }
}

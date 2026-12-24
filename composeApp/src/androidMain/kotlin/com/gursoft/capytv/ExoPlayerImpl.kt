package com.gursoft.capytv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.gursoft.capytv.player.PlayRequest
import com.gursoft.capytv.player.PlayerSnap
import com.gursoft.capytv.player.Track
import java.io.File
import androidx.media3.common.Player as MPlayer
import com.gursoft.capytv.player.Player as AppPlayer

@OptIn(UnstableApi::class)
class ExoPlayerImpl(private val ctx: Context, private val activity: () -> Activity?, private val gone: (ExoPlayerImpl) -> Unit) : AppPlayer {
    private var exo: ExoPlayer? = null
    private var session: MediaSession? = null
    private var view: PlayerView? = null
    private var req: PlayRequest? = null
    private var error = ""; private var bitrate = 0L; private var dropped = 0; private var fill = false; private var size = 1; private var color = 0xFFFFFF; private var speed = 1f

    fun surface(c: Context): View = PlayerView(c).also { v -> v.useController = false; v.setShutterBackgroundColor(Color.BLACK); view?.player = null; view = v; bind() }
    fun detach(v: View) { (v as PlayerView).player = null; if (view === v) view = null }
    private fun bind() { view?.let { v -> v.player = exo; v.resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        v.subtitleView?.apply { setApplyEmbeddedStyles(false); setFractionalTextSize(floatArrayOf(.045f, .06f, .085f)[size]); setStyle(CaptionStyleCompat(color or (0xFF shl 24), Color.TRANSPARENT, Color.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_OUTLINE, Color.BLACK, null)) } } }

    override fun load(r: PlayRequest) = open(r, r.startMs, null)
    private fun open(r: PlayRequest, at: Long, sub: String?) {
        req = r; error = ""; bitrate = 0; dropped = 0
        val http = DefaultHttpDataSource.Factory().setUserAgent("CapyTV/1.0").setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(15_000)
        val p = exo ?: ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http))).build().also { e -> exo = e
            e.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), r.main)
            e.addListener(object : MPlayer.Listener { override fun onPlayerError(x: PlaybackException) { error = x.errorCodeName } })
            e.addAnalyticsListener(object : AnalyticsListener {
                override fun onBandwidthEstimate(t: AnalyticsListener.EventTime, ms: Int, bytes: Long, estimate: Long) { bitrate = estimate }
                override fun onDroppedVideoFrames(t: AnalyticsListener.EventTime, n: Int, ms: Long) { dropped += n } })
            if (r.main) session = MediaSession.Builder(ctx, e).setId("capytv").build() }
        val b = MediaItem.Builder().setUri(if (r.url.startsWith("/")) Uri.fromFile(File(r.url)) else Uri.parse(r.url)).setMediaMetadata(MediaMetadata.Builder().setTitle(r.title).setArtist(r.subtitle).build())
        if (sub != null) b.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(File(sub))).setMimeType(if (sub.lowercase().endsWith("ass") || sub.lowercase().endsWith("ssa")) MimeTypes.TEXT_SSA else MimeTypes.APPLICATION_SUBRIP).setLabel(File(sub).name).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
        p.setMediaItem(b.build(), if (r.live || at <= 0) C.TIME_UNSET else at); p.volume = if (r.muted) 0f else 1f; p.setPlaybackSpeed(1f); p.playWhenReady = true; p.prepare(); bind()
    }
    override fun play() { exo?.let { if (it.playbackState == MPlayer.STATE_IDLE) it.prepare(); it.play() } }
    override fun pause() { exo?.pause() }
    override fun seek(ms: Long) { exo?.seekTo(ms) }
    override fun rate(v: Float) { speed = v; exo?.setPlaybackSpeed(v) }
    override fun volume(v: Float) { exo?.volume = v }
    private fun groups(type: Int) = exo?.currentTracks?.groups?.filter { it.type == type } ?: emptyList()
    private fun select(type: Int, id: Int) { val p = exo ?: return; val g = groups(type).getOrNull(id)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, id < 0).apply { clearOverridesOfType(type); if (g != null) setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)) }.build() }
    override fun selectAudio(id: Int) = select(C.TRACK_TYPE_AUDIO, id)
    override fun selectSub(id: Int) = select(C.TRACK_TYPE_TEXT, id)
    override fun addSubtitle(path: String) { val r = req ?: return; open(r, exo?.currentPosition ?: 0, path); selectSub(0) }
    override fun subStyle(size: Int, color: Int) { this.size = size; this.color = color; bind() }
    override fun subDelay(ms: Long) {}
    override fun fill(on: Boolean) { fill = on; bind() }
    /** Android küçük penceresi bütün uygulamayı küçültür: uygulama içindeyken kendi küçük oynatıcımız kullanılır. */
    override fun pip() = false
    override fun pipAuto(on: Boolean) {}
    override fun airplay(on: Boolean) {}
    override fun pipEvent() = 0
    override fun stop() { exo?.stop(); exo?.clearMediaItems(); error = "" }
    override fun dispose() { session?.release(); session = null; view?.player = null; exo?.release(); exo = null; gone(this) }

    private fun tracks(type: Int) = groups(type).mapIndexed { i, g -> val f = g.getTrackFormat(0); Track(i, f.label ?: f.language?.let { java.util.Locale(it).displayLanguage } ?: "${i + 1}") }
    override fun snap(): PlayerSnap {
        val p = exo ?: return PlayerSnap(); val st = p.playbackState; val live = req?.live == true
        return PlayerSnap(p.isPlaying, st == MPlayer.STATE_BUFFERING, st == MPlayer.STATE_ENDED && p.mediaItemCount > 0, error, p.currentPosition, if (live || p.duration == C.TIME_UNSET) 0 else p.duration, p.videoSize.width, p.videoSize.height,
            p.videoFormat?.frameRate?.takeIf { it > 0 } ?: 0f, bitrate, dropped, p.totalBufferedDuration, "ExoPlayer", tracks(C.TRACK_TYPE_AUDIO), groups(C.TRACK_TYPE_AUDIO).indexOfFirst { it.isSelected }, tracks(C.TRACK_TYPE_TEXT), groups(C.TRACK_TYPE_TEXT).indexOfFirst { it.isSelected }, false)
    }
}

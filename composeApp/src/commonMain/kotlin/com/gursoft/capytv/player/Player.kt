package com.gursoft.capytv.player

class Track(val id: Int, val name: String)

/** Oynatıcının o anki hâli; arayüz bunu yarım saniyede bir okur. */
class PlayerSnap(
    val playing: Boolean = false, val buffering: Boolean = false, val ended: Boolean = false, val error: String = "",
    val pos: Long = 0, val dur: Long = 0, val width: Int = 0, val height: Int = 0, val fps: Float = 0f,
    /** bit/sn */ val bitrate: Long = 0, val dropped: Int = 0, val bufferMs: Long = 0, val engine: String = "",
    val audio: List<Track> = emptyList(), val audioSel: Int = -1, val subs: List<Track> = emptyList(), val subSel: Int = -1, val external: Boolean = false,
)

class PlayRequest(val url: String, val live: Boolean, val startMs: Long, val title: String, val subtitle: String, val artwork: String, val muted: Boolean = false, val background: Boolean = true)

/** Android'de ExoPlayer, iOS'ta AVPlayer + VLC. */
interface Player {
    fun load(r: PlayRequest)
    fun play()
    fun pause()
    fun seek(ms: Long)
    fun rate(v: Float)
    fun volume(v: Float)
    fun selectAudio(id: Int)
    /** -1: kapalı */
    fun selectSub(id: Int)
    fun addSubtitle(path: String)
    /** size 0..2, color 0xRRGGBB */
    fun subStyle(size: Int, color: Int)
    fun subDelay(ms: Long)
    fun fill(on: Boolean)
    fun pip()
    fun stop()
    fun dispose()
    fun snap(): PlayerSnap
}

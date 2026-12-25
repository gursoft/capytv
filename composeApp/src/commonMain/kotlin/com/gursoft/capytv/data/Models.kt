package com.gursoft.capytv.data

import kotlinx.serialization.Serializable

enum class SourceType { Xtream, M3u, File, Portal, Demo }

@Serializable
data class Source(
    val id: String, val type: SourceType, val name: String,
    val url: String = "", val user: String = "", val pass: String = "", val mac: String = "", val epg: String = "",
    val synced: Long = 0, val channels: Int = 0, val movies: Int = 0, val shows: Int = 0,
    val expires: Long = 0, val maxConnections: Int = 0,
)

@Serializable
data class Channel(
    val id: String, val src: String, val num: Int, val name: String, val logo: String = "", val group: String = "",
    val url: String = "", val epg: String = "", val archiveDays: Int = 0, val xid: String = "", val adult: Boolean = false,
)

@Serializable
data class Movie(
    val id: String, val src: String, val name: String, val poster: String = "", val group: String = "", val rating: Double = 0.0,
    val year: String = "", val added: Long = 0, val url: String = "", val xid: String = "", val adult: Boolean = false, val info: Info? = null,
)

@Serializable
data class Show(
    val id: String, val src: String, val name: String, val poster: String = "", val group: String = "", val rating: Double = 0.0,
    val year: String = "", val added: Long = 0, val xid: String = "", val adult: Boolean = false, val info: Info? = null,
    /** M3U listelerinde bölümler listeyle birlikte gelir */
    val episodes: List<Episode> = emptyList(),
)

/** Yayın listesinin verdiği film ya da dizi bilgisi */
@Serializable
data class Info(
    val plot: String = "", val cast: List<String> = emptyList(), val director: String = "", val genre: String = "", val minutes: Int = 0,
    val release: String = "", val country: String = "", val backdrop: String = "", val trailer: String = "", val age: String = "", val rating: Double = 0.0,
)

@Serializable
data class Episode(
    val id: String, val season: Int, val num: Int, val title: String, val url: String,
    val minutes: Int = 0, val image: String = "", val plot: String = "", val rating: Double = 0.0,
)

@Serializable
data class Catalog(val channels: List<Channel> = emptyList(), val movies: List<Movie> = emptyList(), val shows: List<Show> = emptyList(), val epgUrl: String = "")

@Serializable
data class Program(val start: Long, val end: Long, val title: String, val desc: String = "", /** Sunucu saatiyle, arşiv adresi için */ val raw: String = "")

@Serializable
data class Profile(
    val id: String, val name: String, val art: String, val kids: Boolean = false, val locked: Boolean = false,
    val dailyMinutes: Int = 0, /** 0 = sınır yok; 21 = 21.00'den sonra kapalı */ val curfew: Int = 0,
)

enum class Kind { Movie, Episode, Recording, Channel }

@Serializable
data class Progress(
    val id: String, val kind: Kind, val title: String, val sub: String = "", val image: String = "",
    val pos: Long = 0, val dur: Long = 0, val at: Long = 0, /** Bölümse dizinin, kayıtsa dosyanın kimliği */ val parent: String = "",
) {
    val fraction: Float get() = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val unfinished: Boolean get() = kind != Kind.Channel && pos > 30_000 && fraction < 0.95f
}

@Serializable
data class ProfileData(
    val favorites: List<String> = emptyList(), val list: List<String> = emptyList(), val history: List<Progress> = emptyList(),
    val ratings: Map<String, Int> = emptyMap(), val recent: List<String> = emptyList(), val watchedDay: String = "", val watchedMinutes: Int = 0,
)

@Serializable
data class Reminder(val id: Int, val channel: String, val channelName: String, val title: String, val start: Long, val end: Long)

enum class RecStatus { Planned, Running, Done, Failed }

@Serializable
data class Recording(
    val id: String, val channel: String, val channelName: String, val title: String, val start: Long, val end: Long,
    val status: RecStatus = RecStatus.Planned, val file: String = "", val bytes: Long = 0,
)

@Serializable
data class Download(
    val id: String, val kind: Kind, val title: String, val sub: String, val image: String, val file: String,
    val progress: Float = 0f, val bytes: Long = 0, val done: Boolean = false, val failed: Boolean = false, val parent: String = "",
)

@Serializable
data class Settings(
    val lang: String = "", val pin: String = "", val hideAdult: Boolean = true, val epgShift: Int = 0, val autoRefresh: Boolean = true,
    val subSize: Int = 1, val subColor: Int = 0, val background: Boolean = true, val biometric: Boolean = false, val lockSources: Boolean = false,
    val hiddenGroups: List<String> = emptyList(), val notify: Boolean = true, val onboarded: Boolean = false, val fill: Boolean = false,
    /** Oynatıcıdaki aşağı ok yayını küçük pencerede sürdürür */ val pipDown: Boolean = true, /** Uygulamadan çıkınca küçük pencere */ val pipLeave: Boolean = true, /** Premium'da altın uygulama simgesi */ val goldIcon: Boolean = true,
)

@Serializable
data class Saved(
    val sources: List<Source> = emptyList(), val profiles: List<Profile> = emptyList(), val active: String = "",
    val data: Map<String, ProfileData> = emptyMap(), val settings: Settings = Settings(),
    val reminders: List<Reminder> = emptyList(), val recordings: List<Recording> = emptyList(), val downloads: List<Download> = emptyList(),
    /** Mağazadan son öğrenilen durum; internet yokken de geçerli */ val premium: Boolean = false,
)

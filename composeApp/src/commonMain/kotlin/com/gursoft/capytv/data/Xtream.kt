package com.gursoft.capytv.data

import com.gursoft.capytv.core.Time
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

val LooseJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; encodeDefaults = false }

/* Sunucular aynı alanı kâh sayı kâh metin gönderir; hepsi buradan okunur. */
internal fun JsonObject.s(key: String): String = when (val v = this[key]) {
    null, JsonNull -> ""
    is JsonPrimitive -> v.content
    is JsonArray -> v.filterIsInstance<JsonPrimitive>().firstOrNull { it !is JsonNull }?.content ?: ""
    else -> ""
}
internal fun JsonObject.obj(key: String): JsonObject = this[key] as? JsonObject ?: JsonObject(emptyMap())
internal fun rating(s: String): Double = (s.replace(',', '.').toDoubleOrNull() ?: 0.0).let { if (it in 0.1..10.0) it else 0.0 }
private fun arr(e: JsonElement): List<JsonObject> = when (e) {
    is JsonArray -> e.filterIsInstance<JsonObject>()
    is JsonObject -> e.values.filterIsInstance<JsonObject>()
    else -> emptyList()
}
fun splitNames(s: String): List<String> = s.split(',', ';', '|').map { it.trim() }.filter { it.isNotEmpty() && it.length < 60 }.distinct()

class SourceException(val code: String) : Exception(code)

class Xtream(private val src: Source, private val get: suspend (String) -> String) {
    val base: String = normalize(src.url)
    private val auth = "username=${enc(src.user)}&password=${enc(src.pass)}"
    private suspend fun api(action: String, extra: String = ""): JsonElement =
        LooseJson.parseToJsonElement(get("$base/player_api.php?$auth" + (if (action.isEmpty()) "" else "&action=$action") + extra).ifBlank { "[]" })

    suspend fun login(): Source {
        val r = try { api("") as? JsonObject } catch (e: SourceException) { throw e } catch (e: Exception) { throw SourceException("address") }
        val u = (r ?: throw SourceException("address")).obj("user_info")
        if (u.isEmpty() || u.s("auth") == "0") throw SourceException("login")
        if (u.s("status").let { it.isNotEmpty() && it != "Active" && it != "Trial" }) throw SourceException("expired")
        return src.copy(expires = (u.s("exp_date").toLongOrNull() ?: 0) * 1000, maxConnections = u.s("max_connections").toIntOrNull() ?: 0)
    }

    private suspend fun groups(action: String): Map<String, String> = arr(api(action)).associate { it.s("category_id") to it.s("category_name") }

    suspend fun catalog(): Catalog {
        val lg = groups("get_live_categories")
        val live = arr(api("get_live_streams")).mapIndexedNotNull { i, o ->
            val x = o.s("stream_id"); if (x.isEmpty()) return@mapIndexedNotNull null
            val g = lg[o.s("category_id")] ?: ""
            Channel("${src.id}:c:$x", src.id, o.s("num").toIntOrNull() ?: (i + 1), o.s("name").trim(), o.s("stream_icon"), g, "", o.s("epg_channel_id"),
                if (o.s("tv_archive") == "1") o.s("tv_archive_duration").toIntOrNull() ?: 0 else 0, x, isAdult(g) || o.s("is_adult") == "1")
        }
        val mg = groups("get_vod_categories")
        val movies = arr(api("get_vod_streams")).mapNotNull { o ->
            val x = o.s("stream_id"); if (x.isEmpty()) return@mapNotNull null
            val g = mg[o.s("category_id")] ?: ""; val n = o.s("name")
            Movie("${src.id}:m:$x", src.id, cleanTitle(n), o.s("stream_icon"), g, rating(o.s("rating")), o.s("year").ifEmpty { yearOf(n) },
                (o.s("added").toLongOrNull() ?: 0) * 1000, "$base/movie/${enc(src.user)}/${enc(src.pass)}/$x.${o.s("container_extension").ifEmpty { "mp4" }}", x, isAdult(g))
        }
        val sg = groups("get_series_categories")
        val shows = arr(api("get_series")).mapNotNull { o ->
            val x = o.s("series_id"); if (x.isEmpty()) return@mapNotNull null
            val g = sg[o.s("category_id")] ?: ""; val rel = o.s("releaseDate").ifEmpty { o.s("release_date") }
            Show("${src.id}:s:$x", src.id, cleanTitle(o.s("name")), o.s("cover"), g, rating(o.s("rating")), rel.take(4).ifEmpty { yearOf(o.s("name")) },
                (o.s("last_modified").toLongOrNull() ?: 0) * 1000, x, isAdult(g),
                Info(o.s("plot"), splitNames(o.s("cast")), o.s("director"), o.s("genre"), o.s("episode_run_time").toIntOrNull() ?: 0, rel, backdrop = o.s("backdrop_path"), trailer = o.s("youtube_trailer")))
        }
        return Catalog(live, movies, shows, "$base/xmltv.php?$auth")
    }

    fun liveUrl(xid: String, ext: String) = "$base/live/${enc(src.user)}/${enc(src.pass)}/$xid.$ext"
    /** raw: sunucu saatiyle "2026-01-01 20:30:00" */
    fun archiveUrl(xid: String, raw: String, minutes: Int, ext: String): String {
        val d = raw.take(10); val h = raw.drop(11).take(5).replace(':', '-')
        return "$base/timeshift/${enc(src.user)}/${enc(src.pass)}/$minutes/$d:$h/$xid.$ext"
    }

    suspend fun movieInfo(xid: String): Info? {
        val o = (api("get_vod_info", "&vod_id=$xid") as? JsonObject)?.obj("info") ?: return null
        if (o.isEmpty()) return null
        val secs = o.s("duration_secs").toIntOrNull() ?: 0
        return Info(o.s("plot").ifEmpty { o.s("description") }, splitNames(o.s("cast").ifEmpty { o.s("actors") }), o.s("director"), o.s("genre"),
            if (secs > 0) secs / 60 else o.s("episode_run_time").toIntOrNull() ?: 0, o.s("releasedate").ifEmpty { o.s("release_date") }, o.s("country"), o.s("backdrop_path"),
            o.s("youtube_trailer"), o.s("mpaa_rating").ifEmpty { o.s("age") }, rating(o.s("rating")))
    }

    suspend fun episodes(xid: String): List<Episode> {
        val r = api("get_series_info", "&series_id=$xid") as? JsonObject ?: return emptyList()
        val lists: List<JsonObject> = when (val e = r["episodes"]) {
            is JsonObject -> e.values.flatMap { v -> arr(v) }
            is JsonArray -> e.flatMap { v -> if (v is JsonArray) arr(v) else listOfNotNull(v as? JsonObject) }
            else -> emptyList()
        }
        return lists.mapNotNull { o ->
            val x = o.s("id"); if (x.isEmpty()) return@mapNotNull null
            val i = o.obj("info"); val t = o.s("title")
            val secs = i.s("duration_secs").toIntOrNull() ?: 0
            Episode("${src.id}:e:$x", o.s("season").toIntOrNull() ?: 1, o.s("episode_num").toIntOrNull() ?: 0,
                t.replace(Regex("""^.*[Ss]\d{1,2}[\s._-]*[Ee]\d{1,3}[\s._-]*"""), "").ifEmpty { if (Regex("[Ss]\\d+[Ee]\\d+").containsMatchIn(t)) "" else t },
                "$base/series/${enc(src.user)}/${enc(src.pass)}/$x.${o.s("container_extension").ifEmpty { "mp4" }}",
                secs / 60, i.s("movie_image"), i.s("plot").ifEmpty { i.s("overview") }, rating(i.s("rating")))
        }.sortedWith(compareBy({ it.season }, { it.num }))
    }

    suspend fun epg(xid: String): List<Program> {
        val full = runCatching { listing(api("get_simple_data_table", "&stream_id=$xid")) }.getOrDefault(emptyList())
        return full.ifEmpty { listing(api("get_short_epg", "&stream_id=$xid&limit=12")) }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun listing(e: JsonElement): List<Program> = arr((e as? JsonObject)?.get("epg_listings") ?: JsonNull).mapNotNull { o ->
        fun b(k: String) = o.s(k).let { v -> runCatching { Base64.decode(v).decodeToString() }.getOrDefault(v) }
        val s = (o.s("start_timestamp").toLongOrNull() ?: return@mapNotNull null) * 1000
        val end = (o.s("stop_timestamp").toLongOrNull() ?: return@mapNotNull null) * 1000
        if (end <= s) null else Program(s, end, b("title").trim(), b("description").trim(), o.s("start"))
    }.distinctBy { it.start }.sortedBy { it.start }

    companion object {
        fun normalize(url: String): String {
            var u = url.trim().substringBefore("/player_api.php").substringBefore("/get.php").substringBefore("/xmltv.php").trimEnd('/')
            if (!u.startsWith("http")) u = "http://$u"
            return u
        }
        /** get.php?username=..&password=.. biçimindeki M3U adresleri aslında Xtream hesabıdır. */
        fun fromM3u(url: String): Triple<String, String, String>? {
            if ("/get.php" !in url) return null
            val q = url.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val u = q["username"]; val p = q["password"]
            return if (u.isNullOrEmpty() || p.isNullOrEmpty()) null else Triple(normalize(url), u, p)
        }
        fun enc(s: String): String = buildString {
            for (b in s.encodeToByteArray()) { val c = b.toInt() and 0xFF
                if (c < 128 && (c.toChar().isLetterOrDigit() || c.toChar() in "-_.~@")) append(c.toChar()) else append('%').append(c.toString(16).uppercase().padStart(2, '0')) }
        }
    }
}

/** Stalker / MAG portalı: canlı kanallar */
class Portal(private val src: Source, private val get: suspend (String, Map<String, String>) -> String) {
    private val root = src.url.trim().let { if (it.startsWith("http")) it else "http://$it" }.trimEnd('/').removeSuffix("/c")
    private var path = "$root/server/load.php"
    private var token = ""
    private fun headers() = buildMap {
        put("User-Agent", "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG200 stbapp ver: 2 rev: 250 Safari/533.3")
        put("Cookie", "mac=${Xtream.enc(src.mac.uppercase())}; stb_lang=en; timezone=Europe%2FIstanbul")
        if (token.isNotEmpty()) put("Authorization", "Bearer $token")
    }
    private suspend fun call(q: String): JsonElement? = (LooseJson.parseToJsonElement(get("$path?$q&JsHttpRequest=1-xml", headers())) as? JsonObject)?.get("js")

    suspend fun connect() {
        for (p in listOf("$root/server/load.php", "$root/portal.php", "$root/stalker_portal/server/load.php")) {
            path = p
            val t = runCatching { (call("type=stb&action=handshake&token=") as? JsonObject)?.s("token") }.getOrNull()
            if (!t.isNullOrEmpty()) { token = t; runCatching { call("type=stb&action=get_profile") }; return }
        }
        throw SourceException("login")
    }

    suspend fun catalog(): Catalog {
        connect()
        val g = arr(call("type=itv&action=get_genres") ?: JsonNull).associate { it.s("id") to it.s("title") }
        val list = arr((call("type=itv&action=get_all_channels") as? JsonObject)?.get("data") ?: JsonNull)
        return Catalog(list.mapIndexed { i, o ->
            val group = g[o.s("tv_genre_id")] ?: ""
            Channel("${src.id}:c:${o.s("id")}", src.id, o.s("number").toIntOrNull() ?: (i + 1), o.s("name"), o.s("logo").takeIf { it.startsWith("http") } ?: "", group,
                "", o.s("xmltv_id"), 0, o.s("cmd"), isAdult(group) || o.s("censored") == "1")
        })
    }

    suspend fun link(cmd: String): String {
        if (token.isEmpty()) connect()
        val r = (call("type=itv&action=create_link&cmd=${Xtream.enc(cmd)}") as? JsonObject)?.s("cmd") ?: ""
        return r.ifEmpty { cmd }.substringAfter(' ').ifEmpty { cmd }.let { if (it.startsWith("http")) it else cmd.substringAfter(' ') }
    }
}

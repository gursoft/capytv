package com.gursoft.capytv.data

private val ATTR = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
private val EPISODE = Regex("""^(.*?)[\s._-]*[Ss](\d{1,2})[\s._-]*[Ee](\d{1,3})(.*)$""")
private val YEAR = Regex("""[(\[]((?:19|20)\d{2})[)\]]""")
private val ADULT = Regex("""xxx|adult|yeti[sş]kin|\+18|18\+|porn""", RegexOption.IGNORE_CASE)
private val VOD_EXT = Regex("""\.(mp4|mkv|avi|m4v|mov|wmv|flv)(\?|$)""", RegexOption.IGNORE_CASE)

fun isAdult(group: String): Boolean = ADULT.containsMatchIn(group)
fun yearOf(name: String): String = YEAR.find(name)?.groupValues?.get(1) ?: ""

/** "TR | Son Vapur (2025) 4K" -> "Son Vapur" */
fun cleanTitle(name: String): String {
    var s = name.replace(Regex("""^\s*[|\[(]?[A-Z]{2,3}[|\])]?\s*[|:\-–]\s*"""), "")
    s = s.replace(YEAR, " ").replace(Regex("""\b(4K|UHD|FHD|HD|1080p|720p|HEVC|HDR|x26[45])\b""", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("""\s{2,}"""), " ").trim(' ', '-', '|', '.', '_')
    return s.ifEmpty { name.trim() }
}

object M3u {
    fun looksValid(text: String) = text.trimStart('\uFEFF', ' ', '\n', '\r').startsWith("#EXTM3U") || text.contains("#EXTINF")

    /** Listeyi kanal, film ve dizilere ayırır. */
    fun parse(text: String, src: String): Catalog {
        val channels = ArrayList<Channel>(); val movies = ArrayList<Movie>()
        val shows = LinkedHashMap<String, MutableList<Pair<Episode, Array<String>>>>()
        var epg = ""; var attrs: Map<String, String> = emptyMap(); var name = ""; var group = ""; var n = 0
        val ids = HashMap<String, Int>()
        fun unique(base: String): String { val c = ids[base] ?: 0; ids[base] = c + 1; return if (c == 0) base else "$base#$c" }
        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('\uFEFF')
            when {
                line.isEmpty() -> {}
                line.startsWith("#EXTM3U") -> epg = ATTR.findAll(line).firstOrNull { it.groupValues[1] in setOf("url-tvg", "x-tvg-url") }?.groupValues?.get(2)?.substringBefore(',') ?: ""
                line.startsWith("#EXTINF") -> {
                    attrs = ATTR.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
                    val afterAttrs = line.lastIndexOf('"').let { q -> if (q >= 0) line.substring(q + 1) else line }
                    name = afterAttrs.substringAfter(',', "").trim().ifEmpty { attrs["tvg-name"] ?: "" }
                    group = attrs["group-title"] ?: ""
                }
                line.startsWith("#EXTGRP:") -> if (group.isEmpty()) group = line.substringAfter(':').trim()
                line.startsWith("#") -> {}
                else -> {
                    if (name.isEmpty()) name = line.substringAfterLast('/').substringBefore('?')
                    val logo = attrs["tvg-logo"] ?: ""
                    val g = group.ifEmpty { "Diğer" }
                    val vod = line.contains("/movie/") || line.contains("/series/") || VOD_EXT.containsMatchIn(line)
                    val ep = if (vod) EPISODE.find(name) else null
                    if (ep != null) {
                        val show = cleanTitle(ep.groupValues[1])
                        val s = ep.groupValues[2].toInt(); val e = ep.groupValues[3].toInt()
                        val title = ep.groupValues[4].trim(' ', '-', '.', '_').ifEmpty { "" }
                        shows.getOrPut(show) { ArrayList() } += Episode(unique("$src:e:$show:$s:$e"), s, e, title, line, image = logo) to arrayOf(logo, g, name)
                    } else if (vod) {
                        movies += Movie(unique("$src:m:$name"), src, cleanTitle(name), logo, g, year = yearOf(name), added = n.toLong(), url = line, adult = isAdult(g))
                    } else {
                        n++
                        val num = attrs["tvg-chno"]?.toIntOrNull() ?: n
                        val days = (attrs["catchup-days"] ?: attrs["timeshift"])?.toIntOrNull() ?: 0
                        channels += Channel(unique("$src:c:" + (attrs["tvg-id"]?.takeIf { it.isNotEmpty() } ?: name)), src, num, name, logo, g, line,
                            attrs["tvg-id"]?.takeIf { it.isNotEmpty() } ?: attrs["tvg-name"] ?: name, if (attrs["catchup-source"].isNullOrEmpty()) 0 else days,
                            attrs["catchup-source"] ?: "", isAdult(g))
                    }
                    attrs = emptyMap(); name = ""; group = ""
                }
            }
        }
        val s = shows.entries.map { (title, list) ->
            Show("$src:s:$title", src, title, list.first().second[0], list.first().second[1], year = yearOf(list.first().second[2]),
                adult = isAdult(list.first().second[1]), episodes = list.map { it.first }.sortedWith(compareBy({ it.season }, { it.num })))
        }
        return Catalog(channels, movies, s, epg)
    }
}

private val TS_LIVE = Regex("^(https?://[^/?#]+)/(?:live/)?([^/?#]+)/([^/?#]+)/(\\d+)(?:\\.ts)?$", RegexOption.IGNORE_CASE)
/** "http://sunucu/kullanıcı/şifre/123(.ts)" biçimindeki canlı adresin HLS karşılığı; başka biçimde null */
fun hlsVariant(url: String): String? = TS_LIVE.find(url)?.destructured?.let { (host, user, pass, id) -> "$host/live/$user/$pass/$id.m3u8" }

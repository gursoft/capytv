package com.gursoft.capytv

import com.gursoft.capytv.core.Time
import com.gursoft.capytv.data.*
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.*

class ParserTest {
    private fun <T> run(block: suspend () -> T): T {
        var r: Result<T>? = null
        block.startCoroutine(Continuation(EmptyCoroutineContext) { r = it })
        return r!!.getOrThrow()
    }

    @Test fun m3u() {
        val c = M3u.parse("""#EXTM3U url-tvg="http://a/epg.xml.gz"
#EXTINF:-1 tvg-id="saha1.tr" tvg-logo="http://l/1.png" group-title="Spor, Canlı",Saha 1, HD
http://s/live/1.ts
#EXTINF:-1 group-title="Filmler",TR | Son Vapur (2025) 4K
http://s/movie/u/p/5.mkv
#EXTINF:-1 group-title="Diziler",Gece Vardiyası S02E04 Kırmızı Tabela
http://s/series/u/p/9.mp4
#EXTINF:-1 group-title="Diziler",Gece Vardiyası S01 E02
http://s/series/u/p/8.mp4
#EXTINF:-1 group-title="XXX",A
http://s/a.m3u8""", "x")
        assertEquals("http://a/epg.xml.gz", c.epgUrl)
        assertEquals(listOf("Saha 1, HD", "A"), c.channels.map { it.name })
        assertEquals("Spor, Canlı", c.channels[0].group); assertEquals("saha1.tr", c.channels[0].epg)
        assertTrue(c.channels[1].adult); assertFalse(c.channels[0].adult)
        assertEquals("Son Vapur", c.movies.single().name); assertEquals("2025", c.movies.single().year)
        val s = c.shows.single()
        assertEquals("Gece Vardiyası", s.name); assertEquals(listOf(1 to 2, 2 to 4), s.episodes.map { it.season to it.num })
        assertEquals("Kırmızı Tabela", s.episodes[1].title)
    }

    @Test fun titles() {
        assertEquals("Up", cleanTitle("EN - Up (2009)")); assertEquals("1917", cleanTitle("1917")); assertEquals("Dune: Part Two", cleanTitle("Dune: Part Two [2024] 4K"))
    }

    @Test fun time() {
        assertEquals(1767285000000, Time.utc(2026, 1, 1, 16, 30)); assertEquals(Time.utc(2026, 1, 1, 17, 30), Time.xmltv("20260101203000 +0300"))
        val p = Time.partsUtc(Time.utc(2024, 2, 29, 23, 59, 58)); assertEquals(listOf(2024, 2, 29, 23, 59, 58, 3), listOf(p.y, p.m, p.d, p.h, p.min, p.s, p.dow))
        assertEquals("1.05.20", Time.clock(3_920_000)); assertEquals("0.09", Time.clock(9_000))
    }

    @Test fun xmltv() {
        val x = """<tv><channel id="S1.tr"><display-name lang="tr">Saha 1</display-name></channel><channel id="z"><display-name>Z</display-name></channel>
<programme start="20260101200000 +0300" stop="20260101210000 +0300" channel="S1.tr"><title lang="tr">Kuzey &amp; Liman</title><desc><![CDATA[Maç]]></desc></programme>
<programme start="20260101200000 +0300" stop="20260101210000 +0300" channel="z"><title>Yok</title></programme></tv>"""
        for (size in listOf(1, 7, 64, 5000)) {
            val r = XmltvReader(setOf("saha 1"), 0, Long.MAX_VALUE); x.chunked(size).forEach(r::feed)
            assertEquals(setOf("saha 1"), r.programs.keys); val p = r.programs["saha 1"]!!.single()
            assertEquals("Kuzey & Liman", p.title); assertEquals("Maç", p.desc); assertEquals(Time.utc(2026, 1, 1, 17), p.start)
        }
    }

    @Test fun xtream() = run {
        val x = Xtream(Source("s", SourceType.Xtream, "a", "http://h:80/", "u", "p w")) { url ->
            assertTrue(url.startsWith("http://h:80/player_api.php?username=u&password=p%20w"))
            when (url.substringAfter("action=", "").substringBefore('&')) {
                "" -> """{"user_info":{"auth":1,"status":"Active","exp_date":"1800000000","max_connections":"2"}}"""
                "get_live_categories", "get_vod_categories", "get_series_categories" -> """[{"category_id":"1","category_name":"Spor"}]"""
                "get_live_streams" -> """[{"num":1,"name":"Saha","stream_id":77,"stream_icon":null,"epg_channel_id":null,"category_id":"1","tv_archive":1,"tv_archive_duration":"7"}]"""
                "get_vod_streams" -> """[{"name":"Film (2020)","stream_id":"5","rating":"7.8","added":"1700000000","container_extension":"mkv","category_id":1}]"""
                "get_series" -> """[{"name":"Dizi","series_id":3,"cover":"c","cast":"A B, C D","rating":8,"backdrop_path":["b1"],"releaseDate":"2021-05-05"}]"""
                "get_series_info" -> """{"episodes":{"1":[{"id":"9","episode_num":2,"season":1,"title":"Dizi - S01E02 - Kapı","container_extension":"mp4","info":{"duration_secs":2940}}],"2":[{"id":"10","episode_num":"1","season":2,"title":"x","info":[]}]}}"""
                "get_vod_info" -> """{"info":{"plot":"P","cast":"A B","duration_secs":6720,"rating":7.8,"backdrop_path":[]}}"""
                "get_simple_data_table" -> """{"epg_listings":[{"title":"TWHDpw==","description":"","start":"2026-01-01 20:00:00","start_timestamp":"1767286800","stop_timestamp":"1767290400"}]}"""
                else -> "[]"
            }
        }
        assertEquals(1800000000000, x.login().expires)
        val c = x.catalog()
        assertEquals(7, c.channels.single().archiveDays); assertEquals("Spor", c.channels[0].group); assertEquals("", c.channels[0].logo)
        assertEquals("http://h:80/movie/u/p%20w/5.mkv", c.movies.single().url); assertEquals(7.8, c.movies[0].rating)
        assertEquals(listOf("A B", "C D"), c.shows.single().info!!.cast); assertEquals("b1", c.shows[0].info!!.backdrop)
        val e = x.episodes("3"); assertEquals(listOf("Kapı", "x"), e.map { it.title }); assertEquals(49, e[0].minutes)
        assertEquals(112, x.movieInfo("5")!!.minutes); assertEquals("Maç", x.epg("77").single().title)
        assertEquals("http://h:80/timeshift/u/p%20w/60/2026-01-01:20-00/77.m3u8", x.archiveUrl("77", "2026-01-01 20:00:00", 60, "m3u8"))
        assertEquals(Triple("http://h:80", "a", "b"), Xtream.fromM3u("http://h:80/get.php?username=a&password=b&type=m3u_plus"))
    }

    @Test fun badLogin() {
        val x = Xtream(Source("s", SourceType.Xtream, "a", "h", "u", "p")) { """{"user_info":{"auth":0}}""" }
        assertEquals("login", assertFailsWith<SourceException> { run { x.login() } }.code)
    }
}

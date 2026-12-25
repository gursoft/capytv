package com.gursoft.capytv

import com.gursoft.capytv.data.hlsVariant
import kotlin.test.Test
import kotlin.test.assertEquals

class HlsTest {
    @Test fun variants() {
        val want = "http://a.tv:8080/live/u/p/12.m3u8"
        listOf("http://a.tv:8080/u/p/12", "http://a.tv:8080/u/p/12.ts", "http://a.tv:8080/live/u/p/12.ts").forEach { assertEquals(want, hlsVariant(it)) }
        listOf("http://a.tv/movie/u/p/12.mkv", "http://a.tv/live/u/p/12.m3u8", "http://a.tv/x.ts", "").forEach { assertEquals(null, hlsVariant(it)) }
    }
}

package com.gursoft.capytv

import com.gursoft.capytv.data.Source
import com.gursoft.capytv.data.SourceType
import kotlin.test.Test
import kotlin.test.assertEquals

class SourcesTest {
    private val all = listOf(Source("d", SourceType.Demo, "Örnek"), Source("a", SourceType.M3u, "A"), Source("b", SourceType.Xtream, "B"))
    @Test fun freeUsesDemoAndFirstOwnSource() = assertEquals(listOf("d", "a"), freeSources(all, false).map { it.id })
    @Test fun premiumUsesAll() = assertEquals(3, freeSources(all, true).size)
}

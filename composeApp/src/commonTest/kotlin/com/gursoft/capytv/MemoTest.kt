package com.gursoft.capytv

import com.gursoft.capytv.core.Memo
import kotlin.test.Test
import kotlin.test.assertEquals

class MemoTest {
    private var source = listOf(1, 2, 3); private var runs = 0
    private val doubled by Memo({ listOf(source) }) { runs++; source.map { it * 2 } }
    private val total by Memo({ listOf(doubled) }) { doubled.sum() }

    @Test fun recomputesOnlyWhenKeysChange() {
        assertEquals(12, total); assertEquals(12, total); assertEquals(1, runs)
        source = listOf(5); assertEquals(10, total); assertEquals(2, runs)
    }
}

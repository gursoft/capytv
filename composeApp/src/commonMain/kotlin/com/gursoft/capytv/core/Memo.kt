package com.gursoft.capytv.core

import kotlin.reflect.KProperty

/**
 * Anahtarları (kimlikçe) değişmedikçe sonucu yeniden hesaplamaz.
 * İç içe derivedStateOf iOS'ta "Reading a state that was created after the snapshot was taken"
 * hatasıyla çökebildiği için kullanılır. Durum okumaları [keys] içinde yapılır; ekranlar oradan izler.
 */
class Memo<T>(private val keys: () -> List<Any?>, private val calc: () -> T) {
    private class Entry<T>(val keys: List<Any?>, val value: T)
    private var last: Entry<T>? = null

    private fun same(a: Any?, b: Any?) = a === b || (a is Boolean && a == b)

    operator fun getValue(owner: Any?, property: KProperty<*>): T {
        val k = keys(); val e = last
        if (e != null && e.keys.size == k.size && k.indices.all { same(e.keys[it], k[it]) }) return e.value
        return calc().also { last = Entry(k, it) }
    }
}

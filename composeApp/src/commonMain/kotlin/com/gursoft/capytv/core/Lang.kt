package com.gursoft.capytv.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Metinler kullanıldıkları yerde iki dilde durur: t("Türkçe", "English"). */
object Lang {
    var current by mutableStateOf("tr")
    fun apply(setting: String, system: String) {
        current = if (setting.ifEmpty { system.lowercase().take(2) } == "tr") "tr" else "en"
    }
}

fun t(tr: String, en: String): String = if (Lang.current == "tr") tr else en

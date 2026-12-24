package com.gursoft.capytv.data

import com.gursoft.capytv.core.Time

/** Yayın akışı dosyası parça parça beslenir; yalnız istenen kanallar ve günler tutulur. */
class XmltvReader(private val wanted: Set<String>, private val from: Long, private val to: Long) {
    /** Anahtar: küçük harfle kanal kimliği ya da adı */
    val programs = HashMap<String, MutableList<Program>>()
    private val alias = HashMap<String, MutableSet<String>>()
    private val buf = StringBuilder()

    fun feed(chunk: String) {
        buf.append(chunk)
        var at = 0
        while (true) {
            val p = buf.indexOf("<programme", at); val c = buf.indexOf("<channel", at)
            val isProgram = p >= 0 && (c < 0 || p < c)
            val s = if (isProgram) p else c
            if (s < 0) { at = maxOf(at, buf.length - 12); break }
            val close = if (isProgram) "</programme>" else "</channel>"
            val e = buf.indexOf(close, s)
            if (e < 0) { at = s; break }
            val el = buf.substring(s, e)
            if (isProgram) program(el) else channel(el)
            at = e + close.length
        }
        if (at > 0) { val rest = buf.substring(at); buf.clear(); buf.append(rest) }
    }

    private fun channel(el: String) {
        val id = attr(el, "id")?.lowercase() ?: return
        var i = 0
        while (true) {
            val a = el.indexOf("<display-name", i); if (a < 0) break
            val b = el.indexOf('>', a); val c = el.indexOf("</display-name>", a); if (b < 0 || c < b) break
            val n = unescape(el.substring(b + 1, c)).trim().lowercase()
            if (n in wanted && n != id) alias.getOrPut(id) { HashSet() } += n
            i = c + 5
        }
    }

    private fun program(el: String) {
        val id = unescape(attr(el, "channel") ?: return).lowercase()
        val keys = (alias[id] ?: emptySet()) + if (id in wanted) setOf(id) else emptySet()
        if (keys.isEmpty()) return
        val start = Time.xmltv(attr(el, "start") ?: return) ?: return
        val end = attr(el, "stop")?.let(Time::xmltv) ?: (start + Time.HOUR)
        if (end < from || start > to || end <= start) return
        val p = Program(start, end, text(el, "title"), text(el, "desc"))
        for (k in keys) programs.getOrPut(k) { ArrayList() } += p
    }

    private fun attr(el: String, name: String): String? {
        val a = el.indexOf(" $name=\""); if (a < 0) return null
        val s = a + name.length + 3; val e = el.indexOf('"', s)
        return if (e < 0) null else el.substring(s, e)
    }

    private fun text(el: String, tag: String): String {
        val a = el.indexOf("<$tag"); if (a < 0) return ""
        val b = el.indexOf('>', a); val c = el.indexOf("</$tag>", a)
        return if (b < 0 || c <= b) "" else unescape(el.substring(b + 1, c).removePrefix("<![CDATA[").removeSuffix("]]>")).trim()
    }
}

fun unescape(s: String): String {
    if ('&' !in s) return s
    return s.replace(Regex("&#(x?)([0-9a-fA-F]+);")) { m ->
        m.groupValues[2].toIntOrNull(if (m.groupValues[1].isEmpty()) 10 else 16)?.takeIf { it in 1..0xFFFF }?.toChar()?.toString() ?: ""
    }.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
}

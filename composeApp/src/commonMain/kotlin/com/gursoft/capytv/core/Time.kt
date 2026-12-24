package com.gursoft.capytv.core

/** Takvim hesabı: ek kitaplık gerekmesin diye burada. Bütün anlar epoch milisaniyedir. */
object Time {
    const val MIN = 60_000L
    const val HOUR = 3_600_000L
    const val DAY = 86_400_000L

    /** Verilen anda yerel saatin UTC'den farkı (saniye); platform başlangıçta doldurur. */
    var offsetSeconds: (Long) -> Int = { 0 }

    data class Parts(val y: Int, val m: Int, val d: Int, val h: Int, val min: Int, val s: Int, /** 0 = Pazartesi */ val dow: Int)

    fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
        val y = if (m <= 2) y0 - 1 else y0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468
    }

    fun utc(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0, s: Int = 0): Long =
        (daysFromCivil(y, m, d) * 86400 + h * 3600 + min * 60 + s) * 1000

    fun partsUtc(ms: Long): Parts {
        val days = ms.floorDiv(DAY)
        val rest = (ms.mod(DAY) / 1000).toInt()
        val z = days + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400).toInt() + if (m <= 2) 1 else 0
        return Parts(y, m, d, rest / 3600, rest / 60 % 60, rest % 60, (days + 3).mod(7L).toInt())
    }

    fun parts(ms: Long): Parts = partsUtc(ms + offsetSeconds(ms) * 1000L)
    fun dayStart(ms: Long): Long { val o = offsetSeconds(ms) * 1000L; return (ms + o).floorDiv(DAY) * DAY - o }
    fun dayKey(ms: Long): String = parts(ms).let { "${it.y}-${p2(it.m)}-${p2(it.d)}" }
    fun hm(ms: Long): String = parts(ms).let { "${p2(it.h)}.${p2(it.min)}" }

    fun p2(n: Int) = n.toString().padStart(2, '0')

    /** 1.05.20 ya da 41.07 */
    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s / 60 % 60).toInt(); val x = (s % 60).toInt()
        return if (h > 0) "$h.${p2(m)}.${p2(x)}" else "$m.${p2(x)}"
    }

    /** XMLTV: 20260101203000 +0300 */
    fun xmltv(s: String): Long? {
        val t = s.trim()
        if (t.length < 12) return null
        fun n(a: Int, b: Int) = t.substring(a, b).toIntOrNull()
        val base = utc(n(0, 4) ?: return null, n(4, 6) ?: return null, n(6, 8) ?: return null, n(8, 10) ?: return null, n(10, 12) ?: return null,
            if (t.length >= 14) n(12, 14) ?: 0 else 0)
        val z = t.drop(14).trim()
        if (z.length < 5 || (z[0] != '+' && z[0] != '-')) return base
        val off = ((z.substring(1, 3).toIntOrNull() ?: 0) * 60 + (z.substring(3, 5).toIntOrNull() ?: 0)) * MIN
        return if (z[0] == '+') base - off else base + off
    }
}

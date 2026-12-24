package com.gursoft.capytv.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import okio.FileSystem
import okio.GzipSource
import okio.Path.Companion.toPath
import okio.Source as OkSource
import okio.SYSTEM
import okio.buffer
import okio.use

const val AGENT = "CapyTV/1.0"

class Net {
    val client = HttpClient {
        expectSuccess = true
        install(HttpTimeout) { connectTimeoutMillis = 20_000; requestTimeoutMillis = 180_000; socketTimeoutMillis = 40_000 }
    }

    suspend fun text(url: String, headers: Map<String, String> = emptyMap()): String = guard {
        client.get(url) {
            if ("User-Agent" !in headers) header("User-Agent", AGENT)
            headers.forEach { (k, v) -> header(k, v) }
        }.bodyAsText()
    }

    /** Akışı dosyaya ekler; keep false dönünce durur. */
    suspend fun stream(url: String, path: String, append: Boolean, keep: (Long) -> Boolean): Long = guard {
        client.prepareGet(url) {
            header("User-Agent", AGENT)
            timeout { requestTimeoutMillis = Long.MAX_VALUE }
        }.execute { r ->
            val ch = r.bodyAsChannel(); val fs = FileSystem.SYSTEM; val p = path.toPath()
            val sink = (if (append) fs.appendingSink(p) else fs.sink(p)).buffer()
            var total = 0L
            sink.use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = ch.readAvailable(buf, 0, buf.size)
                    if (n < 0) break
                    out.write(buf, 0, n); total += n
                    if (!keep(total)) break
                }
            }
            total
        }
    }

    private suspend fun <T> guard(block: suspend () -> T): T = try { block() } catch (e: CancellationException) { throw e }
    catch (e: SourceException) { throw e }
    catch (e: ResponseException) { throw SourceException(if (e.response.status.value in 401..403) "login" else "server") }
    catch (e: Throwable) { throw SourceException("network") }
}

object Files {
    private val fs = FileSystem.SYSTEM
    fun read(path: String): String? = runCatching { fs.read(path.toPath()) { readUtf8() } }.getOrNull()
    fun write(path: String, text: String) { runCatching {
        val tmp = "$path.tmp".toPath(); fs.write(tmp) { writeUtf8(text) }; fs.atomicMove(tmp, path.toPath()) } }
    fun delete(path: String) { runCatching { fs.delete(path.toPath()) } }
    fun size(path: String): Long = runCatching { fs.metadata(path.toPath()).size }.getOrNull() ?: 0
    fun exists(path: String) = runCatching { fs.exists(path.toPath()) }.getOrDefault(false)

    /** Düz ya da gzip'li dosyayı UTF-8 parçalar hâlinde okur. */
    fun chunks(path: String, on: (String) -> Unit) {
        val p = path.toPath()
        val gz = fs.source(p).buffer().use { it.request(2) && it.readByte() == 0x1f.toByte() && it.readByte() == 0x8b.toByte() }
        val raw: OkSource = if (gz) GzipSource(fs.source(p)) else fs.source(p)
        raw.buffer().use { s ->
            var rest = ByteArray(0); val buf = ByteArray(256 * 1024)
            while (true) {
                val n = s.read(buf, 0, buf.size); if (n < 0) break
                val all = rest + buf.copyOf(n)
                // Çok baytlı bir harf parçanın sonunda bölünmesin
                var cut = all.size; var back = 0
                while (back < 4 && cut - back > 0) {
                    val b = all[cut - back - 1].toInt() and 0xFF; back++
                    if (b < 0x80) break
                    if (b >= 0xC0) { val need = if (b >= 0xF0) 4 else if (b >= 0xE0) 3 else 2; if (need > back) cut -= back; break }
                }
                on(all.decodeToString(0, cut)); rest = all.copyOfRange(cut, all.size)
            }
            if (rest.isNotEmpty()) on(rest.decodeToString())
        }
    }
}

/** HLS canlı yayını parça parça tek .ts dosyasına yazar. */
suspend fun recordHls(net: Net, url: String, path: String, keep: () -> Boolean, wrote: (Long) -> Unit) {
    fun resolve(base: String, ref: String) = when {
        ref.startsWith("http") -> ref
        ref.startsWith("/") -> base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/') + ref
        else -> base.substringBefore('?').substringBeforeLast('/') + "/" + ref
    }
    var list = url
    val first = net.text(url)
    if ("#EXT-X-STREAM-INF" in first) {
        val lines = first.lines(); var best = -1L
        lines.forEachIndexed { i, l -> if (l.startsWith("#EXT-X-STREAM-INF")) {
            val bw = Regex("BANDWIDTH=(\\d+)").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0
            val u = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
            if (u != null && bw > best) { best = bw; list = resolve(url, u.trim()) } } }
    }
    val seen = LinkedHashSet<String>(); var total = 0L
    while (keep()) {
        val body = net.text(list)
        if ("METHOD=AES-128" in body || "METHOD=SAMPLE-AES" in body) throw SourceException("encrypted")
        val segs = body.lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { resolve(list, it.trim()) }
        val fresh = if (seen.isEmpty()) segs.takeLast(3) else segs.filter { it !in seen }
        seen += segs
        for (s in fresh) { if (!keep()) break; total += net.stream(s, path, true) { true }; wrote(total) }
        if ("#EXT-X-ENDLIST" in body) break
        kotlinx.coroutines.delay(if (fresh.isEmpty()) 2500 else 1000)
    }
}

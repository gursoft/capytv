package com.gursoft.capytv

import androidx.compose.runtime.*
import com.gursoft.capytv.core.*
import com.gursoft.capytv.data.*
import com.gursoft.capytv.player.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.encodeToString
import kotlin.random.Random

sealed interface Screen {
    data object Welcome : Screen
    data object AddSource : Screen
    data object Sources : Screen
    data object Profiles : Screen
    class Pin(val title: String, val note: String, /** true: yeni PIN belirle */ val create: Boolean, val then: () -> Unit) : Screen
    data object Tabs : Screen
    data class MovieInfo(val id: String) : Screen
    data class ShowInfo(val id: String) : Screen
    data class Person(val name: String) : Screen
    data object Play : Screen
    data object Multi : Screen
    data object Search : Screen
    data object Sports : Screen
    data object Continue : Screen
    data object Remote : Screen
    data object Settings : Screen
    data object Parental : Screen
    data object StreamTest : Screen
    data object Groups : Screen
    data object Alerts : Screen
    data object About : Screen
    data object Premium : Screen
}

class PlayItem(
    val kind: Kind, val id: String, val title: String, val sub: String, val image: String, val urls: List<String>, val live: Boolean, val startMs: Long = 0,
    val channel: Channel? = null, val movie: Movie? = null, val show: Show? = null, val episode: Episode? = null, val program: Program? = null, val parent: String = "",
)

private val SPORT = Regex("spor|sport|futbol|football|bein|maç|match|basket|tenis|tennis|f1|motor|nba|uefa|lig", RegexOption.IGNORE_CASE)
private val KIDS = Regex("çocuk|cocuk|kids|child|cartoon|çizgi|cizgi|aile|family|anim|disney|bebek|junior", RegexOption.IGNORE_CASE)

/** Premium yoksa örnek içerik ve eklenen ilk kaynak */
fun freeSources(all: List<Source>, premium: Boolean): List<Source> {
    if (premium) return all
    val own = all.firstOrNull { it.type != SourceType.Demo }
    return all.filter { it.type == SourceType.Demo || it.id == own?.id }
}

class AppState(val p: Platform) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val net = Net()
    private val stateFile = "${p.dataDir}/state.json"
    var saved by mutableStateOf(Files.read(stateFile)?.let { runCatching { LooseJson.decodeFromString<Saved>(it) }.getOrNull() } ?: Saved())
        private set
    val catalogs = mutableStateMapOf<String, Catalog>()
    val epg = mutableStateMapOf<String, List<Program>>()
    var ready by mutableStateOf(false); private set
    var now by mutableStateOf(p.now()); private set
    /** Kaynak kimliği -> "" (sürüyor) ya da hata kodu */
    val sync = mutableStateMapOf<String, String>()
    var toast by mutableStateOf<String?>(null)

    val stack = mutableStateListOf<Screen>()
    var tab by mutableStateOf(0)
    var libraryTab by mutableStateOf(0)
    var filmsShow by mutableStateOf(false)
    var filmsGroup by mutableStateOf("")
    private var unlockedUntil = 0L

    init {
        Time.offsetSeconds = p::offsetSeconds
        Lang.apply(saved.settings.lang, p.systemLanguage())
        stack += when { saved.sources.isEmpty() -> Screen.Welcome; saved.profiles.size > 1 -> Screen.Profiles; else -> Screen.Tabs }
        scope.launch {
            for (s in saved.sources) {
                val c = withContext(Dispatchers.Default) { Files.read(file(s.id))?.let { runCatching { LooseJson.decodeFromString<Catalog>(it) }.getOrNull() } }
                if (c != null) catalogs[s.id] = c
            }
            ready = true
            for (s in saved.sources) if (catalogs[s.id] == null || (saved.settings.autoRefresh && now - s.synced > 20 * Time.HOUR)) refresh(s.id) else loadXmltv(s)
        }
        scope.launch { while (true) { tick(); delay(500) } }
    }

    /* ---------- Kalıcı durum ---------- */
    private var saveJob: Job? = null
    fun update(change: (Saved) -> Saved) {
        saved = change(saved)
        saveJob?.cancel()
        saveJob = scope.launch { delay(400); val s = saved; withContext(Dispatchers.Default) { Files.write(stateFile, LooseJson.encodeToString(s)) } }
    }
    val settings get() = saved.settings
    fun settings(change: (Settings) -> Settings) = update { it.copy(settings = change(it.settings)) }
    val profile: Profile get() = saved.profiles.firstOrNull { it.id == saved.active } ?: saved.profiles.firstOrNull() ?: Profile("main", t("Ben", "Me"), "tuz")
    val mine: ProfileData get() = saved.data[profile.id] ?: ProfileData()
    fun mine(change: (ProfileData) -> ProfileData) { val id = profile.id; update { it.copy(data = it.data + (id to change(it.data[id] ?: ProfileData()))) } }
    private fun file(src: String) = "${p.dataDir}/cat_$src.json"

    /* ---------- Gezinme ---------- */
    val top: Screen get() = stack.last()
    fun open(s: Screen) {
        if (stack.last() == s) return
        // Küçük pencere yoksa oynatıcıdan başka sayfaya geçince yayın arkada gizlice sürmesin
        if (!premium && top == Screen.Play && s != Screen.StreamTest && s !is Screen.Pin) { fullscreen(false); player.pause() }
        stack += s
    }
    fun back() { if (stack.size > 1) { if (stack.last() == Screen.Play) leavePlayer(); stack.removeAt(stack.lastIndex) } }
    fun home(t: Int = 0) { if (top == Screen.Play) leavePlayer(); stack.clear(); stack += Screen.Tabs; tab = t }
    fun say(s: String) { toast = s; scope.launch { delay(2600); if (toast == s) toast = null } }

    /* ---------- Premium ---------- */
    val premium: Boolean get() = saved.premium
    /** Premium yoksa tarifeleri açar. */
    fun withPremium(go: () -> Unit) { if (premium) go() else open(Screen.Premium) }
    /** Ücretsiz sürümde kendi listelerinden ilki (ve örnek içerik) kullanılır. */
    val activeSources: List<Source> get() = freeSources(saved.sources, premium)
    val canAddSource: Boolean get() = premium || saved.sources.none { it.type != SourceType.Demo }
    fun addSourcePage() { if (canAddSource) open(Screen.AddSource) else open(Screen.Premium) }
    fun openRemote() = withPremium { open(Screen.Remote) }
    fun cast() = withPremium { p.showCast() }
    fun openMulti() = withPremium { if (item != null) stop(); if (top == Screen.Play) stack.removeAt(stack.lastIndex); open(Screen.Multi) }

    /* ---------- Kaynaklar ---------- */
    fun newId() = p.now().toString(36) + Random.nextInt(1296).toString(36)

    /** Kaynağı ekler ve kanallarını indirir; hata kodu ya da null döner. */
    suspend fun addSource(input: Source, text: String? = null): String? {
        var s = input.copy(id = newId())
        if (s.type == SourceType.M3u) Xtream.fromM3u(s.url)?.let { (b, u, pw) -> s = s.copy(type = SourceType.Xtream, url = b, user = u, pass = pw) }
        return try {
            val (src, cat) = fetch(s, text)
            if (cat.channels.isEmpty() && cat.movies.isEmpty() && cat.shows.isEmpty()) return "empty"
            store(src, cat); null
        } catch (e: SourceException) { e.code } catch (e: CancellationException) { throw e } catch (e: Exception) { "format" }
    }

    private suspend fun fetch(s: Source, text: String? = null): Pair<Source, Catalog> = withContext(Dispatchers.Default) {
        when (s.type) {
            SourceType.Xtream -> Xtream(s) { net.text(it) }.let { it.login() to it.catalog() }
            SourceType.M3u, SourceType.File -> {
                val body = text ?: if (s.type == SourceType.File) Files.read("${p.dataDir}/${s.url.substringAfterLast('/')}") ?: throw SourceException("empty") else net.text(s.url)
                if (!M3u.looksValid(body)) throw SourceException("format")
                s to M3u.parse(body, s.id)
            }
            SourceType.Portal -> s to portal(s).catalog()
            SourceType.Demo -> s to Demo.catalog(s.id)
        }
    }
    private fun portal(s: Source) = Portal(s) { u, h -> net.text(u, h) }

    private suspend fun store(s: Source, c: Catalog) {
        val done = s.copy(synced = p.now(), channels = c.channels.size, movies = c.movies.size, shows = c.shows.size)
        // Önceden alınmış film bilgileri yenilemede kaybolmasın
        val old = catalogs[s.id]?.movies?.filter { it.info != null }?.associate { it.id to it.info }.orEmpty()
        val merged = if (old.isEmpty()) c else c.copy(movies = c.movies.map { m -> old[m.id]?.let { m.copy(info = it) } ?: m })
        catalogs[s.id] = merged
        update { st -> st.copy(sources = if (st.sources.any { it.id == s.id }) st.sources.map { if (it.id == s.id) done else it } else st.sources + done,
            profiles = st.profiles.ifEmpty { listOf(Profile("main", t("Ben", "Me"), "tuz")) }, active = st.active.ifEmpty { "main" }) }
        saveCatalog(s.id); loadXmltv(done)
    }
    private fun saveCatalog(id: String) { val c = catalogs[id] ?: return; scope.launch(Dispatchers.Default) { Files.write(file(id), LooseJson.encodeToString(c)) } }

    fun refresh(id: String) {
        val s = saved.sources.firstOrNull { it.id == id } ?: return
        if (sync[id] == "") return
        sync[id] = ""
        scope.launch {
            try { val (a, c) = fetch(s); store(a, c); sync.remove(id) } catch (e: SourceException) { sync[id] = e.code } catch (e: Exception) { sync[id] = "format" }
        }
    }
    fun removeSource(id: String) {
        catalogs.remove(id); sync.remove(id); Files.delete(file(id)); epg.keys.filter { it.startsWith("$id:") }.forEach(epg::remove)
        update { it.copy(sources = it.sources.filter { s -> s.id != id }) }
        if (saved.sources.isEmpty()) { stack.clear(); stack += Screen.Welcome }
    }
    fun errorText(code: String) = when (code) {
        "login" -> t("Kullanıcı adı, şifre veya MAC adresi kabul edilmedi.", "The username, password or MAC address was rejected.")
        "expired" -> t("Bu hesabın süresi dolmuş ya da kapatılmış.", "This account has expired or been disabled.")
        "network" -> t("Sunucuya ulaşılamadı. Adresi ve internet bağlantını kontrol et.", "Couldn't reach the server. Check the address and your connection.")
        "server" -> t("Sunucu hata verdi. Biraz sonra yeniden dene.", "The server returned an error. Try again shortly.")
        "address" -> t("Bu adreste bir Xtream sunucusu bulunamadı.", "No Xtream server was found at this address.")
        "empty" -> t("Listede kanal ya da film yok.", "The list has no channels or movies.")
        else -> t("Dosya okunamadı. Geçerli bir M3U listesi olmalı.", "Couldn't read the file. It must be a valid M3U list.")
    }

    /* ---------- İçerik ---------- */
    private fun allowed(group: String, adult: Boolean): Boolean =
        group !in settings.hiddenGroups && !(adult && (settings.hideAdult || profile.kids)) && (!profile.kids || !kidsOnly || KIDS.containsMatchIn(group))
    /** İçeriği değiştirebilen her şey: kaynaklar, listeler, gizli gruplar, profil */
    private fun contentKeys() = listOf(saved.sources, saved.premium, catalogs.toMap(), settings.hiddenGroups, settings.hideAdult, saved.profiles, saved.active)
    /** Çocuk profili: listede çocuk grubu varsa yalnız onlar görünür */
    private val kidsOnly by Memo({ contentKeys() }) { profile.kids && catalogs.values.any { c -> c.channels.any { KIDS.containsMatchIn(it.group) } || c.movies.any { KIDS.containsMatchIn(it.group) } } }
    val channels by Memo({ contentKeys() }) { activeSources.flatMap { catalogs[it.id]?.channels ?: emptyList() }.filter { allowed(it.group, it.adult) } }
    val movies by Memo({ contentKeys() }) { activeSources.flatMap { catalogs[it.id]?.movies ?: emptyList() }.filter { allowed(it.group, it.adult) } }
    val shows by Memo({ contentKeys() }) { activeSources.flatMap { catalogs[it.id]?.shows ?: emptyList() }.filter { allowed(it.group, it.adult) } }
    private val channelIndex by Memo({ listOf(channels) }) { channels.associateBy { it.id } }
    private val movieIndex by Memo({ listOf(movies) }) { movies.associateBy { it.id } }
    private val showIndex by Memo({ listOf(shows) }) { shows.associateBy { it.id } }
    fun channel(id: String) = channelIndex[id]
    fun movie(id: String) = movieIndex[id]
    fun show(id: String) = showIndex[id]
    val channelGroups by Memo({ listOf(channels) }) { channels.map { it.group }.filter { it.isNotEmpty() }.distinct() }
    val movieGroups by Memo({ listOf(movies) }) { movies.map { it.group }.filter { it.isNotEmpty() }.distinct() }
    val showGroups by Memo({ listOf(shows) }) { shows.map { it.group }.filter { it.isNotEmpty() }.distinct() }
    val allGroups by Memo({ listOf(catalogs.toMap()) }) { catalogs.values.flatMap { c -> c.channels.map { it.group } + c.movies.map { it.group } + c.shows.map { it.group } }.filter { it.isNotEmpty() }.distinct().sorted() }
    val favorites by Memo({ listOf(mine.favorites, channels) }) { mine.favorites.mapNotNull { channelIndex[it] } }
    val continuing by Memo({ listOf(mine.history) }) { mine.history.filter { it.unfinished } }
    val freshMovies by Memo({ listOf(movies) }) { movies.sortedByDescending { it.added }.take(20) }
    val freshShows by Memo({ listOf(shows) }) { shows.sortedByDescending { it.added }.take(20) }
    val topMovies by Memo({ listOf(movies) }) { movies.filter { it.rating > 0 }.sortedByDescending { it.rating }.take(10) }
    val topShows by Memo({ listOf(shows) }) { shows.filter { it.rating > 0 }.sortedByDescending { it.rating }.take(9) }
    val sportChannels by Memo({ listOf(channels) }) { channels.filter { SPORT.containsMatchIn(it.group) || SPORT.containsMatchIn(it.name) } }
    /** Son izlenen yapım ve ona benzeyenler */
    val because by Memo({ listOf(mine.history, movies, shows) }) {
        val h = mine.history.firstOrNull { it.kind == Kind.Movie || it.kind == Kind.Episode } ?: return@Memo null
        val sim = if (h.kind == Kind.Movie) movieIndex[h.id]?.let(::similarMovies)?.map { it as Any } else showIndex[h.parent]?.let(::similarShows)?.map { it as Any }
        if (sim.isNullOrEmpty()) null else h.title to sim
    }

    private fun score(g1: String, i1: Info?, y1: String, g2: String, i2: Info?, y2: String): Int {
        var s = if (g1.isNotEmpty() && g1 == g2) 3 else 0
        if (i1 != null && i2 != null) {
            s += 4 * i1.cast.count { it in i2.cast }
            if (i1.director.isNotEmpty() && i1.director == i2.director) s += 5
            val a = splitNames(i1.genre.lowercase()); s += 3 * splitNames(i2.genre.lowercase()).count { it in a }
        }
        val a = y1.toIntOrNull(); val b = y2.toIntOrNull()
        if (s > 0 && a != null && b != null && kotlin.math.abs(a - b) <= 4) s += 1
        return s
    }
    fun similarMovies(m: Movie): List<Movie> = movies.asSequence().filter { it.id != m.id }.map { it to score(m.group, m.info, m.year, it.group, it.info, it.year) }
        .filter { it.second > 0 }.sortedWith(compareByDescending<Pair<Movie, Int>> { it.second }.thenByDescending { it.first.rating }).take(12).map { it.first }.toList()
    fun similarShows(m: Show): List<Show> = shows.asSequence().filter { it.id != m.id }.map { it to score(m.group, m.info, m.year, it.group, it.info, it.year) }
        .filter { it.second > 0 }.sortedWith(compareByDescending<Pair<Show, Int>> { it.second }.thenByDescending { it.first.rating }).take(12).map { it.first }.toList()
    fun moviesWith(name: String) = movies.filter { name in (it.info?.cast ?: emptyList()) || it.info?.director == name }
    fun showsWith(name: String) = shows.filter { name in (it.info?.cast ?: emptyList()) || it.info?.director == name }

    /** Film sayfası açılınca bilgileri sunucudan alır ve saklar. */
    suspend fun loadInfo(m: Movie, force: Boolean = false) {
        if ((m.info != null && !force) || m.xid.isEmpty()) return
        val s = saved.sources.firstOrNull { it.id == m.src && it.type == SourceType.Xtream } ?: return
        val i = runCatching { withContext(Dispatchers.Default) { Xtream(s) { net.text(it) }.movieInfo(m.xid) } }.getOrNull() ?: return
        val c = catalogs[m.src] ?: return
        catalogs[m.src] = c.copy(movies = c.movies.map { if (it.id == m.id) it.copy(info = i, rating = if (it.rating > 0) it.rating else i.rating) else it })
        saveCatalog(m.src)
    }
    private val episodeCache = mutableStateMapOf<String, List<Episode>>()
    fun episodes(s: Show): List<Episode>? = s.episodes.ifEmpty { episodeCache[s.id] }
    suspend fun loadEpisodes(s: Show): Boolean {
        if (episodes(s) != null) return true
        val src = saved.sources.firstOrNull { it.id == s.src && it.type == SourceType.Xtream } ?: return false
        val e = runCatching { withContext(Dispatchers.Default) { Xtream(src) { net.text(it) }.episodes(s.xid) } }.getOrNull() ?: return false
        episodeCache[s.id] = e; return true
    }

    /* ---------- Favori, liste, puan ---------- */
    fun toggleFavorite(id: String) = mine { it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id) }
    fun toggleList(id: String) { val add = id !in mine.list; mine { it.copy(list = if (add) listOf(id) + it.list else it.list - id) }; say(if (add) t("Listene eklendi", "Added to your list") else t("Listenden çıkarıldı", "Removed from your list")) }
    fun rate(id: String, v: Int) = mine { it.copy(ratings = if (v == 0) it.ratings - id else it.ratings + (id to v)) }
    fun forget(id: String) = mine { it.copy(history = it.history.filter { h -> h.id != id }) }
    fun progress(id: String) = mine.history.firstOrNull { it.id == id }

    /* ---------- Yayın akışı ---------- */
    private val epgGate = Semaphore(3)
    private val epgAt = HashMap<String, Long>()
    fun programs(c: Channel): List<Program> = epg[c.id] ?: emptyList()
    private val shift get() = settings.epgShift * Time.HOUR
    fun current(c: Channel): Program? = programs(c).firstOrNull { it.start + shift <= now && it.end + shift > now }?.let { it.copy(start = it.start + shift, end = it.end + shift) }
    fun next(c: Channel): Program? = programs(c).firstOrNull { it.start + shift > now }?.let { it.copy(start = it.start + shift, end = it.end + shift) }
    fun day(c: Channel, start: Long, end: Long) = programs(c).map { if (shift == 0L) it else it.copy(start = it.start + shift, end = it.end + shift) }.filter { it.end > start && it.start < end }

    suspend fun ensureEpg(c: Channel) {
        val at = epgAt[c.id]; if (at != null && now - at < 2 * Time.HOUR) return
        epgAt[c.id] = now
        val s = saved.sources.firstOrNull { it.id == c.src } ?: return
        when (s.type) {
            SourceType.Demo -> epg[c.id] = Demo.programs(c, now)
            SourceType.Xtream -> epgGate.withPermit {
                val l = runCatching { withContext(Dispatchers.Default) { Xtream(s) { net.text(it) }.epg(c.xid) } }.getOrNull()
                if (l == null) epgAt.remove(c.id) else if (l.isNotEmpty()) epg[c.id] = l
            }
            else -> {}
        }
    }
    private fun loadXmltv(s: Source) {
        if (s.type != SourceType.M3u && s.type != SourceType.File && s.epg.isEmpty()) return
        val c = catalogs[s.id] ?: return
        val url = s.epg.ifEmpty { c.epgUrl }; if (url.isEmpty()) return
        scope.launch {
            val path = "${p.dataDir}/epg_${s.id}.xml"
            val byKey = HashMap<String, MutableList<String>>()
            for (ch in c.channels) for (k in setOf(ch.epg.lowercase(), ch.name.lowercase())) if (k.isNotEmpty()) byKey.getOrPut(k) { ArrayList() } += ch.id
            val found = runCatching { withContext(Dispatchers.Default) {
                if (!Files.exists(path) || now - (s.synced) < 5 * Time.MIN) net.stream(url, path, false) { true }
                val r = XmltvReader(byKey.keys, now - 2 * Time.DAY, now + 3 * Time.DAY); Files.chunks(path, r::feed)
                r.programs.mapValues { (_, v) -> v.distinctBy { it.start }.sortedBy { it.start } }
            } }.getOrNull() ?: return@launch
            for ((k, v) in found) for (id in byKey[k].orEmpty()) epg[id] = v
        }
    }

    /* ---------- Oynatma ---------- */
    private var playerOrNull: Player? = null
    val player: Player get() = playerOrNull ?: p.createPlayer().also { playerOrNull = it; it.subStyle(settings.subSize, SUB_COLORS[settings.subColor]) }
    var item by mutableStateOf<PlayItem?>(null); private set
    var snap by mutableStateOf(PlayerSnap()); private set
    var full by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var retryIn by mutableStateOf(0); private set
    var rate by mutableStateOf(1f); private set
    var sleepAt by mutableStateOf(0L)
    var sleepEnd by mutableStateOf(false)
    val speed = mutableStateListOf<Float>()
    private var urlIndex = 0; private var tries = 0; private var lastSave = 0L; private var minuteAt = 0L; private var jumpTo = 0L; private var loadedAt = 0L; private var played = false

    fun fullscreen(on: Boolean) { if (full != on) { full = on; p.fullscreen(on) } }
    fun leavePlayer() { saveProgress(); fullscreen(false); if (tab != 1 || item?.live != true) stop() }
    /** Aşağı ok: ekran kapanır, yayın küçük pencerede sürer. */
    fun minimize() {
        val i = item
        if (i == null || failed || !premium || !settings.pipDown || (tab == 1 && i.live)) { back(); return }
        saveProgress(); fullscreen(false)
        if (player.pip()) pipWait = p.now() + 2_000 else closePlayPage()
    }
    private var pipWait = 0L
    private fun closePlayPage() { pipWait = 0; if (top == Screen.Play && stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Küçük pencereden oynatıcıya döner. */
    fun showPlayer() { if (item == null) return; if (Screen.Play in stack) { while (top != Screen.Play) stack.removeAt(stack.lastIndex) } else stack += Screen.Play }
    /** Uygulama içi küçük oynatıcı görünsün mü */
    val mini: Boolean get() = premium && item != null && !snap.pip && !failed && when (val s = top) { Screen.Play, Screen.Multi, Screen.StreamTest, Screen.Premium, is Screen.Pin -> false; Screen.Tabs -> !(tab == 1 && item?.live == true); else -> s != Screen.Welcome }
    /** Android küçük penceresinde yalnız görüntü çizilir */
    var pipWindow by mutableStateOf(false)
    fun pipLeave(on: Boolean) { settings { it.copy(pipLeave = on) }; player.pipAuto(on && premium) }
    fun stop() { pipWait = 0; saveProgress(); playerOrNull?.stop(); item = null; snap = PlayerSnap(); failed = false; retryIn = 0; p.keepAwake(false); speed.clear() }

    /** PIN, yaş ve süre sınırlarından geçirip açar. */
    private fun gate(adult: Boolean, title: String, go: () -> Unit) {
        val pr = profile
        val h = Time.parts(now).h
        val today = Time.dayKey(now); val used = if (mine.watchedDay == today) mine.watchedMinutes else 0
        when {
            pr.kids && pr.curfew > 0 && (h >= pr.curfew || h < 6) -> { say(t("Bu profil bu saatte kapalı.", "This profile is closed at this hour.")) }
            pr.kids && pr.dailyMinutes in 1..used -> { say(t("Bugünkü izleme süresi doldu.", "Today's watch time is used up.")) }
            adult && settings.pin.isNotEmpty() && now > unlockedUntil -> open(Screen.Pin(title, t("Bu içerik kilitli. Ebeveyn PIN'ini gir.", "This title is locked. Enter the parental PIN."), false) { unlockedUntil = now + 2 * Time.HOUR; go() })
            else -> go()
        }
    }
    private fun start(i: PlayItem, screen: Boolean) {
        saveProgress(); item = i; urlIndex = 0; tries = 0; failed = false; retryIn = 0; rate = 1f; speed.clear(); jumpTo = i.startMs; played = false
        load(); if (screen) open(Screen.Play)
    }
    private fun load(at: Long = jumpTo) {
        val i = item ?: return
        val url = i.urls.getOrNull(urlIndex) ?: return
        loadedAt = p.now(); snap = PlayerSnap(buffering = true)
        player.load(PlayRequest(url, i.live, at, i.title, i.sub, i.image, background = settings.background, autoPip = premium && settings.pipLeave))
        player.airplay(premium); player.fill(settings.fill); p.keepAwake(true)
    }
    fun retry() { urlIndex = 0; tries = 0; failed = false; retryIn = 0; jumpTo = if (item?.live == true) 0 else snap.pos; load() }
    fun nextUrl() { val n = item?.urls?.size ?: return; if (n > 1) { urlIndex = (urlIndex + 1) % n; failed = false; retryIn = 0; tries = 0; load() } }

    fun playChannel(c: Channel, screen: Boolean = true) = gate(c.adult, c.name) {
        if (item?.channel?.id == c.id && item?.live == true && item?.program == null) { if (screen) open(Screen.Play); return@gate }
        scope.launch {
            ensureEpgSoon(c)
            // iPhone küçük pencereye yalnız HLS alır: TS adresli kanalın önce HLS karşılığı denenir
            val hls = if (p.isIos && c.src !in noHls) hlsVariant(c.url) else null
            val urls = listOfNotNull(hls) + liveUrls(c); if (urls.isEmpty()) { say(t("Kanal bağlantısı alınamadı", "Couldn't get the channel link")); return@launch }
            start(PlayItem(Kind.Channel, c.id, c.name, current(c)?.title ?: c.group, c.logo, urls, true, channel = c), screen)
            mine { it.copy(recent = (listOf(c.id) + it.recent).distinct().take(20)) }
        }
    }
    /** HLS vermediği görülen kaynaklar: bu açılışta bir daha denenmez */
    private val noHls = HashSet<String>()
    private fun ensureEpgSoon(c: Channel) { scope.launch { ensureEpg(c) } }
    suspend fun liveUrls(c: Channel): List<String> {
        val s = saved.sources.firstOrNull { it.id == c.src } ?: return emptyList()
        return when (s.type) {
            SourceType.Xtream -> Xtream(s) { "" }.let { listOf(it.liveUrl(c.xid, "m3u8"), it.liveUrl(c.xid, "ts")) }
            SourceType.Portal -> runCatching { listOf(withContext(Dispatchers.Default) { portal(s).link(c.xid) }) }.getOrDefault(emptyList())
            else -> listOf(c.url)
        }
    }
    fun canCatchUp(c: Channel, pr: Program) = c.archiveDays > 0 && pr.start < now && pr.start > now - c.archiveDays * Time.DAY
    fun playCatchUp(c: Channel, pr: Program) = withPremium { gate(c.adult, c.name) {
        val s = saved.sources.firstOrNull { it.id == c.src } ?: return@gate
        val min = ((pr.end - pr.start) / Time.MIN).toInt() + 5; val start = pr.start - shift
        val urls = if (s.type == SourceType.Xtream) {
            val raw = pr.raw.ifEmpty { Time.partsUtc(start).let { "${it.y}-${Time.p2(it.m)}-${Time.p2(it.d)} ${Time.p2(it.h)}:${Time.p2(it.min)}:00" } }
            Xtream(s) { "" }.let { listOf(it.archiveUrl(c.xid, raw, min, "m3u8"), it.archiveUrl(c.xid, raw, min, "ts")) }
        } else listOf(c.xid.replace("{utc}", "${start / 1000}").replace("\${start}", "${start / 1000}").replace("{start}", "${start / 1000}").replace("{duration}", "${min * 60}")
            .replace("{lutc}", "${now / 1000}").replace("\${end}", "${(pr.end - shift) / 1000}").replace("{end}", "${(pr.end - shift) / 1000}").let { if (it.startsWith("http")) it else c.url + it })
        start(PlayItem(Kind.Recording, "${c.id}@${pr.start}", pr.title, "${c.name}, ${Time.hm(pr.start)}", c.logo, urls, false, progress("${c.id}@${pr.start}")?.pos ?: 0, channel = c, program = pr), true)
    } }
    private fun local(id: String) = saved.downloads.firstOrNull { it.id == id && it.done }?.let { "${p.mediaDir}/${it.file}" }?.takeIf(Files::exists)
    fun playMovie(m: Movie, fromStart: Boolean = false) = gate(m.adult, m.name) {
        val h = progress(m.id)
        start(PlayItem(Kind.Movie, m.id, m.name, listOf(m.year, m.info?.genre ?: m.group).filter { it.isNotEmpty() }.joinToString(", "), m.poster, listOfNotNull(local(m.id), m.url), false,
            if (fromStart || h == null || !h.unfinished) 0 else h.pos, movie = m), true)
    }
    fun playEpisode(s: Show, e: Episode, fromStart: Boolean = false, screen: Boolean = true) = gate(s.adult, s.name) {
        val h = progress(e.id)
        start(PlayItem(Kind.Episode, e.id, s.name, episodeLabel(e), e.image.ifEmpty { s.poster }, listOfNotNull(local(e.id), e.url), false,
            if (fromStart || h == null || !h.unfinished) 0 else h.pos, show = s, episode = e, parent = s.id), screen)
    }
    fun episodeLabel(e: Episode) = t("${e.season}. sezon ${e.num}. bölüm", "Season ${e.season} episode ${e.num}") + if (e.title.isEmpty()) "" else ", ${e.title}"
    fun playRecording(r: Recording) = start(PlayItem(Kind.Recording, r.id, r.title, r.channelName, "", listOf("${p.mediaDir}/${r.file}"), false, progress(r.id)?.pos ?: 0, parent = r.id), true)
    fun playDownload(d: Download) {
        val m = movie(d.id); if (m != null) return playMovie(m)
        start(PlayItem(d.kind, d.id, d.title, d.sub, d.image, listOf("${p.mediaDir}/${d.file}"), false, progress(d.id)?.pos ?: 0, parent = d.parent), true)
    }
    /** Yarım kalan satırı kaldığı yerden açar. */
    fun resume(h: Progress, fromStart: Boolean = false) {
        when (h.kind) {
            Kind.Movie -> movie(h.id)?.let { playMovie(it, fromStart) } ?: say(t("Bu film artık listende yok", "This movie is no longer in your list"))
            Kind.Episode -> scope.launch {
                val s = show(h.parent); if (s != null) loadEpisodes(s)
                val e = s?.let(::episodes)?.firstOrNull { it.id == h.id }
                if (s != null && e != null) playEpisode(s, e, fromStart) else say(t("Bölüm bilgisi alınamadı", "Couldn't load the episode"))
            }
            Kind.Recording -> saved.recordings.firstOrNull { it.id == h.id }?.let(::playRecording) ?: run {
                val c = channel(h.id.substringBeforeLast('@')); val st = h.id.substringAfterLast('@').toLongOrNull()
                if (c != null && st != null) scope.launch { ensureEpg(c); day(c, st, st + 1).firstOrNull()?.let { playCatchUp(c, it) } ?: say(t("Arşiv süresi dolmuş", "No longer in the archive")) }
            }
            Kind.Channel -> channel(h.id)?.let { playChannel(it) }
        }
    }
    fun nextEpisode(): Episode? { val i = item ?: return null; val l = i.show?.let(::episodes) ?: return null; return l.getOrNull(l.indexOfFirst { it.id == i.id } + 1)?.takeIf { l.any { e -> e.id == i.id } } }
    fun zap(step: Int) { val c = item?.channel ?: return; val l = channels.filter { it.group == c.group }; val k = l.indexOfFirst { it.id == c.id }; if (k >= 0 && l.size > 1) playChannel(l[(k + step + l.size) % l.size], false) }
    fun toggle() { if (snap.playing || snap.buffering) player.pause() else player.play() }
    fun seek(ms: Long) { player.seek(if (snap.dur > 0) ms.coerceIn(0, snap.dur) else ms.coerceAtLeast(0)) }
    fun rate(v: Float) { rate = v; player.rate(v) }
    fun subtitleStyle(size: Int, color: Int) { settings { it.copy(subSize = size, subColor = color) }; player.subStyle(size, SUB_COLORS[color]) }

    private fun saveProgress() {
        val i = item ?: return
        if (i.live || i.kind == Kind.Channel || snap.pos < 5_000 || snap.dur <= 0) return
        val h = Progress(i.id, i.kind, i.title, i.sub, i.image, snap.pos, snap.dur, now, i.parent)
        mine { it.copy(history = (listOf(h) + it.history.filter { x -> x.id != h.id }).take(200)) }
    }

    private var iconChecked = false
    /** Ana ekran simgesini Premium durumuna ve ayara uydurur. Satın alma penceresi kapansın diye az bekler. */
    fun syncIcon() { scope.launch { delay(1500); p.goldIcon(premium && settings.goldIcon) } }
    fun setPremium(on: Boolean) { update { it.copy(premium = on) }; playerOrNull?.let { it.airplay(on); it.pipAuto(on && settings.pipLeave) } }
    private fun tick() {
        val now = p.now()
        if (now - this.now > 5_000) this.now = now
        val pre = p.premium(); if (pre >= 0) { val change = (pre == 1) != saved.premium; if (change) setPremium(pre == 1); if (change || !iconChecked) { iconChecked = true; syncIcon() } }
        val i = item
        if (i != null) {
            val s = player.snap(); snap = s
            if (pipWait > 0 && (s.pip || now > pipWait)) closePlayPage()
            when (player.pipEvent()) { 1 -> showPlayer(); 2 -> if (top != Screen.Play) { stop(); return } }
            if (s.playing && s.pos > 0 || s.width > 0) { played = true; if (urlIndex == 1) i.channel?.let { if (hlsVariant(it.url) == i.urls[0]) noHls += it.src } }
            if (s.bitrate > 0 && now / 500 % 2 == 0L) { speed += s.bitrate / 1_000_000f; if (speed.size > 30) speed.removeAt(0) }
            val stuck = !played && now - loadedAt > 25_000
            if ((s.error.isNotEmpty() || stuck) && !failed) {
                val at = if (i.live) 0 else maxOf(s.pos, jumpTo); jumpTo = at
                when {
                    urlIndex + 1 < i.urls.size -> { urlIndex++; load(at) }
                    tries < 3 -> { tries++; failed = true; retryIn = 4 + tries * 4; minuteAt = now }
                    else -> { failed = true; retryIn = 0 }
                }
                if (failed) player.stop()
            } else if (failed && retryIn > 0 && now - minuteAt >= 1000) { minuteAt = now; retryIn--; if (retryIn == 0) { failed = false; urlIndex = 0; load() } }
            if (!failed && s.playing && now - lastSave > 5_000) {
                lastSave = now; saveProgress()
            }
            if (s.playing && now - watchAt > Time.MIN) {
                watchAt = now; val d = Time.dayKey(now)
                mine { it.copy(watchedDay = d, watchedMinutes = if (it.watchedDay == d) it.watchedMinutes + 1 else 1) }
                val pr = profile; if (pr.kids && pr.dailyMinutes in 1..mine.watchedMinutes) { say(t("Bugünkü izleme süresi doldu.", "Today's watch time is used up.")); if (top == Screen.Play) back() else stop() }
            }
            if (s.ended && !i.live) {
                val n = nextEpisode(); val sh = i.show
                forget(i.id)
                if (sleepEnd) { sleepEnd = false; if (top == Screen.Play) back() else stop() }
                else if (n != null && sh != null) { item = null; playEpisode(sh, n, true, top == Screen.Play) } else if (top == Screen.Play) back() else stop()
            }
            if (sleepAt in 1..now) { sleepAt = 0; if (top == Screen.Play) back(); stop() }
        }
        pollJobs()
    }
    private var watchAt = 0L; private var jobsAt = 0L

    /* ---------- Hatırlatma, kayıt, indirme ---------- */
    private val recorders = HashMap<String, Job>()
    fun reminder(c: Channel, pr: Program) = saved.reminders.firstOrNull { it.channel == c.id && it.start == pr.start }
    fun toggleReminder(c: Channel, pr: Program) {
        val old = reminder(c, pr)
        if (old != null) { p.unschedule(old.id); update { it.copy(reminders = it.reminders - old) }; return }
        val r = Reminder(Random.nextInt(1, Int.MAX_VALUE), c.id, c.name, pr.title, pr.start, pr.end)
        update { it.copy(reminders = (it.reminders + r).sortedBy { x -> x.start }) }
        scope.launch {
            if (p.requestNotifications()) p.schedule(r.id, pr.title, t("5 dakika sonra ${c.name} kanalında", "In 5 minutes on ${c.name}"), maxOf(pr.start - 5 * Time.MIN, now + 2000))
            else say(t("Bildirim izni kapalı, hatırlatma yalnız uygulamada görünür", "Notifications are off, the reminder only shows in the app"))
        }
    }
    fun recording(c: Channel, pr: Program) = saved.recordings.firstOrNull { it.channel == c.id && it.start == pr.start && it.status != RecStatus.Failed }
    fun toggleRecording(c: Channel, pr: Program) {
        val old = recording(c, pr)
        if (old != null) { if (old.status == RecStatus.Running) stopRecording(old) else if (old.status == RecStatus.Planned) removeRecording(old); return }
        if (!premium) { open(Screen.Premium); return }
        val id = newId(); val r = Recording("r$id", c.id, c.name, pr.title, pr.start, pr.end, file = "rec_$id.ts")
        update { it.copy(recordings = listOf(r) + it.recordings) }
        say(if (pr.start <= now) t("Kayıt başladı", "Recording started") else t("Kayıt planlandı. O saatte uygulama açık olmalı.", "Recording planned. The app must be open at that time."))
        if (pr.start > now + Time.MIN) scope.launch { if (p.requestNotifications()) p.schedule(r.id.hashCode(), t("Kayıt birazdan başlıyor", "Recording starts soon"), t("${pr.title} için CapyTV'yi aç", "Open CapyTV to record ${pr.title}"), pr.start - Time.MIN) }
    }
    fun recordNow(c: Channel) = toggleRecording(c, current(c) ?: Program(now, now + Time.HOUR, c.name))
    private fun setRecording(id: String, f: (Recording) -> Recording) = update { it.copy(recordings = it.recordings.map { r -> if (r.id == id) f(r) else r }) }
    fun stopRecording(r: Recording) { recorders.remove(r.id)?.cancel(); finishRecording(r.id) }
    private fun finishRecording(id: String) { val r = saved.recordings.firstOrNull { it.id == id } ?: return; val n = Files.size("${p.mediaDir}/${r.file}"); setRecording(id) { it.copy(status = if (n > 200_000) RecStatus.Done else RecStatus.Failed, bytes = n) } }
    fun removeRecording(r: Recording) { recorders.remove(r.id)?.cancel(); p.unschedule(r.id.hashCode()); Files.delete("${p.mediaDir}/${r.file}"); forget(r.id); update { it.copy(recordings = it.recordings.filter { x -> x.id != r.id }) } }
    private fun runRecording(r: Recording) {
        val c = channel(r.channel) ?: return
        setRecording(r.id) { it.copy(status = RecStatus.Running) }
        recorders[r.id] = scope.launch {
            val path = "${p.mediaDir}/${r.file}"; val keep = { p.now() < r.end + 2 * Time.MIN && isActive }
            var fails = 0
            while (keep() && fails < 5) {
                try {
                    val u = liveUrls(c); val url = u.lastOrNull() ?: throw SourceException("network")
                    withContext(Dispatchers.Default) { if (".m3u8" in url) recordHls(net, url, path, keep) {} else net.stream(url, path, true) { keep() } }
                } catch (e: CancellationException) { throw e } catch (e: Exception) { fails++ }
                delay(1500)
            }
            recorders.remove(r.id); finishRecording(r.id)
        }
    }

    fun download(id: String) = saved.downloads.firstOrNull { it.id == id }
    fun startDownload(m: Movie) = startDownload(Download(m.id, Kind.Movie, m.name, m.year, m.poster, "dl_${newId()}.${ext(m.url)}"), m.url)
    fun startDownload(s: Show, e: Episode) = startDownload(Download(e.id, Kind.Episode, s.name, episodeLabel(e), e.image.ifEmpty { s.poster }, "dl_${newId()}.${ext(e.url)}", parent = s.id), e.url)
    private fun ext(u: String) = u.substringBefore('?').substringAfterLast('.', "mp4").take(4).ifEmpty { "mp4" }
    private fun startDownload(d: Download, url: String) {
        if (".m3u8" in url) return say(t("Bu yayın türü indirilemiyor", "This stream type can't be downloaded"))
        if (download(d.id) != null) return
        if (!premium) return open(Screen.Premium)
        update { it.copy(downloads = listOf(d) + it.downloads) }
        p.startDownload(d.id, url, "${p.mediaDir}/${d.file}", d.title); say(t("İndiriliyor", "Downloading"))
    }
    fun removeDownload(d: Download) { p.cancelDownload(d.id); Files.delete("${p.mediaDir}/${d.file}"); update { it.copy(downloads = it.downloads.filter { x -> x.id != d.id }) } }
    val usedBytes get() = saved.downloads.sumOf { it.bytes } + saved.recordings.sumOf { it.bytes }

    private fun pollJobs() {
        val now = p.now()
        if (now - jobsAt < 1000) return
        jobsAt = now
        if (saved.downloads.any { !it.done && !it.failed }) {
            val st = p.downloads().associateBy { it.id }
            val next = saved.downloads.map { d -> val s = st[d.id]
                if (d.done || s == null) d else when (s.state) { 1 -> d.copy(done = true, progress = 1f, bytes = maxOf(s.bytes, Files.size("${p.mediaDir}/${d.file}"))); 2 -> d.copy(failed = true)
                    else -> d.copy(progress = if (s.total > 0) s.bytes.toFloat() / s.total else 0f, bytes = s.bytes) } }
            if (next != saved.downloads) update { it.copy(downloads = next) }
        }
        if (!ready) return
        for (r in saved.recordings) {
            if (r.id in recorders) continue
            if (r.status == RecStatus.Running) { if (now < r.end) runRecording(r) else finishRecording(r.id) }
            else if (r.status == RecStatus.Planned) { if (now > r.end) setRecording(r.id) { it.copy(status = RecStatus.Failed) } else if (now >= r.start) runRecording(r) }
        }
        val due = saved.reminders.firstOrNull { it.start <= now }
        if (due != null) { if (now - due.start < 5 * Time.MIN) say(t("Başladı: ${due.title}, ${due.channelName}", "Now on: ${due.title}, ${due.channelName}")); update { it.copy(reminders = it.reminders - due) } }
    }

    /* ---------- Profil ve PIN ---------- */
    fun hash(pin: String): String { var h = 1469598103934665603uL; for (c in "capytv:$pin") { h = h xor c.code.toULong(); h *= 1099511628211uL }; return h.toString(16) }
    fun checkPin(pin: String) = hash(pin) == settings.pin
    fun choose(pr: Profile) {
        if (profileLocked(pr)) { open(Screen.Premium); return }
        val go = { if (item != null) stop(); update { it.copy(active = pr.id) }; home() }
        val leaving = saved.profiles.firstOrNull { it.id == saved.active }?.kids == true && !pr.kids
        if (settings.pin.isNotEmpty() && (pr.locked || leaving)) open(Screen.Pin(pr.name, t("Bu profil için PIN'i gir.", "Enter the PIN for this profile."), false, go)) else go()
    }
    /** Yetişkin alanları (ayarlar, ebeveyn) çocuk profilinden PIN ister. */
    fun guarded(go: () -> Unit) { if (settings.pin.isNotEmpty() && profile.kids) open(Screen.Pin(t("Ayarlar kilitli", "Settings are locked"), t("Ebeveyn PIN'ini gir.", "Enter the parental PIN."), false, go)) else go() }
    fun saveProfile(pr: Profile) = update { it.copy(profiles = if (it.profiles.any { x -> x.id == pr.id }) it.profiles.map { x -> if (x.id == pr.id) pr else x } else it.profiles + pr) }
    fun removeProfile(id: String) = update { if (it.profiles.size < 2) it else it.copy(profiles = it.profiles.filter { x -> x.id != id }, data = it.data - id, active = if (it.active == id) it.profiles.first { x -> x.id != id }.id else it.active) }

    val canAddProfile: Boolean get() = premium || saved.profiles.isEmpty()
    /** Ücretsiz sürümde yalnız ilk profil açılır. */
    fun profileLocked(pr: Profile) = !premium && pr.id != saved.profiles.firstOrNull()?.id

    companion object { val SUB_COLORS = listOf(0xFFFFFF, 0xFFE066, 0x9FDCFF) }
}

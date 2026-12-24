package com.gursoft.capytv.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.gursoft.capytv.*
import com.gursoft.capytv.core.*
import com.gursoft.capytv.data.*
import com.gursoft.capytv.player.*
import com.gursoft.capytv.ui.*
import com.gursoft.capytv.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
@Composable
fun Films(app: AppState) {
    val series = app.filmsShow; val group = app.filmsGroup; var sort by rememberSaveable { mutableStateOf(0) }
    val groups = if (series) app.showGroups else app.movieGroups
    val list: List<Any> = remember(series, group, sort, app.movies, app.shows) {
        if (series) app.shows.filter { group.isEmpty() || it.group == group }.let { l -> when (sort) { 0 -> l.sortedByDescending { it.added }; 1 -> l.sortedByDescending { it.rating }; else -> l.sortedBy { it.name.lowercase() } } }
        else app.movies.filter { group.isEmpty() || it.group == group }.let { l -> when (sort) { 0 -> l.sortedByDescending { it.added }; 1 -> l.sortedByDescending { it.rating }; else -> l.sortedBy { it.name.lowercase() } } }
    }
    Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(54.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(18.dp)) { listOf(t("Filmler", "Movies"), t("Diziler", "Series")).forEachIndexed { i, s -> Box(Modifier.heightIn(min = 48.dp).tap { app.filmsShow = i == 1; app.filmsGroup = "" }.semantics { selected = series == (i == 1) }, Alignment.Center) { Title(s, 38, color = if (series == (i == 1)) C.sil else Color(0xFF8D6B73)) } } }
            IconBtn(I.search, t("Ara", "Search")) { app.open(Screen.Search) }; Spacer(Modifier.width(8.dp)); LogoMark(30.dp)
        }
        val grid = rememberSaveable(series, group, sort, saver = LazyGridState.Saver) { LazyGridState() }
        ChipRow { item { Chip(t("Hepsi", "All"), group.isEmpty()) { app.filmsGroup = "" } }; items(groups) { g -> Chip(g, group == g) { app.filmsGroup = g } } }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), grid, contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, navSpace() + 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) { Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Txt(if (series) t("${list.size} dizi", "${list.size} series") else t("${list.size} film", "${list.size} movies"), 15, 400, C.mut)
                Row(Modifier.heightIn(min = 44.dp).tap { sort = (sort + 1) % 3 }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Txt(listOf(t("En yeni", "Newest"), t("Puan", "Rating"), t("Ada göre", "By name"))[sort], 15, 600); Ic(I.down, 18.dp) } } }
            items(list) { AnyPoster(app, it, Modifier.fillMaxWidth()) }
            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty(if (series) t("Dizi yok", "No series") else t("Film yok", "No movies"), t("Eklediğin kaynakta bu türden içerik bulunmuyor.", "The source you added has none of this type.")) }
        }
    }
}

@Composable
private fun Backdrop(url: String, seed: String, group: String, h: Dp) {
    Glow(Modifier.fillMaxWidth().padding(top = h * .6f).height(h), .5f) { Pic(url, seed, group, Modifier.fillMaxSize()) }
    Pic(url, seed, group, Modifier.fillMaxWidth().height(h).fadeBottom())
    Box(Modifier.fillMaxWidth().height(120.dp).background(fade(Color(0xA616070C), Color.Transparent)))
}
private val dark = Color(0x8C16070C)

@Composable
private fun DetailTop(app: AppState, actions: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    IconBtn(I.back, t("Geri", "Back"), bg = dark, onClick = app::back); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions(); LogoMark(32.dp) } }

@Composable
fun RatingCard(app: AppState, id: String, rating: Double) {
    var open by remember { mutableStateOf(false) }; val mine = app.mine.ratings[id] ?: 0
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xDB2A1119)).padding(start = 16.dp, end = 6.dp).height(64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (rating > 0) { Ic(I.star, 28.dp, C.gold, true); Title(score(rating), 40) }
        Column(Modifier.weight(1f)) { Txt(if (rating > 0) t("İzleyici puanı", "Viewer rating") else t("Puan bilgisi yok", "No rating yet"), 15, 700); Txt(t("Yayın listenden", "From your playlist"), 13, 400, C.mut) }
        Box(Modifier.height(48.dp).tap { open = !open }.padding(horizontal = 12.dp), Alignment.Center) { Txt(if (mine > 0) t("Puanın $mine", "Your rating $mine") else t("Puan ver", "Rate it"), 15, 700) }
    }
    AnimatedVisibility(open) { Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp)) { (1..10).chunked(5).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { r.forEach { n ->
        Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (n == mine) C.sil else C.s2).tap { app.rate(id, if (n == mine) 0 else n); open = false }, Alignment.Center) { Txt("$n", 15, 700, if (n == mine) C.ink else C.sil) } } } } } }
}

@Composable
fun Cast(app: AppState, names: List<String>, edge: Boolean = true) = LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = if (edge) 20.dp else 0.dp)) {
    items(names) { n -> Column(Modifier.width(84.dp).tap(n) { app.open(Screen.Person(n)) }, horizontalAlignment = Alignment.CenterHorizontally) { Face(n, 72.dp); Txt(n, 13, 600, modifier = Modifier.padding(top = 6.dp), lines = 2, align = TextAlign.Center, lh = 1.2f) } }
}
@Composable
fun Face(n: String, size: Dp) { val cs = listOf(0xFF8C1C38, 0xFF23568F, 0xFF4B6B35, 0xFF5A3A9A, 0xFF9A5A1C, 0xFF146C7C); Box(Modifier.size(size).background(Color(cs[kotlin.math.abs(n.hashCode() % cs.size)]), CircleShape), Alignment.Center) { Title(n.split(' ').filter { it.isNotEmpty() }.let { (it.firstOrNull()?.take(1) ?: "") + (if (it.size > 1) it.last().take(1) else "") }.uppercase(), (size.value * .4f).toInt()) } }

@Composable
private fun Facts(l: List<Pair<String, String>>) = Column(Modifier.padding(horizontal = 20.dp)) { l.filter { it.second.isNotBlank() }.forEach { (k, v) -> Row(Modifier.padding(vertical = 7.dp), Arrangement.spacedBy(12.dp)) { Txt(k, 15, 400, C.mut, Modifier.width(100.dp)); Txt(v, 15, 500, modifier = Modifier.weight(1f)) } } }

@Composable
private fun Grid3(items: List<Any>, app: AppState) = Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) { items.chunked(3).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { AnyPoster(app, it, Modifier.weight(1f)) }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }

@Composable
fun MovieDetail(app: AppState, id: String) {
    val m = app.movie(id) ?: return Page(t("Film bulunamadı", "Movie not found"), app::back) { item { Empty(t("Bu film artık listende yok", "This movie is no longer in your list"), t("Kaynağın içeriği değişmiş olabilir.", "Your source may have changed.")) } }
    var loading by remember(id) { mutableStateOf(m.info == null && m.xid.isNotEmpty()) }; val scope = rememberCoroutineScope()
    LaunchedEffect(id) { app.loadInfo(m); loading = false }
    val i = m.info; val h = app.progress(id)?.takeIf { it.unfinished }; val dl = app.download(id); val img = i?.backdrop?.ifEmpty { m.poster } ?: m.poster
    val similar = remember(m, app.movies) { app.similarMovies(m) }
    LazyColumn(Modifier.fillMaxSize().background(C.ground), contentPadding = PaddingValues(bottom = 40.dp + bottomInset())) {
        item { Box { Backdrop(img, m.name, m.group, 440.dp)
            Column { DetailTop(app) { IconBtn(I.cast, t("Televizyona yansıt", "Cast to TV"), bg = dark) { app.open(Screen.Remote) }; IconBtn(if (id in app.mine.list) I.check else I.plus, t("Listem", "My list"), bg = dark) { app.toggleList(id) } }
                Spacer(Modifier.height(210.dp))
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Title(m.name, if (m.name.length > 20) 46 else 66, lines = 3)
                    Txt(listOf(m.year, i?.genre?.ifEmpty { m.group } ?: m.group, i?.minutes?.takeIf { it > 0 }?.let(::dur) ?: "", i?.age ?: "").filter { it.isNotEmpty() }.joinToString(", "), 15, 400, C.soft, Modifier.padding(top = 8.dp, bottom = 14.dp))
                    RatingCard(app, id, if (m.rating > 0) m.rating else i?.rating ?: 0.0)
                    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                        Btn(if (h != null) t("${Time.clock(h.pos)} konumundan sürdür", "Resume at ${Time.clock(h.pos)}") else t("Filmi izle", "Play movie"), Modifier.weight(1.8f), I.play) { app.playMovie(m) }
                        Btn(when { dl == null -> t("İndir", "Save"); dl.done -> t("İndi", "Saved"); dl.failed -> t("Olmadı", "Failed"); else -> "%${(dl.progress * 100).toInt()}" }, Modifier.weight(1f), if (dl?.done == true) I.check else I.dl, false) { if (dl == null) app.startDownload(m) else if (dl.failed) { app.removeDownload(dl); app.startDownload(m) } else { app.libraryTab = 2; app.home(4) } }
                    }
                    if (h != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Bar(h.fraction, Modifier.weight(1f)); Txt(left(h.dur - h.pos), 14, 400, C.soft); Box(Modifier.heightIn(min = 44.dp).tap { app.playMovie(m, true) }, Alignment.Center) { Txt(t("Baştan başla", "Start over"), 14, 600) } }
                }
            } } }
        if (loading) item { Row(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Spinner(22.dp); Txt(t("Film bilgileri alınıyor", "Loading movie details"), 15, 400, C.soft) } }
        if (!i?.plot.isNullOrEmpty()) item { Txt(i!!.plot, 16, modifier = Modifier.padding(20.dp, 14.dp, 20.dp, 0.dp), lh = 1.5f) }
        if (!i?.cast.isNullOrEmpty()) item { Section(t("Oyuncular", "Cast"), Modifier.padding(top = 16.dp)) { Cast(app, i!!.cast) } }
        if (similar.isNotEmpty()) item { Section(t("Benzer filmler", "More like this"), Modifier.padding(top = 18.dp)) { Grid3(similar.take(6), app) } }
        if (!i?.trailer.isNullOrEmpty()) item { Btn(t("Fragmanı aç", "Open trailer"), Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp).fillMaxWidth(), I.film, false) { app.p.openUrl(i!!.trailer.let { if (it.startsWith("http")) it else "https://www.youtube.com/watch?v=$it" }) } }
        item { Section(t("Künye", "About"), Modifier.padding(top = 18.dp)) { Facts(listOf(t("Yönetmen", "Director") to (i?.director ?: ""), t("Tür", "Genre") to (i?.genre ?: m.group), t("Vizyon", "Release") to (i?.release ?: m.year), t("Ülke", "Country") to (i?.country ?: ""), t("Kategori", "Category") to m.group)) }
            if (m.xid.isNotEmpty()) Row(Modifier.padding(20.dp, 6.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(t("Bilgiler yayın listenden geliyor", "Details come from your playlist"), 13, 400, C.mut, Modifier.weight(1f)); Box(Modifier.heightIn(min = 44.dp).tap { if (!loading) { loading = true; scope.launch { app.loadInfo(m, true); loading = false } } }, Alignment.Center) { Txt(t("Yenile", "Refresh"), 14, 600) } } }
    }
}

@Composable
fun ShowDetail(app: AppState, id: String) {
    val s = app.show(id) ?: return Page(t("Dizi bulunamadı", "Series not found"), app::back) { item { Empty(t("Bu dizi artık listende yok", "This series is no longer in your list"), t("Kaynağın içeriği değişmiş olabilir.", "Your source may have changed.")) } }
    var failed by remember { mutableStateOf(false) }; var tryNo by remember { mutableStateOf(0) }
    LaunchedEffect(id, tryNo) { failed = false; failed = !app.loadEpisodes(s) }
    val eps = app.episodes(s); val i = s.info
    val last = app.mine.history.firstOrNull { it.parent == id }; val cont = last?.takeIf { it.unfinished }?.let { l -> eps?.firstOrNull { it.id == l.id } }
    var season by rememberSaveable(eps != null) { mutableStateOf(cont?.season ?: eps?.firstOrNull()?.season ?: 1) }
    val seasons = eps?.map { it.season }?.distinct() ?: emptyList(); val similar = remember(s, app.shows) { app.similarShows(s) }
    LazyColumn(Modifier.fillMaxSize().background(C.ground), contentPadding = PaddingValues(bottom = 40.dp + bottomInset())) {
        item { Box { Backdrop(i?.backdrop?.ifEmpty { s.poster } ?: s.poster, s.name, s.group, 400.dp)
            Column { DetailTop(app) { IconBtn(if (id in app.mine.list) I.check else I.plus, t("Listem", "My list"), bg = dark) { app.toggleList(id) } }
                Spacer(Modifier.height(180.dp))
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Title(s.name, if (s.name.length > 20) 46 else 62, lines = 3)
                    Row(Modifier.padding(top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Score(s.rating, 15); Txt(listOf(s.year, if (seasons.isNotEmpty()) t("${seasons.size} sezon", "${seasons.size} seasons") else "", i?.genre?.ifEmpty { s.group } ?: s.group).filter { it.isNotEmpty() }.joinToString(", "), 15, 400, C.soft, lines = 2) }
                    val first = cont ?: eps?.firstOrNull()
                    if (first != null) Btn(if (cont != null) t("${first.season}. sezon ${first.num}. bölüme devam et", "Resume S${first.season} E${first.num}") else t("İlk bölümü izle", "Play first episode"), Modifier.fillMaxWidth(), I.play) { app.playEpisode(s, first) }
                    if (cont != null && last != null) Bar(last.fraction, Modifier.padding(25.dp, 10.dp, 25.dp, 0.dp))
                    if (!i?.plot.isNullOrEmpty()) Txt(i!!.plot, 16, modifier = Modifier.padding(top = 14.dp), lh = 1.5f, lines = 6)
                }
            } } }
        when {
            eps == null && failed -> item { Empty(t("Bölümler alınamadı", "Couldn't load episodes"), t("Sunucu yanıt vermedi.", "The server didn't respond."), action = t("Yeniden dene", "Try again")) { tryNo++ } }
            eps == null -> item { Row(Modifier.fillMaxWidth().padding(30.dp), Arrangement.Center) { Spinner() } }
            else -> {
                item { Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { ChipRow { items(seasons) { n -> Chip(t("$n. sezon", "Season $n"), n == season) { season = n } } } }
                    Row(Modifier.heightIn(min = 44.dp).padding(end = 20.dp).tap(t("Sezonu indir", "Download season")) { eps.filter { it.season == season }.forEach { app.startDownload(s, it) } }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ic(I.dl, 19.dp); Txt(t("Sezonu indir", "Download"), 14, 600) } } }
                items(eps.filter { it.season == season }, key = { it.id }) { e -> val h = app.progress(e.id); val d = app.download(e.id)
                    Row(Modifier.padding(20.dp, 14.dp, 8.dp, 0.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).tap { app.playEpisode(s, e) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(124.dp, 72.dp).clip(RoundedCornerShape(10.dp))) { Pic(e.image, s.name + e.num, s.group, Modifier.fillMaxSize()); if (h != null) Bar(h.fraction, Modifier.align(Alignment.BottomCenter)) }
                            Column { Txt("${e.num}. ${e.title.ifEmpty { t("Bölüm", "Episode") }}", 15, 600, lines = 2); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Txt(if (h?.unfinished == true) left(h.dur - h.pos) else if (e.minutes > 0) dur(e.minutes) else "", 14, 400, C.mut); Score(e.rating) } }
                        }
                        if (d != null && !d.done && !d.failed) Box(Modifier.size(44.dp), Alignment.Center) { Txt("%${(d.progress * 100).toInt()}", 13, 600) }
                        else IconBtn(if (d?.done == true) I.check else I.dl, t("Bölümü indir", "Download episode"), icon = 22.dp) { if (d == null) app.startDownload(s, e) else if (d.failed) { app.removeDownload(d); app.startDownload(s, e) } else { app.libraryTab = 2; app.home(4) } }
                    } }
            }
        }
        if (!i?.cast.isNullOrEmpty()) item { Section(t("Oyuncular", "Cast"), Modifier.padding(top = 20.dp)) { Cast(app, i!!.cast) } }
        item { Box(Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp)) { Column { RatingCard(app, id, s.rating) } } }
        if (similar.isNotEmpty()) item { Section(t("Benzer diziler", "More like this"), Modifier.padding(top = 18.dp)) { Grid3(similar.take(6), app) } }
        item { Section(t("Künye", "About"), Modifier.padding(top = 18.dp)) { Facts(listOf(t("Yönetmen", "Director") to (i?.director ?: ""), t("Tür", "Genre") to (i?.genre ?: ""), t("İlk yayın", "First aired") to (i?.release ?: s.year), t("Kategori", "Category") to s.group)) } }
    }
}

@Composable
fun PersonPage(app: AppState, name: String) {
    val m = remember(app.movies) { app.moviesWith(name) }; val s = remember(app.shows) { app.showsWith(name) }; val all: List<Any> = m + s
    val with = remember(m, s) { (m.flatMap { it.info!!.cast } + s.flatMap { it.info!!.cast }).filter { it != name }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(12).map { it.key } }
    Page(name, app::back) {
        item { Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Face(name, 132.dp); Title(name, 50, Modifier.padding(top = 14.dp), align = TextAlign.Center); Txt(t("Arşivinde ${all.size} yapım", "${all.size} titles in your library"), 15, 400, C.mut) } }
        items(all) { x -> val (id, title, sub) = when (x) { is Movie -> Triple(x.poster, x.name, listOf(x.year, x.info?.genre ?: "").filter { it.isNotEmpty() }.joinToString(", ")); is Show -> Triple(x.poster, x.name, t("Dizi", "Series") + ", ${x.group}"); else -> Triple("", "", "") }
            Row(Modifier.fillMaxWidth().tap(title) { app.open(if (x is Movie) Screen.MovieInfo(x.id) else Screen.ShowInfo((x as Show).id)) }.padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Pic(id, title, sub, Modifier.size(112.dp, 66.dp).clip(RoundedCornerShape(10.dp))); Column(Modifier.weight(1f)) { Txt(title, 16, 600, lines = 1); Txt(sub, 14, 400, C.mut, lines = 1) }; Score(if (x is Movie) x.rating else (x as Show).rating, 15) } }
        if (with.isNotEmpty()) item { Section(t("Birlikte oynadıkları", "Often appears with"), Modifier.padding(top = 14.dp), edge = 0.dp) { Cast(app, with, false) } }
        item { Txt(t("Film kadroları, film sayfaları açıldıkça arşivine eklenir.", "Movie casts are added as you open movie pages."), 13, 400, C.mut, Modifier.padding(top = 18.dp)) }
    }
}

@Composable
fun ContinuePage(app: AppState) {
    var tab by rememberSaveable { mutableStateOf(0) }; var edit by remember { mutableStateOf(false) }
    val l = app.continuing.filter { tab == 0 || (tab == 1 && it.kind == Kind.Movie) || (tab == 2 && it.kind == Kind.Episode) || (tab == 3 && it.kind == Kind.Recording) }
    Page(t("Kaldığın yerden devam et", "Continue watching"), app::back, { Box(Modifier.heightIn(min = 44.dp).tap { edit = !edit }, Alignment.Center) { Txt(if (edit) t("Bitti", "Done") else t("Düzenle", "Edit"), 15, 700) } }) {
        item { Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) { listOf(t("Hepsi", "All"), t("Filmler", "Movies"), t("Diziler", "Series"), t("Kayıtlar", "Recordings")).forEachIndexed { i, s -> Chip(s, tab == i) { tab = i } } } }
        if (l.isEmpty()) item { Empty(t("Yarım kalan bir şey yok", "Nothing unfinished"), t("Başlayıp bitirmediğin film, dizi ve kayıtlar burada durur.", "Movies, episodes and recordings you haven't finished appear here.")) }
        itemsIndexed(l, key = { _, h -> h.id }) { i, h ->
            if (i == 0 && !edit) Box(Modifier.padding(bottom = 8.dp).fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp)).tap(h.title) { app.resume(h) }) {
                Pic(h.image, h.title, h.sub, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.3f to Color.Transparent, 1f to Color(0xEB16070C))))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp, 14.dp)) { Row(verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { Title(h.title, 36, lines = 1); Txt(h.sub, 14, 400, C.soft, lines = 1) }; Box(Modifier.size(50.dp).background(C.sil, CircleShape), Alignment.Center) { Ic(I.play, 22.dp, C.ink, true) } }
                    Bar(h.fraction, Modifier.padding(top = 12.dp, bottom = 6.dp)); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(Time.clock(h.pos), 13); Txt(left(h.dur - h.pos), 13) } }
            } else Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).tap(h.title) { app.resume(h) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(136.dp, 80.dp).clip(RoundedCornerShape(10.dp))) { Pic(h.image, h.title, h.sub, Modifier.fillMaxSize()); Bar(h.fraction, Modifier.align(Alignment.BottomCenter).padding(8.dp, 7.dp), bg = Color(0x66F5ECEA)) }
                    Column { Txt(h.title, 16, 600, lines = 1); Txt(h.sub, 14, 400, C.mut, lines = 1); Txt(left(h.dur - h.pos), 14, 600) } }
                if (edit) IconBtn(I.close, t("${h.title} satırını kaldır", "Remove ${h.title}")) { app.forget(h.id) }
            }
        }
    }
}

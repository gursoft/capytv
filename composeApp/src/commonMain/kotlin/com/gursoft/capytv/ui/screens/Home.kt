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

private class Hero(val id: String, val title: String, val image: String, val group: String, val rating: Double, val meta: String, val show: Boolean)

@Composable
fun Home(app: AppState) {
    var filter by rememberSaveable { mutableStateOf(0) }; var cats by remember { mutableStateOf(false) }; var menu by remember { mutableStateOf<Progress?>(null) }
    val all = filter == 0; val tv = all || filter == 1; val series = all || filter == 2; val film = all || filter == 3; val fresh = all || filter == 4
    val heroes = remember(app.movies, app.shows, filter) {
        val m = (app.movies.filter { it.poster.isNotEmpty() || it.info != null }.ifEmpty { app.movies }).sortedByDescending { it.added }.take(60).sortedByDescending { it.rating }.take(3)
            .map { Hero(it.id, it.name, it.info?.backdrop?.ifEmpty { it.poster } ?: it.poster, it.group, it.rating, listOf(it.year, it.group, it.info?.minutes?.takeIf { x -> x > 0 }?.let(::dur) ?: "").filter { x -> x.isNotEmpty() }.joinToString(", "), false) }
        val s = app.shows.sortedByDescending { it.added }.take(60).sortedByDescending { it.rating }.take(if (filter == 2) 4 else 2)
            .map { Hero(it.id, it.name, it.info?.backdrop?.ifEmpty { it.poster } ?: it.poster, it.group, it.rating, listOf(it.year, it.info?.genre?.ifEmpty { it.group } ?: it.group).filter { x -> x.isNotEmpty() }.joinToString(", "), true) }
        if (filter == 2) s else if (filter == 3) m else m + s
    }
    val top = topInset()
    Box(Modifier.fillMaxSize().background(C.ground)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = navSpace() + 20.dp)) {
            item(key = "hero") {
                if (filter != 1 && heroes.isNotEmpty()) HeroCard(app, heroes, top) else Spacer(Modifier.height(top + 118.dp))
                if (!app.ready) Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.Center) { Spinner() }
                app.sync.entries.firstOrNull { it.value.isNotEmpty() }?.let { e ->
                    Row(Modifier.padding(20.dp, 14.dp, 20.dp, 0.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.s1).tap { app.open(Screen.Sources) }.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Ic(I.nowifi, 22.dp, C.gold); Txt(t("Liste yenilenemedi. ", "Couldn't refresh the list. ") + app.errorText(e.value), 14, 500, modifier = Modifier.weight(1f)) }
                }
            }
            val cont = app.continuing.filter { all || (filter == 2 && it.kind == Kind.Episode) || (filter == 3 && it.kind == Kind.Movie) }
            if (cont.isNotEmpty()) item(key = "cont") { Section(t("Kaldığın yerden devam et", "Continue watching"), Modifier.padding(top = 4.dp), t("Tümü", "All"), { app.open(Screen.Continue) }) { Rail { items(cont.take(15), key = { it.id }) { h -> ContinueCard(app, h) { menu = h } } } } }
            if (tv && app.channels.isNotEmpty()) item(key = "live") {
                val list = (app.favorites + app.mine.recent.mapNotNull(app::channel) + app.channels.take(12)).distinctBy { it.id }.take(12)
                Section(t("Şu an canlı", "Live now"), Modifier.padding(top = 18.dp), t("Tüm kanallar", "All channels"), { app.tab = 1 }) { Rail { items(list, key = { it.id }) { LiveCard(app, it) } } }
            }
            if (tv && app.favorites.isNotEmpty()) item(key = "fav") { Section(t("Favori kanalların", "Your favorite channels"), Modifier.padding(top = 22.dp)) { Rail(14.dp) { items(app.favorites, key = { it.id }) { c ->
                Column(Modifier.width(66.dp).tap(c.name) { app.playChannel(c) }, horizontalAlignment = Alignment.CenterHorizontally) { ChannelLogo(c, 62.dp, app.p.isIos); Txt(c.name, 13, modifier = Modifier.padding(top = 5.dp), lines = 2, align = TextAlign.Center, lh = 1.2f) } } } } }
            if (film && app.topMovies.size >= 5) item(key = "top") { Section(t("En yüksek puanlı 10 film", "Top 10 highest rated movies"), Modifier.padding(top = 22.dp)) { Rail(10.dp) { itemsIndexed(app.topMovies, key = { _, m -> m.id }) { i, m ->
                Box(Modifier.width(if (i == 9) 206.dp else 164.dp).height(178.dp).tap("${i + 1}. ${m.name}") { app.open(Screen.MovieInfo(m.id)) }) {
                    Title("${i + 1}", 150, Modifier.align(Alignment.BottomStart).offset(y = 14.dp), color = Color(0xFFB5304F))
                    Box(Modifier.align(Alignment.TopEnd).size(118.dp, 176.dp).clip(RoundedCornerShape(10.dp))) { Pic(m.poster, m.name, m.group, Modifier.fillMaxSize())
                        if (m.poster.isEmpty()) Title(m.name, 24, Modifier.align(Alignment.BottomStart).padding(8.dp)) } } } } } }
            val b = app.because
            if (b != null && (film || series)) item(key = "because") { Section(t("${b.first} izlediğin için", "Because you watched ${b.first}"), Modifier.padding(top = 26.dp)) { Rail { items(b.second.size) { i -> AnyPoster(app, b.second[i]) } } } }
            if (series) app.freshShows.firstOrNull { it.info?.backdrop?.isNotEmpty() == true || it.poster.isNotEmpty() }?.let { s -> item(key = "spot") { Spotlight(app, s) } }
            if (tv && app.sportChannels.isNotEmpty()) item(key = "sport") { Section(t("Spor yayınları", "Sports on now"), Modifier.padding(top = 26.dp), t("Spor merkezi", "Sports center"), { app.open(Screen.Sports) }) { Rail { items(app.sportChannels.take(12), key = { it.id }) { SportCard(app, it) } } } }
            if (series && app.topShows.size >= 3) item(key = "best") { Section(t("En yüksek puanlı diziler", "Highest rated series"), Modifier.padding(top = 26.dp), t("Tümü", "All"), { app.filmsShow = true; app.filmsGroup = ""; app.tab = 3 }) { Rail(16.dp) { items(app.topShows.chunked(3)) { g ->
                Column(Modifier.width(306.dp)) { g.forEach { s -> Row(Modifier.fillMaxWidth().height(78.dp).tap(s.name) { app.open(Screen.ShowInfo(s.id)) }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Pic(s.info?.backdrop?.ifEmpty { s.poster } ?: s.poster, s.name, s.group, Modifier.size(104.dp, 64.dp).clip(RoundedCornerShape(9.dp)))
                    Column(Modifier.weight(1f)) { Txt(s.name, 16, 600, lines = 1); Txt(s.info?.genre?.ifEmpty { s.group } ?: s.group, 14, 400, C.mut, lines = 1) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Ic(I.star, 17.dp, C.gold, true); Title(score(s.rating), 26) } } } } } } } }
            if ((film || fresh) && app.freshMovies.isNotEmpty()) item(key = "new") { Section(t("Yeni eklenen filmler", "New movies"), Modifier.padding(top = 26.dp), t("Tümü", "All"), { app.filmsShow = false; app.filmsGroup = ""; app.tab = 3 }) { Rail { items(app.freshMovies, key = { it.id }) { AnyPoster(app, it) } } } }
            if ((series || fresh) && app.freshShows.isNotEmpty()) item(key = "newshows") { Section(t("Yeni bölümü gelen diziler", "Series with new episodes"), Modifier.padding(top = 26.dp)) { Rail { items(app.freshShows, key = { it.id }) { AnyPoster(app, it) } } } }
            if (tv || fresh) { val soon = (app.favorites.ifEmpty { app.channels.take(12) }).mapNotNull { c -> app.next(c)?.let { c to it } }.filter { it.second.start - app.now < 3 * Time.HOUR }.sortedBy { it.second.start }.take(10)
                if (soon.isNotEmpty()) item(key = "soon") { Section(t("Birazdan başlıyor", "Starting soon"), Modifier.padding(top = 26.dp)) { Rail { items(soon, key = { it.first.id }) { (c, pr) -> SoonCard(app, c, pr) } } } } }
            val list = app.mine.list.mapNotNull { app.movie(it) ?: app.show(it) }.filter { all || (it is Show && series) || (it is Movie && film) }
            if (list.isNotEmpty()) item(key = "list") { Section(t("Listem", "My list"), Modifier.padding(top = 26.dp), t("Tümü", "All"), { app.libraryTab = 0; app.tab = 4 }) { Rail { items(list.size) { i -> AnyPoster(app, list[i]) } } } }
            val groups = if (filter == 2) app.showGroups else app.movieGroups
            if (filter != 1 && groups.isNotEmpty()) item(key = "cats") { Section(t("Kategoriler", "Categories"), Modifier.padding(top = 26.dp)) { Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) { groups.take(8).chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                r.forEach { g -> Box(Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(12.dp)).tap(g) { app.filmsShow = filter == 2; app.filmsGroup = g; app.tab = 3 }) { Scene(sceneFor(g, g), Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xD916070C), Color(0x2216070C))))); Title(g, 26, Modifier.align(Alignment.BottomStart).padding(14.dp, 9.dp), 2) } }
                if (r.size == 1) Spacer(Modifier.weight(1f)) } } } } }
            if (app.ready && app.channels.isEmpty() && app.movies.isEmpty() && app.shows.isEmpty()) item { Empty(t("Burada henüz bir şey yok", "Nothing here yet"), t("Yayın listeni yenile ya da yeni bir kaynak ekle.", "Refresh your list or add a new source."), action = t("Kaynaklara git", "Go to sources")) { app.open(Screen.Sources) } }
        }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color(0xF016070C), .7f to Color(0xA816070C), 1f to Color.Transparent)).padding(top = top)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp).height(48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Logo()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(I.cast, t("Televizyona yansıt", "Cast to TV")) { app.open(Screen.Remote) }
                    Box { IconBtn(I.bell, t("Hatırlatmalar", "Reminders")) { app.open(Screen.Alerts) }; val n = app.saved.reminders.size; if (n > 0) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).background(C.live, CircleShape), Alignment.Center) { Txt("$n", 11, 700, Color.White, lines = 1) } }
                    IconBtn(I.search, t("Ara", "Search")) { app.open(Screen.Search) }
                    Box(Modifier.size(44.dp).clip(CircleShape).tap(t("Profil ve ayarlar", "Profile and settings")) { app.guarded { app.open(Screen.Settings) } }, Alignment.Center) { Scene(scene(app.profile.art), Modifier.size(32.dp).clip(CircleShape)) }
                }
            }
            ChipRow { itemsIndexed(listOf(t("Hepsi", "All"), t("Canlı", "Live"), t("Diziler", "Series"), t("Filmler", "Movies"), t("Yeni", "New"), t("Kategoriler", "Categories"))) { i, s ->
                Box(Modifier.height(44.dp).tap { if (i == 5) cats = true else filter = i }.semantics { selected = filter == i }, Alignment.Center) { Box(Modifier.height(34.dp).clip(CircleShape).background(if (filter == i) C.sil else Color(0x5916070C)).border(1.dp, if (filter == i) C.sil else Color(0x73F5ECEA), CircleShape).padding(horizontal = 14.dp), Alignment.Center) { Txt(s, 15, 600, if (filter == i) C.ink else C.sil, lines = 1) } } } }
        }
        menu?.let { h -> Sheet({ menu = null }) {
            Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Pic(h.image, h.title, h.sub, Modifier.size(104.dp, 62.dp).clip(RoundedCornerShape(9.dp))); Column { Title(h.title, 28, lines = 2); Txt(left(h.dur - h.pos), 14, 400, C.mut) } }
            SheetRow(I.play, t("Kaldığın yerden izle", "Resume")) { menu = null; app.resume(h) }
            SheetRow(I.refresh, t("Baştan başla", "Start over")) { menu = null; app.resume(h, true) }
            if (h.kind == Kind.Movie || h.kind == Kind.Episode) SheetRow(I.info, t("Bilgiler ve oyuncular", "Details and cast")) { menu = null; app.open(if (h.kind == Kind.Movie) Screen.MovieInfo(h.id) else Screen.ShowInfo(h.parent)) }
            SheetRow(I.close, t("Bu satırdan kaldır", "Remove from row")) { menu = null; app.forget(h.id) }
        } }
        if (cats) Box(Modifier.fillMaxSize().background(Color(0xF716070C))) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, top + 50.dp, 20.dp, 130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                items(app.movieGroups.map { it to false } + app.showGroups.map { it to true }) { (g, s) -> Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).tap { cats = false; app.filmsShow = s; app.filmsGroup = g; app.tab = 3 }, Alignment.Center) { Title(g, 28, align = TextAlign.Center) } } }
            IconBtn(I.close, t("Kategorileri kapat", "Close categories"), Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp + bottomInset()), C.sil, 56.dp, 26.dp, C.ink) { cats = false }
        }
    }
}

@Composable
fun AnyPoster(app: AppState, x: Any, modifier: Modifier = Modifier.width(122.dp)) = when (x) {
    is Movie -> Poster(x.name, x.poster, x.group, x.rating, x.year, modifier, app.progress(x.id)?.takeIf { it.unfinished }?.fraction ?: 0f) { app.open(Screen.MovieInfo(x.id)) }
    is Show -> Poster(x.name, x.poster, x.group, x.rating, x.year.ifEmpty { t("Dizi", "Series") }, modifier) { app.open(Screen.ShowInfo(x.id)) }
    else -> Unit
}

@Composable
private fun HeroCard(app: AppState, list: List<Hero>, top: Dp) {
    var i by remember(list) { mutableStateOf(0) }; val h = list[i.coerceIn(list.indices)]
    LaunchedEffect(list) { while (true) { delay(9000); i = (i + 1) % list.size } }
    val listed = h.id in app.mine.list
    val go = { app.open(if (h.show) Screen.ShowInfo(h.id) else Screen.MovieInfo(h.id)) }
    Box(Modifier.fillMaxWidth().height(500.dp + top / 2)) {
        Glow(Modifier.fillMaxWidth().padding(top = 180.dp).fillMaxHeight()) { Pic(h.image, h.title, h.group, Modifier.fillMaxSize(), Alignment.BottomCenter) }
        AnimatedContent(h, transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(700)) }) { x -> Pic(x.image, x.title, x.group, Modifier.fillMaxSize().fadeBottom().tap(x.title, onClick = go)) }
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) {
            Title(h.title, if (h.title.length > 18) 46 else 64, lines = 2)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Score(h.rating, 15); Txt(h.meta, 15, 400, C.soft, lines = 1) }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
                Btn(t("İzle", "Play"), Modifier.weight(1f), I.play) { if (h.show) go() else app.movie(h.id)?.let { app.playMovie(it) } }
                Btn(t("Listem", "My list"), Modifier.weight(1f), if (listed) I.check else I.plus, false, C.glass) { app.toggleList(h.id) }
                IconBtn(I.info, t("Ayrıntılar", "Details"), bg = C.glass, size = 50.dp, onClick = go)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.Center) { list.forEachIndexed { k, x -> Box(Modifier.size(30.dp, 32.dp).tap(x.title) { i = k }, Alignment.Center) { Box(Modifier.size(animateDpAsState(if (k == i) 22.dp else 8.dp).value, 4.dp).background(if (k == i) C.sil else Color(0xFF8D6B73), CircleShape)) } } }
}

@Composable
private fun ContinueCard(app: AppState, h: Progress, onMenu: () -> Unit) = Column(Modifier.width(222.dp)) {
    Box(Modifier.fillMaxWidth().height(125.dp).clip(RoundedCornerShape(12.dp)).tap(h.title) { app.resume(h) }) {
        Pic(h.image, h.title, h.sub, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Color(0x2E16070C)))
        Box(Modifier.align(Alignment.Center).size(46.dp).background(Color(0xA816070C), CircleShape), Alignment.Center) { Ic(I.play, 20.dp, fill = true) }
        Bar(h.fraction, Modifier.align(Alignment.BottomCenter).padding(10.dp, 9.dp), bg = Color(0x66F5ECEA))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(top = 6.dp)) { Txt(h.title, 16, 600, lines = 1); Txt((if (h.kind == Kind.Episode) h.sub.substringBefore(',') + ", " else "") + left(h.dur - h.pos), 14, 400, C.mut, lines = 1) }
        IconBtn(I.menu, t("${h.title} seçenekleri", "${h.title} options"), icon = 22.dp, onClick = onMenu)
    }
}

@Composable
fun LiveCard(app: AppState, c: Channel, w: Dp = 186.dp) {
    LaunchedEffect(c.id) { app.ensureEpg(c) }
    val pr = app.current(c)
    Column(Modifier.width(w).tap(c.name) { app.playChannel(c) }) {
        Box(Modifier.fillMaxWidth().height(w * .565f).clip(RoundedCornerShape(10.dp))) {
            Scene(sceneFor(c.name, c.group), Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Color(0x3316070C)))
            Box(Modifier.padding(8.dp)) { LiveTag() }; Box(Modifier.align(Alignment.BottomEnd).padding(8.dp, 10.dp)) { ChannelLogo(c, 34.dp) }
            if (pr != null) Bar((app.now - pr.start).toFloat() / (pr.end - pr.start), Modifier.align(Alignment.BottomCenter))
        }
        Txt(pr?.title ?: c.name, 15, 600, modifier = Modifier.padding(top = 7.dp), lines = 1)
        Txt(if (pr != null) "${c.name}, ${left(pr.end - app.now)}" else c.group, 14, 400, C.mut, lines = 1)
    }
}

@Composable
private fun Spotlight(app: AppState, s: Show) = Box(Modifier.padding(top = 30.dp).fillMaxWidth().height(330.dp)) {
    Pic(s.info?.backdrop?.ifEmpty { s.poster } ?: s.poster, s.name, s.group, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to C.ground, .16f to Color.Transparent, .42f to Color.Transparent, .98f to C.ground)))
    Column(Modifier.align(Alignment.BottomStart).padding(20.dp, 4.dp)) {
        Title(s.name, 50, lines = 2)
        Row(Modifier.padding(top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Score(s.rating, 15); Txt(s.info?.genre?.ifEmpty { s.group } ?: s.group, 15, 400, C.soft, lines = 1) }
        Btn(t("Bölümlere git", "See episodes"), icon = I.play, h = 46.dp) { app.open(Screen.ShowInfo(s.id)) }
    }
}

@Composable
fun SportCard(app: AppState, c: Channel) {
    LaunchedEffect(c.id) { app.ensureEpg(c) }
    val pr = app.current(c); val n = app.next(c)
    Column(Modifier.width(218.dp).clip(RoundedCornerShape(14.dp)).background(C.s1).tap(c.name) { app.playChannel(c) }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { ChannelLogo(c, 32.dp); Txt(c.name, 14, 400, C.mut, lines = 1) }
        Txt(pr?.title ?: t("Canlı yayın", "Live"), 16, 600, modifier = Modifier.padding(top = 10.dp), lines = 1)
        Txt(if (n != null) "${Time.hm(n.start)} ${n.title}" else " ", 14, 400, C.mut, lines = 1)
    }
}

@Composable
private fun SoonCard(app: AppState, c: Channel, pr: Program) = Column(Modifier.width(256.dp)) {
    Box(Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(12.dp)).tap(pr.title) { app.playChannel(c) }) {
        Scene(sceneFor(pr.title, c.group), Modifier.fillMaxSize()); Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(fade(Color.Transparent, Color(0xD916070C))).padding(12.dp, 44.dp, 12.dp, 9.dp)) { Title(pr.title, 28, lines = 1) } }
    val on = app.reminder(c, pr) != null
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("${Time.hm(pr.start)}, ${c.name}", 14, 400, C.mut, Modifier.weight(1f), lines = 1)
        Row(Modifier.heightIn(min = 44.dp).tap { app.toggleReminder(c, pr) }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ic(if (on) I.check else I.bell, 19.dp, w = 2f); Txt(if (on) t("Kuruldu", "Set") else t("Hatırlat", "Remind me"), 15, 700) } }
}

package com.gursoft.capytv.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
fun PlayScreen(app: AppState) {
    val i = app.item
    if (i == null) { LaunchedEffect(Unit) { if (app.top == Screen.Play) app.back() }; return }
    var sheet by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(if (app.full) Color.Black else C.ground)) {
        if (app.full) FullPlayer(app, i) { sheet = true } else Portrait(app, i) { sheet = true }
        if (sheet) AudioSheet(app) { sheet = false }
    }
}

@Composable
private fun Skip(s: String, label: String, size: Dp, f: () -> Unit) = Box(Modifier.size(size).clip(CircleShape).background(Color(0x9916070C)).tap(label, onClick = f), Alignment.Center) { Txt(s, 17, 700, lines = 1) }

@Composable
private fun Portrait(app: AppState, i: PlayItem, onSheet: () -> Unit) {
    val s = app.snap; var ui by remember { mutableStateOf(true) }
    LaunchedEffect(ui, s.playing) { if (ui && s.playing) { delay(4500); ui = false } }
    val art = i.image.takeIf { !i.live } ?: ""; val g = i.channel?.group ?: i.movie?.group ?: i.show?.group ?: ""
    Glow(Modifier.fillMaxWidth().padding(top = 190.dp).height(460.dp), .55f) { Pic(art, i.title, g, Modifier.fillMaxSize()) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).background(Color.Black)) {
            if (app.failed) Failure(app, i) else {
                app.p.Video(app.player, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().tap(t("Kontroller", "Controls")) { ui = !ui })
                if (ui) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x9916070C), .35f to Color(0x2016070C), .6f to Color(0x2016070C), 1f to Color(0xD916070C))).tap(t("Kontrolleri gizle", "Hide controls")) { ui = false }) {
                    Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(I.down, if (app.premium) t("Küçült", "Minimize") else t("Oynatıcıyı kapat", "Close player"), onClick = app::minimize); LogoMark(26.dp); Spacer(Modifier.weight(1f)); IconBtn(I.pip, t("Pencere içinde pencere", "Picture in picture")) { app.withPremium { app.minimize() } }; IconBtn(I.cast, t("Televizyona yansıt", "Cast to TV")) { app.cast() }; IconBtn(I.sub, t("Ses ve altyazı", "Audio and subtitles"), onClick = onSheet) }
                    Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(34.dp), Alignment.CenterVertically) {
                        if (i.live) IconBtn(I.prev, t("Önceki kanal", "Previous channel"), bg = Color(0x9916070C), size = 48.dp) { app.zap(-1) } else Skip("-10", t("10 saniye geri", "Back 10 seconds"), 48.dp) { app.seek(s.pos - 10_000) }
                        Box(Modifier.size(64.dp).clip(CircleShape).background(C.sil).tap(if (s.playing) t("Duraklat", "Pause") else t("Oynat", "Play")) { app.toggle() }, Alignment.Center) { if (s.buffering) Spinner(28.dp, C.ink) else Ic(if (s.playing) I.pause else I.play, 30.dp, C.ink, true) }
                        if (i.live) IconBtn(I.nxt, t("Sonraki kanal", "Next channel"), bg = Color(0x9916070C), size = 48.dp) { app.zap(1) } else Skip("+10", t("10 saniye ileri", "Forward 10 seconds"), 48.dp) { app.seek(s.pos + 10_000) }
                    }
                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp, 0.dp, 6.dp, 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { if (i.live) LiveTag() else Txt("${Time.clock(s.pos)} / ${Time.clock(s.dur)}", 14, 500); IconBtn(I.full, t("Tam ekran", "Full screen")) { app.fullscreen(true) } }
                } else if (s.buffering) Box(Modifier.align(Alignment.Center)) { Spinner(38.dp) }
            }
        }
        if (!i.live && s.dur > 0) Slider(s.pos.toFloat() / s.dur, Modifier.padding(horizontal = 12.dp), t("Konum", "Position"), { app.seek((it * s.dur).toLong()) }) { }
        else if (i.channel != null) app.current(i.channel)?.let { Bar((app.now - it.start).toFloat() / (it.end - it.start)) }
        if (i.live || i.channel != null) LiveInfo(app, i, onSheet) else VodInfo(app, i, onSheet)
    }
}

@Composable
private fun Act(icon: String, s: String, on: Boolean = false, f: () -> Unit) = Column(Modifier.width(70.dp).tap(s, onClick = f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box(Modifier.size(50.dp).background(if (on) C.live else C.s2, CircleShape), Alignment.Center) { Ic(icon, 23.dp) }; Txt(s, 13, 400, lines = 2, align = TextAlign.Center, lh = 1.15f) }

@Composable
private fun SleepAct(app: AppState) { var open by remember { mutableStateOf(false) }
    Act(I.moon, if (app.sleepAt > 0) left(app.sleepAt - app.now) else if (app.sleepEnd) t("Sonunda", "At end") else t("Uyku süresi", "Sleep timer")) { open = true }
    if (open) androidx.compose.ui.window.Popup(onDismissRequest = { open = false }) { Sheet({ open = false }) { Title(t("Ne zaman kapansın?", "Stop playing when?"), 30, Modifier.padding(bottom = 8.dp)); listOf(15, 30, 45, 60, 90).forEach { m -> SheetRow(I.moon, t("$m dakika sonra", "In $m minutes")) { app.sleepAt = app.p.now() + m * Time.MIN; app.sleepEnd = false; open = false } }
        if (app.item?.live == false) SheetRow(I.film, t("Bu yapım bitince", "When this ends")) { app.sleepEnd = true; app.sleepAt = 0; open = false }; SheetRow(I.close, t("Kapalı", "Off")) { app.sleepAt = 0; app.sleepEnd = false; open = false } } } }

@Composable
private fun LiveInfo(app: AppState, i: PlayItem, onSheet: () -> Unit) {
    val c = i.channel!!; LaunchedEffect(c.id) { app.ensureEpg(c) }
    val pr = i.program ?: app.current(c); val s = app.snap; val rec = pr?.let { app.recording(c, it) } ?: app.saved.recordings.firstOrNull { it.channel == c.id && it.status == RecStatus.Running }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 14.dp, bottom = 30.dp + bottomInset())) {
        item { Column(Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { ChannelLogo(c); Column(Modifier.weight(1f)) { Txt(c.name, 16, 600, lines = 1); Txt(listOf(if (s.height > 0) quality(s.height) else "", if (s.fps > 0) t("${s.fps.toInt()} kare", "${s.fps.toInt()} fps") else "", if (s.bitrate > 0) "${s.bitrate / 100_000 / 10.0} Mb/sn" else "").filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { c.group }, 14, 400, C.soft, lines = 1) }
                val fav = c.id in app.mine.favorites; IconBtn(I.heart, t("Favori", "Favorite"), color = if (fav) C.rose else C.sil, fill = fav) { app.toggleFavorite(c.id) } }
            Title(pr?.title ?: c.name, 42, Modifier.padding(top = 12.dp), 2)
            if (pr != null) Txt("${Time.hm(pr.start)} - ${Time.hm(pr.end)}" + if (pr.desc.isNotEmpty()) ". ${pr.desc}" else "", 15, 400, C.soft, Modifier.padding(top = 6.dp), 4)
        } }
        item { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(14.dp, 18.dp, 14.dp, 4.dp), Arrangement.spacedBy(6.dp)) {
            if (i.live && pr != null && app.canCatchUp(c, pr)) Act(I.refresh, t("Baştan izle", "Start over")) { app.playCatchUp(c, pr) }
            if (!i.live) Act(I.tv, t("Canlıya dön", "Go live")) { app.playChannel(c, false) }
            if (i.live) Act(I.rec, if (rec != null) t("Kaydı durdur", "Stop rec") else t("Kaydet", "Record"), rec != null) { if (rec?.status == RecStatus.Running) app.stopRecording(rec) else app.recordNow(c) }
            Act(I.grid, t("Çoklu ekran", "Multiview")) { app.openMulti() }; SleepAct(app); Act(I.sub, t("Ses, altyazı", "Audio, subs"), f = onSheet); Act(I.speed, t("Yayın testi", "Stream test")) { app.open(Screen.StreamTest) } } }
        val l = app.day(c, app.now - 6 * Time.HOUR, app.now + 12 * Time.HOUR)
        if (l.isNotEmpty()) item { Section(t("Yayın akışı", "Schedule"), Modifier.padding(top = 10.dp), t("Rehberi aç", "Open guide"), { app.home(2) }) {} }
        items(l, key = { it.start }) { p -> val live = p.start <= app.now && p.end > app.now; val arch = app.canCatchUp(c, p) && !live
            Row(Modifier.fillMaxWidth().background(if (live) Color(0x1FF5ECEA) else Color.Transparent).padding(20.dp, 0.dp, 8.dp, 0.dp).heightIn(min = 56.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Txt(Time.hm(p.start), 14, 400, C.mut, Modifier.width(44.dp)); Column(Modifier.weight(1f)) { Txt(p.title, 15, 600, lines = 1); Txt(if (live) t("Şu an yayında", "On now") else if (arch) t("Arşivde", "In archive") else "${(p.end - p.start) / Time.MIN} " + t("dk", "min"), 14, 400, C.mut) }
                if (arch) IconBtn(I.play, t("Arşivden izle", "Watch replay"), icon = 21.dp) { app.playCatchUp(c, p) } else if (p.start > app.now) { val on = app.reminder(c, p) != null; IconBtn(if (on) I.check else I.bell, t("Hatırlat", "Remind me"), icon = 21.dp) { app.toggleReminder(c, p) } } } }
        val near = app.channels.filter { it.group == c.group && it.id != c.id }.take(12)
        if (near.isNotEmpty()) item { Section(t("Benzer kanallar", "Similar channels"), Modifier.padding(top = 12.dp)) { Rail { items(near, key = { it.id }) { n -> Column(Modifier.width(150.dp).tap(n.name) { app.playChannel(n, false) }) { Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(10.dp))) { Scene(sceneFor(n.name, n.group), Modifier.fillMaxSize()); Box(Modifier.padding(8.dp)) { ChannelLogo(n, 30.dp) } }; Txt(n.name, 14, 600, modifier = Modifier.padding(top = 6.dp), lines = 1) } } } } }
    }
}

@Composable
private fun VodInfo(app: AppState, i: PlayItem, onSheet: () -> Unit) {
    var tab by remember { mutableStateOf(0) }; val m = i.movie?.let { app.movie(it.id) ?: it }; val sh = i.show; var loading by remember(i.id) { mutableStateOf(m != null && m.info == null && m.xid.isNotEmpty()) }
    LaunchedEffect(i.id) { if (m != null) app.loadInfo(m); loading = false }
    val info = m?.info ?: sh?.info; val rating = m?.rating ?: sh?.rating ?: 0.0
    val similar: List<Any> = remember(m, sh, app.movies) { if (m != null) app.similarMovies(m) else if (sh != null) app.similarShows(sh) else emptyList() }
    val eps = sh?.let { app.episodes(it) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 30.dp + bottomInset())) {
        item { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) { Column(Modifier.weight(1f)) { Title(i.title, 40, lines = 2); Txt(i.sub, 15, 400, C.soft, Modifier.padding(top = 6.dp), 2) }
            if (rating > 0) Column(horizontalAlignment = Alignment.End) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Ic(I.star, 24.dp, C.gold, true); Title(score(rating), 36) }; Txt(t("izleyici puanı", "viewer rating"), 13, 400, C.soft) } } }
        item { Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 14.dp), Arrangement.spacedBy(6.dp)) {
            val id = m?.id ?: sh?.id; if (id != null) Act(if (id in app.mine.list) I.check else I.plus, t("Listem", "My list")) { app.toggleList(id) }
            Act(I.speed, "${app.rate.toString().removeSuffix(".0")}x") { val r = listOf(1f, 1.25f, 1.5f, 2f, .5f); app.rate(r[(r.indexOf(app.rate) + 1) % r.size]) }; Act(I.sub, t("Ses, altyazı", "Audio, subs"), f = onSheet); SleepAct(app)
            if (m != null && app.download(m.id) == null) Act(I.dl, t("İndir", "Download")) { app.startDownload(m) }; Act(I.wifi, t("Yayın testi", "Stream test")) { app.open(Screen.StreamTest) } } }
        if (info != null || loading || similar.isNotEmpty() || eps != null) item { Segments(listOf(t("Bilgiler", "Details"), if (eps != null) t("Bölümler", "Episodes") else t("Oyuncular", "Cast"), t("Benzerleri", "Similar")), tab) { tab = it } }
        if (loading) item { Row(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Spinner(22.dp); Txt(t("Film bilgileri alınıyor", "Loading movie details"), 15, 400, C.soft) } }
        else when (tab) {
            0 -> item { Column { if (!info?.plot.isNullOrEmpty()) Txt(info!!.plot, 16, modifier = Modifier.padding(top = 14.dp), lh = 1.5f)
                i.episode?.plot?.takeIf { it.isNotEmpty() }?.let { Txt(it, 15, 400, C.soft, Modifier.padding(top = 10.dp)) }
                if (!info?.cast.isNullOrEmpty()) Section(t("Oyuncular", "Cast"), Modifier.padding(top = 10.dp), edge = 0.dp) { Cast(app, info!!.cast, false) }
                if (similar.isNotEmpty()) Section(t("Benzer yapımlar", "Similar titles"), Modifier.padding(top = 12.dp), edge = 0.dp) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { similar.take(3).forEach { AnyPoster(app, it, Modifier.weight(1f)) }; repeat(3 - similar.take(3).size) { Spacer(Modifier.weight(1f)) } } }
                if (!info?.director.isNullOrEmpty()) Txt(t("Yönetmen: ", "Director: ") + info!!.director, 15, 400, C.mut, Modifier.padding(top = 14.dp)) } }
            1 -> if (eps != null) items(eps, key = { it.id }) { e -> Row(Modifier.fillMaxWidth().tap { app.playEpisode(sh, e) }.heightIn(min = 60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(if (e.id == i.id) I.vol else I.play, 20.dp, if (e.id == i.id) C.teal else C.mut); Column(Modifier.weight(1f)) { Txt(app.episodeLabel(e), 15, 600, lines = 2); app.progress(e.id)?.let { Bar(it.fraction, Modifier.padding(top = 6.dp)) } } } }
                else items(info?.cast ?: emptyList()) { n -> Row(Modifier.fillMaxWidth().tap(n) { app.open(Screen.Person(n)) }.padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Face(n, 56.dp); Txt(n, 16, 600, modifier = Modifier.weight(1f)); Ic(I.right, 18.dp) } }
            else -> items(similar.chunked(3)) { r -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { r.forEach { AnyPoster(app, it, Modifier.weight(1f)) }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } }
        }
    }
}

@Composable
private fun Failure(app: AppState, i: PlayItem) = Box(Modifier.fillMaxSize()) {
    Scene(scene("kar"), Modifier.fillMaxSize().blur(6.dp).alpha(.4f)); IconBtn(I.back, t("Geri", "Back"), Modifier.padding(6.dp, 4.dp)) { if (app.full) app.fullscreen(false) else app.back() }
    Column(Modifier.align(Alignment.Center).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Ic(I.nowifi, 38.dp); Title(t("${i.title} yanıt vermiyor", "${i.title} isn't responding"), 28, Modifier.padding(top = 6.dp), 1, align = TextAlign.Center)
        Txt(if (app.retryIn > 0) t("${app.retryIn} saniye sonra yeniden denenecek", "Trying again in ${app.retryIn} seconds") else t("Yayın sunucusu bağlantıyı kurmadı.", "The stream server didn't connect."), 14, 400, C.soft, align = TextAlign.Center)
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Btn(t("Şimdi dene", "Try now"), h = 42.dp) { app.retry() }; if (i.urls.size > 1) Btn(t("Yedek adres", "Backup link"), h = 42.dp, primary = false) { app.nextUrl() } }
    }
}

@Composable
private fun FullPlayer(app: AppState, i: PlayItem, onSheet: () -> Unit) {
    var ui by remember { mutableStateOf(true) }; var locked by remember { mutableStateOf(false) }; var chans by remember { mutableStateOf(false) }; var bright by remember { mutableStateOf(app.p.brightness(-1f)) }; var vol by remember { mutableStateOf(1f) }; val s = app.snap
    LaunchedEffect(ui, s.playing, chans) { if (ui && s.playing && !chans) { delay(5000); ui = false } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (app.failed) { Failure(app, i); return@Box }
        app.p.Video(app.player, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().tap(t("Kontroller", "Controls")) { ui = !ui })
        if (s.buffering && !ui) Box(Modifier.align(Alignment.Center)) { Spinner(44.dp) }
        AnimatedVisibility(ui, enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xCC16070C), .34f to Color(0x2016070C), .52f to Color(0x2016070C), 1f to Color(0xEB16070C))).tap(t("Kontrolleri gizle", "Hide controls")) { ui = false }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(horizontal = 16.dp)) {
            if (locked) IconBtn(I.lock, t("Kilidi aç", "Unlock"), Modifier.align(Alignment.Center), C.sil, 64.dp, 28.dp, C.ink) { locked = false } else {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    IconBtn(I.back, t("Tam ekrandan çık", "Exit full screen")) { app.fullscreen(false) }; LogoMark(30.dp)
                    Column(Modifier.weight(1f).padding(start = 4.dp)) { Title(if (i.live) i.channel?.let { app.current(it)?.title } ?: i.title else i.title, 25, lines = 1); Txt(listOf(if (i.live) i.title else i.sub, if (s.height > 0) quality(s.height) else "").filter { it.isNotEmpty() }.joinToString(", "), 13, 400, C.soft, lines = 1) }
                    IconBtn(I.lock, t("Ekranı kilitle", "Lock controls")) { locked = true }; IconBtn(I.pip, t("Pencere içinde pencere", "Picture in picture")) { app.withPremium { app.minimize() } }; IconBtn(I.cast, t("Televizyona yansıt", "Cast to TV")) { app.cast() }
                    if (i.live && i.channel != null) IconBtn(I.rec, t("Kaydet", "Record")) { app.recordNow(i.channel) }
                }
                Vertical(I.sun, bright, t("Parlaklık", "Brightness"), Modifier.align(Alignment.CenterStart)) { bright = it; app.p.brightness(it) }
                Vertical(I.vol, vol, t("Ses", "Volume"), Modifier.align(Alignment.CenterEnd)) { vol = it; app.player.volume(it) }
                Row(Modifier.align(Alignment.Center).offset(y = (-16).dp), Arrangement.spacedBy(44.dp), Alignment.CenterVertically) {
                    if (i.live) IconBtn(I.prev, t("Önceki kanal", "Previous channel"), bg = Color(0x9916070C), size = 52.dp) { app.zap(-1) } else Skip("-10", t("10 saniye geri", "Back 10 seconds"), 52.dp) { app.seek(s.pos - 10_000) }
                    Box(Modifier.size(76.dp).clip(CircleShape).background(C.sil).tap(if (s.playing) t("Duraklat", "Pause") else t("Oynat", "Play")) { app.toggle() }, Alignment.Center) { if (s.buffering) Spinner(32.dp, C.ink) else Ic(if (s.playing) I.pause else I.play, 36.dp, C.ink, true) }
                    if (i.live) IconBtn(I.nxt, t("Sonraki kanal", "Next channel"), bg = Color(0x9916070C), size = 52.dp) { app.zap(1) } else Skip("+30", t("30 saniye ileri", "Forward 30 seconds"), 52.dp) { app.seek(s.pos + 30_000) }
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) {
                    if (!i.live && s.dur > 0) { var drag by remember { mutableStateOf<Float?>(null) }; Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(Time.clock(drag?.let { (it * s.dur).toLong() } ?: s.pos), 13); Txt("-" + Time.clock(s.dur - s.pos), 13) }; Slider(drag ?: (s.pos.toFloat() / s.dur), label = t("Konum", "Position"), onDone = { app.seek((it * s.dur).toLong()); drag = null }) { drag = it } }
                    else Row(Modifier.padding(bottom = 8.dp)) { LiveTag() }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                        val b: @Composable (String, String, () -> Unit) -> Unit = { ic, l, f -> Row(Modifier.height(44.dp).tap(onClick = f).padding(horizontal = 12.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ic(ic, 20.dp); Txt(l, 14, 600, lines = 1) } }
                        if (i.live) b(I.rows, t("Kanallar", "Channels")) { chans = true }; b(I.sub, t("Ses ve altyazı", "Audio and subtitles"), onSheet)
                        if (!i.live) b(I.speed, "${app.rate.toString().removeSuffix(".0")}x") { val r = listOf(1f, 1.25f, 1.5f, 2f, .5f); app.rate(r[(r.indexOf(app.rate) + 1) % r.size]) }
                        b(I.aspect, if (app.settings.fill) t("Doldur", "Fill") else t("Sığdır", "Fit")) { val f = !app.settings.fill; app.settings { it.copy(fill = f) }; app.player.fill(f) }
                        if (i.live) b(I.grid, t("Çoklu ekran", "Multiview")) { app.openMulti() }
                        app.nextEpisode()?.let { n -> b(I.nxt, t("Sonraki bölüm", "Next episode")) { app.playEpisode(i.show!!, n) } }
                    }
                }
            }
        } }
        AnimatedVisibility(chans, Modifier.align(Alignment.CenterStart), enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) { Column(Modifier.width(320.dp).fillMaxHeight().background(Color(0xF216070C)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(i.channel?.group ?: "", 17, 700, lines = 1, modifier = Modifier.weight(1f)); IconBtn(I.close, t("Kapat", "Close")) { chans = false } }
            LazyColumn { items(app.channels.filter { it.group == i.channel?.group }, key = { it.id }) { c -> Row(Modifier.fillMaxWidth().background(if (c.id == i.channel?.id) C.picked else Color.Transparent).tap(c.name) { app.playChannel(c, false) }.padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { ChannelLogo(c, 38.dp); Column { Txt(c.name, 15, 600, lines = 1); app.current(c)?.let { Txt(it.title, 13, 400, C.mut, lines = 1) } } } } } } }
    }
}

@Composable
private fun Vertical(icon: String, v: Float, label: String, modifier: Modifier, set: (Float) -> Unit) = Column(modifier.offset(y = (-16).dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(44.dp, 116.dp).semantics { contentDescription = label }.pointerInput(Unit) { detectTapGestures { set((1 - it.y / size.height).coerceIn(0.02f, 1f)) } }.pointerInput(Unit) { detectVerticalDragGestures { c, _ -> set((1 - c.position.y / size.height).coerceIn(0.02f, 1f)) } }, Alignment.Center) {
        Box(Modifier.width(5.dp).fillMaxHeight().clip(CircleShape).background(Color(0x4DF5ECEA)), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().fillMaxHeight(v.coerceIn(0f, 1f)).background(C.sil)) } }
    Ic(icon, 20.dp)
}

@Composable
private fun AudioSheet(app: AppState, onClose: () -> Unit) {
    val s = app.snap; var delayMs by remember { mutableStateOf(0L) }; val scope = rememberCoroutineScope()
    @Composable fun opt(name: String, on: Boolean, f: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).tap(onClick = f).semantics { selected = on }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(name, 16, 600, modifier = Modifier.weight(1f)); if (on) Ic(I.check, 22.dp, w = 2.4f) }
    Sheet(onClose) {
        Title(t("Ses ve altyazı", "Audio and subtitles"), 30, Modifier.padding(bottom = 10.dp)); Txt(t("Ses", "Audio"), 14, 400, C.mut)
        if (s.audio.isEmpty()) opt(t("Varsayılan", "Default"), true) {} else s.audio.forEach { a -> opt(a.name, a.id == s.audioSel) { app.player.selectAudio(a.id) } }
        Txt(t("Altyazı", "Subtitles"), 14, 400, C.mut, Modifier.padding(top = 10.dp)); opt(t("Kapalı", "Off"), s.subSel < 0) { app.player.selectSub(-1) }; s.subs.forEach { a -> opt(a.name, a.id == s.subSel) { app.player.selectSub(a.id) } }
        if (app.item?.live == false) opt(t("Dosyadan yükle (.srt, .ass)", "Load from file (.srt, .ass)"), false) { if (!app.premium) { onClose(); app.fullscreen(false) }; app.withPremium { scope.launch { app.p.pickFile()?.let { app.player.addSubtitle(it) } } } }
        Txt(t("Altyazı boyutu ve rengi", "Subtitle size and color"), 14, 400, C.mut, Modifier.padding(top = 12.dp, bottom = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { listOf("A-", "A", "A+").forEachIndexed { i, x -> Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (app.settings.subSize == i) C.sil else C.s2).tap { app.subtitleStyle(i, app.settings.subColor) }, Alignment.Center) { Txt(x, 15, 600, if (app.settings.subSize == i) C.ink else C.sil) } } }
            AppState.SUB_COLORS.forEachIndexed { i, c -> Box(Modifier.size(44.dp).tap(listOf(t("Beyaz", "White"), t("Sarı", "Yellow"), t("Açık mavi", "Light blue"))[i]) { app.subtitleStyle(app.settings.subSize, i) }, Alignment.Center) { Box(Modifier.size(28.dp).border(2.dp, if (app.settings.subColor == i) C.sil else Color.Transparent, CircleShape).padding(5.dp).background(Color(0xFF000000 or c.toLong()), CircleShape)) } } }
        if (app.p.isIos && app.item?.live == false) Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Txt(t("Altyazı gecikmesi", "Subtitle delay") + ": ${delayMs / 1000.0} s", 15, modifier = Modifier.weight(1f)); IconBtn(I.minus, t("Azalt", "Less"), bg = C.s2) { delayMs -= 250; app.player.subDelay(delayMs) }; Spacer(Modifier.width(8.dp)); IconBtn(I.plus, t("Artır", "More"), bg = C.s2) { delayMs += 250; app.player.subDelay(delayMs) } }
    }
}

/* ---------- Çoklu ekran ---------- */
@Composable
fun MultiScreen(app: AppState) {
    var count by remember { mutableStateOf(4) }; var focus by remember { mutableStateOf(0) }; var pick by remember { mutableStateOf<Int?>(null) }
    val slots = remember { mutableStateListOf<Channel?>().apply { val l = (app.favorites + app.sportChannels + app.channels).distinctBy { it.id }.filter { !it.adult }; repeat(4) { add(l.getOrNull(it)) } } }
    val players = remember { List(4) { app.p.createPlayer() } }
    DisposableEffect(Unit) { app.p.fullscreen(true); app.p.keepAwake(true); onDispose { players.forEach { it.dispose() }; app.p.fullscreen(false); app.p.keepAwake(false) } }
    Row(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(3.dp)) { (0 until count).chunked(2).forEach { r -> Row(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { r.forEach { k ->
            val c = slots[k]
            LaunchedEffect(c?.id, k < count) { if (c != null) app.liveUrls(c).firstOrNull()?.let { players[k].load(PlayRequest(it, true, 0, c.name, "", "", muted = k != focus, background = false, main = false, autoPip = false)) } }
            LaunchedEffect(focus) { players[k].volume(if (k == focus) 1f else 0f) }
            Box(Modifier.weight(1f).fillMaxHeight().background(C.s1)) {
                if (c != null) app.p.Video(players[k], Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().border(3.dp, if (k == focus) C.sil else Color.Transparent).tap(c?.name ?: t("Kanal seç", "Choose channel")) { if (c == null || k == focus) pick = k else focus = k })
                if (c == null) Txt(t("Kanal seç", "Choose channel"), 16, 700, modifier = Modifier.align(Alignment.Center))
                else { Box(Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xC716070C)).padding(10.dp, 5.dp)) { Column { Txt(app.current(c)?.title ?: c.name, 14, 600, lines = 1); Txt(c.name, 13, 400, C.soft, lines = 1) } }
                    Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).size(34.dp).background(if (k == focus) C.sil else Color(0xB316070C), CircleShape), Alignment.Center) { Ic(if (k == focus) I.vol else I.mute, 19.dp, if (k == focus) C.ink else C.sil) } } } } } } }
        Column(Modifier.width(60.dp).fillMaxHeight().background(C.ground), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) { LogoMark(32.dp); IconBtn(I.back, t("Geri", "Back"), onClick = app::back); IconBtn(I.grid, t("Dörtlü düzen", "Four screens")) { count = 4 }; IconBtn(I.two, t("İkili düzen", "Two screens")) { count = 2; if (focus > 1) focus = 0; players.drop(2).forEach { it.stop() } }; IconBtn(I.plus, t("Kanal değiştir", "Change channel")) { pick = focus } }
    }
    pick?.let { k -> Sheet({ pick = null }) { Title(t("Kanal seç", "Choose channel"), 28); (app.favorites + app.channels).distinctBy { it.id }.take(80).forEach { c -> Row(Modifier.fillMaxWidth().tap(c.name) { slots[k] = c; focus = k; pick = null }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { ChannelLogo(c, 36.dp); Txt(c.name, 15, 600, lines = 1) } } } }
}

/* ---------- Kumanda ---------- */
@Composable
fun Remote(app: AppState) {
    val i = app.item; val s = app.snap
    @Composable fun rocker(up: String, down: String, l: String, a: () -> Unit, b: () -> Unit) = Column(Modifier.size(68.dp, 176.dp).clip(CircleShape).background(C.glass), Arrangement.SpaceBetween, Alignment.CenterHorizontally) { IconBtn(up, "$l +", size = 62.dp, icon = 26.dp, onClick = a); Txt(l, 14, 600); IconBtn(down, "$l -", size = 62.dp, icon = 26.dp, onClick = b) }
    Box(Modifier.fillMaxSize().background(C.ground)) {
        Scene(scene("konser"), Modifier.fillMaxWidth().height(620.dp).blur(50.dp).alpha(.5f)); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x4D16070C), C.ground))))
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp + bottomInset()), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar(t("Televizyon", "TV"), app::back)
            Row(Modifier.padding(20.dp, 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.glass).tap { app.cast() }.padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(I.cast, 24.dp); Column(Modifier.weight(1f)) { Txt(if (s.external) t("Televizyonda oynuyor", "Playing on TV") else t("Televizyon seç", "Choose a TV"), 16, 600); Txt(if (app.p.isIos) t("AirPlay destekleyen televizyon veya Apple TV", "An AirPlay TV or Apple TV") else t("Ekran yansıtma destekleyen televizyon", "A TV that supports screen casting"), 14, 400, C.soft) }; Ic(I.right, 18.dp) }
            if (i == null) Empty(t("Önce bir yayın aç", "Open something first"), t("Bir kanal ya da film açınca buradan yönetebilirsin.", "Start a channel or movie, then control it from here."), action = t("Kanallara git", "Go to channels")) { app.home(1) } else {
                Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Pic(i.image.takeIf { !i.live } ?: "", i.title, i.channel?.group ?: "", Modifier.size(142.dp, 80.dp).clip(RoundedCornerShape(10.dp))); Column { Title(i.title, 28, lines = 2); Txt(i.sub, 14, 400, C.soft, lines = 1) } }
                if (!i.live && s.dur > 0) Slider(s.pos.toFloat() / s.dur, Modifier.padding(horizontal = 20.dp), t("Konum", "Position"), { app.seek((it * s.dur).toLong()) }) {}
                Box(Modifier.padding(top = 14.dp).size(220.dp).background(C.glass, CircleShape)) {
                    IconBtn(I.up, t("Sonraki kanal", "Next channel"), Modifier.align(Alignment.TopCenter), size = 64.dp) { app.zap(1) }; IconBtn(I.down, t("Önceki kanal", "Previous channel"), Modifier.align(Alignment.BottomCenter), size = 64.dp) { app.zap(-1) }
                    IconBtn(I.back, t("10 saniye geri", "Back 10 seconds"), Modifier.align(Alignment.CenterStart), size = 64.dp) { app.seek(s.pos - 10_000) }; IconBtn(I.right, t("10 saniye ileri", "Forward 10 seconds"), Modifier.align(Alignment.CenterEnd), size = 64.dp) { app.seek(s.pos + 10_000) }
                    IconBtn(if (s.playing) I.pause else I.play, t("Oynat veya duraklat", "Play or pause"), Modifier.align(Alignment.Center), C.sil, 84.dp, 34.dp, C.ink, true) { app.toggle() } }
                Row(Modifier.fillMaxWidth().padding(34.dp, 24.dp, 34.dp, 0.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { rocker(I.plus, I.minus, t("Ses", "Vol"), { app.p.systemVolume(1) }, { app.p.systemVolume(-1) }); Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { IconBtn(I.home, t("Ana sayfa", "Home"), bg = C.glass, size = 64.dp) { app.stack.clear(); app.stack += Screen.Tabs; app.tab = 0 }; IconBtn(I.guide, t("Rehber", "Guide"), bg = C.glass, size = 64.dp) { app.stack.clear(); app.stack += Screen.Tabs; app.tab = 2 } }; Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { IconBtn(I.moon, t("30 dakika sonra kapat", "Stop in 30 minutes"), bg = C.glass, size = 64.dp) { app.sleepAt = app.p.now() + 30 * Time.MIN; app.say(t("30 dakika sonra kapanacak", "Will stop in 30 minutes")) }; IconBtn(I.power, t("Yayını kapat", "Stop playback"), bg = C.glass, size = 64.dp) { app.stop() } } }; rocker(I.up, I.down, t("Kanal", "Ch"), { app.zap(1) }, { app.zap(-1) }) }
                Btn(t("Telefonda sürdür", "Continue on phone"), Modifier.padding(20.dp, 24.dp).fillMaxWidth(), primary = false) { app.back(); if (app.top != Screen.Play) app.open(Screen.Play) }
            }
        }
    }
}

/* ---------- Yayın testi ---------- */
@Composable
fun StreamTest(app: AppState) {
    val s = app.snap; val v = app.speed.toList(); val need = when { s.height >= 2000 -> 25f; s.height >= 1000 -> 8f; else -> 4f }; val top = (v.maxOrNull() ?: 1f).coerceAtLeast(need * 1.2f)
    Page(t("Yayın testi", "Stream test"), app::back) {
        if (app.item == null) item { Empty(t("Açık yayın yok", "Nothing is playing"), t("Bir kanal ya da film açıp yeniden gel.", "Open a channel or movie and come back.")) } else {
            item { Title(when { app.failed -> t("Yayın yanıt vermiyor", "The stream isn't responding"); s.buffering -> t("Yayın bekletiyor", "The stream is buffering"); else -> t("Yayın akıyor", "The stream is flowing") }, 46); Txt("${app.item!!.title}, ${app.item!!.sub}", 16, 400, C.mut, Modifier.padding(top = 8.dp, bottom = 20.dp)) }
            if (v.size > 2) item { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(t("Gelen hız, Mb/sn", "Throughput, Mb/s"), 14, 600); Txt(t("Şimdi ", "Now ") + "${(v.last() * 10).toInt() / 10.0}", 14, 400, C.mut) }
                Row(Modifier.fillMaxWidth().height(150.dp).padding(top = 10.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) { v.forEach { x -> Box(Modifier.weight(1f).fillMaxHeight((x / top).coerceIn(.03f, 1f)).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(if (x < need) Color(0xFFFF8A5C) else C.sil)) } }; Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF7A5560))) }
            item { Column(Modifier.padding(vertical = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(16.dp, 4.dp)) { listOf(t("Görüntü", "Picture") to if (s.width > 0) "${s.width} x ${s.height}" else "–", t("Kare hızı", "Frame rate") to if (s.fps > 0) "${s.fps.toInt()}" else "–", t("Oynatıcı", "Engine") to s.engine.ifEmpty { "–" }, t("Tampon", "Buffer") to if (s.bufferMs > 0) t("${s.bufferMs / 1000} saniye", "${s.bufferMs / 1000} seconds") else "–", t("Atlanan kare", "Dropped frames") to "${s.dropped}").forEach { (a, b) -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt(a, 15, 400, C.mut); Txt(b, 15, 600) } } } }
            item { Btn(t("Yayını yeniden başlat", "Restart stream"), Modifier.fillMaxWidth(), I.refresh) { app.retry() } }
        }
    }
}

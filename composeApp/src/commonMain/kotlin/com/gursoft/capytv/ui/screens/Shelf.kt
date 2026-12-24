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
fun Library(app: AppState) {
    val tab = app.libraryTab; var ask by remember { mutableStateOf<Any?>(null) }
    Box { Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(54.dp), verticalAlignment = Alignment.CenterVertically) { Title(t("Kitaplık", "Library"), 40, Modifier.weight(1f)); IconBtn(I.kid, t("Profil değiştir", "Switch profile")) { app.open(Screen.Profiles) }; Spacer(Modifier.width(8.dp)); LogoMark(30.dp) }
        Segments(listOf(t("Listem", "My list"), t("Kayıtlar", "Recorded"), t("İndirilen", "Saved"), t("Geçmiş", "History")), tab, Modifier.padding(horizontal = 20.dp)) { app.libraryTab = it }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 14.dp, 20.dp, navSpace() + 16.dp)) {
            if (tab == 1 || tab == 2) item { Column(Modifier.padding(bottom = 12.dp)) { val free = app.p.freeBytes(); Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween) { Txt(t("CapyTV ${sizeText(app.usedBytes)} kullanıyor", "CapyTV uses ${sizeText(app.usedBytes)}"), 15, 600); Txt(t("${sizeText(free)} boş", "${sizeText(free)} free"), 15, 400, C.mut) }; Bar(app.usedBytes.toFloat() / (app.usedBytes + free).coerceAtLeast(1)) } }
            when (tab) {
                0 -> { val l: List<Any> = app.mine.list.mapNotNull { app.movie(it) ?: app.show(it) }
                    if (l.isEmpty()) item { Empty(t("Listen boş", "Your list is empty"), t("Film ve dizi sayfalarındaki artı düğmesiyle ekle.", "Add movies and series with the plus button.")) } else items(l.chunked(3)) { r -> Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) { r.forEach { AnyPoster(app, it, Modifier.weight(1f)) }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
                1 -> { val plan = app.saved.recordings.filter { it.status == RecStatus.Planned }.sortedBy { it.start }; val done = app.saved.recordings.filter { it.status != RecStatus.Planned }
                    if (plan.isNotEmpty()) item { Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(14.dp, 6.dp)) { Txt(t("Planlanan kayıtlar", "Planned recordings"), 18, 700, modifier = Modifier.padding(vertical = 8.dp)); plan.forEach { r -> Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(Color(0xFFFF6A5C), CircleShape)); Column(Modifier.weight(1f)) { Txt(r.title, 15, 600, lines = 1); Txt("${r.channelName}, ${day(r.start, app.now)} ${Time.hm(r.start)}", 14, 400, C.mut, lines = 1) }; IconBtn(I.close, t("Kaydı iptal et", "Cancel recording")) { app.removeRecording(r) } } }; Txt(t("Kayıt için o saatte CapyTV açık olmalı.", "CapyTV must be open at that time to record."), 13, 400, C.mut, Modifier.padding(bottom = 8.dp)) } }
                    if (plan.isEmpty() && done.isEmpty()) item { Empty(t("Kayıt yok", "No recordings"), t("Canlı yayında ya da rehberde Kaydet'e dokun.", "Tap Record on a live channel or in the guide.")) }
                    items(done, key = { it.id }) { r -> Line(app.progress(r.id)?.fraction ?: 0f, "", r.title, "${r.channelName}, ${day(r.start, app.now)}. " + when (r.status) { RecStatus.Running -> t("Kaydediliyor", "Recording"); RecStatus.Failed -> t("Kaydedilemedi", "Failed"); else -> sizeText(r.bytes) }, { if (r.status == RecStatus.Done) app.playRecording(r) else if (r.status == RecStatus.Running) app.stopRecording(r) }) { ask = r } } }
                2 -> { if (app.saved.downloads.isEmpty()) item { Empty(t("İndirilen yok", "Nothing saved"), t("Film ve bölümleri indirip internetsiz izleyebilirsin.", "Download movies and episodes to watch offline.")) }
                    items(app.saved.downloads, key = { it.id }) { d -> Line(if (d.done) app.progress(d.id)?.fraction ?: 0f else d.progress, d.image, d.title, listOf(d.sub, if (d.done) sizeText(d.bytes) else if (d.failed) t("İndirilemedi", "Failed") else t("İndiriliyor, yüzde ${(d.progress * 100).toInt()}", "Downloading, ${(d.progress * 100).toInt()}%")).filter { it.isNotEmpty() }.joinToString(", "), { if (d.done) app.playDownload(d) }) { ask = d } } }
                else -> { val l = app.mine.history; if (l.isEmpty()) item { Empty(t("Geçmiş boş", "No history yet"), t("İzlediklerin burada görünür.", "What you watch appears here.")) } else item { Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).tap { app.mine { it.copy(history = emptyList()) } }, Alignment.CenterEnd) { Txt(t("Geçmişi temizle", "Clear history"), 15, 600) } }
                    items(l, key = { it.id }) { h -> Line(h.fraction, h.image, h.title, "${h.sub}. ${day(h.at, app.now)}", { app.resume(h) }) { ask = h } } }
            }
        }
    }
    ask?.let { x -> Sheet({ ask = null }) { Title(when (x) { is Recording -> x.title; is Download -> x.title; is Progress -> x.title; else -> "" }, 28, Modifier.padding(bottom = 8.dp)); if (x is Recording && x.status == RecStatus.Running) SheetRow(I.rec, t("Kaydı durdur", "Stop recording")) { app.stopRecording(x); ask = null }
        SheetRow(I.trash, if (x is Progress) t("Geçmişten kaldır", "Remove from history") else t("Telefondan sil", "Delete from phone")) { when (x) { is Recording -> app.removeRecording(x); is Download -> app.removeDownload(x); is Progress -> app.forget(x.id) }; ask = null } } } }
}

private fun day(ms: Long, now: Long): String { val d = ((Time.dayStart(ms) - Time.dayStart(now)) / Time.DAY).toInt(); return when (d) { 0 -> t("bugün", "today"); -1 -> t("dün", "yesterday"); 1 -> t("yarın", "tomorrow"); else -> Time.parts(ms).let { "${it.d}.${Time.p2(it.m)}" } } }

@Composable
private fun Line(f: Float, img: String, title: String, sub: String, onClick: () -> Unit, onMenu: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f).tap(title, onClick = onClick), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(128.dp, 74.dp).clip(RoundedCornerShape(10.dp))) { Pic(img, title, sub, Modifier.fillMaxSize()); if (f > 0) Bar(f, Modifier.align(Alignment.BottomCenter)) }; Column { Txt(title, 16, 600, lines = 1); Txt(sub, 14, 400, C.mut, lines = 2) } }
    IconBtn(I.menu, t("$title seçenekleri", "$title options"), icon = 22.dp, onClick = onMenu)
}

@Composable
fun SearchPage(app: AppState) {
    var q by rememberSaveable { mutableStateOf("") }; val n = q.trim().lowercase()
    val ch = remember(n, app.channels) { if (n.length < 2) emptyList() else app.channels.filter { n in it.name.lowercase() }.take(12) }
    val mv = remember(n, app.movies) { if (n.length < 2) emptyList() else app.movies.filter { n in it.name.lowercase() || it.info?.cast?.any { c -> n in c.lowercase() } == true }.take(20) }
    val sh = remember(n, app.shows) { if (n.length < 2) emptyList() else app.shows.filter { n in it.name.lowercase() || it.info?.cast?.any { c -> n in c.lowercase() } == true }.take(20) }
    val pr = remember(n, app.epg.size) { if (n.length < 2) emptyList() else app.channels.asSequence().flatMap { c -> app.programs(c).asSequence().filter { it.end > app.now && n in it.title.lowercase() }.map { c to it } }.take(12).toList().sortedBy { it.second.start } }
    Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp, 8.dp, 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { LogoMark(34.dp); Spacer(Modifier.width(6.dp)); Field("", q, Modifier.weight(1f), hint = t("Kanal, program, film, oyuncu", "Channel, program, movie, actor")) { q = it }; IconBtn(I.close, t("Aramayı kapat", "Close search"), onClick = app::back) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 30.dp + bottomInset())) {
            if (n.length < 2) { item { Txt(t("Kategoriler", "Categories"), 19, 700, modifier = Modifier.padding(vertical = 10.dp)) }; items(app.movieGroups.take(20)) { g -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(g) { app.filmsShow = false; app.filmsGroup = g; app.home(3) }, verticalAlignment = Alignment.CenterVertically) { Txt(g, 16, 500, modifier = Modifier.weight(1f)); Ic(I.right, 18.dp, C.mut) } } }
            else {
                if (ch.isNotEmpty()) { item { Txt(t("Canlı", "Live"), 19, 700, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)) }; items(ch, key = { it.id }) { c -> LaunchedEffect(c.id) { app.ensureEpg(c) }; Hit({ ChannelLogo(c, 52.dp) }, c.name, app.current(c)?.title ?: c.group) { app.playChannel(c) } } }
                if (pr.isNotEmpty()) { item { Txt(t("Program", "Programs"), 19, 700, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }; items(pr) { (c, p) -> Hit({ ChannelLogo(c, 52.dp) }, p.title, "${c.name}, ${day(p.start, app.now)} ${Time.hm(p.start)}") { if (p.start <= app.now) app.playChannel(c) else app.toggleReminder(c, p) } } }
                if (mv.isNotEmpty() || sh.isNotEmpty()) { item { Txt(t("Film ve dizi", "Movies and series"), 19, 700, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                    items(mv, key = { it.id }) { m -> Hit({ Pic(m.poster, m.name, m.group, Modifier.size(100.dp, 58.dp).clip(RoundedCornerShape(9.dp))) }, m.name, listOf(m.year, m.group).filter { it.isNotEmpty() }.joinToString(", ")) { app.open(Screen.MovieInfo(m.id)) } }
                    items(sh, key = { it.id }) { m -> Hit({ Pic(m.poster, m.name, m.group, Modifier.size(100.dp, 58.dp).clip(RoundedCornerShape(9.dp))) }, m.name, t("Dizi", "Series") + ", ${m.group}") { app.open(Screen.ShowInfo(m.id)) } } }
                if (ch.isEmpty() && pr.isEmpty() && mv.isEmpty() && sh.isEmpty()) item { Empty(t("Sonuç yok", "No results"), t("Daha kısa bir kelime dene ya da kaynaklarını yenile.", "Try a shorter word or refresh your sources.")) }
            }
        }
    }
}

@Composable
private fun Hit(lead: @Composable () -> Unit, title: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().tap(title, onClick = onClick).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { lead(); Column(Modifier.weight(1f)) { Txt(title, 16, 600, lines = 1); Txt(sub, 14, 400, C.mut, lines = 1) }; Ic(I.right, 18.dp, C.mut) }

@Composable
fun Sports(app: AppState) {
    val l = app.sportChannels
    Box(Modifier.fillMaxSize().background(C.ground)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp + bottomInset())) {
            item { Box(Modifier.fillMaxWidth().height(340.dp)) { Scene(scene("stad"), Modifier.fillMaxSize().fadeBottom(.45f), desc = t("Işıklar altında gece maçı", "A night match under floodlights")); Column(Modifier.align(Alignment.BottomStart).padding(20.dp, 0.dp)) { Title(t("Spor merkezi", "Sports center"), 60); Txt(t("Şimdi yayında olanlar ve sıradaki karşılaşmalar", "What's on now and what's next"), 15, 400, C.soft) } } }
            item { Section(t("Şu an yayında", "On now"), Modifier.padding(top = 10.dp)) { Rail { items(l.take(20), key = { it.id }) { LiveCard(app, it, 214.dp) } } } }
            val up = l.flatMap { c -> app.day(c, app.now, app.now + 18 * Time.HOUR).filter { it.start > app.now }.map { c to it } }.sortedBy { it.second.start }.take(40)
            item { Section(t("Bugün", "Today"), Modifier.padding(top = 18.dp)) { if (up.isEmpty()) Txt(t("Spor kanallarının yayın akışı henüz gelmedi.", "No schedule for your sports channels yet."), 15, 400, C.mut, Modifier.padding(horizontal = 20.dp)) } }
            items(up) { (c, p) -> Row(Modifier.padding(20.dp, 5.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(14.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Title(Time.hm(p.start), 26); Column(Modifier.weight(1f)) { Txt(p.title, 16, 600, lines = 2); Txt(c.name, 14, 400, C.mut, lines = 1) }; val on = app.reminder(c, p) != null; IconBtn(if (on) I.check else I.bell, t("Hatırlat", "Remind me")) { app.toggleReminder(c, p) }; IconBtn(I.rec, t("Kaydet", "Record"), color = if (app.recording(c, p) != null) C.rose else C.sil) { app.toggleRecording(c, p) } } }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { IconBtn(I.back, t("Geri", "Back"), bg = Color(0x8C16070C), onClick = app::back); LogoMark(32.dp) }
    }
}

@Composable
fun Alerts(app: AppState) = Page(t("Hatırlatmalar", "Reminders"), app::back) {
    if (app.saved.reminders.isEmpty()) item { Empty(t("Hatırlatma yok", "No reminders"), t("Rehberde bir programa dokunup Hatırlat'ı seç.", "Tap a program in the guide and choose Remind."), action = t("Rehberi aç", "Open guide")) { app.home(2) } }
    items(app.saved.reminders, key = { it.id }) { r -> Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Title(Time.hm(r.start), 28); Column(Modifier.weight(1f)) { Txt(r.title, 16, 600, lines = 1); Txt("${r.channelName}, ${day(r.start, app.now)}", 14, 400, C.mut, lines = 1) }; IconBtn(I.close, t("Hatırlatmayı kaldır", "Remove reminder")) { app.p.unschedule(r.id); app.update { it.copy(reminders = it.reminders - r) } } } }
}

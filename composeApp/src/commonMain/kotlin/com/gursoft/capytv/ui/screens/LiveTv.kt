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
fun Live(app: AppState) {
    var group by rememberSaveable { mutableStateOf("") }
    val list = remember(group, app.channels, app.favorites) { when (group) { "" -> app.channels; "*" -> app.favorites; else -> app.channels.filter { it.group == group } } }
    val cur = app.item?.takeIf { it.live }?.channel
    LaunchedEffect(app.channels.isNotEmpty()) { if (app.item == null) (app.mine.recent.firstNotNullOfOrNull(app::channel) ?: app.channels.firstOrNull { !it.adult })?.let { app.playChannel(it, false) } }
    Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(20.dp, 0.dp, 12.dp, 6.dp).height(46.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Logo(30.dp); Row { IconBtn(I.grid, t("Çoklu ekran", "Multiview")) { app.openMulti() }; IconBtn(I.search, t("Kanal ara", "Search channels")) { app.open(Screen.Search) } } }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).background(Color.Black)) {
            if (cur != null) {
                if (app.failed) { Scene(scene("kar"), Modifier.fillMaxSize().alpha(.35f)); Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { Ic(I.nowifi, 40.dp); Txt(t("Yayın açılmadı", "The stream didn't open"), 16, 700); Btn(t("Yeniden dene", "Try again"), Modifier.padding(top = 10.dp), h = 42.dp) { app.retry() } } }
                else { app.p.Video(app.player, Modifier.fillMaxSize()); if (app.snap.buffering) Box(Modifier.align(Alignment.Center)) { Spinner(36.dp) } }
                Box(Modifier.fillMaxSize().tap(t("Oynatıcıyı aç", "Open player")) { app.playChannel(cur) }.background(Brush.verticalGradient(0f to Color(0x4016070C), .35f to Color.Transparent, .55f to Color.Transparent, 1f to Color(0xD916070C))))
                Row(Modifier.padding(14.dp), Arrangement.spacedBy(6.dp)) { LiveTag(); if (app.snap.height > 0) Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xB316070C)).padding(7.dp, 2.dp)) { Txt(quality(app.snap.height), 12, 700, lines = 1) } }
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp, 0.dp, 8.dp, 6.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(bottom = 6.dp)) { Title(app.current(cur)?.title ?: cur.name, 28, lines = 1); Txt(cur.name, 14, 400, C.soft, lines = 1) }
                    IconBtn(I.full, t("Tam ekran", "Full screen")) { app.playChannel(cur); app.fullscreen(true) } }
            } else Scene(scene("haber"), Modifier.fillMaxSize().alpha(.5f))
        }
        Spacer(Modifier.height(10.dp))
        ChipRow { item { Chip(t("Hepsi", "All"), group == "") { group = "" } }; if (app.favorites.isNotEmpty()) item { Chip(t("Favoriler", "Favorites"), group == "*") { group = "*" } }; items(app.channelGroups) { g -> Chip(g, group == g) { group = g } } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp, 8.dp, 8.dp, navSpace() + 10.dp)) {
            items(list, key = { it.id }) { c -> ChannelRow(app, c, c.id == cur?.id) }
            if (list.isEmpty() && app.ready) item { Empty(t("Kanal yok", "No channels"), t("Bu kaynakta canlı kanal bulunmuyor.", "This source has no live channels.")) }
        }
    }
}

fun quality(h: Int) = when { h >= 2000 -> "4K"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; else -> "SD" }

@Composable
private fun ChannelRow(app: AppState, c: Channel, on: Boolean) {
    LaunchedEffect(c.id) { app.ensureEpg(c) }
    val pr = app.current(c); val n = app.next(c); val fav = c.id in app.mine.favorites
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) Color(0x1FF5ECEA) else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).tap { app.playChannel(c, on) }.padding(8.dp, 10.dp, 0.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            ChannelLogo(c)
            Column(Modifier.weight(1f)) {
                Txt("${c.num}. ${c.name}", 14, 400, C.mut, lines = 1); Txt(pr?.title ?: c.group.ifEmpty { t("Canlı yayın", "Live") }, 16, 600, lines = 1)
                if (pr != null) Bar((app.now - pr.start).toFloat() / (pr.end - pr.start), Modifier.padding(vertical = 4.dp), 3.dp)
                if (n != null) Txt(t("Sırada: ", "Next: ") + "${n.title}, ${Time.hm(n.start)}", 13, 400, C.mut, lines = 1)
            }
        }
        IconBtn(I.heart, if (fav) t("Favorilerden çıkar", "Remove favorite") else t("Favorilere ekle", "Add favorite"), icon = 22.dp, color = if (fav) C.rose else C.mut, fill = fav) { app.toggleFavorite(c.id) }
    }
}

/* ---------- Rehber ---------- */
@Composable
fun Guide(app: AppState) {
    var day by rememberSaveable { mutableStateOf(0) }; var group by rememberSaveable { mutableStateOf("") }; var sel by remember { mutableStateOf<Pair<Channel, Program>?>(null) }
    val list = remember(group, app.channels, app.favorites) { when (group) { "" -> app.channels; "*" -> app.favorites; else -> app.channels.filter { it.group == group } } }
    val start = Time.dayStart(app.now + day * Time.DAY + Time.HOUR) ; val end = start + Time.DAY; val ppm = 3.2f
    val scroll = rememberScrollState(); val den = LocalDensity.current
    LaunchedEffect(day) { val m = if (day == 0) ((app.now - start) / Time.MIN - 25).coerceAtLeast(0) else 18 * 60L; scroll.scrollTo(with(den) { (m * ppm).dp.roundToPx() }) }
    val names = listOf(t("Pzt", "Mon"), t("Sal", "Tue"), t("Çar", "Wed"), t("Per", "Thu"), t("Cum", "Fri"), t("Cmt", "Sat"), t("Paz", "Sun"))
    Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) { Title(t("Rehber", "Guide"), 38, Modifier.weight(1f)); IconBtn(I.search, t("Programlarda ara", "Search programs")) { app.open(Screen.Search) }; Spacer(Modifier.width(8.dp)); LogoMark(30.dp) }
        ChipRow { items((-2..3).toList()) { d -> Chip(when (d) { -1 -> t("Dün", "Yesterday"); 0 -> t("Bugün", "Today"); 1 -> t("Yarın", "Tomorrow"); else -> Time.parts(app.now + d * Time.DAY).let { "${it.d} ${names[it.dow]}" } }, day == d) { day = d } } }
        Spacer(Modifier.height(8.dp))
        ChipRow { item { Chip(t("Hepsi", "All"), group == "", bg = C.s1) { group = "" } }; if (app.favorites.isNotEmpty()) item { Chip(t("Favoriler", "Favorites"), group == "*", bg = C.s1) { group = "*" } }; items(app.channelGroups) { g -> Chip(g, group == g, bg = C.s1) { group = g } } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(start = 66.dp).horizontalScroll(scroll).height(32.dp)) { for (h in 0 until 48) Box(Modifier.width((30 * ppm).dp).fillMaxHeight(), Alignment.CenterStart) { Txt("${Time.p2(h / 2)}.${if (h % 2 == 0) "00" else "30"}", 13, 400, C.mut) } }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (sel != null) 250.dp else navSpace())) {
                    items(list, key = { it.id }) { c ->
                        LaunchedEffect(c.id) { app.ensureEpg(c) }
                        Row(Modifier.fillMaxWidth().height(63.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(66.dp).tap(c.name) { app.playChannel(c) }, Alignment.Center) { ChannelLogo(c, 44.dp) }
                            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll)) { Box(Modifier.width((24 * 60 * ppm).dp).fillMaxHeight()) {
                                val ps = app.day(c, start, end)
                                if (ps.isEmpty()) Box(Modifier.fillMaxWidth().height(59.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2F141D)).tap { app.playChannel(c) }.padding(horizontal = 12.dp).offset { androidx.compose.ui.unit.IntOffset(scroll.value, 0) }, Alignment.CenterStart) { Txt(t("${c.name}, yayın akışı yok", "${c.name}, no guide data"), 14, 500, C.mut) }
                                ps.forEach { p ->
                                    val a = maxOf(p.start, start); val b = minOf(p.end, end); val x = (a - start).toFloat() / Time.MIN * ppm; val w = (b - a).toFloat() / Time.MIN * ppm
                                    val s = sel?.first?.id == c.id && sel?.second?.start == p.start; val live = p.start <= app.now && p.end > app.now
                                    Column(Modifier.offset(x = x.dp).width((w - 4).coerceAtLeast(6f).dp).height(59.dp).clip(RoundedCornerShape(8.dp)).background(if (s) C.sil else if (live) C.picked else Color(0xFF2F141D)).tap(p.title) { sel = c to p }.padding(horizontal = 10.dp), Arrangement.Center) {
                                        Txt(p.title, 14, 600, if (s) C.ink else C.sil, lines = 1); Txt(Time.hm(p.start) + if (app.recording(c, p) != null) t(", kayıt", ", rec") else "", 13, 400, if (s) C.ink else C.mut, lines = 1) }
                                }
                                if (day == 0) Box(Modifier.offset(x = ((app.now - start).toFloat() / Time.MIN * ppm).dp).width(2.dp).fillMaxHeight().background(Color(0xFFFF6A5C)))
                            } }
                        }
                    }
                }
            }
            sel?.let { (c, p) -> Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(C.s1).padding(20.dp, 16.dp, 20.dp, navSpace() - 6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Scene(sceneFor(p.title, c.group), Modifier.size(104.dp, 70.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) { Title(p.title, 27, lines = 2); Txt("${c.name}, ${Time.hm(p.start)} - ${Time.hm(p.end)}", 14, 400, C.mut, lines = 1); if (p.desc.isNotEmpty()) Txt(p.desc, 13, 400, C.soft, lines = 2) }
                    IconBtn(I.close, t("Kapat", "Close"), size = 36.dp, icon = 20.dp) { sel = null }
                }
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    val live = p.start <= app.now && p.end > app.now; val arch = app.canCatchUp(c, p)
                    Btn(if (live) t("İzle", "Watch") else if (arch) t("Arşivden izle", "Watch replay") else t("Kanala git", "Go to channel"), Modifier.weight(1.3f), h = 48.dp) { if (arch && !live) app.playCatchUp(c, p) else app.playChannel(c) }
                    if (live && arch) IconBtn(I.refresh, t("Baştan izle", "Start over"), bg = C.s2, size = 48.dp) { app.playCatchUp(c, p) }
                    if (p.end > app.now) Btn(if (app.recording(c, p) != null) t("Kayıtlı", "Set") else t("Kaydet", "Record"), Modifier.weight(1f), primary = false, h = 48.dp) { app.toggleRecording(c, p) }
                    if (p.start > app.now) Btn(if (app.reminder(c, p) != null) t("Kuruldu", "Set") else t("Hatırlat", "Remind"), Modifier.weight(1f), primary = false, h = 48.dp) { app.toggleReminder(c, p) }
                }
            } }
        }
    }
}

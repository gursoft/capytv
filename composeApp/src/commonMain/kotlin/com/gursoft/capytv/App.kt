package com.gursoft.capytv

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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.gursoft.capytv.core.*
import com.gursoft.capytv.data.*
import com.gursoft.capytv.player.*
import com.gursoft.capytv.ui.*
import com.gursoft.capytv.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

import com.gursoft.capytv.ui.screens.*

/** GIF'teki yayın dalgalarının kare kare saydamlığı (30 kare, 10 kare/sn) */
private val WAVES = floatArrayOf(1f, .99f, .94f, .84f, .74f, .64f, .45f, .35f, .17f, .06f, 0f, .05f, .19f, .39f, .52f, .72f, .87f, .68f, .46f, .31f, .17f, .02f, .05f, .25f, .4f, .54f, .81f, .97f, .83f, 1f)

@Composable
fun App(app: AppState, splash: Boolean) = CompositionLocalProvider(LocalPremium provides app.premium) { AppBody(app, splash) }

@Composable
private fun AppBody(app: AppState, splash: Boolean) = CapyTheme {
    CompositionLocalProvider(LocalApp provides app) {
        var intro by remember { mutableStateOf(splash) }
        Box(Modifier.fillMaxSize().background(C.ground)) {
            Shell(app)
            AnimatedVisibility(intro, enter = EnterTransition.None, exit = fadeOut(tween(450)) + scaleOut(tween(450), 1.12f)) { Splash { intro = false } }
        }
    }
}

@Composable
private fun Splash(done: () -> Unit) {
    val frame = remember { Animatable(0f) }
    LaunchedEffect(Unit) { frame.animateTo(29f, tween(2900, easing = LinearEasing)); done() }
    val i = frame.value.toInt().coerceIn(0, 28); val a = WAVES[i] + (WAVES[i + 1] - WAVES[i]) * (frame.value - i)
    Column(Modifier.fillMaxSize().background(Color.White).semantics { contentDescription = "CapyTV" }.pointerInput(Unit) { detectTapGestures { done() } }, Arrangement.Center, Alignment.CenterHorizontally) {
        Box(Modifier.size(198.dp, 220.dp)) {
            Image(painterResource(Res.drawable.logo_body), null, Modifier.fillMaxSize())
            Image(painterResource(Res.drawable.logo_waves), null, Modifier.fillMaxSize(), alpha = a)
        }
        Image(painterResource(Res.drawable.logo_word), null, Modifier.padding(top = 18.dp).width(224.dp), contentScale = ContentScale.FillWidth)
    }
}

@Composable
private fun Shell(app: AppState) {
    if (app.pipWindow) { Box(Modifier.fillMaxSize().background(Color.Black)) { app.p.Video(app.player, Modifier.fillMaxSize()) }; return }
    // Her sayfanın kaydırma yeri ve seçimleri, üstüne başka sayfa açılıp dönülünce korunur
    val pages = rememberSaveableStateHolder(); val keys = app.stack.mapIndexed { i, x -> "$i ${x}" }; val seen = remember { HashSet<String>() }
    LaunchedEffect(keys) { (seen - keys.toSet()).forEach { pages.removeState(it); seen.remove(it) }; seen += keys }
    val s = app.top
    app.p.Back(app.stack.size > 1 || app.full) { if (app.full) app.fullscreen(false) else app.back() }
    AnimatedContent(keys.last() to s, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, contentKey = { it.first }) { (key, x) -> pages.SaveableStateProvider(key) {
        when (x) {
            Screen.Welcome -> Welcome(app)
            Screen.AddSource -> AddSource(app)
            Screen.Sources -> Sources(app)
            Screen.Profiles -> Profiles(app)
            is Screen.Pin -> PinPad(app, x)
            Screen.Tabs -> Tabs(app)
            is Screen.MovieInfo -> MovieDetail(app, x.id)
            is Screen.ShowInfo -> ShowDetail(app, x.id)
            is Screen.Person -> PersonPage(app, x.name)
            Screen.Play -> PlayScreen(app)
            Screen.Multi -> MultiScreen(app)
            Screen.Search -> SearchPage(app)
            Screen.Sports -> Sports(app)
            Screen.Continue -> ContinuePage(app)
            Screen.Remote -> Remote(app)
            Screen.Settings -> SettingsPage(app)
            Screen.Parental -> Parental(app)
            Screen.StreamTest -> StreamTest(app)
            Screen.Groups -> GroupsPage(app)
            Screen.Alerts -> Alerts(app)
            Screen.About -> About(app)
            Screen.Premium -> PremiumPage(app)
        }
    } }
    if (app.mini) MiniPlayer(app)
    val msg = app.toast
    AnimatedVisibility(msg != null, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().padding(24.dp, 0.dp, 24.dp, navSpace() + 8.dp), Alignment.BottomCenter) {
            var last by remember { mutableStateOf("") }; if (msg != null) last = msg
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(C.sil).padding(18.dp, 12.dp)) { Txt(last, 15, 600, C.ink, align = TextAlign.Center) }
        }
    }
}

/** Uygulama içinde gezerken süren yayın: dokununca büyür */
@Composable
private fun MiniPlayer(app: AppState) {
    val i = app.item ?: return; val s = app.snap
    Box(Modifier.fillMaxSize().padding(14.dp, 0.dp, 14.dp, if (app.top == Screen.Tabs) navSpace() - 4.dp else bottomInset() + 14.dp), Alignment.BottomCenter) {
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp)).background(C.s2).tap(t("Oynatıcıyı aç", "Open player")) { app.showPlayer() }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(128.dp).fillMaxHeight().background(Color.Black)) { app.p.Video(app.player, Modifier.fillMaxSize()); if (s.buffering) Box(Modifier.align(Alignment.Center)) { Spinner(22.dp) } }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Txt(i.title, 15, 700, lines = 1); Txt(if (i.live) i.channel?.let { app.current(it)?.title } ?: t("Canlı", "Live") else if (s.dur > 0) left(s.dur - s.pos) else i.sub, 13, 400, C.soft, lines = 1) }
            IconBtn(if (s.playing || s.buffering) I.pause else I.play, if (s.playing) t("Duraklat", "Pause") else t("Oynat", "Play"), fill = true) { app.toggle() }
            IconBtn(I.close, t("Yayını kapat", "Stop playing")) { app.stop() }; Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun Tabs(app: AppState) = Box(Modifier.fillMaxSize()) {
    val tabs = rememberSaveableStateHolder()
    tabs.SaveableStateProvider(app.tab) { when (app.tab) { 0 -> Home(app); 1 -> Live(app); 2 -> Guide(app); 3 -> Films(app); else -> Library(app) } }
    val items = listOf(I.home to t("Ana sayfa", "Home"), I.tv to t("Canlı", "Live"), I.guide to t("Rehber", "Guide"), I.film to t("Filmler", "Movies"), I.book to t("Kitaplık", "Library"))
    val ios = app.p.isIos
    Row(Modifier.align(Alignment.BottomCenter).then(if (ios) Modifier.padding(14.dp, 0.dp, 14.dp, maxOf(bottomInset() - 8.dp, 12.dp)).widthIn(max = 520.dp).fillMaxWidth().height(66.dp).clip(CircleShape).background(Color(0xF2301420)).padding(horizontal = 8.dp)
        else Modifier.fillMaxWidth().background(Color(0xFF260F17)).padding(bottom = bottomInset()).height(76.dp).padding(horizontal = 8.dp))) {
        items.forEachIndexed { i, (icon, label) ->
            val on = app.tab == i
            Column(Modifier.weight(1f).fillMaxHeight().tap { if (app.tab == 1 && i != 1 && app.item?.live == true && !app.snap.pip) app.stop(); app.tab = i }.semantics { selected = on }, Arrangement.Center, Alignment.CenterHorizontally) {
                Box(if (ios) Modifier else Modifier.size(60.dp, 32.dp).clip(CircleShape).background(if (on) C.wine else Color.Transparent), Alignment.Center) { Ic(icon, 24.dp, if (on) Color.White else Color(0xFFCFB3B8), on && (i == 0 || i == 4), if (on) 2.3f else 1.8f) }
                Txt(label, 12, if (on) 700 else 400, if (on) Color.White else Color(0xFFCFB3B8), Modifier.padding(top = 3.dp), lines = 1)
            }
        }
    }
}

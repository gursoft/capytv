package com.gursoft.capytv.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.gursoft.capytv.AppState
import com.gursoft.capytv.core.t
import com.gursoft.capytv.data.Channel
import com.gursoft.capytv.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs

object C {
    val ground = Color(0xFF16070C); val s1 = Color(0xFF2A1119); val s2 = Color(0xFF3F1C28); val mut = Color(0xFFC9ADB3); val soft = Color(0xFFECD9D8)
    val sil = Color(0xFFF5ECEA); val ink = Color(0xFF1D0A10); val wine = Color(0xFF8C1C38); val live = Color(0xFFC92A2A); val gold = Color(0xFFF2C14E)
    val rose = Color(0xFFE8506F); val glass = Color(0x2BF5ECEA); val teal = Color(0xFF23C09F); val picked = Color(0xFF6D2438)
}

class Type(val text: FontFamily, val title: FontFamily)
val LocalType = staticCompositionLocalOf { Type(FontFamily.Default, FontFamily.Default) }
val LocalApp = staticCompositionLocalOf<AppState> { error("AppState yok") }

@Composable
fun CapyTheme(content: @Composable () -> Unit) {
    val text = FontFamily(Font(Res.font.sofia_400, FontWeight.W400), Font(Res.font.sofia_500, FontWeight.W500), Font(Res.font.sofia_600, FontWeight.W600), Font(Res.font.sofia_700, FontWeight.W700))
    val title = FontFamily(Font(Res.font.sofiax_800, FontWeight.W800))
    CompositionLocalProvider(LocalType provides Type(text, title), content = content)
}

@Composable
fun Txt(s: String, size: Int = 15, w: Int = 400, color: Color = C.sil, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start, lh: Float = 1.33f) =
    BasicText(s, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight(w), fontFamily = LocalType.current.text, lineHeight = (size * lh).sp, textAlign = align), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** Film adları ve ekran başlıkları: dar ve kalın */
@Composable
fun Title(s: String, size: Int, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE, color: Color = C.sil, align: TextAlign = TextAlign.Start) =
    BasicText(s, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.W800, fontFamily = LocalType.current.title, lineHeight = (size * 0.98f).sp, letterSpacing = (-0.3).sp, textAlign = align), maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Ic(d: String, size: Dp = 22.dp, color: Color = C.sil, fill: Boolean = false, w: Float = 1.8f, modifier: Modifier = Modifier) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    val sw = if (d == I.menu) 3f else w
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, this.size.width / 24f, Offset.Zero) { drawPath(path, color, style = if (fill) Fill else Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

fun Modifier.tap(label: String? = null, enabled: Boolean = true, onClick: () -> Unit): Modifier =
    clickable(enabled = enabled, role = Role.Button, onClick = onClick).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)

@Composable
fun IconBtn(d: String, label: String, modifier: Modifier = Modifier, bg: Color = Color.Transparent, size: Dp = 44.dp, icon: Dp = 24.dp, color: Color = C.sil, fill: Boolean = false, onClick: () -> Unit) =
    Box(modifier.size(size).clip(CircleShape).background(bg).tap(label, onClick = onClick), Alignment.Center) { Ic(d, icon, color, fill) }

@Composable
fun Btn(s: String, modifier: Modifier = Modifier, icon: String? = null, primary: Boolean = true, bg: Color? = null, h: Dp = 50.dp, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    val fg = if (primary) C.ink else C.sil
    Row(modifier.height(h).clip(CircleShape).background(bg ?: if (primary) C.sil else C.s2).alpha(if (enabled) 1f else .45f).tap(enabled = enabled && !busy, onClick = onClick).padding(horizontal = 18.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (busy) Spinner(20.dp, fg) else if (icon != null) Ic(icon, 19.dp, fg, icon == I.play, 2f)
        Txt(s, 16, 700, fg, lines = 1)
    }
}

@Composable
fun Spinner(size: Dp = 26.dp, color: Color = C.sil) {
    val a by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
    Canvas(Modifier.size(size).rotate(a)) { drawArc(color, 0f, 260f, false, style = Stroke(size.toPx() / 9, cap = StrokeCap.Round)) }
}

@Composable
fun Chip(s: String, on: Boolean, modifier: Modifier = Modifier, bg: Color = C.s2, onClick: () -> Unit) =
    Box(modifier.height(44.dp).clip(CircleShape).background(if (on) C.sil else bg).tap(onClick = onClick).semantics { selected = on }.padding(horizontal = 16.dp), Alignment.Center) {
        Txt(s, 15, 600, if (on) C.ink else C.sil, lines = 1) }

@Composable
fun Segments(items: List<String>, sel: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.s1).padding(4.dp)) {
        items.forEachIndexed { i, s -> Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(11.dp)).background(if (i == sel) C.sil else Color.Transparent).tap { onPick(i) }.semantics { selected = i == sel }, Alignment.Center) {
            Txt(s, 14, 600, if (i == sel) C.ink else C.sil, lines = 1) } }
    }

@Composable
fun ChipRow(content: LazyListScope.() -> Unit) = LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
fun Bar(f: Float, modifier: Modifier = Modifier, h: Dp = 4.dp, bg: Color = Color(0x47F5ECEA)) =
    Box(modifier.fillMaxWidth().height(h).clip(CircleShape).background(bg)) { Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(C.sil)) }

@Composable
fun LiveTag(s: String = t("Canlı", "Live")) = Box(Modifier.clip(RoundedCornerShape(4.dp)).background(C.live).padding(horizontal = 7.dp, vertical = 2.dp)) { Txt(s, 12, 700, Color.White, lines = 1) }

@Composable
fun Score(v: Double, size: Int = 13) { if (v > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Ic(I.star, size.dp, C.gold, true); Txt(score(v), size, 700, lines = 1) } }
fun score(v: Double): String { val n = kotlin.math.round(v * 10).toInt(); return "${n / 10}${t(",", ".")}${n % 10}" }

/** Logo kendi renkleriyle, beyaz karede: koyu zeminde lacivert üçgen kaybolmasın */
/** Premium açıkken logonun zemini altın olur, yanına taç gelir */
val LocalPremium = compositionLocalOf { false }
private val GOLD = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFFE280), Color(0xFFE7AA26)))

@Composable
fun LogoMark(size: Dp = 34.dp, crown: Boolean = true) {
    val gold = LocalPremium.current; val shape = RoundedCornerShape(size / 4)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(size).clip(shape).then(if (gold) Modifier.background(GOLD) else Modifier.background(Color.White)).semantics { contentDescription = if (gold) "CapyTV Premium" else "CapyTV" }, Alignment.Center) {
            Image(painterResource(Res.drawable.logo_mark), null, Modifier.padding(size / 9).fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (gold && crown) Ic(I.crown, minOf(size * .56f, 28.dp), C.gold, w = 2f)
    }
}
@Composable
fun Logo(size: Dp = 34.dp) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    LogoMark(size, crown = false); Row { Txt("Capy", (size.value * .62f).toInt(), 700); Txt("TV", (size.value * .62f).toInt(), 700, C.teal) }
    if (LocalPremium.current) Ic(I.crown, size * .6f, C.gold, w = 2f) }

private val SCENES: List<Pair<String, DrawableResource>> = listOf(
    "tuz" to Res.drawable.scene_tuz, "vapur" to Res.drawable.scene_vapur, "kar" to Res.drawable.scene_kar, "fener" to Res.drawable.scene_fener, "gece" to Res.drawable.scene_gece,
    "derin" to Res.drawable.scene_derin, "yorunge" to Res.drawable.scene_yorunge, "stad" to Res.drawable.scene_stad, "haber" to Res.drawable.scene_haber, "balon" to Res.drawable.scene_balon,
    "orman" to Res.drawable.scene_orman, "konser" to Res.drawable.scene_konser, "yol" to Res.drawable.scene_yol, "kale" to Res.drawable.scene_kale, "sah" to Res.drawable.scene_sah,
    "teneke" to Res.drawable.scene_teneke, "zirve" to Res.drawable.scene_zirve, "bale" to Res.drawable.scene_bale, "buz" to Res.drawable.scene_buz, "cati" to Res.drawable.scene_cati)
private val THEMES = listOf("spor|sport|maç|bein|futbol" to "stad", "haber|news" to "haber", "müzik|music|konser" to "konser", "çocuk|kids|aile|family|cartoon" to "balon", "belgesel|docu|nature" to "orman",
    "bilim kurgu|sci" to "yorunge", "fantas" to "kale", "macera|advent" to "zirve", "gizem|suç|crime|myst|thrill|gerilim" to "gece", "korku|horror" to "fener", "aksiyon|action" to "yol", "dram" to "tuz", "sınama|test" to "sah")
    .map { Regex(it.first, RegexOption.IGNORE_CASE) to it.second }
fun sceneNames() = SCENES.map { it.first }
fun scene(name: String): DrawableResource = SCENES.firstOrNull { it.first == name }?.second ?: SCENES[0].second
/** Afişi olmayan yapıma türüne ya da adına göre değişmeyen bir sahne */
fun sceneFor(seed: String, group: String = ""): DrawableResource = THEMES.firstOrNull { it.first.containsMatchIn(group) }?.let { scene(it.second) } ?: SCENES[abs(seed.hashCode() % SCENES.size)].second

@Composable
fun Scene(r: DrawableResource, modifier: Modifier = Modifier, align: Alignment = Alignment.Center, desc: String? = null) = Image(painterResource(r), desc, modifier, contentScale = ContentScale.Crop, alignment = align)

/** Uzaktan gelen görsel; yoksa ya da yüklenmezse sahne */
@Composable
fun Pic(url: String, seed: String, group: String, modifier: Modifier = Modifier, align: Alignment = Alignment.Center) {
    var ok by remember(url) { mutableStateOf(false) }
    Box(modifier) {
        if (!ok) Scene(sceneFor(seed, group), Modifier.fillMaxSize(), align)
        if (url.startsWith("http")) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = align, onSuccess = { ok = true })
    }
}

@Composable
fun ChannelLogo(c: Channel, size: Dp = 48.dp, round: Boolean = false) {
    val colors = listOf(0xFF1D7A46, 0xFF23568F, 0xFFA3283F, 0xFF8A2F86, 0xFF4B6B35, 0xFF146C7C, 0xFFB0501A, 0xFF5A3A9A)
    var ok by remember(c.logo) { mutableStateOf(false) }
    val shape = if (round) CircleShape else RoundedCornerShape(size / 4)
    Box(Modifier.size(size).clip(shape).background(if (ok) Color(0xFFF1EAE8) else Color(colors[abs(c.name.hashCode() % colors.size)])), Alignment.Center) {
        if (!ok) Title(monogram(c.name), (size.value * .52f).toInt(), lines = 1)
        if (c.logo.startsWith("http")) AsyncImage(c.logo, null, Modifier.padding(size / 10).fillMaxSize(), contentScale = ContentScale.Fit, onSuccess = { ok = true })
    }
}
fun monogram(name: String): String {
    val w = name.replace(Regex("^[A-Z]{2}\\s*[|:-]\\s*"), "").split(' ', '-').filter { it.isNotEmpty() && it.uppercase() !in setOf("HD", "FHD", "4K", "TV", "SD", "UHD") }
    if (w.isEmpty()) return name.take(1).uppercase()
    val num = w.drop(1).firstOrNull { it[0].isDigit() }?.take(2) ?: ""
    return w[0].take(1).uppercase() + num
}

fun fade(from: Color, to: Color) = Brush.verticalGradient(listOf(from, to))
/** Altta karararak zemine karışan resim */
fun Modifier.fadeBottom(start: Float = .58f) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(start to Color.Black, .98f to Color.Transparent), blendMode = BlendMode.DstIn) }

/** Sahnenin ışığı sayfaya yayılır */
@Composable
fun Glow(modifier: Modifier = Modifier, alpha: Float = .5f, content: @Composable () -> Unit) =
    Box(modifier.fadeBottom(.25f).alpha(alpha)) { Box(Modifier.fillMaxSize().blur(44.dp)) { content() } }

@Composable
fun Poster(title: String, url: String, group: String, rating: Double, sub: String, modifier: Modifier = Modifier.width(122.dp), progress: Float = 0f, onClick: () -> Unit) {
    Column(modifier.tap(title, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.67f).clip(RoundedCornerShape(10.dp))) {
            Pic(url, title, group, Modifier.fillMaxSize())
            if (!url.startsWith("http")) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(fade(Color.Transparent, Color(0xD916070C))).padding(8.dp, 36.dp, 8.dp, 8.dp)) { Title(title, 24, lines = 3) }
            if (progress > 0) Bar(progress, Modifier.align(Alignment.BottomStart).padding(6.dp))
        }
        if (url.startsWith("http")) Txt(title, 14, 600, modifier = Modifier.padding(top = 6.dp), lines = 2, lh = 1.2f)
        Row(Modifier.fillMaxWidth().padding(top = if (url.startsWith("http")) 0.dp else 5.dp).heightIn(min = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Score(rating); Txt(sub, 13, 400, C.mut, lines = 1) }
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, edge: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = edge), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Txt(title, 19, 700, modifier = Modifier.weight(1f).semantics { heading() }, lines = 2)
        if (action != null) Box(Modifier.heightIn(min = 44.dp).tap(onClick = onAction), Alignment.CenterEnd) { Txt(action, 15, 500, Color(0xFFD9BFC3)) }
    }
    content()
}

@Composable
fun Rail(gap: Dp = 12.dp, content: LazyListScope.() -> Unit) = LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(gap), content = content)

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(vertical = 3.dp), content = content)

@Composable
fun RowItem(icon: String, title: String, value: String = "", sub: String = "", toggle: Boolean? = null, danger: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(onClick = onClick).then(if (toggle != null) Modifier.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(toggle) } else Modifier).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        val col = if (danger) C.rose else C.sil
        Ic(icon, 22.dp, col)
        Column(Modifier.weight(1f)) { Txt(title, 16, 500, col); if (sub.isNotEmpty()) Txt(sub, 13, 400, C.mut) }
        if (value.isNotEmpty()) Txt(value, 14, 400, C.mut, Modifier.widthIn(max = 150.dp), lines = 1)
        if (toggle != null) Switch(toggle) else if (!danger) Ic(I.right, 17.dp, C.mut)
    }

@Composable
fun Switch(on: Boolean) {
    val x by animateDpAsState(if (on) 23.dp else 3.dp)
    Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(if (on) Color(0xFFC2375A) else Color(0xFF6B4A53))) { Box(Modifier.offset(x, 3.dp).size(24.dp).background(Color.White, CircleShape)) }
}

@Composable
fun Slider(v: Float, modifier: Modifier = Modifier, label: String = "", onDone: (Float) -> Unit = {}, onChange: (Float) -> Unit) {
    var w by remember { mutableStateOf(1f) }
    val cb by rememberUpdatedState(onChange); val done by rememberUpdatedState(onDone); var last by remember { mutableStateOf(v) }
    Box(modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f) }
        .pointerInput(Unit) { detectTapGestures { last = (it.x / size.width).coerceIn(0f, 1f); cb(last); done(last) } }
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { done(last) }) { ch, _ -> last = (ch.position.x / size.width).coerceIn(0f, 1f); cb(last) } }) {
        Canvas(Modifier.fillMaxSize()) {
            w = size.width; val y = size.height / 2; val r = 9.dp.toPx(); val x = r + (size.width - 2 * r) * v.coerceIn(0f, 1f)
            drawLine(Color(0x47F5ECEA), Offset(r, y), Offset(size.width - r, y), 5.dp.toPx(), StrokeCap.Round)
            drawLine(C.sil, Offset(r, y), Offset(x, y), 5.dp.toPx(), StrokeCap.Round); drawCircle(C.sil, r, Offset(x, y))
        }
    }
}

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, secret: Boolean = false, type: KeyboardType = KeyboardType.Text, hint: String = "", onChange: (String) -> Unit) = Column(modifier) {
    if (label.isNotEmpty()) Txt(label, 14, 400, C.mut, Modifier.padding(bottom = 6.dp))
    BasicTextField(value, onChange, Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(C.s1).border(1.dp, Color(0xFF6B3A48), RoundedCornerShape(12.dp)).semantics { contentDescription = label }, singleLine = true,
        textStyle = TextStyle(color = C.sil, fontSize = 16.sp, fontFamily = LocalType.current.text), cursorBrush = SolidColor(C.sil), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else type, autoCorrectEnabled = false),
        decorationBox = { f -> Box(Modifier.padding(horizontal = 14.dp), Alignment.CenterStart) { if (value.isEmpty()) Txt(hint, 16, 400, Color(0xFF9A7B83), lines = 1); f() } })
}

/** Geri düğmeli sayfa başlığı; logo her sayfada sağdadır. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, extra: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(I.back, t("Geri", "Back"), onClick = onBack)
        Txt(title, 20, 700, modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, lines = 1)
        extra(); Spacer(Modifier.width(8.dp)); LogoMark(30.dp)
    }

@Composable
fun Page(title: String, onBack: () -> Unit, extra: @Composable RowScope.() -> Unit = {}, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding()) {
    TopBar(title, onBack, extra)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 40.dp + bottomInset()), content = content)
}

@Composable fun topInset(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
@Composable fun bottomInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
/** Alt menünün kapladığı yer */
@Composable fun navSpace(): Dp = bottomInset() + 96.dp

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) = Column(modifier.fillMaxWidth().padding(24.dp, 56.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Title(title, 34, align = TextAlign.Center); Txt(body, 15, 400, C.mut, align = TextAlign.Center)
    if (action != null) Btn(action, Modifier.padding(top = 10.dp), onClick = onAction)
}

@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().background(Color(0xA80A0306)).tap(t("Kapat", "Close"), onClick = onClose))
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(C.s1)
        .pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(20.dp, 20.dp, 20.dp, 24.dp + bottomInset()).imePadding(), content = content)
}

@Composable
fun SheetRow(icon: String, s: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(onClick = onClick), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ic(icon, 22.dp); Txt(s, 16, 600) }

fun sizeText(bytes: Long): String = if (bytes >= 1_000_000_000) "${bytes / 1_000_000_000}${t(",", ".")}${bytes / 100_000_000 % 10} GB" else "${bytes / 1_000_000} MB"
fun left(ms: Long): String { val m = (ms / 60_000).coerceAtLeast(1); return if (m >= 60) t("${m / 60} sa ${m % 60} dk kaldı", "${m / 60} h ${m % 60} min left") else t("$m dk kaldı", "$m min left") }
fun dur(min: Int): String = if (min >= 60) t("${min / 60} sa ${min % 60} dk", "${min / 60} h ${min % 60} min") else t("$min dk", "$min min")

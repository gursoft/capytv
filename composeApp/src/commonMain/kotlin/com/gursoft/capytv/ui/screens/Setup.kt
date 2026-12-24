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
fun Welcome(app: AppState) {
    var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(C.ground)) {
        Scene(scene("vapur"), Modifier.fillMaxWidth().fillMaxHeight(.74f), desc = t("Gece ışıkları yanan bir vapur", "A ferry with its lights on at night"))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x5916070C), .24f to Color.Transparent, .4f to Color.Transparent, .68f to C.ground)))
        Box(Modifier.statusBarsPadding().padding(24.dp, 10.dp)) { Logo(44.dp) }
        Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).padding(24.dp, 0.dp, 24.dp, 16.dp + bottomInset())) {
            Title(t("Yayın listeni getir, sinema gibi izle", "Bring your playlist, watch it like cinema"), 54)
            Txt(t("Canlı kanalların, filmlerin ve dizilerin tek uygulamada.", "Your live channels, movies and series in one app."), 17, 400, C.soft, Modifier.padding(top = 12.dp, bottom = 20.dp))
            Btn(t("Yayın listesi ekle", "Add a playlist"), Modifier.fillMaxWidth()) { app.open(Screen.AddSource) }
            Btn(t("Önce örnek içerikle dene", "Try it with sample content"), Modifier.fillMaxWidth().padding(top = 6.dp), primary = false, bg = Color.Transparent, busy = busy) { busy = true; scope.launch { app.addSource(Source("", SourceType.Demo, t("Örnek içerik", "Sample content"))); app.home() } }
            Txt(t("CapyTV yayın veya içerik sunmaz. Yalnızca izleme hakkın olan listeleri ekle.", "CapyTV does not provide any channels or content. Only add playlists you have the right to watch."), 13, 400, C.mut, Modifier.fillMaxWidth().padding(top = 8.dp), align = TextAlign.Center)
        }
    }
}

@Composable
fun AddSource(app: AppState) {
    var tab by remember { mutableStateOf(0) }; var name by remember { mutableStateOf("") }; var url by remember { mutableStateOf("") }; var user by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("00:1A:79:") }; var epg by remember { mutableStateOf("") }; var file by remember { mutableStateOf<String?>(null) }; var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ok = when (tab) { 0 -> url.isNotBlank() && user.isNotBlank() && pass.isNotBlank(); 1 -> url.isNotBlank(); 2 -> file != null; else -> url.isNotBlank() && mac.length == 17 }
    Column(Modifier.fillMaxSize().background(C.ground).statusBarsPadding().imePadding()) {
        TopBar(t("Yayın kaynağı ekle", "Add a source"), app::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 6.dp), Arrangement.spacedBy(14.dp)) {
            Segments(listOf("Xtream", "M3U", t("Dosya", "File"), "Portal"), tab) { tab = it; error = null }
            Txt(listOf(t("Sağlayıcının verdiği sunucu ve kullanıcı bilgilerini gir.", "Enter the server and account details from your provider."), t("Listenin bağlantısını yapıştır.", "Paste the link to your playlist."), t("Telefonundaki bir liste dosyasını yükle.", "Load a playlist file from your phone."), t("Portal adresini ve MAC adresini gir. Bu türde yalnız canlı kanallar gelir.", "Enter the portal address and MAC. This type loads live channels only."))[tab], 15, 400, C.mut)
            Field(t("Kaynak adı", "Source name"), name, hint = t("Ev aboneliği", "Home subscription")) { name = it }
            when (tab) {
                0 -> { Field(t("Sunucu adresi", "Server address"), url, type = KeyboardType.Uri, hint = "http://sunucu.tv:8080") { url = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Field(t("Kullanıcı adı", "Username"), user, Modifier.weight(1f)) { user = it }; Field(t("Şifre", "Password"), pass, Modifier.weight(1f), true) { pass = it } } }
                1 -> { Field(t("M3U veya M3U8 bağlantısı", "M3U or M3U8 link"), url, type = KeyboardType.Uri, hint = "https://…/liste.m3u8") { url = it }; Field(t("Yayın akışı adresi (isteğe bağlı)", "Guide address (optional)"), epg, type = KeyboardType.Uri, hint = "https://…/epg.xml.gz") { epg = it } }
                2 -> Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(C.s1).border(1.5.dp, Color(0xFFA36A79), RoundedCornerShape(14.dp)).tap { scope.launch { app.p.pickFile()?.let { file = it; error = null } } }, Alignment.Center) { Txt(file?.substringAfterLast('/') ?: t("Dosyalardan .m3u seç", "Choose an .m3u file"), 16, 600) }
                else -> { Field(t("Portal adresi", "Portal address"), url, type = KeyboardType.Uri, hint = "http://portal.tv/c/") { url = it }; Field(t("Cihaz MAC adresi", "Device MAC address"), mac) { mac = it.uppercase().take(17) } }
            }
            error?.let { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.picked).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(I.info, 22.dp); Txt(it, 15, 500, modifier = Modifier.weight(1f)) } }
            RowItem(I.lock, t("Yetişkin kategorilerini gizle", "Hide adult categories"), toggle = app.settings.hideAdult) { app.settings { it.copy(hideAdult = !it.hideAdult) } }
        }
        Column(Modifier.padding(20.dp, 10.dp, 20.dp, 16.dp + bottomInset())) {
            if (busy) Txt(t("Kanallar ve filmler alınıyor. Büyük listelerde bir dakika sürebilir.", "Loading channels and movies. Large lists can take a minute."), 14, 400, C.mut, Modifier.padding(bottom = 10.dp))
            Btn(t("Bağlan ve kanalları yükle", "Connect and load channels"), Modifier.fillMaxWidth(), enabled = ok, busy = busy) {
                busy = true; error = null
                scope.launch {
                    val type = listOf(SourceType.Xtream, SourceType.M3u, SourceType.File, SourceType.Portal)[tab]
                    val e = app.addSource(Source("", type, name.trim().ifEmpty { if (tab == 2) file!!.substringAfterLast('/').substringBeforeLast('.') else url.substringAfter("://").substringBefore('/').substringBefore(':') },
                        if (tab == 2) file!! else url.trim(), user.trim(), pass.trim(), mac, epg.trim()))
                    busy = false; if (e == null) app.home() else error = app.errorText(e)
                }
            }
        }
    }
}

@Composable
fun Sources(app: AppState) {
    var ask by remember { mutableStateOf<Source?>(null) }
    Box { Page(t("Yayın kaynakları", "Sources"), app::back) {
        items(app.saved.sources, key = { it.id }) { s ->
            Column(Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(16.dp)) {
                Txt(s.name, 17, 700); Txt(listOf(s.type.name, t("${s.channels} kanal", "${s.channels} channels"), t("${s.movies} film", "${s.movies} movies"), t("${s.shows} dizi", "${s.shows} series")).joinToString(", "), 14, 400, C.mut)
                if (s.expires > 0) Txt(t("Hesap bitişi: ", "Account ends: ") + Time.parts(s.expires).let { "${it.d}.${Time.p2(it.m)}.${it.y}" }, 14, 400, C.mut)
                if (app.activeSources.none { it.id == s.id }) Txt(t("Bu liste Premium ile açılır", "This playlist opens with Premium"), 14, 600, C.gold)
                val st = app.sync[s.id]
                Txt(when { st == "" -> t("Yenileniyor", "Refreshing"); st != null -> app.errorText(st); else -> t("Son yenileme: ", "Last refresh: ") + Time.parts(s.synced).let { "${it.d}.${Time.p2(it.m)}, ${Time.hm(s.synced)}" } }, 14, 400, if (st.isNullOrEmpty()) C.mut else C.gold)
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Btn(t("Yenile", "Refresh"), Modifier.weight(1f), I.refresh, false, h = 44.dp, busy = st == "") { app.refresh(s.id) }; Btn(t("Kaldır", "Remove"), Modifier.weight(1f), primary = false, h = 44.dp) { ask = s } }
            }
        }
        item { if (app.settings.lockSources && app.settings.pin.isNotEmpty()) Btn(t("Kaynak ekle", "Add source"), Modifier.fillMaxWidth(), I.lock) { app.open(Screen.Pin(t("Kaynak ekleme kilitli", "Adding sources is locked"), t("Ebeveyn PIN'ini gir.", "Enter the parental PIN."), false) { app.addSourcePage() }) } else Btn(t("Kaynak ekle", "Add source"), Modifier.fillMaxWidth(), if (app.canAddSource) I.plus else I.crown) { app.addSourcePage() }
            if (!app.premium) Txt(t("Ücretsiz sürümde bir yayın listesi kullanılır. Premium ile istediğin kadar ekle.", "The free version uses one playlist. Add as many as you like with Premium."), 14, 400, C.mut, Modifier.fillMaxWidth().padding(top = 12.dp), align = TextAlign.Center) }
    }
    ask?.let { s -> Sheet({ ask = null }) { Title(t("${s.name} kaldırılsın mı?", "Remove ${s.name}?"), 30); Txt(t("Kanalları ve filmleri uygulamadan silinir. İndirdiklerin kalır.", "Its channels and movies leave the app. Your downloads stay."), 15, 400, C.mut, Modifier.padding(vertical = 10.dp)); Btn(t("Kaldır", "Remove"), Modifier.fillMaxWidth(), bg = C.live, primary = false) { app.removeSource(s.id); ask = null }; Btn(t("Vazgeç", "Cancel"), Modifier.fillMaxWidth().padding(top = 8.dp), primary = false) { ask = null } } } }
}

@Composable
fun Profiles(app: AppState) {
    var edit by remember { mutableStateOf(false) }; var form by remember { mutableStateOf<Profile?>(null) }
    Box(Modifier.fillMaxSize().background(C.ground)) {
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, topInset() + 14.dp, 20.dp, 30.dp + bottomInset()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(2) }) { Column { Logo(36.dp); Title(if (edit) t("Profilleri düzenle", "Edit profiles") else t("Kim izliyor?", "Who's watching?"), 52, Modifier.padding(top = 18.dp, bottom = 10.dp)) } }
            items(app.saved.profiles, key = { it.id }) { pr -> Box(Modifier.height(230.dp).clip(RoundedCornerShape(18.dp)).tap(pr.name) { if (edit) form = pr else app.choose(pr) }) {
                Scene(scene(pr.art), Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(fade(Color.Transparent, Color(0xE016070C))).padding(14.dp, 60.dp, 14.dp, 12.dp)) { Title(pr.name, 32, lines = 1); Txt(if (pr.kids) t("Çocuk profili", "Kids profile") else t("Tüm içerikler", "All content"), 14, 400, C.soft) }
                if (edit || pr.locked || app.profileLocked(pr)) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(32.dp).background(Color(0xB316070C), CircleShape), Alignment.Center) { Ic(if (edit) I.menu else if (app.profileLocked(pr)) I.crown else I.lock, 17.dp) } } }
            item(span = { GridItemSpan(2) }) { Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
                Btn(t("Profil ekle", "Add profile"), Modifier.weight(1f), if (app.canAddProfile) I.plus else I.crown, false) { app.guarded { if (app.canAddProfile) form = Profile(app.newId(), "", sceneNames().random()) else app.open(Screen.Premium) } }
                Btn(if (edit) t("Bitti", "Done") else t("Düzenle", "Edit"), Modifier.weight(1f), primary = false) { app.guarded { edit = !edit } } } }
            item(span = { GridItemSpan(2) }) { Txt(t("Her profilin favorileri, geçmişi ve önerileri ayrı tutulur.", "Each profile keeps its own favorites, history and suggestions."), 14, 400, C.mut, Modifier.fillMaxWidth().padding(top = 6.dp), align = TextAlign.Center) }
        }
        form?.let { f0 -> var f by remember(f0.id) { mutableStateOf(f0) }; val exists = app.saved.profiles.any { it.id == f.id }
            Sheet({ form = null }) {
                Field(t("Ad", "Name"), f.name) { f = f.copy(name = it.take(16)) }
                LazyRow(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(sceneNames()) { n -> Scene(scene(n), Modifier.size(62.dp).clip(RoundedCornerShape(14.dp)).border(if (n == f.art) 3.dp else 0.dp, if (n == f.art) C.sil else Color.Transparent, RoundedCornerShape(14.dp)).tap(n) { f = f.copy(art = n) }) } }
                RowItem(I.kid, t("Çocuk profili", "Kids profile"), sub = t("Yalnız çocuk ve aile içerikleri", "Kids and family content only"), toggle = f.kids) { f = f.copy(kids = !f.kids) }
                if (app.settings.pin.isNotEmpty()) RowItem(I.lock, t("PIN ile aç", "Open with PIN"), toggle = f.locked) { f = f.copy(locked = !f.locked) }
                Btn(t("Kaydet", "Save"), Modifier.fillMaxWidth().padding(top = 12.dp), enabled = f.name.isNotBlank()) { app.saveProfile(f.copy(name = f.name.trim())); form = null }
                if (exists && app.saved.profiles.size > 1) Btn(t("Profili sil", "Delete profile"), Modifier.fillMaxWidth().padding(top = 8.dp), primary = false) { app.removeProfile(f.id); form = null }
            } }
    }
}

@Composable
fun PinPad(app: AppState, s: Screen.Pin) {
    var pin by remember { mutableStateOf("") }; var first by remember { mutableStateOf<String?>(null) }; var wrong by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    fun ok() { app.back(); s.then() }
    fun add(d: String) {
        if (pin.length >= 4) return
        pin += d; wrong = false
        if (pin.length == 4) scope.launch { delay(180)
            if (s.create) { if (first == null) { first = pin; pin = "" } else if (first == pin) { val h = app.hash(pin); app.settings { it.copy(pin = h) }; ok() } else { first = null; pin = ""; wrong = true } }
            else if (app.checkPin(pin)) ok() else { pin = ""; wrong = true } }
    }
    val bio = !s.create && app.settings.biometric && app.p.hasBiometrics
    fun face() { scope.launch { if (app.p.biometrics(s.title)) ok() } }
    LaunchedEffect(Unit) { if (bio) face() }
    Box(Modifier.fillMaxSize().background(C.ground)) {
        Scene(scene("gece"), Modifier.fillMaxSize().blur(16.dp).alpha(.4f)); Box(Modifier.fillMaxSize().background(Color(0x8016070C)))
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomInset()), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("", app::back); Spacer(Modifier.weight(.5f))
            Title(if (s.create && first != null) t("PIN'i bir kez daha gir", "Enter the PIN again") else s.title, 42, Modifier.padding(horizontal = 30.dp), align = TextAlign.Center)
            Txt(if (wrong) (if (s.create) t("İki PIN aynı değil. Yeniden belirle.", "The PINs don't match. Start again.") else t("PIN yanlış. Yeniden dene.", "Wrong PIN. Try again.")) else s.note, 15, 400, if (wrong) C.gold else C.soft, Modifier.padding(30.dp, 10.dp), align = TextAlign.Center)
            Row(Modifier.padding(vertical = 22.dp).semantics { contentDescription = "${pin.length} / 4" }, Arrangement.spacedBy(18.dp)) { repeat(4) { Box(Modifier.size(16.dp).border(2.dp, C.sil, CircleShape).background(if (it < pin.length) C.sil else Color.Transparent, CircleShape)) } }
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("f", "0", "d")).forEach { r -> Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(26.dp)) { r.forEach { k -> when (k) {
                "f" -> Box(Modifier.size(76.dp)) { if (bio) IconBtn(I.face, t("Yüz tanıma ile aç", "Unlock with Face ID"), size = 76.dp, icon = 30.dp) { face() } }
                "d" -> IconBtn(I.del, t("Son haneyi sil", "Delete digit"), size = 76.dp, icon = 30.dp) { pin = pin.dropLast(1) }
                else -> Box(Modifier.size(76.dp).clip(CircleShape).background(C.glass).tap { add(k) }, Alignment.Center) { Txt(k, 30, 500) } } } } }
            Spacer(Modifier.weight(1f))
        }
    }
}

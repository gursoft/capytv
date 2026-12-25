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
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) { Txt(title, 15, 600, C.mut, Modifier.padding(4.dp, 18.dp, 4.dp, 8.dp)); Card(content = content) }

@Composable
fun SettingsPage(app: AppState) {
    val s = app.settings; var lang by remember { mutableStateOf(false) }
    fun needPin(go: () -> Unit) { if (s.pin.isEmpty()) go() else app.open(Screen.Pin(t("Ebeveyn denetimi", "Parental controls"), t("PIN'ini gir.", "Enter your PIN."), false, go)) }
    Box { Page(t("Ayarlar", "Settings"), app::back) {
        item { Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(18.dp)).tap(t("Profil değiştir", "Switch profile")) { app.open(Screen.Profiles) }) { Scene(scene(app.profile.art), Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xD916070C), Color(0x1016070C))))); Column(Modifier.fillMaxHeight().padding(16.dp), Arrangement.SpaceBetween) { Column { Title(app.profile.name, 36, lines = 1); Txt(if (app.profile.kids) t("Çocuk profili", "Kids profile") else t("${app.mine.favorites.size} favori kanal", "${app.mine.favorites.size} favorite channels"), 15, 400, C.soft) }; Txt(t("Profil değiştir", "Switch profile"), 15, 700) } } }
        item { Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.wine).tap(t("Premium", "Premium")) { if (app.premium) app.p.manageSubscription() else app.open(Screen.Premium) }.padding(16.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Ic(I.crown, 26.dp, C.gold); Column(Modifier.weight(1f)) { Txt("CapyTV Premium", 17, 700); Txt(if (app.premium) t("Açık. Aboneliği yönet", "Active. Manage subscription") else t("Sınırsız liste, küçük pencere, AirPlay, kayıt ve indirme", "Unlimited playlists, small window, AirPlay, recording and downloads"), 14, 400, C.soft) }; Ic(I.right, 17.dp) } }
        item { Group(t("Yayın", "Content")) {
            RowItem(I.server, t("Yayın kaynakları", "Sources"), "${app.saved.sources.size}") { app.open(Screen.Sources) }
            RowItem(I.guide, t("Rehber saat kayması", "Guide time shift"), t("${if (s.epgShift > 0) "+" else ""}${s.epgShift} saat", "${if (s.epgShift > 0) "+" else ""}${s.epgShift} h")) { app.settings { it.copy(epgShift = if (it.epgShift >= 4) -4 else it.epgShift + 1) } }
            RowItem(I.rows, t("Kategorileri düzenle", "Edit categories"), t("${s.hiddenGroups.size} gizli", "${s.hiddenGroups.size} hidden")) { app.open(Screen.Groups) }
            RowItem(I.refresh, t("Her gün otomatik yenile", "Refresh every day"), toggle = s.autoRefresh) { app.settings { it.copy(autoRefresh = !it.autoRefresh) } } } }
        item { Group(t("Oynatma", "Playback")) {
            RowItem(I.pip, t("Aşağı okla küçük pencere", "Minimize with the down arrow"), if (app.premium) "" else "Premium", t("Kapalıyken aşağı ok yayını kapatır", "When off, the down arrow stops playback"), if (app.premium) s.pipDown else null) { app.withPremium { app.settings { it.copy(pipDown = !it.pipDown) } } }
            RowItem(I.two, t("Uygulamadan çıkınca küçük pencere", "Small window when you leave the app"), if (app.premium) "" else "Premium", if (app.p.isIos) t("HLS ve MP4 yayınlarda çalışır", "Works with HLS and MP4 streams") else "", if (app.premium) s.pipLeave else null) { app.withPremium { app.pipLeave(!s.pipLeave) } }
            RowItem(I.vol, t("Sesi arka planda sürdür", "Keep audio in the background"), toggle = s.background) { app.settings { it.copy(background = !it.background) } }
            RowItem(I.aspect, t("Görüntüyü ekrana doldur", "Fill the screen"), toggle = s.fill) { app.settings { it.copy(fill = !it.fill) } }
            RowItem(I.sub, t("Altyazı boyutu", "Subtitle size"), listOf(t("Küçük", "Small"), t("Orta", "Medium"), t("Büyük", "Large"))[s.subSize]) { app.subtitleStyle((s.subSize + 1) % 3, s.subColor) }
            RowItem(I.speed, t("Yayın testi", "Stream test")) { app.open(Screen.StreamTest) } } }
        item { Group(t("Güvenlik", "Safety")) {
            RowItem(I.kid, t("Ebeveyn denetimi", "Parental controls"), if (s.pin.isEmpty()) t("Kapalı", "Off") else t("Açık", "On")) { needPin { app.open(Screen.Parental) } }
            if (app.p.hasBiometrics && s.pin.isNotEmpty()) RowItem(I.face, t("PIN yerine yüz veya parmak izi", "Use Face ID or fingerprint for PIN"), toggle = s.biometric) { app.settings { it.copy(biometric = !it.biometric) } } } }
        item { Group(t("Uygulama", "App")) {
            RowItem(I.globe, t("Dil", "Language"), when (s.lang) { "tr" -> "Türkçe"; "en" -> "English"; else -> t("Telefonun dili", "Phone language") }) { lang = true }
            RowItem(I.crown, t("Altın uygulama simgesi", "Gold app icon"), if (app.premium) "" else "Premium", toggle = if (app.premium) s.goldIcon else null) { app.withPremium { app.settings { it.copy(goldIcon = !it.goldIcon) }; app.syncIcon() } }
            RowItem(I.dl, t("Depolama", "Storage"), sizeText(app.usedBytes)) { app.libraryTab = 2; app.home(4) }
            RowItem(I.bell, t("Hatırlatmalar", "Reminders"), "${app.saved.reminders.size}") { app.open(Screen.Alerts) }
            RowItem(I.info, t("Hakkında", "About")) { app.open(Screen.About) } } }
        item { Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Logo(40.dp); Txt(app.p.version, 14, 400, C.mut, Modifier.padding(top = 6.dp)) } }
    }
    if (lang) Sheet({ lang = false }) { listOf("" to t("Telefonun dili", "Phone language"), "tr" to "Türkçe", "en" to "English").forEach { (k, n) -> SheetRow(if (s.lang == k) I.check else I.globe, n) { app.settings { it.copy(lang = k) }; Lang.apply(k, app.p.systemLanguage()); lang = false } } } }
}

@Composable
fun Parental(app: AppState) {
    val s = app.settings; val kids = app.saved.profiles.filter { it.kids }
    Page(t("Ebeveyn denetimi", "Parental controls"), app::back) {
        if (kids.isEmpty()) item { Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp))) { Scene(scene("balon"), Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(fade(Color.Transparent, Color(0xE016070C)))); Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) { Title(t("Çocuk profili yok", "No kids profile"), 32); Txt(t("Profillerden bir çocuk profili ekle, süre ve saat sınırı koy.", "Add a kids profile, then set time limits."), 14, 400, C.soft); } } ; Btn(t("Profillere git", "Go to profiles"), Modifier.fillMaxWidth().padding(top = 10.dp), primary = false) { app.open(Screen.Profiles) } }
        items(kids, key = { it.id }) { k -> val today = app.saved.data[k.id]?.let { if (it.watchedDay == Time.dayKey(app.now)) it.watchedMinutes else 0 } ?: 0
            Column(Modifier.padding(bottom = 12.dp)) { Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp))) { Scene(scene(k.art), Modifier.fillMaxSize()); Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(fade(Color.Transparent, Color(0xE016070C))).padding(16.dp, 50.dp, 16.dp, 12.dp)) { Title(k.name, 34, lines = 1); Txt(t("Bugün $today dakika izledi", "Watched $today minutes today"), 15) } }
                Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.s1).padding(14.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(t("Günlük süre", "Daily limit"), 15, 600); Txt(if (k.dailyMinutes == 0) t("Sınırsız", "No limit") else dur(k.dailyMinutes), 15, 600) }
                    var v by remember(k.id) { mutableStateOf(k.dailyMinutes / 180f) }; Slider(v, label = t("Günlük süre", "Daily limit"), onDone = { app.saveProfile(k.copy(dailyMinutes = (it * 12).toInt() * 15)) }) { v = it }
                    RowItem(I.moon, t("Akşam kapat", "Evening cutoff"), if (k.curfew == 0) t("Kapalı", "Off") else "${k.curfew}.00") { app.saveProfile(k.copy(curfew = when (k.curfew) { 0 -> 19; 22 -> 0; else -> k.curfew + 1 })) } } } }
        item { Group(t("Kilitler", "Locks")) {
            RowItem(I.lock, if (s.pin.isEmpty()) t("PIN belirle", "Set a PIN") else t("PIN'i değiştir", "Change PIN")) { app.open(Screen.Pin(t("Yeni PIN belirle", "Set a new PIN"), t("Dört haneli bir sayı seç.", "Choose a four-digit number."), true) { app.say(t("PIN kaydedildi", "PIN saved")) }) }
            if (s.pin.isNotEmpty()) RowItem(I.close, t("PIN'i kaldır", "Remove PIN")) { app.settings { it.copy(pin = "", biometric = false, lockSources = false) } }
            RowItem(I.film, t("Yetişkin kategorilerini gizle", "Hide adult categories"), toggle = s.hideAdult) { app.settings { it.copy(hideAdult = !it.hideAdult) } }
            if (s.pin.isNotEmpty()) RowItem(I.server, t("Kaynak eklemeyi kilitle", "Lock adding sources"), toggle = s.lockSources) { app.settings { it.copy(lockSources = !it.lockSources) } } }
            Txt(t("PIN varken yetişkin içerik, çocuk profilinden çıkış ve ayarlar kilitlenir.", "With a PIN, adult content, leaving a kids profile and settings are locked."), 13, 400, C.mut, Modifier.padding(4.dp, 12.dp)) }
    }
}

@Composable
fun GroupsPage(app: AppState) = Page(t("Kategorileri düzenle", "Edit categories"), app::back) {
    item { Txt(t("Kapattığın kategoriler uygulamanın hiçbir yerinde görünmez.", "Categories you turn off are hidden everywhere."), 15, 400, C.mut, Modifier.padding(bottom = 10.dp)) }
    items(app.allGroups, key = { it }) { g -> val on = g !in app.settings.hiddenGroups; Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap { app.settings { it.copy(hiddenGroups = if (on) it.hiddenGroups + g else it.hiddenGroups - g) } }, verticalAlignment = Alignment.CenterVertically) { Txt(g, 16, 500, modifier = Modifier.weight(1f), lines = 2); Switch(on) } }
}

@Composable
fun About(app: AppState) = Page(t("Hakkında", "About"), app::back) {
    item { Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { LogoMark(96.dp); Row(Modifier.padding(top = 12.dp)) { Txt("Capy", 32, 700); Txt("TV", 32, 700, C.teal) }; Txt(app.p.version, 15, 400, C.mut) } }
    item { Txt(t("CapyTV bir oynatıcıdır. Kanal, film ya da yayın listesi sunmaz ve satmaz. İzlediğin içerik, eklediğin kaynaktan gelir. Yalnızca izleme hakkın olan listeleri kullan.", "CapyTV is a player. It does not provide or sell channels, movies or playlists. What you watch comes from the source you add. Only use playlists you have the right to watch."), 16, lh = 1.5f) }
    item { Txt(t("Verilerin telefonunda kalır. CapyTV hesap açmaz, izlediklerini kimseye göndermez.", "Your data stays on your phone. CapyTV has no accounts and sends your viewing to no one."), 16, 400, C.soft, Modifier.padding(top = 14.dp), lh = 1.5f) }
    item { Card(Modifier.padding(top = 18.dp)) { RowItem(I.globe, "gursoft.com") { app.p.openUrl("https://www.gursoft.com") }; RowItem(I.info, t("Destek", "Support"), "info@gursoft.com") { app.p.openUrl("mailto:info@gursoft.com?subject=CapyTV") } } }
    item { Txt(t("Örnek içerikteki filmler Blender Vakfı'nındır (CC BY). Yazı tipi Sofia Sans (OFL).", "Sample movies are by the Blender Foundation (CC BY). Typeface: Sofia Sans (OFL).") + if (app.p.isIos) t(" Video çözücü: MobileVLCKit (LGPL 2.1).", " Video decoder: MobileVLCKit (LGPL 2.1).") else "", 13, 400, C.mut, Modifier.padding(top = 18.dp)) }
}

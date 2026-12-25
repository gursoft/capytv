package com.gursoft.capytv.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gursoft.capytv.AppState
import com.gursoft.capytv.core.Plan
import com.gursoft.capytv.core.t
import com.gursoft.capytv.ui.*
import kotlinx.coroutines.launch

private const val PRIVACY = "https://github.com/gursoft/capytv/blob/main/PRIVACY.md"
private const val EULA = "https://www.apple.com/legal/internet-services/itunes/dev/stdeula/"

@Composable
fun PremiumPage(app: AppState) {
    var plans by remember { mutableStateOf<List<Plan>?>(null) }; var sel by remember { mutableStateOf(1) }; var busy by remember { mutableStateOf(false) }; var tryNo by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tryNo) { plans = null; plans = app.p.plans().sortedBy { it.kind } }
    val l = plans; val plan = l?.firstOrNull { it.kind == sel } ?: l?.firstOrNull()
    Box(Modifier.fillMaxSize().background(C.ground)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(250.dp)) {
                Scene(scene("yorunge"), Modifier.fillMaxSize().fadeBottom(.4f))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp)) { Title(t("Bütün koltuklar senin", "Every seat is yours"), 46); Txt("CapyTV Premium", 16, 600, C.gold, Modifier.padding(top = 4.dp)) }
            }
            Column(Modifier.widthIn(max = 560.dp).padding(20.dp, 10.dp, 20.dp, 24.dp + bottomInset())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.weight(1f)); Cell(t("Ücretsiz", "Free"), C.mut); Cell("Premium", C.sil) }
                listOf(
                    Triple(t("Yayın listesi", "Playlists"), "1", t("Sınırsız", "Unlimited")), Triple(t("Canlı TV, film ve dizi", "Live TV, movies and series"), "+", "+"), Triple(t("Yayın akışı ve hatırlatma", "Guide and reminders"), "+", "+"),
                    Triple(t("Küçük pencere ve AirPlay", "Small window and AirPlay"), "", "+"), Triple(t("Kanal kaydı", "Channel recording"), "", "+"), Triple(t("Film ve bölüm indirme", "Movie and episode downloads"), "", "+"),
                    Triple(t("Çoklu ekran", "Multiview"), "", "+"), Triple(t("Arşivden izleme", "Archive replay"), "", "+"), Triple(t("Altyazı dosyası yükleme", "Subtitle files"), "", "+"), Triple(t("Profil", "Profiles"), "1", t("Sınırsız", "Unlimited")), Triple(t("Altın logo ve uygulama simgesi", "Gold logo and app icon"), "", "+"),
                ).forEach { (n, a, b) -> Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) { Txt(n, 15, 500, modifier = Modifier.weight(1f)); Cell(a, C.mut); Cell(b, C.sil) } }
                Spacer(Modifier.height(16.dp))
                when {
                    app.premium -> { Txt(t("Premium açık. Teşekkürler!", "Premium is active. Thank you!"), 17, 700, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), align = TextAlign.Center)
                        Btn(t("Aboneliği yönet", "Manage subscription"), Modifier.fillMaxWidth(), primary = false) { app.p.manageSubscription() } }
                    l == null -> Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.Center) { Spinner() }
                    l.isEmpty() -> { Txt(t("Tarifeler alınamadı. İnternet bağlantını kontrol et.", "Couldn't load the plans. Check your connection."), 15, 400, C.soft, Modifier.fillMaxWidth().padding(vertical = 12.dp), align = TextAlign.Center); Btn(t("Yeniden dene", "Try again"), Modifier.fillMaxWidth()) { tryNo++ } }
                    else -> {
                        l.forEach { p -> val on = p.kind == plan?.kind
                            Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) C.wine else C.s1).border(1.5.dp, if (on) C.sil else Color.Transparent, RoundedCornerShape(14.dp)).tap { sel = p.kind }.semantics { selected = on }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Txt(listOf(t("Aylık", "Monthly"), t("Yıllık", "Yearly"), t("Ömür boyu", "Lifetime"))[p.kind], 17, 700); Txt(listOf(t("Her ay yenilenir", "Renews every month"), t("Her yıl yenilenir", "Renews every year"), t("Tek ödeme, abonelik değil", "One payment, not a subscription"))[p.kind], 14, 400, C.soft) }
                                Txt(p.price + listOf(t(" / ay", " / month"), t(" / yıl", " / year"), "")[p.kind], 17, 700) } }
                        Btn(if (plan?.kind == 2) t("Satın al", "Buy") else t("Abone ol", "Subscribe"), Modifier.fillMaxWidth().padding(top = 6.dp), busy = busy) { val p = plan ?: return@Btn; busy = true
                            scope.launch { val r = app.p.buy(p.id); busy = false; when (r) { "ok" -> { app.say(t("Premium açıldı", "Premium is on")); app.setPremium(true); app.syncIcon(); if (app.top == com.gursoft.capytv.Screen.Premium) app.back() }; "pending" -> app.say(t("Satın alma onay bekliyor", "The purchase is waiting for approval")); "error" -> app.say(t("Satın alma tamamlanamadı", "The purchase didn't go through")) } } }
                        Txt(if (plan?.kind == 2) t("Ödeme bir kez alınır.", "You are charged once.") else t("Abonelik, dönem bitmeden en az 24 saat önce iptal edilmezse aynı fiyattan yenilenir. Mağaza hesabının ayarlarından istediğin zaman iptal edebilirsin.", "The subscription renews at the same price unless you cancel at least 24 hours before the period ends. Cancel anytime in your store account settings."), 13, 400, C.mut, Modifier.fillMaxWidth().padding(top = 12.dp), align = TextAlign.Center)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceEvenly) {
                    if (!app.premium) Link(t("Geri yükle", "Restore")) { if (!busy) { busy = true; scope.launch { val ok = app.p.restorePurchases(); busy = false; app.say(if (ok) t("Premium geri yüklendi", "Premium restored") else t("Geri yüklenecek satın alma yok", "No purchase to restore")) } } }
                    if (app.p.isIos) Link(t("Kullanım koşulları", "Terms of use")) { app.p.openUrl(EULA) }; Link(t("Gizlilik", "Privacy")) { app.p.openUrl(PRIVACY) } }
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { IconBtn(I.close, t("Kapat", "Close"), bg = Color(0x8C16070C), onClick = app::back); LogoMark(32.dp) }
    }
}

@Composable
private fun Cell(s: String, color: Color) = Box(Modifier.width(86.dp), Alignment.Center) { when (s) { "+" -> Ic(I.check, 20.dp, color, w = 2.4f); "" -> Ic(I.minus, 16.dp, Color(0xFF8D6B73)); else -> Txt(s, 14, 700, color, lines = 1) } }

@Composable
private fun Link(s: String, f: () -> Unit) = Box(Modifier.heightIn(min = 44.dp).tap(onClick = f).padding(horizontal = 6.dp), Alignment.Center) { Txt(s, 14, 600, C.soft) }

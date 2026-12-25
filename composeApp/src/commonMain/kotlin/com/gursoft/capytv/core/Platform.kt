package com.gursoft.capytv.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gursoft.capytv.player.Player

/** Bir indirmenin durumu. state: 0 sürüyor, 1 bitti, 2 hata */
class DownloadState(val id: String, val bytes: Long, val total: Long, val state: Int)

/** Premium tarifesi. kind: 0 aylık, 1 yıllık, 2 ömür boyu */
class Plan(val id: String, val kind: Int, val price: String)

/** Telefona özgü işler: AndroidPlatform.kt ve IosPlatform.kt. */
interface Platform {
    val isIos: Boolean
    val version: String
    fun systemLanguage(): String
    fun now(): Long
    fun offsetSeconds(ms: Long): Int
    /** Ayar ve önbellek klasörü */
    val dataDir: String
    /** İndirme ve kayıt klasörü */
    val mediaDir: String
    fun freeBytes(): Long

    fun createPlayer(): Player
    @Composable fun Video(player: Player, modifier: Modifier)
    /** Tam ekran oynatıcı: yatay ve sistem çubukları gizli */
    fun fullscreen(on: Boolean)
    fun keepAwake(on: Boolean)
    /** AirPlay / yansıtma seçicisi */
    fun showCast()
    fun systemVolume(delta: Int)
    /** 0..1; negatif değer yalnız okur */
    fun brightness(v: Float): Float

    /** .m3u ya da altyazı seçer; dosyanın uygulama içindeki kopyasının yolunu döner. */
    suspend fun pickFile(): String?
    suspend fun requestNotifications(): Boolean
    fun schedule(id: Int, title: String, body: String, at: Long)
    fun unschedule(id: Int)
    fun startDownload(id: String, url: String, path: String, title: String)
    fun cancelDownload(id: String)
    fun downloads(): List<DownloadState>
    val hasBiometrics: Boolean
    suspend fun biometrics(reason: String): Boolean
    fun openUrl(url: String)
    fun share(text: String)

    /** Mağazadaki Premium durumu: -1 bilinmiyor, 0 yok, 1 var */
    fun premium(): Int
    suspend fun plans(): List<Plan>
    /** "ok", "cancel", "pending" ya da "error" */
    suspend fun buy(id: String): String
    suspend fun restorePurchases(): Boolean
    fun manageSubscription()
    /** Ana ekrandaki simge: altın ya da beyaz */
    fun goldIcon(on: Boolean)
    @Composable fun Back(enabled: Boolean, onBack: () -> Unit)
}

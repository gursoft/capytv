package com.gursoft.capytv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import com.gursoft.capytv.core.DownloadState
import com.gursoft.capytv.core.Plan
import com.gursoft.capytv.core.Platform
import com.gursoft.capytv.data.Source
import com.gursoft.capytv.data.SourceType
import com.gursoft.capytv.player.Player
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import kotlin.coroutines.resume

interface TextCallback { fun onResult(value: String?) }
interface FlagCallback { fun onResult(ok: Boolean) }
interface PlansCallback { fun onResult(list: List<Plan>) }

/** iosApp/iosApp/DualPlayer.swift */
interface IosPlayer : Player { fun surface(): UIView }

/** iosApp/iosApp/NativeBridge.swift */
interface IosNative {
    fun version(): String
    fun language(): String
    fun dataFolder(): String
    fun mediaFolder(): String
    fun freeBytes(): Long
    fun makePlayer(): IosPlayer
    fun fullscreen(on: Boolean)
    fun keepAwake(on: Boolean)
    fun showCast()
    fun systemVolume(delta: Int)
    fun brightness(v: Float): Float
    fun pickFile(done: TextCallback)
    fun requestNotifications(done: FlagCallback)
    fun schedule(id: Int, title: String, body: String, at: Long)
    fun unschedule(id: Int)
    fun startDownload(id: String, url: String, path: String)
    fun cancelDownload(id: String)
    fun downloads(): List<DownloadState>
    fun hasBiometrics(): Boolean
    fun biometrics(reason: String, done: FlagCallback)
    fun openUrl(url: String)
    fun share(text: String)
    fun premium(): Int
    fun plans(done: PlansCallback)
    fun buy(id: String, done: TextCallback)
    fun restorePurchases(done: FlagCallback)
    fun manageSubscription()
    fun goldIcon(on: Boolean)
}

class IosPlatform(private val n: IosNative) : Platform {
    override val isIos = true
    override val version: String get() = n.version()
    override fun systemLanguage() = n.language()
    override fun now(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
    override fun offsetSeconds(ms: Long): Int = NSTimeZone.localTimeZone.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(ms / 1000.0)).toInt()
    override val dataDir: String = n.dataFolder()
    override val mediaDir: String = n.mediaFolder()
    override fun freeBytes() = n.freeBytes()
    override fun createPlayer(): Player = n.makePlayer()

    @OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
    @Composable
    override fun Video(player: Player, modifier: Modifier) = key(player) {
        UIKitView(factory = { (player as IosPlayer).surface() }, modifier = modifier, properties = UIKitInteropProperties(interactionMode = null, isNativeAccessibilityEnabled = false))
    }

    override fun fullscreen(on: Boolean) = n.fullscreen(on)
    override fun keepAwake(on: Boolean) = n.keepAwake(on)
    override fun showCast() = n.showCast()
    override fun systemVolume(delta: Int) = n.systemVolume(delta)
    override fun brightness(v: Float) = n.brightness(v)
    override suspend fun pickFile(): String? = suspendCancellableCoroutine { c -> n.pickFile(object : TextCallback { override fun onResult(value: String?) { if (c.isActive) c.resume(value) } }) }
    override suspend fun requestNotifications(): Boolean = flag { n.requestNotifications(it) }
    override fun schedule(id: Int, title: String, body: String, at: Long) = n.schedule(id, title, body, at)
    override fun unschedule(id: Int) = n.unschedule(id)
    override fun startDownload(id: String, url: String, path: String, title: String) = n.startDownload(id, url, path)
    override fun cancelDownload(id: String) = n.cancelDownload(id)
    override fun downloads(): List<DownloadState> = n.downloads()
    override val hasBiometrics: Boolean get() = n.hasBiometrics()
    override suspend fun biometrics(reason: String): Boolean = flag { n.biometrics(reason, it) }
    override fun openUrl(url: String) = n.openUrl(url)
    override fun share(text: String) = n.share(text)
    override fun premium() = n.premium()
    override suspend fun plans(): List<Plan> = suspendCancellableCoroutine { c -> n.plans(object : PlansCallback { override fun onResult(list: List<Plan>) { if (c.isActive) c.resume(list) } }) }
    override suspend fun buy(id: String): String = suspendCancellableCoroutine { c -> n.buy(id, object : TextCallback { override fun onResult(value: String?) { if (c.isActive) c.resume(value ?: "error") } }) }
    override suspend fun restorePurchases(): Boolean = flag { n.restorePurchases(it) }
    override fun manageSubscription() = n.manageSubscription()
    override fun goldIcon(on: Boolean) = n.goldIcon(on)
    @Composable override fun Back(enabled: Boolean, onBack: () -> Unit) {}

    private suspend fun flag(call: (FlagCallback) -> Unit): Boolean = suspendCancellableCoroutine { c -> call(object : FlagCallback { override fun onResult(ok: Boolean) { if (c.isActive) c.resume(ok) } }) }
}

private var shared: AppState? = null

/** demo: ekran görüntüsü alırken açılacak ekran; normalde boş */
fun MainViewController(native: IosNative, demo: String): UIViewController {
    val app = shared ?: AppState(IosPlatform(native)).also { shared = it }
    if (demo.isNotEmpty()) app.scope.launch { openDemo(app, demo) }
    return ComposeUIViewController { App(app, splash = demo.isEmpty() || demo == "splash") }
}

private suspend fun openDemo(app: AppState, name: String) {
    if (name == "welcome" || name == "splash") return
    if (app.saved.sources.isEmpty()) app.addSource(Source("", SourceType.Demo, "Demo"))
    while (!app.ready) delay(100)
    app.home()
    if (app.mine.favorites.isEmpty()) app.channels.take(3).forEach { app.toggleFavorite(it.id) }
    app.channels.forEach { app.ensureEpg(it) }
    when (name) {
        "live" -> app.tab = 1
        "guide" -> app.tab = 2
        "movies" -> app.tab = 3
        "library" -> app.tab = 4
        "movie" -> app.open(Screen.MovieInfo(app.movies[1].id))
        "show" -> app.open(Screen.ShowInfo(app.shows[0].id))
        "play" -> app.playMovie(app.movies[1])
        "channel" -> app.playChannel(app.channels[1])
        "full" -> { app.playMovie(app.movies[0]); app.fullscreen(true) }
        "add" -> app.open(Screen.AddSource)
        "settings" -> app.open(Screen.Settings)
        "parental" -> app.open(Screen.Parental)
        "remote" -> app.open(Screen.Remote)
        "sports" -> app.open(Screen.Sports)
        "multi" -> app.open(Screen.Multi)
        "profiles" -> app.open(Screen.Profiles)
        "pin" -> app.open(Screen.Pin("PIN", "1234", true) {})
        "person" -> app.open(Screen.Person("Derek de Lint"))
        "search" -> app.open(Screen.Search)
        "premium" -> app.open(Screen.Premium)
        "mini" -> { app.playMovie(app.movies[0]); delay(4000); app.setPremium(true); app.minimize() }
    }
}

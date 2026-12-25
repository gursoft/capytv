package com.gursoft.capytv

import android.Manifest
import android.app.AlarmManager
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gursoft.capytv.core.DownloadState
import com.gursoft.capytv.core.Platform
import com.gursoft.capytv.player.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TimeZone
import kotlin.coroutines.resume

class AndroidPlatform(private val ctx: Context) : Platform {
    var activity: MainActivity? = null
    private val players = ArrayList<ExoPlayerImpl>()
    fun pauseAll() = players.forEach { it.pause() }

    override val isIos = false
    override val version: String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    override fun systemLanguage(): String = java.util.Locale.getDefault().language
    override fun now() = System.currentTimeMillis()
    override fun offsetSeconds(ms: Long) = TimeZone.getDefault().getOffset(ms) / 1000
    override val dataDir: String = File(ctx.filesDir, "capytv").apply { mkdirs() }.path
    override val mediaDir: String = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "media").apply { mkdirs() }.path
    override fun freeBytes() = File(mediaDir).usableSpace
    override fun createPlayer(): Player = ExoPlayerImpl(ctx, { activity }) { players -= it }.also { players += it }

    @Composable
    override fun Video(player: Player, modifier: Modifier) = key(player) {
        val p = player as ExoPlayerImpl
        AndroidView({ p.surface(it) }, modifier, onRelease = { p.detach(it) })
    }

    override fun fullscreen(on: Boolean) {
        val a = activity ?: return
        a.requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val c = WindowCompat.getInsetsController(a.window, a.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }
    override fun keepAwake(on: Boolean) { activity?.window?.let { if (on) it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
    override fun showCast() { open(Intent("android.settings.CAST_SETTINGS")) || open(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
    private fun open(i: Intent): Boolean = runCatching { (activity ?: ctx).startActivity(i.apply { if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }.isSuccess
    override fun systemVolume(delta: Int) { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).adjustStreamVolume(AudioManager.STREAM_MUSIC, if (delta > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
    override fun brightness(v: Float): Float {
        val w = activity?.window ?: return .5f
        if (v >= 0) w.attributes = w.attributes.apply { screenBrightness = v }
        return w.attributes.screenBrightness.takeIf { it >= 0 } ?: (Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
    }

    override suspend fun pickFile(): String? {
        val u = activity?.pick() ?: return null
        return withContext(Dispatchers.IO) { runCatching {
            val name = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "liste.m3u"
            val f = File(dataDir, File(name).name); ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; f.path
        }.getOrNull() }
    }

    override suspend fun requestNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return true
        return activity?.ask(Manifest.permission.POST_NOTIFICATIONS) ?: false
    }
    private fun pending(id: Int, title: String, body: String) = PendingIntent.getBroadcast(ctx, id, Intent(ctx, AlertReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("body", body), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    override fun schedule(id: Int, title: String, body: String, at: Long) { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(id, title, body)) }
    override fun unschedule(id: Int) { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(id, "", "")) }

    private val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val ids = ctx.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    override fun startDownload(id: String, url: String, path: String, title: String) {
        val r = DownloadManager.Request(Uri.parse(url)).setTitle(title).addRequestHeader("User-Agent", "CapyTV/1.0").setDestinationUri(Uri.fromFile(File(path))).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        ids.edit().putLong(id, runCatching { dm.enqueue(r) }.getOrDefault(-1)).apply()
    }
    override fun cancelDownload(id: String) { val k = ids.getLong(id, -1); if (k >= 0) dm.remove(k); ids.edit().remove(id).apply() }
    override fun downloads(): List<DownloadState> = ids.all.mapNotNull { (id, v) ->
        val k = v as? Long ?: return@mapNotNull null
        if (k < 0) return@mapNotNull DownloadState(id, 0, 0, 2)
        dm.query(DownloadManager.Query().setFilterById(k))?.use { c ->
            if (!c.moveToFirst()) return@use null
            fun l(n: String) = c.getLong(c.getColumnIndexOrThrow(n))
            DownloadState(id, l(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR), l(DownloadManager.COLUMN_TOTAL_SIZE_BYTES), when (l(DownloadManager.COLUMN_STATUS).toInt()) { DownloadManager.STATUS_SUCCESSFUL -> 1; DownloadManager.STATUS_FAILED -> 2; else -> 0 })
        }
    }

    override val hasBiometrics: Boolean get() = Build.VERSION.SDK_INT >= 28 && (ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) || (Build.VERSION.SDK_INT >= 29 && ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)))
    override suspend fun biometrics(reason: String): Boolean {
        val a = activity ?: return false
        if (Build.VERSION.SDK_INT < 28) return false
        return suspendCancellableCoroutine { k ->
            BiometricPrompt.Builder(a).setTitle(reason).setNegativeButton("PIN", a.mainExecutor) { _, _ -> if (k.isActive) k.resume(false) }.build()
                .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { if (k.isActive) k.resume(true) }
                    override fun onAuthenticationError(c: Int, m: CharSequence?) { if (k.isActive) k.resume(false) }
                })
        }
    }
    override fun openUrl(url: String) { open(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    override fun share(text: String) { open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
    private val billing = Billing(ctx) { activity }
    override fun premium() = billing.state
    override suspend fun plans() = billing.plans()
    override suspend fun buy(id: String) = billing.buy(id)
    override suspend fun restorePurchases() = billing.refresh()
    override fun manageSubscription() = openUrl("https://play.google.com/store/account/subscriptions?package=${ctx.packageName}")
    /** Simge, uygulama kapanmasın diye arka plana geçince değiştirilir */
    private var gold: Boolean? = null
    override fun goldIcon(on: Boolean) { gold = on }
    fun applyIcon() {
        val on = gold ?: return; gold = null
        fun set(name: String, state: Boolean) = ctx.packageManager.setComponentEnabledSetting(android.content.ComponentName(ctx, "com.gursoft.capytv.$name"),
            if (state) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
        runCatching { if (on) { set("IconGold", true); set("IconWhite", false) } else { set("IconWhite", true); set("IconGold", false) } }
    }
    @Composable override fun Back(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("reminders", "CapyTV", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(i.getIntExtra("id", 1), NotificationCompat.Builder(c, "reminders").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(i.getStringExtra("title")).setContentText(i.getStringExtra("body")).setAutoCancel(true).setContentIntent(open).build())
    }
}

package com.gursoft.capytv

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred

object Graph {
    private var holder: Pair<AndroidPlatform, AppState>? = null
    fun get(c: android.content.Context) = holder ?: AndroidPlatform(c.applicationContext).let { p -> (p to AppState(p)).also { holder = it } }
}

class MainActivity : ComponentActivity() {
    private var file: CompletableDeferred<Uri?>? = null
    private var permission: CompletableDeferred<Boolean>? = null
    private val files = registerForActivityResult(ActivityResultContracts.OpenDocument()) { file?.complete(it) }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestPermission()) { permission?.complete(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val (p, app) = Graph.get(this)
        p.activity = this
        setContent { App(app, splash = savedInstanceState == null) }
    }
    override fun onResume() { super.onResume(); Graph.get(this).first.activity = this }
    override fun onStop() { super.onStop(); val (p, app) = Graph.get(this); if (!app.settings.background && !isInPictureInPictureMode) p.pauseAll(); if (!isInPictureInPictureMode) p.applyIcon() }
    /** Uygulamadan çıkınca yayın küçük pencerede sürer */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint(); val app = Graph.get(this).second
        if (app.premium && app.item != null && app.snap.playing && app.settings.pipLeave && app.top != Screen.Multi) runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()) }
    }
    override fun onPictureInPictureModeChanged(on: Boolean, c: Configuration) { super.onPictureInPictureModeChanged(on, c); Graph.get(this).second.pipWindow = on }
    override fun onDestroy() { Graph.get(this).first.let { if (it.activity === this) it.activity = null }; super.onDestroy() }

    suspend fun pick(): Uri? { val d = CompletableDeferred<Uri?>().also { file = it }; files.launch(arrayOf("*/*")); return d.await() }
    suspend fun ask(name: String): Boolean { val d = CompletableDeferred<Boolean>().also { permission = it }; permissions.launch(name); return d.await() }
}

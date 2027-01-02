package com.emilioeh.tomo

import android.Manifest
import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emilioeh.tomo.check.CheckScreen
import com.emilioeh.tomo.check.reportText
import com.emilioeh.tomo.contracts.ExportedWav
import com.emilioeh.tomo.ui.Page
import com.emilioeh.tomo.ui.ShellActions
import com.emilioeh.tomo.ui.TomoShell
import com.emilioeh.tomo.ui.theme.TomoTheme

class MainActivity : ComponentActivity() {
    private val graph get() = (application as TomoApp).graph
    private var lessMotion by mutableStateOf(false)

    /** He pressed a check before Android asked about the microphone. It survives folding in between. */
    private var waiting: String? = null

    /** What needs the microphone on the pages. When he folds while Android asks, he taps once more. */
    private var afterYes: (() -> Unit)? = null

    private val askForMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        graph.permissionChanged()
        // Yes or no, the check runs. Without the microphone it says what it could not measure.
        waiting?.let(::runCheck) ?: if (allowed) afterYes?.invoke() else graph.model.tell(NO_MICROPHONE)
        waiting = null
        afterYes = null
    }

    private val askForApp = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { graph.recordApp(it.resultCode, it.data) }
    private val askForFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(graph::openFile) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tomo is always dark, so the clock and battery are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        volumeControlStream = AudioManager.STREAM_MUSIC
        waiting = savedInstanceState?.getString(WAITING)
        setContent {
            val checking by graph.life.checking.collectAsStateWithLifecycle()
            TomoTheme(lessMotion) { if (checking) Check() else Tomo() }
        }
    }

    override fun onStart() {
        super.onStart()
        lessMotion = !ValueAnimator.areAnimatorsEnabled()
        graph.life.shown()
    }

    override fun onStop() {
        super.onStop()
        graph.life.hidden()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(WAITING, waiting)
    }

    @Composable
    private fun Tomo() {
        val model = graph.model
        val ui by model.ui.collectAsStateWithLifecycle()
        val play by model.play.state.collectAsStateWithLifecycle()
        val sound by model.sound.state.collectAsStateWithLifecycle()

        BackHandler(ui.page != Page.PLAY) { model.openPage(Page.PLAY) }
        BackHandler(ui.page == Page.SONGS && ui.song != null) { model.showSong(null) }
        BackHandler(ui.over != null) { model.closeOver() }
        BackHandler(ui.setsSong && ui.songPart != null) { model.openSong() }
        BackHandler(ui.track && ui.trackTab == TrackTab.INSTRUMENT) { model.showTrackTab(TrackTab.SOUND) }
        BackHandler(ui.tomoBig) { model.showTomo(false) }
        BackHandler(ui.sheet != null) { model.closeSheet() }
        BackHandler(sound.catching != null, model.sound::throwAway)
        BackHandler(ui.kidLock) { } // the lock is the only way out
        KidProof(ui.kidLock)
        StayLit(ui.kidLock || ui.beatRuns || ui.metronome || play.rhythm || sound.catching != null || ui.tomoBig && model.dance.hears)

        val pinned = remember(ui.kidLock) { isPinned() }
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
        TomoShell(
            model,
            ShellActions(
                onCheckSetup = graph.life::openCheck,
                onPin = if (pinned) null else ::startLockTask,
                withMicrophone = ::withMicrophone,
                onRecordApp = { askForApp.launch(graph.appSound.question()) },
                onPickFile = { askForFile.launch(arrayOf("audio/*")) },
                onSend = ::send,
            ),
            bars = bars,
            opening = !graph.opened,
            onOpened = { graph.opened = true },
        )
    }

    @Composable
    private fun Check() {
        val check = graph.check
        val state by check.state.collectAsStateWithLifecycle()
        val played = remember { graph.life.played() }
        val shown = state.copy(played = played)
        BackHandler { graph.life.closeCheck() }
        CheckScreen(
            state = shown,
            onCheckPhone = { startCheck(PHONE) },
            onCheckFm1 = { startCheck(FM1) },
            onStop = check::stop,
            onShare = { share(reportText(shown)) },
            onWindowSize = check::windowSeen,
            onBack = graph.life::closeCheck,
        )
    }

    /** Hides Android's own bars while Kid Lock is on, and unpins Tomo when it ends. */
    @Composable
    private fun KidProof(on: Boolean) = LaunchedEffect(on) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) {
            bars.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars())
            if (isPinned()) stopLockTask()
        }
    }

    @Composable
    private fun StayLit(on: Boolean) {
        val view = LocalView.current
        DisposableEffect(on) {
            view.keepScreenOn = on
            onDispose { view.keepScreenOn = false }
        }
    }

    private fun isPinned() =
        getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    private fun runCheck(which: String) = if (which == PHONE) graph.check.checkPhoneSound() else graph.check.checkFm1()

    private fun mayListen() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun withMicrophone(then: () -> Unit) {
        if (mayListen()) return then()
        afterYes = then
        askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startCheck(which: String) {
        if (mayListen()) {
            runCheck(which)
        } else {
            waiting = which
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    internal fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    /** The mix he just made, to whichever app he picks. */
    internal fun send(mix: ExportedWav) {
        val sound = Uri.parse(mix.contentUri)
        val send = Intent(Intent.ACTION_SEND).setType(mix.type).putExtra(Intent.EXTRA_STREAM, sound).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(mix.fileName, sound) // so that the picker may look at it too
        startActivity(Intent.createChooser(send, null))
    }

    private companion object {
        const val NO_MICROPHONE = "Tomo needs your permission to listen. If Android doesn't ask, turn on Microphone for Tomo in your phone's settings."
        const val WAITING = "waiting"
        const val PHONE = "phone"
        const val FM1 = "fm1"
    }
}

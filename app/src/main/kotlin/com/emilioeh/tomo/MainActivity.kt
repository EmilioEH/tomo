package com.emilioeh.tomo

import android.Manifest
import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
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
import com.emilioeh.tomo.ui.ShellActions
import com.emilioeh.tomo.ui.TomoShell
import com.emilioeh.tomo.ui.theme.TomoTheme

class MainActivity : ComponentActivity() {
    private val graph get() = (application as TomoApp).graph
    private var lessMotion by mutableStateOf(false)

    /** He pressed a check or mic record before Android asked about the microphone. It survives folding in between. */
    private var waiting: String? = null
    private var pendingSlot: Int = 0

    private val askForMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        graph.permissionChanged()
        when (waiting) {
            PHONE, FM1 -> waiting?.let(::runCheck) // Yes or no, the check runs.
            MIC -> if (granted) graph.model.startMicSampling(pendingSlot)
        }
        waiting = null
    }

    private val pickAudioFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        graph.importSampleFile(pendingSlot, uri)
    }

    private val askForAppCapture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        graph.onAppCaptureConsent(pendingSlot, result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tomo is always dark, so the clock and battery are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        volumeControlStream = AudioManager.STREAM_MUSIC
        waiting = savedInstanceState?.getString(WAITING)
        pendingSlot = savedInstanceState?.getInt(PENDING_SLOT, 0) ?: 0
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
        outState.putInt(PENDING_SLOT, pendingSlot)
    }

    @Composable
    private fun Tomo() {
        val model = graph.model
        val ui by model.ui.collectAsStateWithLifecycle()
        val play by model.play.state.collectAsStateWithLifecycle()

        BackHandler(ui.sheet != null) { model.closeSheet() }
        BackHandler(ui.kidLock) { } // the lock is the only way out
        KidProof(ui.kidLock)
        StayLit(ui.kidLock || ui.metronome || play.rhythm || ui.tape.playing)

        val pinned = remember(ui.kidLock) { isPinned() }
        TomoShell(
            model,
            ShellActions(
                onCheckSetup = graph.life::openCheck,
                onPin = if (pinned) null else ::startLockTask,
                onStartMic = ::startMicSample,
                onPickFile = ::openSampleFile,
                onStartAppCapture = ::startAppSample,
                onShareWav = ::shareWav,
            ),
            bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues(),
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

    private fun startCheck(which: String) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runCheck(which)
        } else {
            waiting = which
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startMicSample(slot: Int) {
        pendingSlot = slot
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            graph.model.startMicSampling(slot)
        } else {
            waiting = MIC
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun openSampleFile(slot: Int) {
        pendingSlot = slot
        pickAudioFile.launch(arrayOf("audio/*"))
    }

    private fun startAppSample(slot: Int) {
        pendingSlot = slot
        askForAppCapture.launch(graph.createAppCaptureIntent(slot))
    }

    internal fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    internal fun shareWav(contentUri: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("audio/x-wav")
            .putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse(contentUri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(send, null))
    }

    private companion object {
        const val WAITING = "waiting"
        const val PENDING_SLOT = "pending_slot"
        const val PHONE = "phone"
        const val FM1 = "fm1"
        const val MIC = "mic"
    }
}

package com.emilioeh.tomo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emilioeh.tomo.check.CheckScreen
import com.emilioeh.tomo.check.reportText
import com.emilioeh.tomo.ui.theme.TomoTheme

class MainActivity : ComponentActivity() {
    private val graph get() = (application as TomoApp).graph

    /** What he pressed before Android asked about the microphone. A name, so it survives folding in between. */
    private var waiting: String? = null

    private val askForMicrophone = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        graph.permissionChanged()
        // Yes or no, the check runs. Without the microphone it says what it could not measure.
        when (waiting) {
            PHONE -> graph.check.checkPhoneSound()
            FM1 -> graph.check.checkFm1()
        }
        waiting = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tomo is always dark, so the clock and battery are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        waiting = savedInstanceState?.getString(WAITING)
        val check = graph.check
        setContent {
            val state by check.state.collectAsStateWithLifecycle()
            TomoTheme {
                CheckScreen(
                    state = state,
                    onCheckPhone = { startCheck(PHONE) },
                    onCheckFm1 = { startCheck(FM1) },
                    onStop = check::stop,
                    onShare = { share(reportText(state)) },
                    onWindowSize = check::windowSeen,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(WAITING, waiting)
    }

    private fun startCheck(which: String) {
        waiting = which
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (which == PHONE) graph.check.checkPhoneSound() else graph.check.checkFm1()
            waiting = null
        } else {
            askForMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    internal fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    private companion object {
        const val WAITING = "waiting"
        const val PHONE = "phone"
        const val FM1 = "fm1"
    }
}

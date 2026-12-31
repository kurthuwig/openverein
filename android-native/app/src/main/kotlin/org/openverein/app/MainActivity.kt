package org.openverein.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import org.openverein.app.ui.navigation.OpenVereinRoot
import org.openverein.app.ui.theme.OpenVereinTheme

class MainActivity : ComponentActivity() {
    private val incomingPairingUri = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        capturePairingIntent(intent)

        val app = application as OpenVereinApp
        setContent {
            OpenVereinTheme {
                val uri by incomingPairingUri.collectAsStateWithLifecycle()
                OpenVereinRoot(
                    app = app,
                    incomingPairingUri = uri,
                    onPairingUriConsumed = { incomingPairingUri.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        capturePairingIntent(intent)
    }

    private fun capturePairingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("openverein", ignoreCase = true) && data.host.equals("pair", ignoreCase = true)) {
            incomingPairingUri.value = data.toString()
        }
    }
}

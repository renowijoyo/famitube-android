package com.famitube.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.rememberNavController
import com.famitube.app.ui.navigation.FamiTubeNavGraph
import com.famitube.app.ui.theme.FamiTubeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as FamiTubeApp
        val repository = app.repository
        handleIncomingIntent(intent, repository)

        setContent {
            val themeMode by repository.getPreferences().themeModeFlow.collectAsState()
            val darkTheme = when (themeMode) {
                "DARK" -> true
                "LIGHT" -> false
                else -> isSystemInDarkTheme()
            }
            FamiTubeTheme(darkTheme = darkTheme) {
                val navController = rememberNavController()
                FamiTubeNavGraph(
                    navController = navController,
                    repository = repository
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val app = application as FamiTubeApp
        handleIncomingIntent(intent, app.repository)
    }

    private fun handleIncomingIntent(intent: Intent?, repository: com.famitube.app.data.repository.FamiTubeRepository) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            if (!shared.isNullOrBlank()) {
                repository.emitSharedText(shared)
            }
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.action = Intent.ACTION_MAIN
            return
        }
        val data = intent.data ?: return
        if (data.scheme == "famitube" && data.host == "auth-callback") {
            repository.emitOAuthCallback(data)
        }
    }
}

package com.example.macronomocon

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.macronomocon.ui.MacronomoconApp
import com.example.macronomocon.ui.theme.MacronomOconTheme

class MainActivity : ComponentActivity() {
    private var deepLinkRecipeId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MacronomoconApplication).container
        if (savedInstanceState == null) {
            container.handleAuthRedirect(intent)
            deepLinkRecipeId = extractRecipeId(intent)
        }
        setContent {
            val darkSetting by container.appearance.darkMode.collectAsStateWithLifecycle()
            val dark = darkSetting ?: isSystemInDarkTheme()
            // Status and navigation bar icons follow the app's theme, not only the device setting.
            LaunchedEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            MacronomOconTheme(darkTheme = dark) {
                MacronomoconApp(
                    container = container,
                    initialRecipeId = deepLinkRecipeId,
                    onDeepLinkConsumed = { deepLinkRecipeId = null }
                )
            }
        }
    }

    // singleTask: the OAuth redirect or shared recipe link reuses this activity instead of stacking a new one.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        (application as MacronomoconApplication).container.handleAuthRedirect(intent)
        extractRecipeId(intent)?.let { deepLinkRecipeId = it }
    }

    private fun extractRecipeId(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme == "macronomocon" && data.host == "recipe") {
            return data.getQueryParameter("id")
        }
        return null
    }
}

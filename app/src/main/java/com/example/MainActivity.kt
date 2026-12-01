package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemePreferences
import com.example.data.ThemePreferencesRepository
import com.example.ui.screens.WidgetCraftRoot
import com.example.ui.theme.WidgetCraftTheme
import com.example.widget.WidgetCraftAppWidgetProvider
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingEditWidgetId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetConfigureEditIntent(intent)

        setContent {
            val themeRepo = remember { ThemePreferencesRepository(applicationContext) }
            val themePrefs by themeRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = ThemePreferences()
            )
            val scope = rememberCoroutineScope()

            WidgetCraftTheme(
                themeMode = themePrefs.themeMode,
                palette = themePrefs.palette
            ) {
                WidgetCraftRoot(
                    themePrefs = themePrefs,
                    editWidgetIdRequest = pendingEditWidgetId,
                    onConsumeEditWidgetRequest = { pendingEditWidgetId = null },
                    onThemeModeChange = { mode ->
                        scope.launch { themeRepo.setThemeMode(mode) }
                    },
                    onPaletteChange = { palette ->
                        scope.launch { themeRepo.setPalette(palette) }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetConfigureEditIntent(intent)
    }

    private fun handleWidgetConfigureEditIntent(intent: Intent?) {
        val widgetId = intent?.getLongExtra(WidgetCraftAppWidgetProvider.EXTRA_EDIT_WIDGET_ID, -1L) ?: -1L
        if (widgetId > 0L) {
            pendingEditWidgetId = widgetId
        }
    }
}

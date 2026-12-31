package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.AppThemeMode
import com.example.ui.LunaAppRoot
import com.example.ui.LunaViewModel
import com.example.ui.theme.LunaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as LunaApplication).container

        setContent {
            val viewModel: LunaViewModel = viewModel(
                factory = LunaViewModel.Factory(applicationContext, appContainer),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = uiState.preferences.themeMode
            val useDark = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(useDark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }

            LunaTheme(themeMode = themeMode) {
                LunaAppRoot(uiState = uiState, viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        HolidayIconManager.syncLauncherIcon(applicationContext)
    }
}

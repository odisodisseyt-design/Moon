package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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

            LunaTheme(themeMode = uiState.preferences.themeMode) {
                LunaAppRoot(uiState = uiState, viewModel = viewModel)
            }
        }
    }
}

package com.drift.schedule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drift.schedule.ui.DriftScheduleScreen
import com.drift.schedule.ui.ScheduleViewModel
import com.drift.schedule.ui.theme.DriftScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: ScheduleViewModel = viewModel()
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (uiState.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            DriftScheduleTheme(darkTheme = darkTheme) {
                DriftScheduleScreen(viewModel = vm)
            }
        }
    }
}

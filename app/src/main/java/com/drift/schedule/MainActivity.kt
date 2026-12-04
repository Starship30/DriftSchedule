package com.drift.schedule

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drift.schedule.ui.DriftScheduleScreen
import com.drift.schedule.ui.ScheduleViewModel
import com.drift.schedule.ui.theme.DriftScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DriftScheduleTheme {
                val vm: ScheduleViewModel = viewModel()
                DriftScheduleScreen(viewModel = vm)
            }
        }
    }
}

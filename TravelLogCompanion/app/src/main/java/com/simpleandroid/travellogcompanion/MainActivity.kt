package com.simpleandroid.travellogcompanion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.simpleandroid.travellogcompanion.ui.AppRoot
import com.simpleandroid.travellogcompanion.ui.AppViewModel
import com.simpleandroid.travellogcompanion.ui.theme.TravelLogCompanionTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TravelLogCompanionTheme {
                AppRoot(viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app is the moment to save a copy of the data, if a backup folder is set up
        viewModel.backupIfNeeded()
    }
}

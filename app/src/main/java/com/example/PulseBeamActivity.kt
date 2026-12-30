package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.PulseBeamApp
import com.example.ui.theme.PulseBeamTheme

class PulseBeamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseBeamTheme {
                val viewModel: MainViewModel = viewModel()
                PulseBeamApp(viewModel = viewModel)
            }
        }
    }
}

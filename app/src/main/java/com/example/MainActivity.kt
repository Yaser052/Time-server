package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BenchmarkScreen
import com.example.ui.theme.StratumPulseTheme
import com.example.viewmodel.BenchmarkViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            StratumPulseTheme {
                val viewModel: BenchmarkViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                BenchmarkScreen(
                    uiState = uiState,
                    onServerInputChange = viewModel::onServerInputChanged,
                    onWorkerCredentialChange = viewModel::onWorkerCredentialChanged,
                    onClearInput = viewModel::clearServerInput,
                    onStartClick = viewModel::startBenchmark,
                    onStopClick = viewModel::stopBenchmark
                )
            }
        }
    }
}

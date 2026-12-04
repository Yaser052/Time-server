package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.model.PoolBenchmarkResult
import com.example.model.ServerScanState
import com.example.model.StratumAddressParser
import com.example.stratum.PoolBenchmarkRunner
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BenchmarkUiState(
    val serverInputText: String = "",
    val workerCredential: String = PreferencesRepository.DEFAULT_WORKER,
    val isScanning: Boolean = false,
    val currentServerIndex: Int = 0,
    val totalServers: Int = 0,
    val results: List<PoolBenchmarkResult> = emptyList(),
    val inputValidationMessage: String? = null,
    val hasCompletedRun: Boolean = false
) {
    val parsedServerCount: Int
        get() = StratumAddressParser.parseServerList(serverInputText).size

    val rankedResults: List<PoolBenchmarkResult>
        get() = results.sortedWith(PoolBenchmarkResult.RANKING_COMPARATOR)

    val fastestWinner: PoolBenchmarkResult?
        get() = rankedResults.firstOrNull { it.hasMeasuredShareResponse }

    val activeServer: PoolBenchmarkResult?
        get() = results.firstOrNull {
            it.scanState != ServerScanState.PENDING &&
                it.scanState != ServerScanState.COMPLETED &&
                it.scanState != ServerScanState.FAILED
        }

    val completedCount: Int
        get() = results.count {
            it.scanState == ServerScanState.COMPLETED || it.scanState == ServerScanState.FAILED
        }
}

class BenchmarkViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesRepository(application.applicationContext)
    private val runner = PoolBenchmarkRunner()

    private val _uiState = MutableStateFlow(BenchmarkUiState())
    val uiState: StateFlow<BenchmarkUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    init {
        viewModelScope.launch {
            val savedServers = prefs.serverListFlow.first()
            val savedWorker = prefs.workerCredentialFlow.first()
            _uiState.update {
                it.copy(
                    serverInputText = savedServers,
                    workerCredential = savedWorker
                )
            }
        }
    }

    fun onServerInputChanged(text: String) {
        _uiState.update {
            it.copy(
                serverInputText = text,
                inputValidationMessage = null
            )
        }
        viewModelScope.launch {
            prefs.saveServerList(text)
        }
    }

    fun onWorkerCredentialChanged(worker: String) {
        _uiState.update { it.copy(workerCredential = worker) }
        viewModelScope.launch {
            prefs.saveWorkerCredential(worker)
        }
    }

    fun clearServerInput() {
        if (_uiState.value.isScanning) return
        onServerInputChanged("")
    }

    fun startBenchmark() {
        if (_uiState.value.isScanning) return

        val endpoints = StratumAddressParser.parseServerList(_uiState.value.serverInputText)
        if (endpoints.isEmpty()) {
            _uiState.update {
                it.copy(inputValidationMessage = "Paste at least one Stratum server address (e.g. host:port).")
            }
            return
        }

        val initialResults = endpoints.map { endpoint ->
            PoolBenchmarkResult(
                endpoint = endpoint,
                scanState = ServerScanState.PENDING,
                statusDetail = "Queued"
            )
        }

        _uiState.update {
            it.copy(
                isScanning = true,
                currentServerIndex = 0,
                totalServers = endpoints.size,
                results = initialResults,
                inputValidationMessage = null,
                hasCompletedRun = false
            )
        }

        val workerCred = _uiState.value.workerCredential.trim()
            .ifEmpty { PreferencesRepository.DEFAULT_WORKER }

        scanJob = viewModelScope.launch {
            try {
                for (index in endpoints.indices) {
                    val endpoint = endpoints[index]
                    _uiState.update { it.copy(currentServerIndex = index + 1) }

                    runner.benchmarkServer(
                        endpoint = endpoint,
                        defaultWorker = workerCred,
                        onUpdate = { updated ->
                            _uiState.update { state ->
                                val mutable = state.results.toMutableList()
                                val matchIdx = mutable.indexOfFirst { it.endpoint.id == updated.endpoint.id }
                                if (matchIdx >= 0) {
                                    mutable[matchIdx] = updated
                                }
                                state.copy(results = mutable)
                            }
                        }
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        hasCompletedRun = true
                    )
                }
            }
        }
    }

    fun stopBenchmark() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { state ->
            val updated = state.results.map { result ->
                if (result.scanState != ServerScanState.COMPLETED && result.scanState != ServerScanState.FAILED) {
                    result.copy(
                        scanState = if (result.hasMeasuredShareResponse) ServerScanState.COMPLETED else ServerScanState.FAILED,
                        statusDetail = if (result.hasMeasuredShareResponse) {
                            "Stopped • ${result.acceptedShares} valid share(s) measured"
                        } else {
                            "Stopped before valid share measurement"
                        }
                    )
                } else {
                    result
                }
            }
            state.copy(
                isScanning = false,
                results = updated,
                hasCompletedRun = true
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
    }
}

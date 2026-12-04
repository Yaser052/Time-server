package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.PoolBenchmarkResult
import com.example.ui.components.PoolResultCard
import com.example.ui.components.WinnerHeroBanner
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.BenchmarkUiState

@Composable
fun BenchmarkScreen(
    uiState: BenchmarkUiState,
    onServerInputChange: (String) -> Unit,
    onWorkerCredentialChange: (String) -> Unit,
    onClearInput: () -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var showWorkerField by remember { mutableStateOf(false) }

    val rankedResults = remember(uiState.results) { uiState.rankedResults }
    val measuredResults = remember(rankedResults) { rankedResults.filter { it.hasMeasuredShareResponse } }
    val unmeasuredResults = remember(rankedResults) { rankedResults.filter { !it.hasMeasuredShareResponse } }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0E1525),
                            ObsidianBg,
                            ObsidianBg
                        )
                    )
                )
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // App Header & Bitaxe Gamma 1370 Profile Pill
                item(key = "header") {
                    HeaderSection(isScanning = uiState.isScanning)
                }

                // Server Input & Zero-Config START Action
                item(key = "input_panel") {
                    ServerInputCard(
                        serverInputText = uiState.serverInputText,
                        parsedCount = uiState.parsedServerCount,
                        workerCredential = uiState.workerCredential,
                        showWorkerField = showWorkerField,
                        isScanning = uiState.isScanning,
                        validationMessage = uiState.inputValidationMessage,
                        onServerInputChange = onServerInputChange,
                        onWorkerCredentialChange = onWorkerCredentialChange,
                        onToggleWorkerField = { showWorkerField = !showWorkerField },
                        onPasteClick = {
                            val clipText = clipboardManager.getText()?.text
                            if (!clipText.isNullOrBlank()) {
                                val updated = if (uiState.serverInputText.isBlank()) {
                                    clipText
                                } else {
                                    uiState.serverInputText.trimEnd() + "\n" + clipText
                                }
                                onServerInputChange(updated)
                            }
                        },
                        onClearClick = onClearInput,
                        onStartClick = onStartClick,
                        onStopClick = onStopClick
                    )
                }

                // Live Sequential Scan Status Banner
                if (uiState.isScanning) {
                    item(key = "live_progress") {
                        LiveScanBanner(uiState = uiState)
                    }
                }

                // #1 Fastest Winner Hero Card
                val winner = uiState.fastestWinner
                if (winner != null) {
                    item(key = "winner_banner") {
                        WinnerHeroBanner(winner = winner)
                    }
                }

                // Empty State
                if (uiState.results.isEmpty()) {
                    item(key = "empty_state") {
                        EmptyBenchmarkState()
                    }
                } else {
                    // Section Header: Ranked Pools (Measured Share Response Time)
                    if (measuredResults.isNotEmpty()) {
                        item(key = "section_ranked") {
                            SectionHeader(
                                title = "RANKED BY SHARE RESPONSE TIME",
                                subtitle = "${measuredResults.size} pool${if (measuredResults.size > 1) "s" else ""} • Lowest to Highest",
                                accentColor = AmberPrimary
                            )
                        }

                        items(
                            items = measuredResults,
                            key = { "ranked_${it.endpoint.id}" }
                        ) { result ->
                            val rank = measuredResults.indexOf(result) + 1
                            PoolResultCard(
                                result = result,
                                rank = rank
                            )
                        }
                    }

                    // Section Header: Unranked / N/A Pools
                    if (unmeasuredResults.isNotEmpty()) {
                        item(key = "section_unmeasured") {
                            SectionHeader(
                                title = if (measuredResults.isNotEmpty()) {
                                    "SHARE RESPONSE UNAVAILABLE (N/A)"
                                } else {
                                    "POOL SCAN RESULTS"
                                },
                                subtitle = "${unmeasuredResults.size} server${if (unmeasuredResults.size > 1) "s" else ""}",
                                accentColor = TextSecondary
                            )
                        }

                        items(
                            items = unmeasuredResults,
                            key = { "na_${it.endpoint.id}" }
                        ) { result ->
                            PoolResultCard(
                                result = result,
                                rank = null
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun HeaderSection(isScanning: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isScanning) CyanTelemetry else AmberPrimary)
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }
            Text(
                text = "Stratum Share Response Benchmark",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Surface(
            color = SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = "Bitaxe Gamma 1370",
                    tint = AmberPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Column {
                    Text(
                        text = "Bitaxe Gamma 1370",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    )
                    Text(
                        text = "1.12 TH/s",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = AmberBright
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerInputCard(
    serverInputText: String,
    parsedCount: Int,
    workerCredential: String,
    showWorkerField: Boolean,
    isScanning: Boolean,
    validationMessage: String?,
    onServerInputChange: (String) -> Unit,
    onWorkerCredentialChange: (String) -> Unit,
    onToggleWorkerField: () -> Unit,
    onPasteClick: () -> Unit,
    onClearClick: () -> Unit,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.server_input_label),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (parsedCount == 0) {
                            "One per line or comma-separated"
                        } else {
                            "$parsedCount unique server${if (parsedCount > 1) "s" else ""} ready"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (parsedCount > 0) CyanTelemetry else TextMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onPasteClick,
                        enabled = !isScanning,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("paste_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Paste server list",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_paste))
                    }

                    if (serverInputText.isNotEmpty()) {
                        TextButton(
                            onClick = onClearClick,
                            enabled = !isScanning,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "Clear server list",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = serverInputText,
                onValueChange = onServerInputChange,
                enabled = !isScanning,
                placeholder = {
                    Text(
                        text = stringResource(R.string.server_input_placeholder),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = TextMuted.copy(alpha = 0.7f)
                        )
                    )
                },
                textStyle = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    color = TextPrimary,
                    lineHeight = 20.sp
                ),
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                    disabledContainerColor = ObsidianBg.copy(alpha = 0.6f),
                    focusedBorderColor = AmberPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    cursorColor = AmberPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_list_input")
            )

            if (validationMessage != null) {
                Text(
                    text = validationMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralAlert
                )
            }

            // Optional collapsible worker credential row (zero config required by default)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isScanning, onClick = onToggleWorkerField)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .testTag("toggle_worker_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Worker Auth: ${workerCredential.take(28)}${if (workerCredential.length > 28) "..." else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (showWorkerField) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Toggle worker credential",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = showWorkerField,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                OutlinedTextField(
                    value = workerCredential,
                    onValueChange = onWorkerCredentialChange,
                    enabled = !isScanning,
                    singleLine = true,
                    label = { Text(stringResource(R.string.worker_label)) },
                    textStyle = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                        focusedBorderColor = CyanTelemetry,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("worker_credential_input")
                )
            }

            // Primary START / STOP Button
            Button(
                onClick = if (isScanning) onStopClick else onStartClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_stop_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isScanning) CoralAlert else AmberPrimary,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(
                    imageVector = if (isScanning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isScanning) "Stop benchmark" else "Start benchmark",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isScanning) {
                        stringResource(R.string.action_stop)
                    } else {
                        stringResource(R.string.action_start)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun LiveScanBanner(uiState: BenchmarkUiState) {
    val active = uiState.activeServer
    val total = uiState.totalServers.coerceAtLeast(1)
    val progress = (uiState.completedCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CyanSoft,
        border = BorderStroke(1.dp, CyanTelemetry.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_scan_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = CyanTelemetry,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "SCANNING ${uiState.currentServerIndex} OF ${uiState.totalServers}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = CyanTelemetry
                        )
                    )
                }
                Text(
                    text = active?.endpoint?.shortAddress ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = CyanTelemetry,
                trackColor = SurfaceHighlight
            )

            if (active != null) {
                Text(
                    text = active.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}

@Composable
private fun EmptyBenchmarkState() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.7f)),
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(AmberSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = stringResource(R.string.empty_results_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.empty_results_body),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

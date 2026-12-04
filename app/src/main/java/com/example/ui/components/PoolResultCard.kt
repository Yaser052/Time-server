package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PoolBenchmarkResult
import com.example.model.ServerScanState
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralSoft
import com.example.ui.theme.CyanSoft
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldValid
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun WinnerHeroBanner(
    winner: PoolBenchmarkResult,
    modifier: Modifier = Modifier
) {
    val stats = winner.shareStats ?: return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF241A0B),
                        SurfaceElevated
                    )
                )
            )
            .border(
                width = 1.5.dp,
                color = AmberPrimary,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(16.dp)
            .testTag("winner_hero_banner")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = AmberPrimary,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "Fastest Pool Rank 1",
                            tint = ObsidianBg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "#1 FASTEST SHARE RESPONSE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = ObsidianBg
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${winner.acceptedShares} accepted",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldValid
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = winner.endpoint.shortAddress,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            color = TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Recommended for Bitaxe Gamma 1370",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberBright
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMs(stats.avgMs),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = AmberPrimary
                        )
                    )
                    Text(
                        text = "AVG SHARE RTT",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun PoolResultCard(
    result: PoolBenchmarkResult,
    rank: Int?,
    modifier: Modifier = Modifier
) {
    val stats = result.shareStats
    val isActive = result.scanState != ServerScanState.PENDING &&
        result.scanState != ServerScanState.COMPLETED &&
        result.scanState != ServerScanState.FAILED
    val isWinner = rank == 1 && stats != null

    val borderColor by animateColorAsState(
        targetValue = when {
            isWinner -> AmberPrimary
            isActive -> CyanTelemetry
            result.scanState == ServerScanState.FAILED -> CoralAlert.copy(alpha = 0.45f)
            else -> BorderSubtle
        },
        label = "card_border"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pool_result_card_${result.endpoint.shortAddress}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isWinner) Color(0xFF161A26) else SurfaceDark
        ),
        border = BorderStroke(if (isWinner || isActive) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Rank Badge + Address + Avg Share Response Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RankBadge(rank = rank, isActive = isActive, isFailed = result.scanState == ServerScanState.FAILED)

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = result.endpoint.shortAddress,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 15.sp,
                                color = TextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (result.endpoint.useTls) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "TLS encrypted Stratum",
                                tint = CyanTelemetry,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Text(
                        text = result.endpoint.displayAddress,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Primary KPI: Average Share Response Time (ms)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (stats != null) formatMs(stats.avgMs) else "N/A",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = when {
                                stats != null && isWinner -> AmberPrimary
                                stats != null -> EmeraldValid
                                else -> TextMuted
                            }
                        )
                    )
                    Text(
                        text = "AVG SHARE RTT",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextSecondary
                    )
                }
            }

            if (isActive) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = CyanTelemetry,
                    trackColor = SurfaceHighlight
                )
            }

            // Share Response Time Statistical Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricCell(
                        label = "MIN",
                        value = stats?.let { formatMs(it.minMs) } ?: "N/A",
                        valueColor = if (stats != null) TextPrimary else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "MEDIAN",
                        value = stats?.let { formatMs(it.medianMs) } ?: "N/A",
                        valueColor = if (stats != null) TextPrimary else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "MAX",
                        value = stats?.let { formatMs(it.maxMs) } ?: "N/A",
                        valueColor = if (stats != null) TextPrimary else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))

                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricCell(
                        label = "P95",
                        value = stats?.let { formatMs(it.p95Ms) } ?: "N/A",
                        valueColor = if (stats != null) TextPrimary else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "JITTER",
                        value = stats?.let { formatMs(it.jitterMs) } ?: "N/A",
                        valueColor = if (stats != null) TextPrimary else TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = "POOL DIFF",
                        value = result.poolDifficulty?.let { formatDifficultyCompact(it) } ?: "N/A",
                        valueColor = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Share Counts Row: Accepted, Rejected, Timeouts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareCounterChip(
                    label = "Accepted",
                    count = result.acceptedShares,
                    tint = if (result.acceptedShares > 0) EmeraldValid else TextSecondary,
                    bgColor = if (result.acceptedShares > 0) EmeraldSoft else SurfaceElevated,
                    modifier = Modifier.weight(1f)
                )
                ShareCounterChip(
                    label = "Rejected",
                    count = result.rejectedShares,
                    tint = if (result.rejectedShares > 0) CoralAlert else TextSecondary,
                    bgColor = if (result.rejectedShares > 0) CoralSoft else SurfaceElevated,
                    modifier = Modifier.weight(1f)
                )
                ShareCounterChip(
                    label = "Timeouts",
                    count = result.timeoutCount,
                    tint = if (result.timeoutCount > 0) CoralAlert else TextSecondary,
                    bgColor = if (result.timeoutCount > 0) CoralSoft else SurfaceElevated,
                    modifier = Modifier.weight(1f)
                )
            }

            // Clearly Distinguished Estimated Stratum Handshake Latency (NOT Share RTT)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CyanSoft.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NetworkCheck,
                        contentDescription = "Estimated Stratum handshake latency",
                        tint = CyanTelemetry,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Est. Stratum Latency (Handshake)",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = CyanTelemetry,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = result.estimatedStratumLatencyMs?.let { formatMs(it) } ?: "N/A",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (result.estimatedStratumLatencyMs != null) TextPrimary else TextMuted
                    )
                )
            }

            // Status / Diagnostic Footer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val (statusIcon, statusTint) = when (result.scanState) {
                    ServerScanState.COMPLETED -> if (stats != null) {
                        Icons.Filled.CheckCircle to EmeraldValid
                    } else {
                        Icons.Filled.Schedule to AmberBright
                    }
                    ServerScanState.FAILED -> Icons.Filled.ErrorOutline to CoralAlert
                    ServerScanState.PENDING -> Icons.Filled.HourglassTop to TextMuted
                    else -> Icons.Filled.Bolt to CyanTelemetry
                }
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = statusTint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = result.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.scanState == ServerScanState.FAILED) CoralAlert else TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RankBadge(
    rank: Int?,
    isActive: Boolean,
    isFailed: Boolean
) {
    val bgColor = when {
        rank == 1 -> AmberPrimary
        rank != null && rank <= 3 -> AmberSoft
        isActive -> CyanSoft
        isFailed -> CoralSoft
        else -> SurfaceHighlight
    }
    val textColor = when {
        rank == 1 -> ObsidianBg
        rank != null && rank <= 3 -> AmberBright
        isActive -> CyanTelemetry
        isFailed -> CoralAlert
        else -> TextSecondary
    }
    val label = when {
        rank != null -> "#$rank"
        isActive -> "..."
        else -> "N/A"
    }

    Box(
        modifier = Modifier
            .size(width = 42.dp, height = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        )
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = valueColor
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ShareCounterChip(
    label: String,
    count: Int,
    tint: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = TextSecondary,
            maxLines = 1
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = tint
            )
        )
    }
}

fun formatMs(ms: Double): String {
    return when {
        ms >= 1000.0 -> "%.0f ms".format(ms)
        ms >= 100.0 -> "%.1f ms".format(ms)
        else -> "%.2f ms".format(ms)
    }
}

fun formatDifficultyCompact(diff: Double): String {
    return when {
        diff >= 1_000_000.0 -> "%.1fM".format(diff / 1_000_000.0)
        diff >= 1_000.0 -> "%.1fK".format(diff / 1_000.0)
        diff >= 1.0 -> "%.2f".format(diff).trimEnd('0').trimEnd('.')
        else -> "%.5f".format(diff).trimEnd('0').trimEnd('.')
    }
}

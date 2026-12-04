package com.example.model

import kotlin.math.abs
import kotlin.math.ceil

enum class ServerScanState {
    PENDING,
    CONNECTING,
    SUBSCRIBING,
    AUTHORIZING,
    WAITING_JOB,
    MINING_SHARES,
    COMPLETED,
    FAILED
}

data class ShareResponseStats(
    val avgMs: Double,
    val minMs: Double,
    val maxMs: Double,
    val medianMs: Double,
    val p95Ms: Double,
    val jitterMs: Double
)

data class PoolBenchmarkResult(
    val endpoint: StratumServerEndpoint,
    val scanState: ServerScanState = ServerScanState.PENDING,
    val shareResponseTimesMs: List<Double> = emptyList(),
    val acceptedShares: Int = 0,
    val rejectedShares: Int = 0,
    val timeoutCount: Int = 0,
    val lastRejectReason: String? = null,
    val subscribeRttMs: Double? = null,
    val authorizeRttMs: Double? = null,
    val poolDifficulty: Double? = null,
    val hashesChecked: Long = 0L,
    val statusDetail: String = "Queued",
    val errorMessage: String? = null
) {
    val shareStats: ShareResponseStats?
        get() = computeShareStats(shareResponseTimesMs)

    val hasMeasuredShareResponse: Boolean
        get() = shareResponseTimesMs.isNotEmpty()

    /**
     * Clearly distinguished from actual mining.submit Share Response Time.
     * Represents Stratum JSON-RPC handshake latency (subscribe / authorize RTT).
     */
    val estimatedStratumLatencyMs: Double?
        get() {
            val samples = listOfNotNull(subscribeRttMs, authorizeRttMs)
            return if (samples.isEmpty()) null else samples.average()
        }

    companion object {
        fun computeShareStats(samples: List<Double>): ShareResponseStats? {
            if (samples.isEmpty()) return null
            val sorted = samples.sorted()
            val n = sorted.size

            val avg = sorted.sum() / n
            val min = sorted.first()
            val max = sorted.last()
            val median = if (n % 2 == 1) {
                sorted[n / 2]
            } else {
                (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
            }

            val p95Index = (ceil(0.95 * n).toInt() - 1).coerceIn(0, n - 1)
            val p95 = sorted[p95Index]

            val jitter = if (n < 2) {
                0.0
            } else {
                var diffSum = 0.0
                for (i in 1 until samples.size) {
                    diffSum += abs(samples[i] - samples[i - 1])
                }
                diffSum / (samples.size - 1)
            }

            return ShareResponseStats(
                avgMs = avg,
                minMs = min,
                maxMs = max,
                medianMs = median,
                p95Ms = p95,
                jitterMs = jitter
            )
        }

        /**
         * Ranking comparator:
         * 1. Servers WITH genuine measured Share Response Time rank strictly first,
         *    sorted LOWEST to HIGHEST Average Share Response Time (ms).
         * 2. Servers where valid share submission was impossible (N/A) come after,
         *    ordered by completion/connection status and estimated Stratum latency as tiebreaker.
         */
        val RANKING_COMPARATOR = Comparator<PoolBenchmarkResult> { a, b ->
            val aStats = a.shareStats
            val bStats = b.shareStats
            when {
                aStats != null && bStats != null -> {
                    val cmp = aStats.avgMs.compareTo(bStats.avgMs)
                    if (cmp != 0) cmp else b.acceptedShares.compareTo(a.acceptedShares)
                }
                aStats != null -> -1
                bStats != null -> 1
                else -> {
                    val aActive = a.scanState == ServerScanState.MINING_SHARES || a.scanState == ServerScanState.COMPLETED
                    val bActive = b.scanState == ServerScanState.MINING_SHARES || b.scanState == ServerScanState.COMPLETED
                    if (aActive != bActive) {
                        if (aActive) -1 else 1
                    } else {
                        val aEst = a.estimatedStratumLatencyMs ?: Double.MAX_VALUE
                        val bEst = b.estimatedStratumLatencyMs ?: Double.MAX_VALUE
                        aEst.compareTo(bEst)
                    }
                }
            }
        }
    }
}

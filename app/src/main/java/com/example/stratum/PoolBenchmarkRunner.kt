package com.example.stratum

import com.example.model.PoolBenchmarkResult
import com.example.model.ServerScanState
import com.example.model.StratumServerEndpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

class PoolBenchmarkRunner {
    companion object {
        const val TARGET_VALID_SHARES = 5
        const val INITIAL_SEARCH_WINDOW_MS = 8_500L
        const val EXTENDED_SEARCH_WINDOW_MS = 20_000L
        const val JOB_WAIT_TIMEOUT_MS = 6_000L
        const val SUBMIT_TIMEOUT_MS = 6_000L
        const val SUGGESTED_LOW_DIFF = 0.0005
    }

    suspend fun benchmarkServer(
        endpoint: StratumServerEndpoint,
        defaultWorker: String,
        onUpdate: (PoolBenchmarkResult) -> Unit
    ): PoolBenchmarkResult {
        if (!endpoint.isValid) {
            val failed = PoolBenchmarkResult(
                endpoint = endpoint,
                scanState = ServerScanState.FAILED,
                statusDetail = endpoint.parseError ?: "Invalid server address",
                errorMessage = endpoint.parseError ?: "Invalid server address"
            )
            onUpdate(failed)
            return failed
        }

        val worker = endpoint.inlineWorker ?: defaultWorker.trim().ifEmpty {
            "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa.bitaxe_gamma"
        }
        val password = endpoint.inlinePassword ?: "x"

        var currentResult = PoolBenchmarkResult(
            endpoint = endpoint,
            scanState = ServerScanState.CONNECTING,
            statusDetail = "Opening ${if (endpoint.useTls) "TLS" else "TCP"} socket..."
        )
        onUpdate(currentResult)

        val client = StratumClient(endpoint)
        try {
            client.connect()

            // 1. Subscribe
            currentResult = currentResult.copy(
                scanState = ServerScanState.SUBSCRIBING,
                statusDetail = "Sending mining.subscribe..."
            )
            onUpdate(currentResult)

            val subResponse = client.subscribe()
            if (!subResponse.isSuccess || client.extranonce1Hex.isBlank()) {
                val err = subResponse.errorDescription ?: "Invalid subscribe response"
                val failed = currentResult.copy(
                    scanState = ServerScanState.FAILED,
                    subscribeRttMs = subResponse.elapsedMs,
                    statusDetail = "Subscribe failed: $err",
                    errorMessage = err
                )
                onUpdate(failed)
                return failed
            }

            currentResult = currentResult.copy(
                subscribeRttMs = subResponse.elapsedMs,
                scanState = ServerScanState.AUTHORIZING,
                statusDetail = "Authorizing worker..."
            )
            onUpdate(currentResult)

            // 2. Authorize
            val authResponse = client.authorize(worker, password)
            val authOk = (authResponse.result as? Boolean) == true
            if (!authResponse.isSuccess || !authOk) {
                val err = authResponse.errorDescription ?: "Worker authorization rejected"
                val failed = currentResult.copy(
                    scanState = ServerScanState.FAILED,
                    authorizeRttMs = authResponse.elapsedMs,
                    statusDetail = "Auth failed: $err",
                    errorMessage = err
                )
                onUpdate(failed)
                return failed
            }

            currentResult = currentResult.copy(
                authorizeRttMs = authResponse.elapsedMs,
                scanState = ServerScanState.WAITING_JOB,
                statusDetail = "Waiting for real mining.notify job..."
            )
            onUpdate(currentResult)

            // 3. Wait for real mining job
            val initialJob = withTimeoutOrNull(JOB_WAIT_TIMEOUT_MS) {
                client.currentJob.first { it != null }
            }

            if (initialJob == null) {
                val failed = currentResult.copy(
                    scanState = ServerScanState.FAILED,
                    poolDifficulty = client.difficulty.value,
                    statusDetail = "Timed out waiting for mining.notify job",
                    errorMessage = "No mining job received"
                )
                onUpdate(failed)
                return failed
            }

            // Politely suggest low difficulty if pool assigned diff >= 0.05; pool may ignore or clamp
            if (client.difficulty.value >= 0.05) {
                client.suggestDifficulty(SUGGESTED_LOW_DIFF)
                delay(350L)
            }

            val startDiff = client.difficulty.value
            currentResult = currentResult.copy(
                scanState = ServerScanState.MINING_SHARES,
                poolDifficulty = startDiff,
                statusDetail = "Hashing real job (diff ${formatDifficulty(startDiff)})..."
            )
            onUpdate(currentResult)

            // 4. Mine valid shares and measure exact mining.submit -> response RTT
            val stateMutex = Mutex()
            val submitMutex = Mutex()
            val shareTimes = ArrayList<Double>()
            val acceptedCount = AtomicInteger(0)
            val rejectedCount = AtomicInteger(0)
            val timeoutCount = AtomicInteger(0)
            val totalHashes = AtomicLong(0L)
            val stopMining = AtomicBoolean(false)
            val lastRejectReasonRef = arrayOfNulls<String>(1)

            val searchStartMs = System.currentTimeMillis()
            val workerCores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)

            coroutineScope {
                val progressJob = async(Dispatchers.Default) {
                    while (!stopMining.get() && isActive) {
                        val elapsed = System.currentTimeMillis() - searchStartMs
                        val hasShares = acceptedCount.get() > 0 || rejectedCount.get() > 0 || timeoutCount.get() > 0
                        val maxBudget = if (hasShares) EXTENDED_SEARCH_WINDOW_MS else INITIAL_SEARCH_WINDOW_MS

                        if (acceptedCount.get() >= TARGET_VALID_SHARES || elapsed >= maxBudget) {
                            stopMining.set(true)
                            break
                        }

                        val snapshot = stateMutex.withLock {
                            currentResult.copy(
                                poolDifficulty = client.difficulty.value,
                                hashesChecked = totalHashes.get(),
                                shareResponseTimesMs = shareTimes.toList(),
                                acceptedShares = acceptedCount.get(),
                                rejectedShares = rejectedCount.get(),
                                timeoutCount = timeoutCount.get(),
                                lastRejectReason = lastRejectReasonRef[0],
                                statusDetail = buildMiningProgressText(
                                    accepted = acceptedCount.get(),
                                    diff = client.difficulty.value,
                                    hashes = totalHashes.get(),
                                    remainingSec = ((maxBudget - elapsed).coerceAtLeast(0L) / 1000L).toInt()
                                )
                            )
                        }
                        onUpdate(snapshot)
                        delay(250L)
                    }
                }

                val miningWorkers = (0 until workerCores).map { coreIdx ->
                    async(Dispatchers.Default) {
                        runMiningWorker(
                            coreIdx = coreIdx,
                            workerCount = workerCores,
                            client = client,
                            stopMining = stopMining,
                            totalHashes = totalHashes,
                            onValidShareFound = { candidate ->
                                submitMutex.withLock {
                                    if (stopMining.get() || acceptedCount.get() >= TARGET_VALID_SHARES) {
                                        return@withLock
                                    }
                                    try {
                                        val submitResp = client.submitShare(
                                            worker = worker,
                                            candidate = candidate,
                                            timeoutMs = SUBMIT_TIMEOUT_MS
                                        )
                                        val accepted = (submitResp.result as? Boolean) == true && submitResp.isSuccess
                                        if (accepted) {
                                            stateMutex.withLock {
                                                shareTimes.add(submitResp.elapsedMs)
                                            }
                                            if (acceptedCount.incrementAndGet() >= TARGET_VALID_SHARES) {
                                                stopMining.set(true)
                                            }
                                        } else {
                                            rejectedCount.incrementAndGet()
                                            lastRejectReasonRef[0] = submitResp.errorDescription ?: "Rejected by pool"
                                        }
                                    } catch (_: TimeoutCancellationException) {
                                        timeoutCount.incrementAndGet()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        lastRejectReasonRef[0] = e.message ?: "Submit error"
                                        stopMining.set(true)
                                    }
                                }
                            }
                        )
                    }
                }

                miningWorkers.awaitAll()
                progressJob.cancel()
            }

            val finalDiff = client.difficulty.value
            val finalAccepted = acceptedCount.get()
            val finalRejected = rejectedCount.get()
            val finalTimeouts = timeoutCount.get()
            val finalShares = stateMutex.withLock { shareTimes.toList() }

            val detail = when {
                finalAccepted > 0 ->
                    "$finalAccepted/$TARGET_VALID_SHARES valid share${if (finalAccepted > 1) "s" else ""} measured (diff ${formatDifficulty(finalDiff)})"
                finalTimeouts > 0 && finalRejected == 0 ->
                    "$finalTimeouts submit timeout${if (finalTimeouts > 1) "s" else ""} • Share RTT N/A"
                finalRejected > 0 ->
                    "$finalRejected share${if (finalRejected > 1) "s" else ""} rejected (${lastRejectReasonRef[0] ?: "stale"}) • Share RTT N/A"
                else ->
                    "No valid share found in window (pool diff ${formatDifficulty(finalDiff)} > mobile CPU) • Share RTT N/A"
            }

            val completed = currentResult.copy(
                scanState = ServerScanState.COMPLETED,
                shareResponseTimesMs = finalShares,
                acceptedShares = finalAccepted,
                rejectedShares = finalRejected,
                timeoutCount = finalTimeouts,
                lastRejectReason = lastRejectReasonRef[0],
                poolDifficulty = finalDiff,
                hashesChecked = totalHashes.get(),
                statusDetail = detail
            )
            onUpdate(completed)
            return completed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Connection failed"
            val failed = currentResult.copy(
                scanState = ServerScanState.FAILED,
                poolDifficulty = client.difficulty.value.takeIf { currentResult.poolDifficulty != null },
                statusDetail = msg,
                errorMessage = msg
            )
            onUpdate(failed)
            return failed
        } finally {
            withContext(Dispatchers.IO) {
                client.close()
            }
        }
    }

    private suspend fun runMiningWorker(
        coreIdx: Int,
        workerCount: Int,
        client: StratumClient,
        stopMining: AtomicBoolean,
        totalHashes: AtomicLong,
        onValidShareFound: suspend (ValidShareCandidate) -> Unit
    ) {
        val hasher = Sha256Engine.HeaderHasher()
        var extranonce2Counter = coreIdx.toLong() + 1L
        var cachedJobId: String? = null
        var cachedExtranonce1: String? = null
        var cachedDiff = -1.0
        var cachedTarget: BigInteger = StratumJobBuilder.DIFF1_TARGET
        var cachedTopWordThreshold = 0xFFFFL
        var header76: ByteArray? = null
        var currentExtranonce2Hex = ""

        while (!stopMining.get()) {
            currentCoroutineContext().ensureActive()
            val job = client.currentJob.value ?: break
            val diff = client.difficulty.value
            val en1 = client.extranonce1Hex
            val en2Size = client.extranonce2Size

            if (diff != cachedDiff) {
                cachedDiff = diff
                cachedTarget = StratumJobBuilder.difficultyToTarget(diff)
                cachedTopWordThreshold = StratumJobBuilder.topWordThreshold(cachedTarget)
            }

            if (job.jobId != cachedJobId || en1 != cachedExtranonce1 || header76 == null) {
                cachedJobId = job.jobId
                cachedExtranonce1 = en1
                currentExtranonce2Hex = StratumJobBuilder.formatExtranonce2(extranonce2Counter, en2Size)
                header76 = StratumJobBuilder.buildHeaderPrefix76(job, en1, currentExtranonce2Hex)
                hasher.prepareHeader(header76)
            }

            var nonce = 0
            val batchSize = 50_000
            var localCount = 0L

            while (!stopMining.get() && nonce < 2_000_000) {
                val endNonce = nonce + batchSize
                while (nonce < endNonce) {
                    val topWord = hasher.hashWithNonce(nonce).toLong() and 0xFFFFFFFFL
                    localCount++
                    if (topWord <= cachedTopWordThreshold) {
                        hasher.extractFullDigest()
                        if (StratumJobBuilder.isHashValidForTarget(hasher.digestOut, cachedTarget)) {
                            totalHashes.addAndGet(localCount)
                            localCount = 0L
                            onValidShareFound(
                                ValidShareCandidate(
                                    jobId = job.jobId,
                                    extranonce2Hex = currentExtranonce2Hex,
                                    ntimeHex = job.ntimeHex,
                                    nonceHex = StratumJobBuilder.formatNonceHex(nonce)
                                )
                            )
                            // Move to fresh extranonce2 after submitting so we never submit duplicate share
                            extranonce2Counter += workerCount
                            cachedJobId = null
                            break
                        }
                    }
                    nonce++
                }

                if (localCount > 0L) {
                    totalHashes.addAndGet(localCount)
                    localCount = 0L
                }

                // Break out immediately if job updated or share was submitted
                if (cachedJobId == null || client.currentJob.value?.jobId != cachedJobId || client.difficulty.value != cachedDiff) {
                    break
                }
                currentCoroutineContext().ensureActive()
            }

            if (cachedJobId != null) {
                extranonce2Counter += workerCount
                cachedJobId = null
            }
        }
    }

    private fun buildMiningProgressText(
        accepted: Int,
        diff: Double,
        hashes: Long,
        remainingSec: Int
    ): String {
        val hashLabel = when {
            hashes >= 1_000_000 -> "%.2fM".format(hashes / 1_000_000.0)
            hashes >= 1_000 -> "%.1fK".format(hashes / 1_000.0)
            else -> "$hashes"
        }
        return "Shares: $accepted/$TARGET_VALID_SHARES • Diff ${formatDifficulty(diff)} • ${hashLabel}H (${remainingSec}s)"
    }

    private fun formatDifficulty(diff: Double): String {
        return when {
            diff >= 1000.0 -> "%.0f".format(diff)
            diff >= 1.0 -> "%.2f".format(diff).trimEnd('0').trimEnd('.')
            else -> "%.5f".format(diff).trimEnd('0').trimEnd('.')
        }
    }
}

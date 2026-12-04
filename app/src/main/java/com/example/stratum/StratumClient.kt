package com.example.stratum

import com.example.model.StratumServerEndpoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class TimedRpcResponse(
    val id: Int,
    val result: Any?,
    val error: Any?,
    val elapsedMs: Double
) {
    val isSuccess: Boolean
        get() = error == null || error == JSONObject.NULL

    val errorDescription: String?
        get() = when (error) {
            null, JSONObject.NULL -> null
            is JSONArray -> (0 until error.length()).joinToString(" ") { error.optString(it) }.trim()
            else -> error.toString()
        }
}

class StratumClient(
    private val endpoint: StratumServerEndpoint
) {
    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private val writeMutex = Mutex()
    private val nextId = AtomicInteger(1)
    private val pendingRequests = ConcurrentHashMap<Int, Pair<Long, CompletableDeferred<TimedRpcResponse>>>()

    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var readerJob: Job? = null

    private val _currentJob = MutableStateFlow<StratumJob?>(null)
    val currentJob: StateFlow<StratumJob?> = _currentJob.asStateFlow()

    private val _difficulty = MutableStateFlow(1.0)
    val difficulty: StateFlow<Double> = _difficulty.asStateFlow()

    @Volatile
    var extranonce1Hex: String = ""
        private set

    @Volatile
    var extranonce2Size: Int = 4
        private set

    @Volatile
    var connectionError: String? = null
        private set

    suspend fun connect(connectTimeoutMs: Int = 7000, readTimeoutMs: Int = 15000) {
        withContext(Dispatchers.IO) {
            val rawSocket = Socket()
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = readTimeoutMs
            rawSocket.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)

            val activeSocket: Socket = if (endpoint.useTls) {
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val sslSocket = sslFactory.createSocket(
                    rawSocket,
                    endpoint.host,
                    endpoint.port,
                    true
                ) as SSLSocket
                sslSocket.tcpNoDelay = true
                sslSocket.soTimeout = readTimeoutMs
                sslSocket.startHandshake()
                sslSocket
            } else {
                rawSocket
            }

            socket = activeSocket
            outputStream = activeSocket.getOutputStream()

            val reader = BufferedReader(InputStreamReader(activeSocket.getInputStream(), Charsets.UTF_8))
            readerJob = clientScope.launch {
                try {
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        val receiveNano = System.nanoTime()
                        if (line.isNotBlank()) {
                            handleIncomingLine(line.trim(), receiveNano)
                        }
                    }
                } catch (e: Exception) {
                    connectionError = e.message ?: "Connection closed"
                } finally {
                    failPendingRequests(connectionError ?: "Socket closed")
                }
            }
        }
    }

    suspend fun subscribe(userAgent: String = "BitaxeGamma-1370/2.4.0", timeoutMs: Long = 7000L): TimedRpcResponse {
        val params = JSONArray().apply { put(userAgent) }
        val response = sendRpc("mining.subscribe", params, timeoutMs)
        if (response.isSuccess) {
            val arr = response.result as? JSONArray
            if (arr != null && arr.length() >= 3) {
                extranonce1Hex = arr.optString(1, "")
                extranonce2Size = arr.optInt(2, 4).coerceIn(1, 8)
            }
        }
        return response
    }

    suspend fun authorize(worker: String, password: String = "x", timeoutMs: Long = 7000L): TimedRpcResponse {
        val params = JSONArray().apply {
            put(worker)
            put(password)
        }
        return sendRpc("mining.authorize", params, timeoutMs)
    }

    suspend fun suggestDifficulty(suggestedDiff: Double, timeoutMs: Long = 2500L): TimedRpcResponse? {
        return try {
            val params = JSONArray().apply { put(suggestedDiff) }
            sendRpc("mining.suggest_difficulty", params, timeoutMs)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Submits a real valid share via `mining.submit` and measures the exact elapsed time
     * between flushing the request and receiving the pool's matching JSON-RPC response.
     */
    suspend fun submitShare(
        worker: String,
        candidate: ValidShareCandidate,
        timeoutMs: Long = 6000L
    ): TimedRpcResponse {
        val params = JSONArray().apply {
            put(worker)
            put(candidate.jobId)
            put(candidate.extranonce2Hex)
            put(candidate.ntimeHex)
            put(candidate.nonceHex)
        }
        return sendRpc("mining.submit", params, timeoutMs)
    }

    private suspend fun sendRpc(
        method: String,
        params: JSONArray,
        timeoutMs: Long
    ): TimedRpcResponse {
        val id = nextId.getAndIncrement()
        val deferred = CompletableDeferred<TimedRpcResponse>()
        val payload = JSONObject().apply {
            put("id", id)
            put("method", method)
            put("params", params)
        }.toString() + "\n"
        val bytes = payload.toByteArray(Charsets.UTF_8)

        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val out = outputStream ?: throw IllegalStateException("Stratum socket not connected")
                val sendNano = System.nanoTime()
                pendingRequests[id] = sendNano to deferred
                try {
                    out.write(bytes)
                    out.flush()
                } catch (e: Exception) {
                    pendingRequests.remove(id)
                    throw e
                }
            }
        }

        return try {
            withTimeout(timeoutMs) {
                deferred.await()
            }
        } finally {
            pendingRequests.remove(id)
        }
    }

    private fun handleIncomingLine(line: String, receiveNano: Long) {
        val json = try {
            JSONObject(line)
        } catch (_: Exception) {
            return
        }

        val method = json.optString("method", "")
        val hasId = json.has("id") && !json.isNull("id")

        // Server-initiated request or notification
        if (method.isNotEmpty()) {
            when (method) {
                "mining.set_difficulty" -> {
                    val params = json.optJSONArray("params")
                    val diff = params?.optDouble(0, Double.NaN)
                    if (diff != null && !diff.isNaN() && diff > 0.0) {
                        _difficulty.value = diff
                    }
                }
                "mining.set_extranonce" -> {
                    val params = json.optJSONArray("params")
                    if (params != null && params.length() >= 2) {
                        extranonce1Hex = params.optString(0, extranonce1Hex)
                        extranonce2Size = params.optInt(1, extranonce2Size).coerceIn(1, 8)
                    }
                }
                "mining.notify" -> {
                    val params = json.optJSONArray("params")
                    if (params != null && params.length() >= 9) {
                        val branchesJson = params.optJSONArray(4)
                        val branches = ArrayList<String>(branchesJson?.length() ?: 0)
                        if (branchesJson != null) {
                            for (i in 0 until branchesJson.length()) {
                                branches.add(branchesJson.optString(i))
                            }
                        }
                        val job = StratumJob(
                            jobId = params.optString(0),
                            prevHashHex = params.optString(1),
                            coinb1Hex = params.optString(2),
                            coinb2Hex = params.optString(3),
                            merkleBranchesHex = branches,
                            versionHex = params.optString(5),
                            nbitsHex = params.optString(6),
                            ntimeHex = params.optString(7),
                            cleanJobs = params.optBoolean(8, false)
                        )
                        _currentJob.value = job
                    }
                }
                "mining.ping" -> {
                    if (hasId) {
                        val reqId = json.opt("id")
                        sendServerReply(reqId, "pong")
                    }
                }
                "client.get_version" -> {
                    if (hasId) {
                        val reqId = json.opt("id")
                        sendServerReply(reqId, "BitaxeGamma-1370/2.4.0")
                    }
                }
            }
            return
        }

        // Response to client RPC
        if (hasId) {
            val id = json.optInt("id", -1)
            val pending = pendingRequests.remove(id) ?: return
            val (sendNano, deferred) = pending
            val elapsedMs = ((receiveNano - sendNano).coerceAtLeast(0L)) / 1_000_000.0
            val result = if (json.has("result")) json.get("result") else null
            val error = if (json.has("error") && !json.isNull("error")) json.get("error") else null
            deferred.complete(
                TimedRpcResponse(
                    id = id,
                    result = result,
                    error = error,
                    elapsedMs = elapsedMs
                )
            )
        }
    }

    private fun sendServerReply(id: Any?, result: Any?) {
        clientScope.launch {
            try {
                val reply = JSONObject().apply {
                    put("id", id)
                    put("result", result)
                    put("error", JSONObject.NULL)
                }.toString() + "\n"
                writeMutex.withLock {
                    outputStream?.write(reply.toByteArray(Charsets.UTF_8))
                    outputStream?.flush()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun failPendingRequests(reason: String) {
        val entries = pendingRequests.entries.toList()
        for ((_, pair) in entries) {
            pair.second.completeExceptionally(IllegalStateException(reason))
        }
        pendingRequests.clear()
    }

    fun close() {
        failPendingRequests("Client closed")
        readerJob?.cancel()
        clientScope.cancel()
        try {
            outputStream?.close()
        } catch (_: Exception) {
        }
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        outputStream = null
        socket = null
    }
}

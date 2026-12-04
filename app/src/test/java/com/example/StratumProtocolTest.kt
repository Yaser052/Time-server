package com.example

import com.example.model.PoolBenchmarkResult
import com.example.model.ServerScanState
import com.example.model.StratumAddressParser
import com.example.model.StratumServerEndpoint
import com.example.stratum.PoolBenchmarkRunner
import com.example.stratum.Sha256Engine
import com.example.stratum.StratumJob
import com.example.stratum.StratumJobBuilder
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StratumProtocolTest {

    @Test
    fun headerHasher_matchesBitcoinGenesisBlock() {
        // Bitcoin Genesis Block #0 (little-endian 80-byte header)
        val versionLE = "01000000"
        val prevHashLE = "0000000000000000000000000000000000000000000000000000000000000000"
        val merkleRootLE = "3ba3edfd7a7b12b27ac72c3e67768f617fc81bc3888a51323a9fb8aa4b1e5e4a"
        val ntimeLE = "29ab5f49"
        val nbitsLE = "ffff001d"
        val nonce = 0x7c2bac1d // 2083236893

        val header76 = StratumJobBuilder.hexToBytes(versionLE + prevHashLE + merkleRootLE + ntimeLE + nbitsLE)
        val full80 = StratumJobBuilder.buildFullHeader80(header76, nonce)
        val expectedDigest = Sha256Engine.sha256d(full80)

        val hasher = Sha256Engine.HeaderHasher()
        hasher.prepareHeader(header76)
        hasher.hashWithNonce(nonce)
        hasher.extractFullDigest()

        assertArrayEquals(expectedDigest, hasher.digestOut)

        val displayHash = StratumJobBuilder.bytesToHex(hasher.digestOut.reversedArray())
        assertEquals(
            "000000000019d6689c085ae165831e934ff763ae46a2a6c172b3f1b60a8ce26f",
            displayHash
        )
        assertTrue(StratumJobBuilder.isHashValidForTarget(hasher.digestOut, StratumJobBuilder.DIFF1_TARGET))
    }

    @Test
    fun parseServerList_handlesSchemesPortsCredentialsAndDeduplication() {
        val raw = """
            # Mainnet pools
            stratum+tcp://solo.ckpool.org:3333
            public-pool.io:21496
            stratum+ssl://myworker.bitaxe:x@pool.example.com:443
            solo.ckpool.org:3333
            barehost.local
            invalid://bad.host:3333
        """.trimIndent()

        val parsed = StratumAddressParser.parseServerList(raw)
        assertEquals(5, parsed.size)

        assertEquals("solo.ckpool.org", parsed[0].host)
        assertEquals(3333, parsed[0].port)
        assertFalse(parsed[0].useTls)

        assertEquals("public-pool.io", parsed[1].host)
        assertEquals(21496, parsed[1].port)

        assertEquals("pool.example.com", parsed[2].host)
        assertEquals(443, parsed[2].port)
        assertTrue(parsed[2].useTls)
        assertEquals("myworker.bitaxe", parsed[2].inlineWorker)
        assertEquals("x", parsed[2].inlinePassword)

        assertEquals("barehost.local", parsed[3].host)
        assertEquals(3333, parsed[3].port)

        assertFalse(parsed[4].isValid)
    }

    @Test
    fun shareStatsAndRanking_sortsLowestToHighestAndLeavesNaBelow() {
        val fastPool = PoolBenchmarkResult(
            endpoint = StratumAddressParser.parseSingle("fast.pool:3333"),
            scanState = ServerScanState.COMPLETED,
            shareResponseTimesMs = listOf(12.0, 14.0, 10.0, 16.0, 18.0),
            acceptedShares = 5,
            subscribeRttMs = 45.0
        )
        val mediumPool = PoolBenchmarkResult(
            endpoint = StratumAddressParser.parseSingle("medium.pool:3333"),
            scanState = ServerScanState.COMPLETED,
            shareResponseTimesMs = listOf(30.0, 40.0, 50.0),
            acceptedShares = 3,
            subscribeRttMs = 15.0
        )
        val naPoolWithLowHandshake = PoolBenchmarkResult(
            endpoint = StratumAddressParser.parseSingle("highdiff.pool:3333"),
            scanState = ServerScanState.COMPLETED,
            shareResponseTimesMs = emptyList(),
            acceptedShares = 0,
            subscribeRttMs = 5.0
        )

        val fastStats = fastPool.shareStats!!
        assertEquals(14.0, fastStats.avgMs, 0.001)
        assertEquals(10.0, fastStats.minMs, 0.001)
        assertEquals(18.0, fastStats.maxMs, 0.001)
        assertEquals(14.0, fastStats.medianMs, 0.001)
        assertEquals(18.0, fastStats.p95Ms, 0.001)
        assertEquals(3.5, fastStats.jitterMs, 0.001)

        assertNull(naPoolWithLowHandshake.shareStats)

        val ranked = listOf(naPoolWithLowHandshake, mediumPool, fastPool)
            .sortedWith(PoolBenchmarkResult.RANKING_COMPARATOR)

        assertEquals("fast.pool:3333", ranked[0].endpoint.shortAddress)
        assertEquals("medium.pool:3333", ranked[1].endpoint.shortAddress)
        assertEquals("highdiff.pool:3333", ranked[2].endpoint.shortAddress)
    }

    @Test
    fun benchmarkRunner_measuresRealStratumLoopbackShareResponseTime() = runBlocking {
        val serverSocket = ServerSocket(0)
        val port = serverSocket.localPort
        val lowDiff = 0.0001
        val target = StratumJobBuilder.difficultyToTarget(lowDiff)

        val jobId = "job_test_01"
        val prevHash = "0000000000000000000000000000000000000000000000000000000000000000"
        val coinb1 = "01000000010000000000000000000000000000000000000000000000000000000000000000ffffffff0403010000"
        val coinb2 = "ffffffff0100f2052a010000001976a914000000000000000000000000000000000000000088ac00000000"
        val version = "20000000"
        val nbits = "1d00ffff"
        val ntime = "65000000"
        val extranonce1 = "deadbeef"

        val serverThread = thread(start = true) {
            serverSocket.use { srv ->
                val clientSock = srv.accept()
                clientSock.tcpNoDelay = true
                clientSock.use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                    val writer = PrintWriter(sock.getOutputStream(), true)

                    while (true) {
                        val line = reader.readLine() ?: break
                        val req = JSONObject(line)
                        val id = req.getInt("id")
                        val method = req.getString("method")
                        when (method) {
                            "mining.subscribe" -> {
                                val resp = JSONObject().apply {
                                    put("id", id)
                                    put("result", JSONArray().apply {
                                        put(JSONArray())
                                        put(extranonce1)
                                        put(4)
                                    })
                                    put("error", JSONObject.NULL)
                                }
                                writer.println(resp.toString())
                            }
                            "mining.authorize" -> {
                                writer.println(
                                    JSONObject().apply {
                                        put("id", id)
                                        put("result", true)
                                        put("error", JSONObject.NULL)
                                    }.toString()
                                )
                                writer.println(
                                    JSONObject().apply {
                                        put("id", JSONObject.NULL)
                                        put("method", "mining.set_difficulty")
                                        put("params", JSONArray().put(lowDiff))
                                    }.toString()
                                )
                                writer.println(
                                    JSONObject().apply {
                                        put("id", JSONObject.NULL)
                                        put("method", "mining.notify")
                                        put("params", JSONArray().apply {
                                            put(jobId)
                                            put(prevHash)
                                            put(coinb1)
                                            put(coinb2)
                                            put(JSONArray())
                                            put(version)
                                            put(nbits)
                                            put(ntime)
                                            put(true)
                                        })
                                    }.toString()
                                )
                            }
                            "mining.submit" -> {
                                val params = req.getJSONArray("params")
                                val subJobId = params.getString(1)
                                val subEx2 = params.getString(2)
                                val subNtime = params.getString(3)
                                val subNonceHex = params.getString(4)

                                val job = StratumJob(
                                    jobId = subJobId,
                                    prevHashHex = prevHash,
                                    coinb1Hex = coinb1,
                                    coinb2Hex = coinb2,
                                    merkleBranchesHex = emptyList(),
                                    versionHex = version,
                                    nbitsHex = nbits,
                                    ntimeHex = subNtime,
                                    cleanJobs = true
                                )
                                val header76 = StratumJobBuilder.buildHeaderPrefix76(job, extranonce1, subEx2)
                                val nonceInt = subNonceHex.toLong(16).toInt()
                                val full80 = StratumJobBuilder.buildFullHeader80(header76, nonceInt)
                                val digest = Sha256Engine.sha256d(full80)
                                val isValid = StratumJobBuilder.isHashValidForTarget(digest, target)

                                Thread.sleep(8) // Real server processing delay
                                writer.println(
                                    JSONObject().apply {
                                        put("id", id)
                                        put("result", isValid)
                                        put("error", JSONObject.NULL)
                                    }.toString()
                                )
                            }
                        }
                    }
                }
            }
        }

        val runner = PoolBenchmarkRunner()
        val endpoint = StratumServerEndpoint(
            rawInput = "127.0.0.1:$port",
            host = "127.0.0.1",
            port = port,
            useTls = false
        )
        val result = runner.benchmarkServer(
            endpoint = endpoint,
            defaultWorker = "test.bitaxe",
            onUpdate = {}
        )

        serverThread.join(3000)

        assertEquals("Runner failed with: ${result.errorMessage} (${result.statusDetail})", ServerScanState.COMPLETED, result.scanState)
        assertEquals(PoolBenchmarkRunner.TARGET_VALID_SHARES, result.acceptedShares)
        assertEquals(0, result.rejectedShares)
        assertEquals(0, result.timeoutCount)
        assertNotNull(result.shareStats)
        assertTrue(result.shareStats!!.avgMs >= 5.0)
        assertNotNull(result.estimatedStratumLatencyMs)
    }
}

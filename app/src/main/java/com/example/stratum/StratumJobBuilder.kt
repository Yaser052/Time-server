package com.example.stratum

import java.math.BigDecimal
import java.math.BigInteger

data class StratumJob(
    val jobId: String,
    val prevHashHex: String,
    val coinb1Hex: String,
    val coinb2Hex: String,
    val merkleBranchesHex: List<String>,
    val versionHex: String,
    val nbitsHex: String,
    val ntimeHex: String,
    val cleanJobs: Boolean
)

data class ValidShareCandidate(
    val jobId: String,
    val extranonce2Hex: String,
    val ntimeHex: String,
    val nonceHex: String
)

object StratumJobBuilder {
    // Bitcoin Difficulty 1 Target: 0x00000000FFFF0000000000000000000000000000000000000000000000000000
    val DIFF1_TARGET: BigInteger = BigInteger(
        "00000000FFFF0000000000000000000000000000000000000000000000000000",
        16
    )

    private val MAX_256_BIT_TARGET: BigInteger = BigInteger.ONE.shiftLeft(256).subtract(BigInteger.ONE)

    fun difficultyToTarget(difficulty: Double): BigInteger {
        if (difficulty <= 0.0 || difficulty.isNaN() || difficulty.isInfinite()) {
            return DIFF1_TARGET
        }
        val scale = BigDecimal.valueOf(1_000_000_000L)
        val scaledDiff = BigDecimal.valueOf(difficulty).multiply(scale).toBigInteger()
        if (scaledDiff <= BigInteger.ZERO) return MAX_256_BIT_TARGET
        val raw = DIFF1_TARGET.multiply(scale.toBigInteger()).divide(scaledDiff)
        return raw.min(MAX_256_BIT_TARGET)
    }

    /**
     * Returns the unsigned 32-bit top word of the 256-bit target (bits 255..224) as an unsigned Long
     * for fast rejection of non-matching hashes.
     */
    fun topWordThreshold(target: BigInteger): Long {
        return target.shiftRight(224).toLong() and 0xFFFFFFFFL
    }

    fun buildHeaderPrefix76(
        job: StratumJob,
        extranonce1Hex: String,
        extranonce2Hex: String
    ): ByteArray {
        val coinbaseBytes = hexToBytes(job.coinb1Hex + extranonce1Hex + extranonce2Hex + job.coinb2Hex)
        var merkleRoot = Sha256Engine.sha256d(coinbaseBytes)

        for (branchHex in job.merkleBranchesHex) {
            val branchBytes = hexToBytes(branchHex)
            val combined = ByteArray(merkleRoot.size + branchBytes.size)
            System.arraycopy(merkleRoot, 0, combined, 0, merkleRoot.size)
            System.arraycopy(branchBytes, 0, combined, merkleRoot.size, branchBytes.size)
            merkleRoot = Sha256Engine.sha256d(combined)
        }

        val header = ByteArray(76)

        // 1. Version (4 bytes, little-endian)
        val versionLE = hexToBytes(job.versionHex).reversedArray()
        require(versionLE.size == 4) { "Invalid version length" }
        System.arraycopy(versionLE, 0, header, 0, 4)

        // 2. Prevhash (32 bytes, Stratum V1 swaps endianness of each 4-byte chunk)
        val prevHashRaw = hexToBytes(job.prevHashHex)
        require(prevHashRaw.size == 32) { "Invalid prevhash length" }
        for (i in 0 until 32 step 4) {
            header[4 + i] = prevHashRaw[i + 3]
            header[4 + i + 1] = prevHashRaw[i + 2]
            header[4 + i + 2] = prevHashRaw[i + 1]
            header[4 + i + 3] = prevHashRaw[i]
        }

        // 3. Merkle root (32 bytes, internal little-endian order)
        require(merkleRoot.size == 32) { "Invalid merkle root length" }
        System.arraycopy(merkleRoot, 0, header, 36, 32)

        // 4. nTime (4 bytes, little-endian)
        val ntimeLE = hexToBytes(job.ntimeHex).reversedArray()
        require(ntimeLE.size == 4) { "Invalid ntime length" }
        System.arraycopy(ntimeLE, 0, header, 68, 4)

        // 5. nBits (4 bytes, little-endian)
        val nbitsLE = hexToBytes(job.nbitsHex).reversedArray()
        require(nbitsLE.size == 4) { "Invalid nbits length" }
        System.arraycopy(nbitsLE, 0, header, 72, 4)

        return header
    }

    fun buildFullHeader80(header76: ByteArray, nonce: Int): ByteArray {
        val full = ByteArray(80)
        System.arraycopy(header76, 0, full, 0, 76)
        full[76] = (nonce and 0xFF).toByte()
        full[77] = ((nonce ushr 8) and 0xFF).toByte()
        full[78] = ((nonce ushr 16) and 0xFF).toByte()
        full[79] = ((nonce ushr 24) and 0xFF).toByte()
        return full
    }

    fun isHashValidForTarget(digest32: ByteArray, target: BigInteger): Boolean {
        val hashAsBigInt = BigInteger(1, digest32.reversedArray())
        return hashAsBigInt <= target
    }

    fun formatExtranonce2(counter: Long, sizeBytes: Int): String {
        val clampedSize = sizeBytes.coerceIn(1, 8)
        val hexChars = clampedSize * 2
        val mask = if (clampedSize >= 8) -1L else (1L shl (clampedSize * 8)) - 1L
        val value = counter and mask
        return "%0${hexChars}x".format(value)
    }

    fun formatNonceHex(nonce: Int): String = "%08x".format(nonce)

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Hex string must have even length: ${clean.length}" }
        val result = ByteArray(clean.length / 2)
        for (i in result.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character in: $clean" }
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }

    fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

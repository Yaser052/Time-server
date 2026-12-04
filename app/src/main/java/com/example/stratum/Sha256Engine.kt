package com.example.stratum

import java.security.MessageDigest

/**
 * High-speed pure-Kotlin SHA-256 implementation with Bitcoin block-header midstate support.
 * Zero heap allocations inside the inner nonce-scanning loop.
 */
object Sha256Engine {
    private val K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
        0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
        0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
        0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
        0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
        0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
        0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
    )

    private val IV = intArrayOf(
        0x6a09e667, 0xbb67ae85.toInt(), 0x3c6ef372, 0xa54ff53a.toInt(),
        0x510e527f, 0x9b05688c.toInt(), 0x1f83d9ab, 0x5be0cd19
    )

    fun sha256d(input: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val first = md.digest(input)
        return md.digest(first)
    }

    /**
     * Reusable scratchpad for mining an 80-byte Bitcoin block header with precomputed midstate.
     * Not thread-safe; allocate one instance per worker thread/coroutine.
     */
    class HeaderHasher {
        private val midstate = IntArray(8)
        private val w = IntArray(64)
        private val state = IntArray(8)
        private val tailWords = IntArray(16)
        private val secondBlock = IntArray(16)
        val digestOut = ByteArray(32)

        /**
         * Prepares midstate from the first 64 bytes of the 80-byte header and loads bytes 64..75
         * (last 4 bytes of merkleRoot, ntime, nbits).
         */
        fun prepareHeader(header76: ByteArray) {
            require(header76.size >= 76)
            for (i in 0 until 8) {
                midstate[i] = IV[i]
            }
            val firstBlock = IntArray(16)
            for (i in 0 until 16) {
                val base = i * 4
                firstBlock[i] = ((header76[base].toInt() and 0xFF) shl 24) or
                    ((header76[base + 1].toInt() and 0xFF) shl 16) or
                    ((header76[base + 2].toInt() and 0xFF) shl 8) or
                    (header76[base + 3].toInt() and 0xFF)
            }
            compress(midstate, firstBlock, w)

            // Bytes 64..75 -> tailWords[0..2]
            for (i in 0 until 3) {
                val base = 64 + i * 4
                tailWords[i] = ((header76[base].toInt() and 0xFF) shl 24) or
                    ((header76[base + 1].toInt() and 0xFF) shl 16) or
                    ((header76[base + 2].toInt() and 0xFF) shl 8) or
                    (header76[base + 3].toInt() and 0xFF)
            }
            // tailWords[3] will be nonce (little-endian bytes written as big-endian SHA word)
            tailWords[4] = 0x80000000.toInt()
            for (i in 5..14) tailWords[i] = 0
            tailWords[15] = 640 // 80 bytes * 8 bits

            secondBlock[8] = 0x80000000.toInt()
            for (i in 9..14) secondBlock[i] = 0
            secondBlock[15] = 256 // 32 bytes * 8 bits
        }

        /**
         * Computes double-SHA-256 for the given 32-bit nonce (placed in little-endian at header[76..79]).
         * Writes the 32-byte result into [digestOut].
         * Returns the big-endian 32-bit integer value of the most-significant 4 bytes (bytes 31 down to 28)
         * for ultra-fast pre-filtering against difficulty targets.
         */
        fun hashWithNonce(nonce: Int): Int {
            // Convert uint32 nonce to little-endian 4 bytes packed into big-endian SHA-256 word
            val b0 = nonce and 0xFF
            val b1 = (nonce ushr 8) and 0xFF
            val b2 = (nonce ushr 16) and 0xFF
            val b3 = (nonce ushr 24) and 0xFF
            tailWords[3] = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3

            System.arraycopy(midstate, 0, state, 0, 8)
            compress(state, tailWords, w)

            System.arraycopy(state, 0, secondBlock, 0, 8)
            System.arraycopy(IV, 0, state, 0, 8)
            compress(state, secondBlock, w)

            // Final digest bytes: state[0..7] in big-endian.
            // Most significant 4 bytes of Bitcoin LE 256-bit hash are state[7] byte-reversed.
            val s7 = state[7]
            return ((s7 and 0xFF) shl 24) or
                (((s7 ushr 8) and 0xFF) shl 16) or
                (((s7 ushr 16) and 0xFF) shl 8) or
                ((s7 ushr 24) and 0xFF)
        }

        fun extractFullDigest() {
            for (i in 0 until 8) {
                val v = state[i]
                val base = i * 4
                digestOut[base] = (v ushr 24).toByte()
                digestOut[base + 1] = (v ushr 16).toByte()
                digestOut[base + 2] = (v ushr 8).toByte()
                digestOut[base + 3] = v.toByte()
            }
        }
    }

    private fun compress(state: IntArray, block: IntArray, w: IntArray) {
        for (i in 0 until 16) {
            w[i] = block[i]
        }
        for (i in 16 until 64) {
            val s0 = Integer.rotateRight(w[i - 15], 7) xor
                Integer.rotateRight(w[i - 15], 18) xor
                (w[i - 15] ushr 3)
            val s1 = Integer.rotateRight(w[i - 2], 17) xor
                Integer.rotateRight(w[i - 2], 19) xor
                (w[i - 2] ushr 10)
            w[i] = w[i - 16] + s0 + w[i - 7] + s1
        }

        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        for (i in 0 until 64) {
            val S1 = Integer.rotateRight(e, 6) xor
                Integer.rotateRight(e, 11) xor
                Integer.rotateRight(e, 25)
            val ch = (e and f) xor (e.inv() and g)
            val temp1 = h + S1 + ch + K[i] + w[i]
            val S0 = Integer.rotateRight(a, 2) xor
                Integer.rotateRight(a, 13) xor
                Integer.rotateRight(a, 22)
            val maj = (a and b) xor (a and c) xor (b and c)
            val temp2 = S0 + maj

            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }

        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
        state[4] += e
        state[5] += f
        state[6] += g
        state[7] += h
    }
}

package com.example.model

import java.util.UUID

data class StratumServerEndpoint(
    val id: String = UUID.randomUUID().toString(),
    val rawInput: String,
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val inlineWorker: String? = null,
    val inlinePassword: String? = null,
    val parseError: String? = null
) {
    val displayAddress: String
        get() = if (parseError != null) {
            rawInput
        } else {
            val scheme = if (useTls) "stratum+ssl://" else "stratum+tcp://"
            "$scheme$host:$port"
        }

    val shortAddress: String
        get() = if (parseError != null) rawInput else "$host:$port"

    val isValid: Boolean
        get() = parseError == null && host.isNotBlank() && port in 1..65535
}

object StratumAddressParser {
    private const val DEFAULT_STRATUM_PORT = 3333
    private const val DEFAULT_TLS_PORT = 443

    fun parseServerList(rawInput: String): List<StratumServerEndpoint> {
        if (rawInput.isBlank()) return emptyList()

        val tokens = rawInput
            .split('\n', '\r', ',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }

        val seenKeys = LinkedHashSet<String>()
        val results = ArrayList<StratumServerEndpoint>(tokens.size)

        for (token in tokens) {
            val parsed = parseSingle(token)
            val dedupKey = if (parsed.isValid) {
                "${parsed.useTls}:${parsed.host.lowercase()}:${parsed.port}:${parsed.inlineWorker.orEmpty()}"
            } else {
                "err:${token.lowercase()}"
            }
            if (seenKeys.add(dedupKey)) {
                results.add(parsed)
            }
        }
        return results
    }

    fun parseSingle(rawLine: String): StratumServerEndpoint {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) {
            return StratumServerEndpoint(
                rawInput = rawLine,
                host = "",
                port = DEFAULT_STRATUM_PORT,
                useTls = false,
                parseError = "Empty address"
            )
        }

        var working = trimmed
        var useTls = false

        val lower = working.lowercase()
        when {
            lower.startsWith("stratum+ssl://") -> {
                useTls = true
                working = working.substring("stratum+ssl://".length)
            }
            lower.startsWith("stratum+tls://") -> {
                useTls = true
                working = working.substring("stratum+tls://".length)
            }
            lower.startsWith("ssl://") -> {
                useTls = true
                working = working.substring("ssl://".length)
            }
            lower.startsWith("tls://") -> {
                useTls = true
                working = working.substring("tls://".length)
            }
            lower.startsWith("stratum+tcp://") -> {
                useTls = false
                working = working.substring("stratum+tcp://".length)
            }
            lower.startsWith("tcp://") -> {
                useTls = false
                working = working.substring("tcp://".length)
            }
            lower.startsWith("stratum://") -> {
                useTls = false
                working = working.substring("stratum://".length)
            }
            working.contains("://") -> {
                val scheme = working.substringBefore("://")
                return StratumServerEndpoint(
                    rawInput = trimmed,
                    host = "",
                    port = DEFAULT_STRATUM_PORT,
                    useTls = false,
                    parseError = "Unsupported scheme: $scheme"
                )
            }
        }

        // Strip trailing path/query if pasted from a URL
        working = working.substringBefore("/").trim()

        var inlineWorker: String? = null
        var inlinePassword: String? = null
        val atIdx = working.lastIndexOf('@')
        if (atIdx >= 0) {
            val authPart = working.substring(0, atIdx)
            working = working.substring(atIdx + 1)
            val colonIdx = authPart.indexOf(':')
            if (colonIdx >= 0) {
                inlineWorker = authPart.substring(0, colonIdx).ifBlank { null }
                inlinePassword = authPart.substring(colonIdx + 1).ifBlank { null }
            } else {
                inlineWorker = authPart.ifBlank { null }
            }
        }

        val host: String
        val port: Int

        if (working.startsWith("[")) {
            val closeBracket = working.indexOf(']')
            if (closeBracket < 0) {
                return StratumServerEndpoint(
                    rawInput = trimmed,
                    host = "",
                    port = DEFAULT_STRATUM_PORT,
                    useTls = useTls,
                    parseError = "Malformed IPv6 host"
                )
            }
            host = working.substring(1, closeBracket).trim()
            val remainder = working.substring(closeBracket + 1).trim()
            port = if (remainder.startsWith(":")) {
                val p = remainder.substring(1).toIntOrNull()
                if (p == null || p !in 1..65535) {
                    return StratumServerEndpoint(
                        rawInput = trimmed,
                        host = host,
                        port = DEFAULT_STRATUM_PORT,
                        useTls = useTls,
                        parseError = "Invalid port"
                    )
                }
                p
            } else {
                if (useTls) DEFAULT_TLS_PORT else DEFAULT_STRATUM_PORT
            }
        } else {
            val lastColon = working.lastIndexOf(':')
            if (lastColon >= 0) {
                host = working.substring(0, lastColon).trim()
                val portStr = working.substring(lastColon + 1).trim()
                val p = portStr.toIntOrNull()
                if (p == null || p !in 1..65535) {
                    return StratumServerEndpoint(
                        rawInput = trimmed,
                        host = host,
                        port = DEFAULT_STRATUM_PORT,
                        useTls = useTls,
                        parseError = "Invalid port: $portStr"
                    )
                }
                port = p
            } else {
                host = working.trim()
                port = if (useTls) DEFAULT_TLS_PORT else DEFAULT_STRATUM_PORT
            }
        }

        if (host.isBlank() || host.any { it.isWhitespace() }) {
            return StratumServerEndpoint(
                rawInput = trimmed,
                host = host,
                port = port,
                useTls = useTls,
                parseError = "Invalid hostname"
            )
        }

        return StratumServerEndpoint(
            rawInput = trimmed,
            host = host,
            port = port,
            useTls = useTls,
            inlineWorker = inlineWorker,
            inlinePassword = inlinePassword
        )
    }
}

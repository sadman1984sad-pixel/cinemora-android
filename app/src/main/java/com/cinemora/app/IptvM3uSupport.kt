package com.cinemora.app

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Preserves the small, widely used set of HTTP request headers carried by IPTV M3U files.
 * Header values are deliberately allow-listed and CR/LF is rejected before reaching HTTP.
 */
internal object IptvM3uSupport {
    private val allowedHeaders = setOf(
        "User-Agent", "Referer", "Origin", "Cookie", "Authorization", "Accept", "Accept-Language"
    )

    fun normalizeHeaderName(raw: String): String? = when (raw.trim().lowercase(Locale.ROOT)) {
        "user-agent", "http-user-agent" -> "User-Agent"
        "referer", "referrer", "http-referer", "http-referrer" -> "Referer"
        "origin", "http-origin" -> "Origin"
        "cookie", "http-cookie" -> "Cookie"
        "authorization", "http-authorization" -> "Authorization"
        "accept" -> "Accept"
        "accept-language" -> "Accept-Language"
        else -> null
    }

    fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> = buildMap {
        headers.forEach { (rawName, rawValue) ->
            val name = normalizeHeaderName(rawName) ?: return@forEach
            val value = rawValue.trim()
            if (value.isNotEmpty() && value.length <= 2048 &&
                '\r' !in value && '\n' !in value && '\u0000' !in value
            ) put(name, value)
        }
    }

    fun applyVlcOption(line: String, headers: MutableMap<String, String>) {
        val option = line.substringAfter(':', "").trim()
        val separator = option.indexOf('=')
        if (separator <= 0) return
        val name = normalizeHeaderName(option.substring(0, separator)) ?: return
        val value = option.substring(separator + 1).trim()
        sanitizeHeaders(mapOf(name to value))[name]?.let { headers[name] = it }
    }

    fun applyExtHttp(line: String, headers: MutableMap<String, String>) {
        val payload = line.substringAfter(':', "").trim()
        // EXTHTTP is a JSON object. Parse string-valued fields without exposing unknown headers.
        val pattern = Regex(""""([^"]+)"\\s*:\\s*"((?:\\\\.|[^"\\\\])*)"""")
        pattern.findAll(payload).forEach { match ->
            val name = normalizeHeaderName(match.groupValues[1]) ?: return@forEach
            val value = match.groupValues[2]
                .replace("\\\\/", "/")
                .replace("\\\\n", " ")
                .replace("\\\\r", " ")
                .replace("\\\\t", " ")
                .replace("\\\\\"", "\"")
                .replace("\\\\\\", "\\")
            sanitizeHeaders(mapOf(name to value))[name]?.let { headers[name] = it }
        }
    }

    /**
     * VLC-compatible URL suffix: https://host/live.ts|User-Agent=VLC&Referer=https%3A%2F%2Fhost
     * Returns only the media URL and merges its options into the current entry headers.
     */
    fun stripStreamOptions(line: String, headers: MutableMap<String, String>): String {
        val separator = line.indexOf('|')
        if (separator <= 0 || separator == line.lastIndex) return line
        val mediaUrl = line.substring(0, separator).trim()
        val options = line.substring(separator + 1)
        options.split('&').forEach { option ->
            val equals = option.indexOf('=')
            if (equals <= 0) return@forEach
            val rawName = decode(option.substring(0, equals)).trim()
            val rawValue = decode(option.substring(equals + 1))
            val name = normalizeHeaderName(rawName) ?: return@forEach
            sanitizeHeaders(mapOf(name to rawValue))[name]?.let { headers[name] = it }
        }
        return mediaUrl
    }

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
    }.getOrDefault(value)
}

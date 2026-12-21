package com.example.echobox.util

import java.net.URLDecoder

data class GiftLink(
    val giftName: String,
    val giftCode: String
)

object GiftLinkParser {

    const val SCHEME = "echobox"
    const val HOST = "gift"
    const val PARAM_NAME = "name"
    const val PARAM_CODE = "code"

    fun parse(link: String?): GiftLink? {
        val raw = link?.trim()
        if (raw.isNullOrEmpty()) return null

        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        if (!raw.substring(0, schemeEnd).equals(SCHEME, ignoreCase = true)) return null

        val rest = raw.substring(schemeEnd + 3).substringBefore('#')
        val host = rest.substringBefore('?').trimEnd('/')
        if (!host.equals(HOST, ignoreCase = true)) return null
        if ('?' !in rest) return null

        val params = parseQuery(rest.substringAfter('?')) ?: return null

        val name = params[PARAM_NAME]?.trim()
        val code = params[PARAM_CODE]?.trim()
        if (name.isNullOrEmpty() || code.isNullOrEmpty()) return null

        return GiftLink(giftName = name, giftCode = code)
    }

    private fun parseQuery(query: String): Map<String, String>? {
        val result = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val key = pair.substringBefore('=')
            val value = if ('=' in pair) pair.substringAfter('=') else ""
            try {
                val decodedKey = URLDecoder.decode(key, "UTF-8")
                val decodedValue = URLDecoder.decode(value, "UTF-8")
                result.getOrPut(decodedKey) { decodedValue } // first occurrence wins
            } catch (e: IllegalArgumentException) {
                return null
            }
        }
        return result
    }
}
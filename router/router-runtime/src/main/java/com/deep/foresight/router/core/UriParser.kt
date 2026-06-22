package com.deep.foresight.router.core

import java.net.URLDecoder

data class ParsedUri(
    val scheme: String,
    val host: String,
    val path: String,
    val query: Map<String, String>
) {
    /** 用于匹配的归一化 key：scheme://host/path（不含 query） */
    val routeKey: String get() = "$scheme://$host$path"
}

object UriParser {
    fun parse(uri: String): ParsedUri {
        val schemeSep = uri.indexOf("://")
        require(schemeSep > 0) { "非法 uri，缺少 scheme://: $uri" }
        val scheme = uri.substring(0, schemeSep)
        var rest = uri.substring(schemeSep + 3)
        val queryStart = rest.indexOf('?')
        val query: Map<String, String>
        if (queryStart >= 0) {
            query = parseQuery(rest.substring(queryStart + 1))
            rest = rest.substring(0, queryStart)
        } else {
            query = emptyMap()
        }
        val slash = rest.indexOf('/')
        val host = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else ""
        return ParsedUri(scheme, host, path, query)
    }

    private fun parseQuery(q: String): Map<String, String> =
        q.split('&').filter { it.isNotEmpty() }.associate {
            val i = it.indexOf('=')
            if (i >= 0) decode(it.substring(0, i)) to decode(it.substring(i + 1))
            else decode(it) to ""
        }

    private fun decode(s: String): String = URLDecoder.decode(s, "UTF-8")
}

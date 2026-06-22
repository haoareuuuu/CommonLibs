package com.deep.foresight.router.core

class RouteTable {
    private val exact = HashMap<String, RouteEntry>()
    private val patterns = ArrayList<RouteEntry>()

    data class Match(val entry: RouteEntry, val pathParams: Map<String, String>)

    fun register(entry: RouteEntry) {
        if (entry.pattern.contains('{')) patterns.add(entry) else exact[entry.pattern] = entry
    }

    fun registerAll(entries: List<RouteEntry>) = entries.forEach(::register)

    fun match(routeKey: String): Match? {
        exact[routeKey]?.let { return Match(it, emptyMap()) }
        for (e in patterns) {
            val params = matchPattern(e.pattern, routeKey) ?: continue
            return Match(e, params)
        }
        return null
    }

    private fun matchPattern(pattern: String, key: String): Map<String, String>? {
        val ps = pattern.split('/')
        val ks = key.split('/')
        if (ps.size != ks.size) return null
        val out = HashMap<String, String>()
        for (i in ps.indices) {
            val seg = ps[i]
            if (seg.length >= 2 && seg[0] == '{' && seg.last() == '}') {
                out[seg.substring(1, seg.length - 1)] = ks[i]
            } else if (seg != ks[i]) {
                return null
            }
        }
        return out
    }
}

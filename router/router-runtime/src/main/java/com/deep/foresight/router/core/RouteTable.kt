package com.deep.foresight.router.core

class RouteTable {
    private val exact = HashMap<String, RouteEntry>()
    private val patterns = ArrayList<RouteEntry>()
    private val pendingByGroup = HashMap<String, MutableList<RouteEntry>>()

    data class Match(val entry: RouteEntry, val pathParams: Map<String, String>)

    fun register(entry: RouteEntry) {
        if (entry.pattern.contains('{')) patterns.add(entry) else exact[entry.pattern] = entry
    }

    fun registerAll(entries: List<RouteEntry>) = entries.forEach(::register)

    /** 懒注册：按 group(host) 分桶暂存，首次 match 到该 group 才灌入索引。 */
    fun registerLazy(entry: RouteEntry) {
        pendingByGroup.getOrPut(groupOf(entry.pattern)) { ArrayList() }.add(entry)
    }

    fun registerAllLazy(entries: List<RouteEntry>) = entries.forEach(::registerLazy)

    internal fun pendingGroups(): Set<String> = pendingByGroup.keys.toSet()

    private fun loadGroupIfPending(group: String) {
        pendingByGroup.remove(group)?.forEach { register(it) }
    }

    private fun groupOf(s: String): String {
        val i = s.indexOf("://")
        val rest = if (i >= 0) s.substring(i + 3) else s
        val slash = rest.indexOf('/')
        return if (slash >= 0) rest.substring(0, slash) else rest
    }

    fun match(routeKey: String): Match? {
        loadGroupIfPending(groupOf(routeKey))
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

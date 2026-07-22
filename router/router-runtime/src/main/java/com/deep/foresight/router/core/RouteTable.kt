package com.deep.foresight.router.core

/**
 * 路由索引表。**非线程安全**，约定在主线程使用。
 * 按 group 懒加载：注册阶段只存「目录 + loader」，首次 match 命中某 group 才实例化该组节点。
 */
class RouteTable {
    private val exact = HashMap<String, RouteEntry>()
    private val patterns = ArrayList<RouteEntry>()
    private val pendingGroupLoaders = HashMap<String, MutableList<() -> List<RouteEntry>>>()
    private val providerIndex = HashMap<String, RouteEntry>()

    data class Match(val entry: RouteEntry, val pathParams: Map<String, String>)

    fun register(entry: RouteEntry) {
        if (entry.pattern.contains('{')) patterns.add(entry) else exact[entry.pattern] = entry
        if (entry.type == RouteType.PROVIDER) {
            providerIndex[entry.className] = entry
            entry.providerInterfaces.forEach { interfaceFqn ->
                providerIndex[interfaceFqn] = entry
            }
        }
    }

    fun registerAll(entries: List<RouteEntry>) = entries.forEach(::register)

    /** 懒注册：按 group 暂存「能产出该组节点的 loader」，首次 match 命中该 group 才调用 loader 灌入索引。 */
    fun registerLazyGroup(group: String, loader: () -> List<RouteEntry>) {
        pendingGroupLoaders.getOrPut(group) { ArrayList() }.add(loader)
    }

    internal fun pendingGroups(): Set<String> = pendingGroupLoaders.keys.toSet()

    private fun loadGroupIfPending(group: String) {
        pendingGroupLoaders.remove(group)?.forEach { loader -> loader().forEach(::register) }
    }

    private fun loadAllPendingGroups() {
        if (pendingGroupLoaders.isNotEmpty()) {
            pendingGroupLoaders.keys.toList().forEach(::loadGroupIfPending)
        }
    }

    fun findProviderEntry(clazzFqn: String): RouteEntry? {
        providerIndex[clazzFqn]?.let { return it }
        loadAllPendingGroups()
        return providerIndex[clazzFqn]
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

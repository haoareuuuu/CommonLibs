package com.deep.foresight.router.core

/** 服务端可下发的运行时重映射/禁用表。 */
class RemapTable {
    @Volatile private var map: Map<String, String?> = emptyMap()

    fun set(remap: Map<String, String?>) { map = remap }

    sealed class Result {
        object None : Result()
        data class To(val uri: String) : Result()
        object Disabled : Result()
    }

    fun resolve(routeKey: String): Result =
        if (!map.containsKey(routeKey)) Result.None
        else map[routeKey]?.let { Result.To(it) } ?: Result.Disabled
}

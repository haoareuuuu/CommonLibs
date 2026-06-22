package com.deep.foresight.router.core

/** 按 FQN 反射实例化 Provider 并缓存为单例。 */
class ProviderCache {
    private val cache = HashMap<String, Any>()

    @Synchronized
    fun get(className: String): Any =
        cache.getOrPut(className) {
            Class.forName(className).getDeclaredConstructor().newInstance()
        }
}

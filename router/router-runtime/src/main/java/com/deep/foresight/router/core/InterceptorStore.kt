package com.deep.foresight.router.core

/** 按 FQN 实例化拦截器并缓存。 */
class InterceptorStore {
    private val cache = HashMap<String, RouteInterceptor>()

    @Synchronized
    fun get(className: String): RouteInterceptor =
        cache.getOrPut(className) {
            Class.forName(className).getDeclaredConstructor().newInstance() as RouteInterceptor
        }
}

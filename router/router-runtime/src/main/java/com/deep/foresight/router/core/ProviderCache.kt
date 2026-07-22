package com.deep.foresight.router.core

import android.content.Context
import com.deep.foresight.router.internal.TopActivityTracker

/** 按 FQN 反射实例化 Provider 并缓存为单例。 */
class ProviderCache {
    private val cache = HashMap<String, Any>()

    @Synchronized
    fun get(className: String, context: Context? = null): Any =
        cache.getOrPut(className) {
            val instance = Class.forName(className).getDeclaredConstructor().newInstance()
            if (instance is IProvider) {
                val appContext = (context as? android.app.Application)
                    ?: context?.applicationContext
                    ?: TopActivityTracker.app
                    ?: context
                if (appContext != null) {
                    instance.init(appContext)
                }
            }
            instance
        }
}

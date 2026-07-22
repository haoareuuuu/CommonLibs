package com.deep.foresight.router.adapter

import android.content.Context
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.core.ProviderCache
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteHandlerProvider
import com.deep.foresight.router.core.RouteRequest
import kotlinx.coroutines.runBlocking

/**
 * 处理 RouteType.PROVIDER 目标的适配器。
 * 1. 从 ProviderCache 获取或反射实例化 Provider 单例（兼顾 IProvider 生命周期 init 初始化）
 * 2. 如果 options.extras 非空，通过 ParamInjector 为该 Provider 实例注入 URL 携带的参数
 * 3. 如果 Provider 实现了 RouteHandlerProvider 契约，则同步响应调用 onRoute(context, request, options)
 */
class ProviderAdapter(
    private val providerCache: ProviderCache
) : RouteAdapter {
    override fun dispatch(
        context: Context?,
        request: RouteRequest,
        entry: RouteEntry,
        options: NavOptions
    ): Boolean {
        val instance = providerCache.get(entry.className, context)
        if (!options.extras.isEmpty) {
            XbotRouter.injectFrom(instance, options.extras)
        }
        if (instance is RouteHandlerProvider) {
            return runBlocking {
                instance.onRoute(context, request, options)
            }
        }
        return true
    }
}

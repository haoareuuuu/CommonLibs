package com.deep.foresight.common.demo.interceptor

import com.deep.foresight.common.demo.DemoState
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteResult

/** 全局日志拦截器：记录每次分发的路由 key 然后放行。在 DemoApp 里 addInterceptor 注册。 */
class LogInterceptor : RouteInterceptor {
    override val priority: Int = 0
    override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
        DemoState.log("[LogInterceptor] 分发: ${chain.request.routeKey}")
        return chain.proceed(chain.request)
    }
}

package com.deep.foresight.common.demo.interceptor

import com.deep.foresight.common.demo.DemoState
import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteResult

/** 单路由登录守卫：未登录则跳登录页并拦截。被 @Route(interceptors=[...]) 引用，须无参构造。 */
class LoginInterceptor : RouteInterceptor {
    override val priority: Int = 5
    override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
        if (DemoState.loggedIn) return chain.proceed(chain.request)
        DemoState.log("[LoginInterceptor] 未登录，拦截 ${chain.request.routeKey} → 跳登录页")
        XbotRouter.route("app://demo/login").navigation()
        return RouteResult.Intercepted("need login")
    }
}

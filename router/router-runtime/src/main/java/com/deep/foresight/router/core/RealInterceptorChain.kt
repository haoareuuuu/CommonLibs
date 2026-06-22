package com.deep.foresight.router.core

class RealInterceptorChain(
    private val interceptors: List<RouteInterceptor>,
    private val index: Int,
    override val request: RouteRequest,
    private val terminal: suspend (RouteRequest) -> RouteResult
) : RouteInterceptor.Chain {
    override suspend fun proceed(request: RouteRequest): RouteResult {
        if (index >= interceptors.size) return terminal(request)
        val next = RealInterceptorChain(interceptors, index + 1, request, terminal)
        return interceptors[index].intercept(next)
    }
}

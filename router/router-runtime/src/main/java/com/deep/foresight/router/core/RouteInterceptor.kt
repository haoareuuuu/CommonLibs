package com.deep.foresight.router.core

interface RouteInterceptor {
    val priority: Int get() = 0

    suspend fun intercept(chain: Chain): RouteResult

    interface Chain {
        val request: RouteRequest
        suspend fun proceed(request: RouteRequest): RouteResult
    }
}

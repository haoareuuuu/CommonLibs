package com.deep.foresight.router.core

sealed class RouteResult {
    data class Success(val request: RouteRequest, val entry: RouteEntry) : RouteResult()
    data class Redirect(val request: RouteRequest) : RouteResult()
    data class Intercepted(val reason: String) : RouteResult()
    object NotFound : RouteResult()
    data class Failure(val cause: Throwable) : RouteResult()
}

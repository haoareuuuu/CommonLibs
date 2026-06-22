package com.deep.foresight.router.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterceptorChainTest {
    private fun req() = RouteRequest.of("app://a/b")

    private fun terminal(): suspend (RouteRequest) -> RouteResult =
        { r -> RouteResult.Success(r, RouteEntry("app://a/b", RouteType.ACTIVITY, "T")) }

    @Test fun runs_in_priority_order_then_terminal() = runTest {
        val order = mutableListOf<String>()
        val a = object : RouteInterceptor {
            override val priority = 1
            override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
                order += "a"; return chain.proceed(chain.request)
            }
        }
        val b = object : RouteInterceptor {
            override val priority = 2
            override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
                order += "b"; return chain.proceed(chain.request)
            }
        }
        val chain = RealInterceptorChain(listOf(a, b), 0, req(), terminal())
        val result = chain.proceed(req())
        assertEquals(listOf("a", "b"), order)
        assertTrue(result is RouteResult.Success)
    }

    @Test fun short_circuits_when_intercepted() = runTest {
        val blocker = object : RouteInterceptor {
            override suspend fun intercept(chain: RouteInterceptor.Chain) =
                RouteResult.Intercepted("need login")
        }
        var reachedTerminal = false
        val term: suspend (RouteRequest) -> RouteResult = { reachedTerminal = true; RouteResult.NotFound }
        val chain = RealInterceptorChain(listOf(blocker), 0, req(), term)
        val result = chain.proceed(req())
        assertTrue(result is RouteResult.Intercepted)
        assertEquals(false, reachedTerminal)
    }
}

package com.deep.foresight.router

import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteResult
import com.deep.foresight.router.core.RouteTable
import com.deep.foresight.router.core.RouteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

var perRouteRan = false
class RecordingInterceptor : RouteInterceptor {
    override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
        perRouteRan = true
        return chain.proceed(chain.request)
    }
}

class DispatcherInterceptorTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()); perRouteRan = false }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun runs_per_route_interceptor_from_entry() = runTest {
        val table = RouteTable()
        table.register(
            RouteEntry(
                "app://x/y", RouteType.ACTIVITY, "com.demo.X",
                interceptorClassNames = listOf(RecordingInterceptor::class.java.name)
            )
        )
        val adapter = object : RouteAdapter {
            override fun dispatch(context: android.content.Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions) = true
        }
        val dispatcher = Dispatcher(table, mapOf(RouteType.ACTIVITY to adapter), emptyList())
        val result = dispatcher.dispatch(null, RouteRequest.of("app://x/y"), NavOptions())
        assertTrue(result is RouteResult.Success)
        assertTrue("per-route 拦截器应执行", perRouteRan)
    }
}

package com.deep.foresight.router

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.InterceptorStore
import com.deep.foresight.router.core.RealInterceptorChain
import com.deep.foresight.router.core.RemapTable
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteResult
import com.deep.foresight.router.core.RouteTable
import com.deep.foresight.router.core.RouteType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Dispatcher(
    private val table: RouteTable,
    private val adapters: Map<RouteType, RouteAdapter>,
    private val globalInterceptors: List<RouteInterceptor>,
    private val interceptorStore: InterceptorStore = InterceptorStore(),
    private val remapTable: RemapTable = RemapTable()
) {
    suspend fun dispatch(
        context: Context?,
        request: RouteRequest,
        options: NavOptions,
        allowFallback: Boolean = true
    ): RouteResult {
        when (val r = remapTable.resolve(request.routeKey)) {
            is RemapTable.Result.Disabled -> return RouteResult.NotFound
            is RemapTable.Result.To -> return dispatch(context, RouteRequest.of(r.uri), options, allowFallback)
            is RemapTable.Result.None -> { /* 继续 */ }
        }
        val match = table.match(request.routeKey) ?: return RouteResult.NotFound
        val withParams = request.withPathParams(match.pathParams)
        val perRoute = match.entry.interceptorClassNames.map { interceptorStore.get(it) }
        val interceptors = (globalInterceptors + perRoute).sortedBy { it.priority }

        val chain = RealInterceptorChain(interceptors, 0, withParams) { req ->
            val adapter = adapters[match.entry.type]
                ?: return@RealInterceptorChain RouteResult.Failure(
                    IllegalStateException("无适配器: ${match.entry.type}")
                )
            // Main.immediate：已在主线程时内联执行，避免 runBlocking + 暂停主 looper 下死锁。
            withContext(Dispatchers.Main.immediate) {
                if (adapter.dispatch(context, req, match.entry, options)) {
                    RouteResult.Success(req, match.entry)
                } else {
                    RouteResult.Failure(IllegalStateException("分发失败: ${match.entry.className}"))
                }
            }
        }
        val result = chain.proceed(withParams)
        val fb = match.entry.fallback
        if (result is RouteResult.Failure && allowFallback && !fb.isNullOrEmpty()) {
            return dispatch(context, RouteRequest.of(fb), options, allowFallback = false)
        }
        return result
    }
}

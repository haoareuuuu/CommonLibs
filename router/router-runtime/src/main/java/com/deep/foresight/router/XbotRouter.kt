package com.deep.foresight.router

import android.app.Application
import android.content.Context
import android.os.Bundle
import com.deep.foresight.router.adapter.ActivityAdapter
import com.deep.foresight.router.adapter.FragmentAdapter
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteRegistryLoader
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteResult
import com.deep.foresight.router.core.RouteTable
import com.deep.foresight.router.core.RouteType
import com.deep.foresight.router.internal.TopActivityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object XbotRouter {
    private val table = RouteTable()
    private val globalInterceptors = mutableListOf<RouteInterceptor>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var dispatcher: Dispatcher? = null

    fun init(app: Application) {
        if (dispatcher != null) return
        TopActivityTracker.install(app)
        RouteRegistryLoader.loadInto(table)
        dispatcher = Dispatcher(table, defaultAdapters(), globalInterceptors)
    }

    fun register(pattern: String, target: Class<*>, type: RouteType = RouteType.ACTIVITY) {
        table.register(RouteEntry(pattern, type, target.name))
    }

    fun addInterceptor(interceptor: RouteInterceptor) { globalInterceptors.add(interceptor) }

    fun route(uri: String): Navigation = Navigation(uri)

    /** 同步分发，用于测试或必须阻塞的场景。 */
    fun routeBlocking(uri: String, context: Context? = null): RouteResult =
        runBlocking { requireDispatcher().dispatch(context, RouteRequest.of(uri), NavOptions()) }

    private fun requireDispatcher(): Dispatcher =
        dispatcher ?: error("XbotRouter 未初始化，请先在 Application 调用 XbotRouter.init(app)")

    private fun defaultAdapters(): Map<RouteType, RouteAdapter> = mapOf(
        RouteType.ACTIVITY to ActivityAdapter(),
        RouteType.FRAGMENT to FragmentAdapter()
    )

    class Navigation internal constructor(private val uri: String) {
        private val extras = Bundle()
        private var flags = 0

        fun withFlags(value: Int) = apply { flags = flags or value }
        fun withString(key: String, value: String) = apply { extras.putString(key, value) }
        fun withInt(key: String, value: Int) = apply { extras.putInt(key, value) }

        fun navigation(context: Context? = null) {
            val request = RouteRequest.of(uri)
            val options = NavOptions(flags, extras)
            scope.launch { requireDispatcher().dispatch(context, request, options) }
        }
    }
}

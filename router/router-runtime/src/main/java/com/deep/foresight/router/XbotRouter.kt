package com.deep.foresight.router

import android.app.Application
import android.content.Context
import android.os.Bundle
import com.deep.foresight.router.adapter.ActivityAdapter
import com.deep.foresight.router.adapter.FragmentAdapter
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.ProviderAdapter
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.NotFoundHandler
import com.deep.foresight.router.core.SerializationService
import com.deep.foresight.router.core.ProviderCache
import com.deep.foresight.router.core.RemapTable
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteInterceptor
import com.deep.foresight.router.core.RouteRootLoader
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteResult
import com.deep.foresight.router.core.RouteTable
import com.deep.foresight.router.core.RouteType
import com.deep.foresight.router.internal.TopActivityTracker
import com.deep.foresight.router.adapter.IntentFactory
import com.deep.foresight.router.result.ResultRelayFragment
import androidx.fragment.app.FragmentActivity
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object XbotRouter {
    private val table = RouteTable()
    private val providerCache = ProviderCache()
    private val globalInterceptors = mutableListOf<RouteInterceptor>()
    private val remapTable = RemapTable()
    private var notFoundHandler: NotFoundHandler? = null
    @Volatile private var serializationService: SerializationService? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var dispatcher: Dispatcher? = null

    fun init(app: Application) {
        // tracker 总是绑定当前 app（install 幂等）；注册表只聚合一次。
        TopActivityTracker.install(app)
        if (dispatcher != null) return
        RouteRootLoader.loadInto(table)
        dispatcher = Dispatcher(table, adapters, globalInterceptors, remapTable = remapTable)
    }

    fun register(
        pattern: String,
        target: Class<*>,
        type: RouteType = RouteType.ACTIVITY,
        providerInterfaces: List<String> = emptyList()
    ) {
        table.register(RouteEntry(pattern, type, target.name, providerInterfaces = providerInterfaces))
    }

    fun addInterceptor(interceptor: RouteInterceptor) { globalInterceptors.add(interceptor) }

    fun route(uri: String): Navigation = Navigation(uri)

    fun setNotFoundHandler(handler: NotFoundHandler) { notFoundHandler = handler }

    /** 设置服务端下发的重映射/禁用表（动态化降级）。 */
    fun setRemap(map: Map<String, String?>) { remapTable.set(map) }

    /** 注册（或传 null 注销）序列化服务，用于 @Param 复杂类型注入与 withObject。 */
    fun setSerializationService(svc: SerializationService?) { serializationService = svc }

    /** 供生成的 ParamInjector 调用：JSON→对象；未注册 service 或失败返回 null。 */
    fun <T> deserializeParam(json: String, clazz: Class<T>): T? =
        serializationService?.parseObject(json, clazz)

    private fun handleResult(request: RouteRequest, result: RouteResult) {
        if (result is RouteResult.NotFound) notFoundHandler?.invoke(request)
    }

    /** 同步分发，用于测试或必须阻塞的场景。 */
    fun routeBlocking(uri: String, context: Context? = null): RouteResult {
        val request = RouteRequest.of(uri)
        val result = runBlocking { requireDispatcher().dispatch(context, request, NavOptions()) }
        handleResult(request, result)
        return result
    }

    /** 按 provider 路由取服务单例；未注册或非 PROVIDER 返回 null。调用方负责类型转换。 */
    @Suppress("UNCHECKED_CAST")
    fun <T> service(uri: String): T? {
        val match = table.match(RouteRequest.of(uri).routeKey) ?: return null
        if (match.entry.type != RouteType.PROVIDER) return null
        return providerCache.get(match.entry.className) as T
    }

    /** 按服务接口 Class 或实现类 Class 获取单例；支持倒排索引自动查找或延迟组懒加载。 */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> service(serviceClass: Class<T>): T? {
        val entry = table.findProviderEntry(serviceClass.name) ?: return null
        return providerCache.get(entry.className) as? T
    }

    /** 在多个实现类实现相同接口时，可同时传入 Class 和 uri 双重匹配筛选该服务实例。 */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> service(serviceClass: Class<T>, uri: String): T? {
        val match = table.match(RouteRequest.of(uri).routeKey) ?: return null
        if (match.entry.type != RouteType.PROVIDER) return null
        val instance = providerCache.get(match.entry.className)
        return if (serviceClass.isInstance(instance)) instance as T else null
    }

    /** Kotlin Reified 语法糖：按接口直接获取单例，例：val userService: IUserService? = XbotRouter.service() */
    inline fun <reified T : Any> service(): T? = service(T::class.java)

    /** 显式 extras 注入（测试/特殊场景）。 */
    fun injectFrom(target: Any, extras: android.os.Bundle?) {
        val name = target.javaClass.name + "_ParamInjector"
        try {
            val injector = Class.forName(name).getDeclaredConstructor().newInstance() as ParamInjector
            injector.inject(target, extras)
        } catch (_: ClassNotFoundException) {
            // 无 @Param 字段，忽略
        }
    }

    /** 便捷注入：从 Activity 的 intent extras 注入。在目标 Activity onCreate 调用。 */
    fun inject(activity: android.app.Activity) = injectFrom(activity, activity.intent?.extras)

    private fun requireDispatcher(): Dispatcher =
        dispatcher ?: error("XbotRouter 未初始化，请先在 Application 调用 XbotRouter.init(app)")

    private val adapters: MutableMap<RouteType, RouteAdapter> = mutableMapOf(
        RouteType.ACTIVITY to ActivityAdapter(),
        RouteType.FRAGMENT to FragmentAdapter(),
        RouteType.PROVIDER to ProviderAdapter(providerCache)
    )

    /** 注册/替换某类型的适配器（如 router-compose 注册 ComposeAdapter）。 */
    fun registerAdapter(type: RouteType, adapter: RouteAdapter) { adapters[type] = adapter }

    class Navigation internal constructor(private val uri: String) {
        private val extras = Bundle()
        private var flags = 0

        fun withFlags(value: Int) = apply { flags = flags or value }
        fun withString(key: String, value: String) = apply { extras.putString(key, value) }
        fun withInt(key: String, value: Int) = apply { extras.putInt(key, value) }
        fun withParcelable(key: String, value: android.os.Parcelable) = apply { extras.putParcelable(key, value) }
        fun withSerializable(key: String, value: java.io.Serializable) = apply { extras.putSerializable(key, value) }
        fun withBundle(bundle: Bundle) = apply { extras.putAll(bundle) }

        /**
         * 将**普通 POJO** 序列化为 JSON 字符串后存入 extras（以 String 形式传递）。
         * 目标字段须为普通对象类型，由注入侧 [deserializeParam] 反序列化还原。
         * 若目标字段是 Parcelable/Serializable 类型，请改用 [withParcelable]/[withSerializable]——
         * 它们走原生传递；用 withObject 存成 String 会导致注入侧 getParcelable/getSerializable 取到 null。
         * 须在调用前通过 [XbotRouter.setSerializationService] 注册序列化服务，否则抛 [IllegalStateException]。
         */
        fun withObject(key: String, value: Any) = apply {
            // Navigation 是 XbotRouter object 的内部类，可直接读私有 serializationService。
            val svc = serializationService
                ?: error("SerializationService 未注册，无法 withObject(\"$key\")")
            extras.putString(key, svc.toJson(value))
        }

        fun navigation(context: Context? = null) {
            val request = RouteRequest.of(uri)
            val options = NavOptions(flags, extras)
            scope.launch {
                val result = requireDispatcher().dispatch(context, request, options)
                handleResult(request, result)
            }
        }

        /** 求结果跳转（仅 ACTIVITY 目标）。不经拦截器链。 */
        fun navigationForResult(activity: FragmentActivity, onResult: (resultCode: Int, data: Intent?) -> Unit) {
            val request = RouteRequest.of(uri)
            val match = table.match(request.routeKey)
            if (match == null || match.entry.type != RouteType.ACTIVITY) {
                handleResult(request, RouteResult.NotFound)
                return
            }
            val withParams = request.withPathParams(match.pathParams)
            val intent = IntentFactory.create(activity, withParams, match.entry, NavOptions(flags, extras))
            val frag = ResultRelayFragment().apply { pending = intent; this.onResult = onResult }
            activity.supportFragmentManager.beginTransaction()
                .add(frag, ResultRelayFragment.TAG)
                .commitNow()
        }
    }
}

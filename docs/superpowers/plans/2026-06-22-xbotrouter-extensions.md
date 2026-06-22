# XbotRouter 扩展（引擎完整化）Implementation Plan — Plan 2

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** 在 Plan 1 的基础路由引擎上补齐：Provider 服务路由、降级/404、`@Param` KSP 参数注入、单路由拦截器——让引擎功能完整。

**Architecture:** 全部落在已存在的 `:router:router-runtime`（核心 + 门面）与 `:router:router-ksp`（处理器）两个模块；核心新增逻辑保持纯 Kotlin 可 JVM 单测，KSP 生成用 kctfork 验证，门面/Android 交互用 Robolectric 验证。

**Tech Stack:** 同 Plan 1。**不改任何现有版本/构建环境**；本计划不需要新增任何依赖或插件。

**前置：** Plan 1 已完成（分支 `feature/xbotrouter`）。关键既有类型与签名：
- `core.RouteEntry(pattern, type, className, hostClassName?=null, graphRoute?=null, interceptorClassNames=emptyList())`
- `core.RouteType { ACTIVITY, FRAGMENT, COMPOSE, PROVIDER }`
- `core.RouteTable.match(routeKey): Match?`（`Match(entry, pathParams)`），`register/registerAll`
- `core.RouteRequest.of(uri)` / `.withPathParams(map)` / `.routeKey`
- `core.RouteInterceptor`（`priority`, `suspend intercept(chain)`, `Chain{request, proceed}`）、`core.RealInterceptorChain`
- `core.RouteResult { Success(request,entry), Redirect(request), Intercepted(reason), NotFound, Failure(cause) }`
- `Dispatcher(table, adapters: Map<RouteType,RouteAdapter>, globalInterceptors: List<RouteInterceptor>)`，`suspend dispatch(context, request, options): RouteResult`，终端用 `Dispatchers.Main.immediate`
- `XbotRouter`（object）：`init(app)`, `register(pattern, target, type=ACTIVITY)`, `addInterceptor(i)`, `route(uri): Navigation`, `routeBlocking(uri, context?): RouteResult`，私有 `table`/`globalInterceptors`/`dispatcher`
- KSP 处理器 `RouteSymbolProcessor` 已生成 `Router_<id>_Registry`（当前只输出 `RouteEntry(pattern, RouteType.X, className)` 三参 + META-INF/services）。kctfork 测试需 `useKsp2()`。

**约束：** 不改 build 文件/版本；不碰 `:app`/`:net`/`:libyuv`/`:video-ai-analyzer`；新核心类不 import `android.*`（门面/注入除外）。每个任务结束 `git commit`，commit message 末尾加 `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`。

---

## File Structure

新增/修改（均在 `:router:router-runtime` 与 `:router:router-ksp`）：

```
router/router-runtime/src/main/java/com/deep/foresight/router/
  core/ProviderCache.kt                 (新增, 纯 Kotlin)
  core/Fallback.kt                      (新增, 纯 Kotlin: NotFoundHandler typealias)
  ParamInjector.kt                      (新增, android: 运行期注入接口)
  XbotRouter.kt                         (修改: service()/setNotFoundHandler()/inject(); per-route 拦截器接入)
  Dispatcher.kt                         (修改: 解析并合并 per-route 拦截器 + 触发 notFound/fallback)
  core/InterceptorStore.kt              (新增, 纯 Kotlin: 按 className 实例化并缓存拦截器)
router/router-runtime/src/test/java/com/deep/foresight/router/
  core/ProviderCacheTest.kt             (新增, JVM)
  core/InterceptorStoreTest.kt          (新增, JVM)
  DispatcherInterceptorTest.kt          (新增, JVM + coroutines-test)
  ParamInjectRuntimeTest.kt             (新增, Robolectric)
  NotFoundRobolectricTest.kt            (新增, Robolectric)
router/router-ksp/src/main/java/com/deep/foresight/router/ksp/
  RouteSymbolProcessor.kt               (修改: 输出 interceptorClassNames + 生成 ParamInjector)
router/router-ksp/src/test/java/com/deep/foresight/router/ksp/
  ParamInjectorProcessorTest.kt         (新增, kctfork)
  RouteProcessorTest.kt                 (修改: 增加 interceptors 断言)
```

---

## Phase 4 — Provider 服务路由 + 降级/404

### Task 1: Provider 服务路由（缓存实例）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/ProviderCache.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/ProviderCacheTest.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`

- [ ] **Step 1: 失败测试 `ProviderCacheTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

interface IGreeter { fun hi(): String }
class GreeterImpl : IGreeter { override fun hi() = "hi" }

class ProviderCacheTest {
    @Test fun instantiates_and_caches_by_class_name() {
        val cache = ProviderCache()
        val a = cache.get(GreeterImpl::class.java.name)
        val b = cache.get(GreeterImpl::class.java.name)
        assertTrue(a is IGreeter)
        assertSame("应缓存同一实例", a, b)
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.ProviderCacheTest"`
Expected: FAIL（ProviderCache 未定义）

- [ ] **Step 3: 实现 `ProviderCache.kt`**

```kotlin
package com.deep.foresight.router.core

/** 按 FQN 反射实例化 Provider 并缓存为单例。 */
class ProviderCache {
    private val cache = HashMap<String, Any>()

    @Synchronized
    fun get(className: String): Any =
        cache.getOrPut(className) {
            Class.forName(className).getDeclaredConstructor().newInstance()
        }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.ProviderCacheTest"`
Expected: PASS

- [ ] **Step 5: 在 `XbotRouter` 接入 `service()`**

在 `XbotRouter` object 内新增字段与方法（紧挨 `table` 字段加 `private val providerCache = ProviderCache()`；在 `routeBlocking` 附近加方法）：

```kotlin
    private val providerCache = ProviderCache()

    /** 按 provider 路由取服务单例；未注册或非 PROVIDER 返回 null。调用方负责类型转换。 */
    @Suppress("UNCHECKED_CAST")
    fun <T> service(uri: String): T? {
        val match = table.match(RouteRequest.of(uri).routeKey) ?: return null
        if (match.entry.type != RouteType.PROVIDER) return null
        return providerCache.get(match.entry.className) as T
    }
```

需补充 import：`com.deep.foresight.router.core.ProviderCache`（同包 core 已 import 其它类型，按现有 import 风格添加）。

- [ ] **Step 6: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/ProviderCache.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/ProviderCacheTest.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt
git commit -m "feat(router): add provider service routing with instance cache

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: 降级 / 404 handler

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/Fallback.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/NotFoundRobolectricTest.kt`

- [ ] **Step 1: 实现 `Fallback.kt`（类型别名，纯 Kotlin）**

```kotlin
package com.deep.foresight.router.core

/** 匹配失败时的全局兜底处理器。 */
typealias NotFoundHandler = (RouteRequest) -> Unit
```

- [ ] **Step 2: 失败测试 `NotFoundRobolectricTest.kt`**

```kotlin
package com.deep.foresight.router

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NotFoundRobolectricTest {
    @Test fun unmatched_uri_invokes_not_found_handler() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        var captured: String? = null
        XbotRouter.setNotFoundHandler { req -> captured = req.uri }

        XbotRouter.routeBlocking("app://no/such/route")

        assertEquals("app://no/such/route", captured)
    }
}
```

- [ ] **Step 3: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NotFoundRobolectricTest"`
Expected: FAIL（setNotFoundHandler 未定义 / handler 未被调用）

- [ ] **Step 4: 在 `XbotRouter` 接入 notFound handler**

新增字段与方法，并在 `routeBlocking` 与 `Navigation.navigation` 的结果处理里，当结果为 `RouteResult.NotFound` 时调用 handler：

```kotlin
    private var notFoundHandler: NotFoundHandler? = null

    fun setNotFoundHandler(handler: NotFoundHandler) { notFoundHandler = handler }

    private fun handleResult(request: RouteRequest, result: RouteResult) {
        if (result is RouteResult.NotFound) notFoundHandler?.invoke(request)
    }
```

修改 `routeBlocking` 让其在返回前触发：

```kotlin
    fun routeBlocking(uri: String, context: Context? = null): RouteResult {
        val request = RouteRequest.of(uri)
        val result = runBlocking { requireDispatcher().dispatch(context, request, NavOptions()) }
        handleResult(request, result)
        return result
    }
```

并在 `Navigation.navigation` 的 `scope.launch { ... }` 内，dispatch 后调用 `handleResult(request, result)`：

```kotlin
        fun navigation(context: Context? = null) {
            val request = RouteRequest.of(uri)
            val options = NavOptions(flags, extras)
            scope.launch {
                val result = requireDispatcher().dispatch(context, request, options)
                handleResult(request, result)
            }
        }
```

补充 import：`com.deep.foresight.router.core.NotFoundHandler`。

- [ ] **Step 5: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NotFoundRobolectricTest"`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/Fallback.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/NotFoundRobolectricTest.kt
git commit -m "feat(router): add global not-found handler

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 5 — @Param 注入 + 单路由拦截器

### Task 3: `@Param` KSP 参数注入

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/ParamInjector.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt`
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Test: `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt`

- [ ] **Step 1: 运行期接口 `ParamInjector.kt`**

```kotlin
package com.deep.foresight.router

import android.os.Bundle

/** KSP 为每个含 @Param 字段的目标生成 `<TargetFqn>_ParamInjector` 实现。 */
interface ParamInjector {
    fun inject(target: Any, extras: Bundle?)
}
```

- [ ] **Step 2: 运行期注入失败测试 `ParamInjectRuntimeTest.kt`**（用手写 injector 验证运行期反射查找契约；生成正确性由 Step 6 的 kctfork 测试覆盖）

```kotlin
package com.deep.foresight.router

import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

class InjectTarget {
    @JvmField var id: String = ""
    @JvmField var count: Int = 0
}

// 模拟 KSP 生成物：FQN 必须是 <目标类FQN>_ParamInjector
class InjectTarget_ParamInjector : ParamInjector {
    override fun inject(target: Any, extras: Bundle?) {
        if (extras == null) return
        val t = target as InjectTarget
        extras.getString("id")?.let { t.id = it }
        t.count = extras.getInt("count", t.count)
    }
}

@RunWith(RobolectricTestRunner::class)
class ParamInjectRuntimeTest {
    @Test fun inject_reads_values_via_generated_injector() {
        val target = InjectTarget()
        val extras = Bundle().apply { putString("id", "abc"); putInt("count", 7) }
        XbotRouter.injectFrom(target, extras)
        assertEquals("abc", target.id)
        assertEquals(7, target.count)
    }
}
```

- [ ] **Step 3: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.ParamInjectRuntimeTest"`
Expected: FAIL（XbotRouter.injectFrom 未定义）

- [ ] **Step 4: 在 `XbotRouter` 实现 `injectFrom` / `inject`**

```kotlin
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
```

- [ ] **Step 5: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.ParamInjectRuntimeTest"`
Expected: PASS

- [ ] **Step 6: KSP 生成 injector 的失败测试 `ParamInjectorProcessorTest.kt`**

```kotlin
package com.deep.foresight.router.ksp

import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspSourcesDir
import com.tschuchort.compiletesting.symbolProcessorProviders
import com.tschuchort.compiletesting.useKsp2
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ParamInjectorProcessorTest {
    @Test fun generates_param_injector() {
        val src = SourceFile.kotlin(
            "Sample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            import com.deep.foresight.router.annotation.Param
            @Route("app://user/profile")
            class ProfileActivity {
                @JvmField @Param("id") var userId: String = ""
                @JvmField @Param var count: Int = 0
            }
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotations())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            inheritClassPath = true
        }
        compilation.compile()
        val gen = File(compilation.kspSourcesDir, "kotlin")
            .walkTopDown().firstOrNull { it.name == "ProfileActivity_ParamInjector.kt" }
        assertTrue("应生成 ProfileActivity_ParamInjector.kt", gen != null)
        val text = gen!!.readText()
        assertTrue(text.contains("getString(\"id\")"))
        assertTrue(text.contains("getInt(\"count\""))
    }

    private fun stubAnnotations() = SourceFile.kotlin(
        "RouterAnno.kt",
        """
        package com.deep.foresight.router.annotation
        import kotlin.reflect.KClass
        @Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
        annotation class Route(
            val path: String,
            val host: KClass<*> = Unit::class,
            val graphRoute: String = "",
            val interceptors: Array<KClass<*>> = []
        )
        @Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
        annotation class Param(val name: String = "")
        """.trimIndent()
    )
}
```

- [ ] **Step 7: 跑测试确认失败**

Run: `./gradlew :router:router-ksp:test --tests "*.ParamInjectorProcessorTest"`
Expected: FAIL（未生成 injector）

- [ ] **Step 8: 扩展 `RouteSymbolProcessor.process()` 生成 injector**

在 `process()` 内、生成 registry 之后，新增 `@Param` 处理段。在文件顶部 import 处补 `import com.google.devtools.ksp.symbol.KSPropertyDeclaration`。在 `process()` 末尾 `return emptyList()` 之前插入：

```kotlin
        // ---- @Param 注入器生成 ----
        val paramProps = resolver
            .getSymbolsWithAnnotation("com.deep.foresight.router.annotation.Param")
            .filterIsInstance<KSPropertyDeclaration>()
            .toList()
        val byClass = paramProps.groupBy { it.parentDeclaration as? KSClassDeclaration }
        byClass.forEach { (owner, props) ->
            if (owner == null) return@forEach
            val ownerFqn = owner.qualifiedName?.asString() ?: return@forEach
            val ownerPkg = owner.packageName.asString()
            val ownerSimple = owner.simpleName.asString()
            codeGenerator.createNewFile(Dependencies(false), ownerPkg, "${ownerSimple}_ParamInjector", "kt").use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                    w.write("package $ownerPkg\n\n")
                    w.write("import android.os.Bundle\n")
                    w.write("import com.deep.foresight.router.ParamInjector\n\n")
                    w.write("class ${ownerSimple}_ParamInjector : ParamInjector {\n")
                    w.write("    override fun inject(target: Any, extras: Bundle?) {\n")
                    w.write("        if (extras == null) return\n")
                    w.write("        val t = target as $ownerFqn\n")
                    props.forEach { p ->
                        val field = p.simpleName.asString()
                        val ann = p.annotations.first { it.shortName.asString() == "Param" }
                        val keyArg = ann.arguments.firstOrNull { it.name?.asString() == "name" }?.value as? String
                        val key = if (keyArg.isNullOrEmpty()) field else keyArg
                        val typeName = p.type.resolve().declaration.simpleName.asString()
                        w.write(readerLine(field, key, typeName))
                    }
                    w.write("    }\n")
                    w.write("}\n")
                }
            }
        }
        return emptyList()
    }

    private fun readerLine(field: String, key: String, typeName: String): String = when (typeName) {
        "String" -> "        extras.getString(\"$key\")?.let { t.$field = it }\n"
        "Int" -> "        t.$field = extras.getInt(\"$key\", t.$field)\n"
        "Long" -> "        t.$field = extras.getLong(\"$key\", t.$field)\n"
        "Boolean" -> "        t.$field = extras.getBoolean(\"$key\", t.$field)\n"
        "Float" -> "        t.$field = extras.getFloat(\"$key\", t.$field)\n"
        "Double" -> "        t.$field = extras.getDouble(\"$key\", t.$field)\n"
        else -> "        // 不支持的类型 $typeName，跳过 $field\n"
```

> 注意：上面把原 `process()` 的结尾 `return emptyList()` 移动到了新段之后，并把 `inferType(...)` 之外新增了 `readerLine(...)` 私有方法。确保 `readerLine` 作为类成员函数闭合（与 `inferType` 同级），且 `process()` 只有一个 `return emptyList()`。

- [ ] **Step 9: 跑两个 KSP 测试确认通过**

Run: `./gradlew :router:router-ksp:test`
Expected: PASS（`RouteProcessorTest` 与 `ParamInjectorProcessorTest` 均通过）

- [ ] **Step 10: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/ParamInjector.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt \
        router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt \
        router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt
git commit -m "feat(router): generate and apply @Param injectors via KSP

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 4: 单路由拦截器

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/InterceptorStore.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/InterceptorStoreTest.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/DispatcherInterceptorTest.kt`
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Modify: `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt`

- [ ] **Step 1: 失败测试 `InterceptorStoreTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreTestInterceptor : RouteInterceptor {
    override suspend fun intercept(chain: RouteInterceptor.Chain) = chain.proceed(chain.request)
}

class InterceptorStoreTest {
    @Test fun instantiates_and_caches() {
        val store = InterceptorStore()
        val a = store.get(StoreTestInterceptor::class.java.name)
        val b = store.get(StoreTestInterceptor::class.java.name)
        assertTrue(a is StoreTestInterceptor)
        assertSame(a, b)
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.InterceptorStoreTest"`
Expected: FAIL（InterceptorStore 未定义）

- [ ] **Step 3: 实现 `InterceptorStore.kt`**

```kotlin
package com.deep.foresight.router.core

/** 按 FQN 实例化拦截器并缓存。 */
class InterceptorStore {
    private val cache = HashMap<String, RouteInterceptor>()

    @Synchronized
    fun get(className: String): RouteInterceptor =
        cache.getOrPut(className) {
            Class.forName(className).getDeclaredConstructor().newInstance() as RouteInterceptor
        }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.InterceptorStoreTest"`
Expected: PASS

- [ ] **Step 5: 失败测试 `DispatcherInterceptorTest.kt`**（验证 per-route 拦截器被解析并执行）

```kotlin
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
```

- [ ] **Step 6: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.DispatcherInterceptorTest"`
Expected: FAIL（Dispatcher 未解析 per-route 拦截器，perRouteRan 为 false）

- [ ] **Step 7: 修改 `Dispatcher` 合并 per-route 拦截器**

给 `Dispatcher` 加一个 `InterceptorStore`，在构建拦截器列表时合并 entry 的 `interceptorClassNames`：

```kotlin
class Dispatcher(
    private val table: RouteTable,
    private val adapters: Map<RouteType, RouteAdapter>,
    private val globalInterceptors: List<RouteInterceptor>,
    private val interceptorStore: InterceptorStore = InterceptorStore()
) {
    suspend fun dispatch(context: Context?, request: RouteRequest, options: NavOptions): RouteResult {
        val match = table.match(request.routeKey) ?: return RouteResult.NotFound
        val withParams = request.withPathParams(match.pathParams)
        val perRoute = match.entry.interceptorClassNames.map { interceptorStore.get(it) }
        val interceptors = (globalInterceptors + perRoute).sortedBy { it.priority }
        // ...（其余不变：RealInterceptorChain + Dispatchers.Main.immediate 终端）
    }
}
```

补充 import：`com.deep.foresight.router.core.InterceptorStore`。其余方法体保持 Plan 1 实现不变。

- [ ] **Step 8: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.DispatcherInterceptorTest"`
Expected: PASS

- [ ] **Step 9: KSP 输出 `interceptorClassNames` —— 先改测试 `RouteProcessorTest.kt`**

在 `RouteProcessorTest` 的样例源码加一个带 interceptors 的路由与断言。把样例类替换为：

```kotlin
            package demo
            import com.deep.foresight.router.annotation.Route
            class LoginGuard
            @Route("app://live/room", interceptors = [LoginGuard::class])
            class RoomActivity
```

并在断言区追加：

```kotlin
        assertTrue(text.contains("interceptorClassNames"))
        assertTrue(text.contains("demo.LoginGuard"))
```

（`LoginGuard` 需在 stub 中可解析；它就在同一 `demo` 包源码里，无需额外 stub。）

- [ ] **Step 10: 跑测试确认失败**

Run: `./gradlew :router:router-ksp:test --tests "*.RouteProcessorTest"`
Expected: FAIL（生成物未含 interceptorClassNames）

- [ ] **Step 11: 扩展 `RouteSymbolProcessor` 读取 interceptors 并输出**

在收集 `items` 时解析 `interceptors` 参数，扩展 `Item` 与生成行。修改：

```kotlin
    private data class Item(
        val pattern: String,
        val className: String,
        val type: String,
        val interceptors: List<String>
    )
```

在 `items` 映射里解析（`KSType` → FQN）：

```kotlin
            val interceptors: List<String> = (ann.arguments
                .firstOrNull { it.name?.asString() == "interceptors" }?.value as? List<*>)
                ?.mapNotNull { (it as? com.google.devtools.ksp.symbol.KSType)?.declaration?.qualifiedName?.asString() }
                ?: emptyList()
            Item(path, fqn, inferType(decl), interceptors)
```

修改生成行（registry 内）以输出 named 参数：

```kotlin
                items.forEach { item ->
                    val ic = item.interceptors.joinToString(", ") { "\"$it\"" }
                    w.write("        RouteEntry(\"${item.pattern}\", RouteType.${item.type}, \"${item.className}\", interceptorClassNames = listOf($ic)),\n")
                }
```

- [ ] **Step 12: 跑全部 KSP 测试确认通过**

Run: `./gradlew :router:router-ksp:test`
Expected: PASS（`RouteProcessorTest` 与 `ParamInjectorProcessorTest` 均通过）

- [ ] **Step 13: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/InterceptorStore.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/InterceptorStoreTest.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/DispatcherInterceptorTest.kt \
        router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt \
        router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt
git commit -m "feat(router): resolve and run per-route interceptors from @Route

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 5: 全量校验

- [ ] **Step 1: 全 router 模块测试**

Run: `./gradlew :router:router-runtime:testDebugUnitTest :router:router-ksp:test --console=plain`
Expected: BUILD SUCCESSFUL，全部测试 PASS

- [ ] **Step 2: 现有 app 不受影响**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL（注：`:net` 独立编译本就失败，与本计划无关，忽略）

---

## Plan 2 完成标准（DoD）

- `XbotRouter.service<T>(uri)` 能取到注册的 Provider 单例（缓存）。
- `XbotRouter.setNotFoundHandler` 在未匹配时被调用。
- `@Param` 字段经 KSP 生成 injector，`XbotRouter.inject(activity)` 能从 intent extras 注入（String/Int/Long/Boolean/Float/Double）。
- `@Route(interceptors=[...])` 的单路由拦截器被 KSP 写入注册表并在分发时执行。
- 现有版本/构建环境零改动；`:app` 构建正常。

## 留给 Plan 3（对外接入面）

`navigationForResult`（Activity Result API，headless fragment 方案）、`RouterJsBridge`（H5→原生）、`RouterDeepLinkActivity`（外部深链）、`router-compose` 的 `NavGraphHost`/`RouterNavHost`/图内两级跳转、`:app` 四链路 Demo。

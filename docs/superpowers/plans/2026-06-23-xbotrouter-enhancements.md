# XbotRouter 增强 Implementation Plan — Plan 5

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:subagent-driven-development 或 executing-plans。步骤用 `- [ ]`。

**Goal:** 给已功能完整的 XbotRouter 加 4 项增强：① 变体感知 KSP 资源接线 + per-route fallback；② 服务端下发重映射表（动态化降级）；③ 按 group 懒加载；④ `RouterNavHost` @Composable 封装。

**约束：** 不改现有 AGP/Kotlin/compileSdk 等版本；新依赖（Compose）仅加到 `:router:router-compose`，且为追加。每任务 `git commit`，message 末尾 `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`。分支 `feature/xbotrouter-enhancements`（已建）。

**前置签名（Plan 1–4 已落地）：**
- `@Route(path, host=Unit::class, graphRoute="", interceptors=[])`
- `RouteEntry(pattern, type, className, hostClassName?=null, graphRoute?=null, interceptorClassNames=emptyList())`
- `RouteTable`：`exact`/`patterns`，`register`/`registerAll`/`match(routeKey): Match?`
- `RouteRegistryLoader.loadInto(table, classLoader)` 用 ServiceLoader
- `Dispatcher(table, adapters, globalInterceptors, interceptorStore=InterceptorStore())`，`suspend dispatch(context, request, options): RouteResult`，终端 `Dispatchers.Main.immediate`
- `XbotRouter`：`init/register/route/routeBlocking/service/setNotFoundHandler/inject/registerAdapter`，私有 `table`/`dispatcher`/`adapters`
- `RouteResult { Success(request,entry), Redirect(request), Intercepted(reason), NotFound, Failure(cause) }`
- KSP `RouteSymbolProcessor`：`Item(pattern, className, type, interceptors)`，生成 `RouteEntry(...)` + `_ParamInjector`
- `router-compose`：`NavGraphHost.navigateInGraph(route, args)`, `ComposeAdapter`, `XbotComposeRouter.install()`

---

## Task 1: 变体感知 KSP 资源接线（修复硬编码 debug）

**Files:** Modify `app/build.gradle.kts`

- [ ] **Step 1: 把硬编码 debug 改成变体感知**

将 `sourceSets["main"].resources.srcDir("build/generated/ksp/debug/resources")` 替换为：

```kotlin
    // AGP 9 内置 Kotlin 不会自动把 KSP 生成资源接进 java 资源合并，
    // 按变体把生成的 META-INF/services 接进对应 sourceSet（debug/release 都覆盖）。
    listOf("debug", "release").forEach { variant ->
        sourceSets.named(variant) {
            resources.srcDir(layout.buildDirectory.dir("generated/ksp/$variant/resources"))
        }
    }
```

- [ ] **Step 2: 验证 debug 仍打包 + 端到端测试**

Run: `./gradlew :app:clean :app:assembleDebug :app:testDebugUnitTest --tests "*.GeneratedRoutingTest" --console=plain`
Expected: BUILD SUCCESSFUL；`unzip -l app/build/outputs/apk/debug/*.apk | grep RouteRegistry` 能看到 services 文件。

- [ ] **Step 3: Commit**

```bash
git add app/build.gradle.kts
git commit -m "build(app): wire ksp generated resources per-variant (debug+release)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 2: per-route fallback URL

**Files:**
- Modify `router/router-annotations/.../Route.kt`
- Modify `router/router-runtime/.../core/RouteEntry.kt`
- Modify `router/router-runtime/.../Dispatcher.kt`
- Modify `router/router-ksp/.../ksp/RouteSymbolProcessor.kt`
- Test: `router/router-runtime/.../FallbackDispatchTest.kt`（Robolectric）
- Test: 扩展 `router/router-ksp/.../RouteProcessorTest.kt`

- [ ] **Step 1: `@Route` 加 `fallback`**

`Route.kt` 注解加参数（放在 graphRoute 之后）：`val fallback: String = "",`

- [ ] **Step 2: `RouteEntry` 加 `fallback`**

`RouteEntry` 末尾加：`val fallback: String? = null`

- [ ] **Step 3: 失败测试 `FallbackDispatchTest.kt`**

```kotlin
package com.deep.foresight.router

import android.app.Activity
import android.content.Context
import com.deep.foresight.router.adapter.ActivityAdapter
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

class FbTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class FallbackDispatchTest {
    @Before fun s() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun t() { Dispatchers.resetMain() }

    @Test fun falls_back_when_primary_dispatch_fails() = runTest {
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()
        val table = RouteTable()
        table.register(RouteEntry("app://primary", RouteType.PROVIDER, "X", fallback = "app://fb/target"))
        table.register(RouteEntry("app://fb/target", RouteType.ACTIVITY, FbTargetActivity::class.java.name))
        val failing = object : RouteAdapter {
            override fun dispatch(c: Context?, r: RouteRequest, e: RouteEntry, o: NavOptions) = false
        }
        val dispatcher = Dispatcher(
            table,
            mapOf(RouteType.PROVIDER to failing, RouteType.ACTIVITY to ActivityAdapter()),
            emptyList()
        )
        val result = dispatcher.dispatch(host, RouteRequest.of("app://primary"), NavOptions())
        assertEquals(FbTargetActivity::class.java.name, shadowOf(host).nextStartedActivity?.component?.className)
        assertNotNull(result)
    }
}
```

- [ ] **Step 4: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.FallbackDispatchTest"`
Expected: FAIL（无 fallback 逻辑，primary 失败后不跳 fallback）

- [ ] **Step 5: `Dispatcher` 加 fallback 逻辑**

给 `dispatch` 加 `allowFallback: Boolean = true` 形参；在终端拿到结果后，如果是 Failure 且 entry.fallback 非空且 allowFallback，则分发 fallback。改 `dispatch`：

```kotlin
    suspend fun dispatch(
        context: Context?, request: RouteRequest, options: NavOptions, allowFallback: Boolean = true
    ): RouteResult {
        val match = table.match(request.routeKey) ?: return RouteResult.NotFound
        val withParams = request.withPathParams(match.pathParams)
        val perRoute = match.entry.interceptorClassNames.map { interceptorStore.get(it) }
        val interceptors = (globalInterceptors + perRoute).sortedBy { it.priority }
        val chain = RealInterceptorChain(interceptors, 0, withParams) { req ->
            val adapter = adapters[match.entry.type]
                ?: return@RealInterceptorChain RouteResult.Failure(IllegalStateException("无适配器: ${match.entry.type}"))
            withContext(Dispatchers.Main.immediate) {
                if (adapter.dispatch(context, req, match.entry, options)) RouteResult.Success(req, match.entry)
                else RouteResult.Failure(IllegalStateException("分发失败: ${match.entry.className}"))
            }
        }
        val result = chain.proceed(withParams)
        val fb = match.entry.fallback
        if (result is RouteResult.Failure && allowFallback && !fb.isNullOrEmpty()) {
            return dispatch(context, RouteRequest.of(fb), options, allowFallback = false)
        }
        return result
    }
```

- [ ] **Step 6: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.FallbackDispatchTest"`
Expected: PASS

- [ ] **Step 7: KSP 输出 fallback —— 先扩展 `RouteProcessorTest`**

在 `RouteProcessorTest` 样例改为带 fallback：把 `@Route("app://live/room", interceptors = [LoginGuard::class])` 改为 `@Route("app://live/room", interceptors = [LoginGuard::class], fallback = "app://web")`，并加断言 `assertTrue(text.contains("fallback = \"app://web\""))`。同步给 stub 的 `Route` 注解加 `val fallback: String = ""`。

- [ ] **Step 8: 跑红**

Run: `./gradlew :router:router-ksp:test --tests "*.RouteProcessorTest"`
Expected: FAIL

- [ ] **Step 9: 处理器读取并输出 fallback**

`Item` 加 `val fallback: String`；映射时 `val fallback = ann.arguments.firstOrNull { it.name?.asString() == "fallback" }?.value as? String ?: ""`，`Item(path, fqn, inferType(decl), interceptors, fallback)`；生成行改为：

```kotlin
                items.forEach { item ->
                    val ic = item.interceptors.joinToString(", ") { "\"$it\"" }
                    val fb = if (item.fallback.isEmpty()) "null" else "\"${item.fallback}\""
                    w.write("        RouteEntry(\"${item.pattern}\", RouteType.${item.type}, \"${item.className}\", interceptorClassNames = listOf($ic), fallback = $fb),\n")
                }
```

- [ ] **Step 10: 跑绿（全 KSP 测试）**

Run: `./gradlew :router:router-ksp:test`
Expected: PASS

- [ ] **Step 11: Commit**

```bash
git add router/router-annotations router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteEntry.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/FallbackDispatchTest.kt \
        router/router-ksp
git commit -m "feat(router): add per-route fallback URL

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 3: 服务端下发重映射表（动态化降级）

**Files:**
- Create `router/router-runtime/.../core/RemapTable.kt`
- Test `router/router-runtime/.../core/RemapTableTest.kt`
- Modify `Dispatcher.kt` + `XbotRouter.kt`
- Test `router/router-runtime/.../RemapDispatchTest.kt`（Robolectric）

- [ ] **Step 1: 失败测试 `RemapTableTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemapTableTest {
    @Test fun resolves_none_to_and_disabled() {
        val t = RemapTable()
        t.set(mapOf("app://a" to "app://b", "app://x" to null))
        assertTrue(t.resolve("app://untouched") is RemapTable.Result.None)
        assertEquals("app://b", (t.resolve("app://a") as RemapTable.Result.To).uri)
        assertTrue(t.resolve("app://x") is RemapTable.Result.Disabled)
    }
}
```

- [ ] **Step 2: 跑红**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RemapTableTest"`
Expected: FAIL

- [ ] **Step 3: 实现 `RemapTable.kt`**

```kotlin
package com.deep.foresight.router.core

/** 服务端可下发的运行时重映射/禁用表。 */
class RemapTable {
    @Volatile private var map: Map<String, String?> = emptyMap()

    fun set(remap: Map<String, String?>) { map = remap }

    sealed class Result {
        object None : Result()
        data class To(val uri: String) : Result()
        object Disabled : Result()
    }

    fun resolve(routeKey: String): Result =
        if (!map.containsKey(routeKey)) Result.None
        else map[routeKey]?.let { Result.To(it) } ?: Result.Disabled
}
```

- [ ] **Step 4: 跑绿**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RemapTableTest"`
Expected: PASS

- [ ] **Step 5: 失败测试 `RemapDispatchTest.kt`**

```kotlin
package com.deep.foresight.router

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class RemapOldTarget : Activity()
class RemapNewTarget : Activity()

@RunWith(RobolectricTestRunner::class)
class RemapDispatchTest {
    @Test fun remaps_to_new_target() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://remap/old", RemapOldTarget::class.java)
        XbotRouter.register("app://remap/new", RemapNewTarget::class.java)
        XbotRouter.setRemap(mapOf("app://remap/old" to "app://remap/new"))
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()

        XbotRouter.routeBlocking("app://remap/old", host)

        assertEquals(RemapNewTarget::class.java.name, shadowOf(host).nextStartedActivity?.component?.className)
    }
}
```

- [ ] **Step 6: 跑红**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RemapDispatchTest"`
Expected: FAIL（setRemap 未定义）

- [ ] **Step 7: `Dispatcher` 应用 remap + `XbotRouter.setRemap`**

`Dispatcher` 构造加 `private val remapTable: RemapTable = RemapTable()`；在 `dispatch` 最前面应用：

```kotlin
        when (val r = remapTable.resolve(request.routeKey)) {
            is RemapTable.Result.Disabled -> return RouteResult.NotFound
            is RemapTable.Result.To -> return dispatch(context, RouteRequest.of(r.uri), options, allowFallback)
            is RemapTable.Result.None -> { /* 继续 */ }
        }
```

需 import `com.deep.foresight.router.core.RemapTable`。`XbotRouter` 持有 `private val remapTable = RemapTable()`，init 时 `Dispatcher(table, adapters, globalInterceptors, remapTable = remapTable)`（给 Dispatcher 构造加该具名参数，放在末尾、带默认值），并加 `fun setRemap(map: Map<String, String?>) { remapTable.set(map) }`。

> 注意 Dispatcher 构造参数顺序：`Dispatcher(table, adapters, globalInterceptors, interceptorStore = InterceptorStore(), remapTable = RemapTable())`。XbotRouter.init 用具名参数传 remapTable。

- [ ] **Step 8: 跑绿**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RemapDispatchTest" --tests "*.RemapTableTest"`
Expected: PASS

- [ ] **Step 9: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RemapTable.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/RemapTableTest.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/RemapDispatchTest.kt
git commit -m "feat(router): add server-pushed route remap/disable table

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 4: 按 group 懒加载（延迟索引）

**说明：** ServiceLoader 聚合的路由不再在 init 时全量建索引，而是按 group（host 段）分桶；首次 `match` 到该 group 才把它的条目灌入 exact/patterns。DSL `register` 仍即时生效。

**Files:**
- Modify `router/router-runtime/.../core/RouteTable.kt`
- Modify `router/router-runtime/.../core/RouteRegistryLoader.kt`
- Test `router/router-runtime/.../core/LazyGroupTest.kt`

- [ ] **Step 1: 失败测试 `LazyGroupTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyGroupTest {
    private fun e(p: String) = RouteEntry(p, RouteType.ACTIVITY, "T")

    @Test fun group_loaded_only_on_first_match() {
        val t = RouteTable()
        t.registerAllLazy(listOf(e("app://live/room"), e("app://shop/home")))
        assertTrue(t.pendingGroups().containsAll(setOf("live", "shop")))

        assertNotNull(t.match("app://live/room"))
        assertFalse("命中 live 后 live 不再 pending", t.pendingGroups().contains("live"))
        assertTrue("未命中的 shop 仍 pending", t.pendingGroups().contains("shop"))
    }
}
```

- [ ] **Step 2: 跑红**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.LazyGroupTest"`
Expected: FAIL（registerAllLazy/pendingGroups 未定义）

- [ ] **Step 3: `RouteTable` 加懒加载**

在 `RouteTable` 加：

```kotlin
    private val pendingByGroup = HashMap<String, MutableList<RouteEntry>>()

    fun registerLazy(entry: RouteEntry) {
        pendingByGroup.getOrPut(groupOf(entry.pattern)) { ArrayList() }.add(entry)
    }
    fun registerAllLazy(entries: List<RouteEntry>) = entries.forEach(::registerLazy)

    internal fun pendingGroups(): Set<String> = pendingByGroup.keys.toSet()

    private fun loadGroupIfPending(group: String) {
        pendingByGroup.remove(group)?.forEach { register(it) }
    }

    private fun groupOf(s: String): String {
        val i = s.indexOf("://")
        val rest = if (i >= 0) s.substring(i + 3) else s
        val slash = rest.indexOf('/')
        return if (slash >= 0) rest.substring(0, slash) else rest
    }
```

并在 `match` 最前面加：`loadGroupIfPending(groupOf(routeKey))`（在查 exact 之前）。

- [ ] **Step 4: `RouteRegistryLoader` 改用 lazy**

把 `table.registerAll(registry.routes())` 改为 `table.registerAllLazy(registry.routes())`。

- [ ] **Step 5: 跑绿（含既有 RouteRegistryLoaderTest 回归）**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.LazyGroupTest" --tests "*.RouteRegistryLoaderTest" --tests "*.RouteTableTest"`
Expected: PASS（既有测试因 match 触发懒加载仍通过）

- [ ] **Step 6: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteTable.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/LazyGroupTest.kt
git commit -m "feat(router): lazy per-group route indexing

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 5: RouterNavHost @Composable 封装（构建风险项，最后做）

**说明：** 给 `:router:router-compose` 加 Compose 编译器配置与 navigation-compose 依赖，提供 `RouterNavHost` composable：包裹 `NavHost`，把其 `NavController` 注册给宿主的 `NavGraphHost`，从而 `ComposeAdapter` 的图内跳转能落地。**仅此模块引入 Compose 依赖。**

**Files:**
- Modify `router/router-compose/build.gradle.kts`
- Modify `gradle/libs.versions.toml`（新增 compose 相关条目）
- Create `router/router-compose/.../compose/NavControllerHost.kt`
- Create `router/router-compose/.../compose/RouterNavHost.kt`

- [ ] **Step 1: catalog 新增 compose 条目**

`[versions]` 加 `composeBom = "2024.09.00"`、`navigationCompose = "2.8.5"`；`[libraries]` 加：
```toml
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }
androidx-compose-runtime = { group = "androidx.compose.runtime", name = "runtime" }
```
`[plugins]` 加 `compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }`。

> 版本若解析失败：composeBom 用与 compileSdk 35 兼容的最新稳定；navigation-compose 用最新 2.8.x。AGP 9 内置 Kotlin 下 compose 编译器插件可能需配合；若构建报错，记录错误并按 #2729 类似思路排查，仍不行则报 BLOCKED 并保留前 4 个任务成果。

- [ ] **Step 2: `router-compose/build.gradle.kts` 启用 Compose**

`plugins` 加 `alias(libs.plugins.compose.compiler)`；`android` 加 `buildFeatures { compose = true }`；`dependencies` 加：
```kotlin
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.runtime)
    api(libs.androidx.navigation.compose)
```

- [ ] **Step 3: `NavControllerHost.kt`（宿主可继承/委托的 NavGraphHost 实现）**

```kotlin
package com.deep.foresight.router.compose

import android.os.Bundle
import androidx.navigation.NavController

/** 宿主 Activity 可用它实现 NavGraphHost：持有当前 NavController 并执行图内跳转。 */
class NavControllerHost : NavGraphHost {
    @Volatile var navController: NavController? = null

    override fun navigateInGraph(route: String, args: Bundle): Boolean {
        val c = navController ?: return false
        c.navigate(route)
        return true
    }
}
```

- [ ] **Step 4: `RouterNavHost.kt`（composable，注册 NavController）**

```kotlin
package com.deep.foresight.router.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController

/**
 * 包裹 NavHost 并把 NavController 注册给宿主的 NavControllerHost，
 * 使 ComposeAdapter 的图内跳转能驱动它。
 */
@Composable
fun RouterNavHost(
    host: NavControllerHost,
    startDestination: String,
    navController: NavHostController = rememberNavController(),
    builder: NavGraphBuilder.() -> Unit
) {
    DisposableEffect(navController) {
        host.navController = navController
        onDispose { if (host.navController === navController) host.navController = null }
    }
    NavHost(navController = navController, startDestination = startDestination, builder = builder)
}
```

- [ ] **Step 5: 编译校验（无单测，Compose UI 难单测；以编译通过为准）**

Run: `./gradlew :router:router-compose:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: 回归 router-compose 既有测试**

Run: `./gradlew :router:router-compose:testDebugUnitTest`
Expected: PASS（ComposeAdapterTest 不受影响）

- [ ] **Step 7: Commit**

```bash
git add gradle/libs.versions.toml router/router-compose
git commit -m "feat(router): add RouterNavHost composable to bridge NavController

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 6: 全量校验

- [ ] **Step 1:** `./gradlew :router:router-runtime:testDebugUnitTest :router:router-ksp:test :router:router-compose:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain` → BUILD SUCCESSFUL
- [ ] **Step 2:** `grep -nE '^agp = |^kotlin = |^compileSdk = ' gradle/libs.versions.toml` → 9.1.0 / 2.2.0 / 35 未变

## DoD

per-route fallback、服务端重映射、按 group 懒加载、变体感知资源接线、`RouterNavHost` composable 均落地且测试/编译通过；现有 AGP/Kotlin/SDK 版本零改动。

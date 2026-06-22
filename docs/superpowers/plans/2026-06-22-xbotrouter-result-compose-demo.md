# XbotRouter 结果回调 + Compose 桥 + Demo Implementation Plan — Plan 4（收官）

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development 或 superpowers:executing-plans。步骤用 `- [ ]` 勾选。

**Goal:** 补齐 `navigationForResult`（Activity Result API）、Compose/Navigation 两级跳转桥（图内 vs 跨 Activity）、可插拔适配器注册，并用 `:app` Demo 端到端验证跨模块 KSP 注册 + ServiceLoader 聚合。

**Architecture:**
- 结果回调：抽 `IntentFactory` 复用建 Intent 逻辑；`ResultRelayFragment`（headless）注册 `ActivityResultLauncher` 发起并回传结果。
- Compose 桥：`NavGraphHost.navigateInGraph(route, args)` 由宿主用自己的 NavController 执行——路由侧只决策「栈顶是宿主→图内跳转，否则起宿主 Activity 带 deep link」。**零 Compose/navigation 依赖**，放在 `:router:router-compose`。
- 可插拔适配器：`XbotRouter.registerAdapter(type, adapter)`，让 `router-compose` 把 `ComposeAdapter` 注册进来。
- Demo：`:app` 应用 ksp + 依赖 router，加 `@Route` Activity 与 Application，用 Robolectric 验证「不手动 register、靠 KSP 生成的注册表」也能路由。

**Tech Stack:** 同前。**不改任何现有版本**。新增：给 `:router:router-compose` 与 `:app` 加 Robolectric/junit 测试依赖与（:app）ksp 插件应用——均为追加。

**前置（Plan 1–3 完成，分支 `feature/xbotrouter`）：** `XbotRouter` 现有 `init/register/route/routeBlocking/service/setNotFoundHandler/inject/injectFrom`；`Navigation` 有 `withFlags/withString/withInt/navigation(context?)`，私有可访问 `table`/`handleResult`/`requireDispatcher`。`ActivityAdapter` 在 `adapter` 包用 `Class.forName` 建 Intent 并注入 query/pathParams/extras。`RouteEntry` 含 `hostClassName?`/`graphRoute?`。`TopActivityTracker.top`（`internal` 包，public）。`router-compose` 现为壳，`api(project(":router:router-runtime"))`。

**约束：** 不改现有版本；每任务 `git commit`，message 末尾 `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`。

---

## Phase 7 — 结果回调

### Task 1: 抽取 IntentFactory（重构 ActivityAdapter）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/IntentFactory.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/ActivityAdapter.kt`

- [ ] **Step 1: 实现 `IntentFactory.kt`**

```kotlin
package com.deep.foresight.router.adapter

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest

/** 由匹配到的 ACTIVITY 路由构造 Intent，统一注入 query/pathParams/extras 与 flags。 */
object IntentFactory {
    fun create(context: Context, request: RouteRequest, entry: RouteEntry, options: NavOptions): Intent {
        val target = Class.forName(entry.className)
        return Intent(context, target).apply {
            request.query.forEach { (k, v) -> putExtra(k, v) }
            request.pathParams.forEach { (k, v) -> putExtra(k, v) }
            putExtras(options.extras)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (options.flags != 0) addFlags(options.flags)
        }
    }
}
```

- [ ] **Step 2: 重构 `ActivityAdapter.dispatch` 用 IntentFactory**

把 `ActivityAdapter.dispatch` 改为：

```kotlin
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val ctx = context ?: TopActivityTracker.top ?: return false
        ctx.startActivity(IntentFactory.create(ctx, request, entry, options))
        return true
    }
```

可删除 `ActivityAdapter` 内不再使用的 import（`Intent`、`Activity` 若未用到）。保留 `TopActivityTracker` import。

- [ ] **Step 3: 回归——既有 Activity 路由测试仍通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.XbotRouterRobolectricTest" --tests "*.RouterJsBridgeTest" --tests "*.RouterDeepLinkActivityTest"`
Expected: BUILD SUCCESSFUL（行为不变）

- [ ] **Step 4: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/adapter/IntentFactory.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/adapter/ActivityAdapter.kt
git commit -m "refactor(router): extract IntentFactory from ActivityAdapter

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: navigationForResult（Activity Result API）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/result/ResultRelayFragment.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationForResultTest.kt`

- [ ] **Step 1: 实现 `ResultRelayFragment.kt`**

```kotlin
package com.deep.foresight.router.result

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.fragment.app.Fragment

/** headless 中转 fragment：注册 ActivityResultLauncher 发起目标并回传结果，结束后移除自身。 */
class ResultRelayFragment : Fragment() {
    var pending: Intent? = null
    var onResult: ((Int, Intent?) -> Unit)? = null

    private val launcher = registerForActivityResult(StartActivityForResult()) { result ->
        onResult?.invoke(result.resultCode, result.data)
        if (isAdded) parentFragmentManager.beginTransaction().remove(this).commitAllowingStateLoss()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pending?.let { launcher.launch(it) }
    }

    companion object { const val TAG = "xbot_result_relay" }
}
```

- [ ] **Step 2: 失败测试 `NavigationForResultTest.kt`**

```kotlin
package com.deep.foresight.router

import android.app.Activity
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ResultHostActivity : FragmentActivity()
class ResultTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class NavigationForResultTest {
    @Test fun launches_target_for_result() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://result/target", ResultTargetActivity::class.java)
        val host = Robolectric.buildActivity(ResultHostActivity::class.java).setup().get()

        XbotRouter.route("app://result/target?k=v").navigationForResult(host) { _, _ -> }
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应发起目标 Activity 求结果", started)
        assertEquals(ResultTargetActivity::class.java.name, started.component?.className)
    }
}
```

- [ ] **Step 3: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NavigationForResultTest"`
Expected: FAIL（navigationForResult 未定义）

- [ ] **Step 4: 在 `XbotRouter.Navigation` 加 `navigationForResult`**

在 `XbotRouter` 顶部加 import：

```kotlin
import androidx.fragment.app.FragmentActivity
import android.content.Intent
import com.deep.foresight.router.adapter.IntentFactory
import com.deep.foresight.router.result.ResultRelayFragment
import com.deep.foresight.router.core.RouteType
```

在 `Navigation` 类内（与 `navigation` 同级）加：

```kotlin
        /** 求结果跳转（仅 ACTIVITY 目标）。不经拦截器链。 */
        fun navigationForResult(activity: FragmentActivity, onResult: (resultCode: Int, data: Intent?) -> Unit) {
            val request = RouteRequest.of(uri)
            val match = table.match(request.routeKey)
            if (match == null || match.entry.type != RouteType.ACTIVITY) {
                handleResult(request, com.deep.foresight.router.core.RouteResult.NotFound)
                return
            }
            val withParams = request.withPathParams(match.pathParams)
            val intent = IntentFactory.create(activity, withParams, match.entry, NavOptions(flags, extras))
            val frag = ResultRelayFragment().apply { pending = intent; this.onResult = onResult }
            activity.supportFragmentManager.beginTransaction()
                .add(frag, ResultRelayFragment.TAG)
                .commitNow()
        }
```

（`Navigation` 是 `XbotRouter` 的嵌套类，可访问其私有 `table`/`handleResult`。）

- [ ] **Step 5: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NavigationForResultTest"`
Expected: PASS

> 若 Robolectric 下 `commitNow()`+launcher 时序导致未记录 started activity，改用 `.add(...).commitNowAllowingStateLoss()` 或在断言前再 `shadowOf(Looper.getMainLooper()).idle()` 一次。结果回传（onResult）的真机行为由 Demo 手动验证，本测试只验证发起。

- [ ] **Step 6: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/result/ResultRelayFragment.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/NavigationForResultTest.kt
git commit -m "feat(router): add navigationForResult via Activity Result API

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 8 — Compose / Navigation 两级跳转桥

### Task 3: 可插拔适配器注册

**Files:**
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/RegisterAdapterTest.kt`

- [ ] **Step 1: 失败测试 `RegisterAdapterTest.kt`**

```kotlin
package com.deep.foresight.router

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteType
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RegisterAdapterTest {
    @Test fun custom_adapter_handles_its_type() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        var handled = false
        XbotRouter.registerAdapter(RouteType.PROVIDER, object : RouteAdapter {
            override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
                handled = true; return true
            }
        })
        XbotRouter.register("app://adapter/x", PlaceholderTarget::class.java, RouteType.PROVIDER)

        XbotRouter.routeBlocking("app://adapter/x")
        assertTrue("自定义适配器应被调用", handled)
    }
}
class PlaceholderTarget
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RegisterAdapterTest"`
Expected: FAIL（registerAdapter 未定义）

- [ ] **Step 3: 改 `XbotRouter` 用可变 adapters 表 + `registerAdapter`**

把原 `private fun defaultAdapters()` 与 init 里的 `defaultAdapters()` 调用，替换为持有可变表：

```kotlin
    private val adapters: MutableMap<RouteType, RouteAdapter> = mutableMapOf(
        RouteType.ACTIVITY to ActivityAdapter(),
        RouteType.FRAGMENT to FragmentAdapter()
    )

    fun registerAdapter(type: RouteType, adapter: RouteAdapter) { adapters[type] = adapter }
```

并把 init 中 `dispatcher = Dispatcher(table, defaultAdapters(), globalInterceptors)` 改为 `dispatcher = Dispatcher(table, adapters, globalInterceptors)`。删除原 `defaultAdapters()` 方法。（Dispatcher 形参类型为 `Map<RouteType, RouteAdapter>`，传可变表即可，分发时实时读取。）

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RegisterAdapterTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/RegisterAdapterTest.kt
git commit -m "feat(router): support pluggable adapter registration

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 4: Compose 两级跳转桥（router-compose，零 Compose 依赖）

**Files:**
- Modify: `router/router-compose/build.gradle.kts`（加测试依赖 + testOptions）
- Create: `router/router-compose/src/main/java/com/deep/foresight/router/compose/NavGraphHost.kt`
- Create: `router/router-compose/src/main/java/com/deep/foresight/router/compose/ComposeAdapter.kt`
- Create: `router/router-compose/src/main/java/com/deep/foresight/router/compose/XbotComposeRouter.kt`
- Test: `router/router-compose/src/test/java/com/deep/foresight/router/compose/ComposeAdapterTest.kt`

- [ ] **Step 1: 给 `router-compose/build.gradle.kts` 加测试依赖**

在 `android { ... }` 内加：

```kotlin
    defaultConfig { minSdk = 24 }
    testOptions { unitTests.isIncludeAndroidResources = true }
```

并把 `dependencies { ... }` 改为：

```kotlin
dependencies {
    api(project(":router:router-runtime"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
```

- [ ] **Step 2: 实现 `NavGraphHost.kt`**

```kotlin
package com.deep.foresight.router.compose

import android.os.Bundle

/**
 * 由「持有 NavController 的宿主 Activity」实现：用自己的 NavController 执行图内跳转。
 * 这样路由库无需依赖 Navigation/Compose——宿主自行落地。
 */
interface NavGraphHost {
    /** 图内跳转到 route，成功返回 true。 */
    fun navigateInGraph(route: String, args: Bundle): Boolean
}
```

- [ ] **Step 3: 实现 `ComposeAdapter.kt`**

```kotlin
package com.deep.foresight.router.compose

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

/**
 * COMPOSE 目标分发：
 * - 栈顶就是宿主且实现 NavGraphHost → 图内 navigate；
 * - 否则起宿主 Activity 并带上 deep link uri（宿主在 onCreate 读取后自行入图）。
 */
class ComposeAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val hostClassName = entry.hostClassName ?: return false
        val graphRoute = entry.graphRoute ?: return false
        val args = Bundle().apply {
            request.query.forEach { (k, v) -> putString(k, v) }
            request.pathParams.forEach { (k, v) -> putString(k, v) }
            putAll(options.extras)
        }
        val top = TopActivityTracker.top
        if (top != null && top.javaClass.name == hostClassName && top is NavGraphHost) {
            return (top as NavGraphHost).navigateInGraph(graphRoute, args)
        }
        val ctx = context ?: top ?: return false
        val intent = Intent(ctx, Class.forName(hostClassName)).apply {
            putExtra(EXTRA_ROUTE_URI, request.uri)
            putExtras(args)
            if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        return true
    }

    companion object { const val EXTRA_ROUTE_URI = "xbot_route_uri" }
}
```

- [ ] **Step 4: 实现 `XbotComposeRouter.kt`**

```kotlin
package com.deep.foresight.router.compose

import com.deep.foresight.router.XbotRouter
import com.deep.foresight.router.core.RouteType

/** 在 XbotRouter.init 之后调用，把 Compose 适配器接入。 */
object XbotComposeRouter {
    fun install() {
        XbotRouter.registerAdapter(RouteType.COMPOSE, ComposeAdapter())
    }
}
```

- [ ] **Step 5: 失败测试 `ComposeAdapterTest.kt`**

```kotlin
package com.deep.foresight.router.compose

import android.app.Activity
import android.os.Bundle
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

class FakeComposeHost : Activity(), NavGraphHost {
    var lastRoute: String? = null
    override fun navigateInGraph(route: String, args: Bundle): Boolean { lastRoute = route; return true }
}
class OtherActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class ComposeAdapterTest {
    private val adapter = ComposeAdapter()
    private fun entry() = RouteEntry(
        "app://live/room", RouteType.COMPOSE, "ignored",
        hostClassName = FakeComposeHost::class.java.name, graphRoute = "room"
    )

    @Test fun navigates_in_graph_when_top_is_host() {
        val host = Robolectric.buildActivity(FakeComposeHost::class.java).setup().get()
        val handled = adapter.dispatch(host, RouteRequest.of("app://live/room?id=1"), entry(), NavOptions())
        assertTrue(handled)
        assertEquals("room", host.lastRoute)
    }

    @Test fun starts_host_activity_when_top_is_not_host() {
        val other = Robolectric.buildActivity(OtherActivity::class.java).setup().get()
        val handled = adapter.dispatch(other, RouteRequest.of("app://live/room?id=1"), entry(), NavOptions())
        assertTrue(handled)
        val started = shadowOf(other).nextStartedActivity
        assertNotNull(started)
        assertEquals(FakeComposeHost::class.java.name, started.component?.className)
        assertEquals("app://live/room?id=1", started.getStringExtra(ComposeAdapter.EXTRA_ROUTE_URI))
    }
}
```

- [ ] **Step 6: 跑测试（红→绿一次到位）**

Run: `./gradlew :router:router-compose:testDebugUnitTest --console=plain`
Expected: BUILD SUCCESSFUL，2 个测试 PASS

> 若 `:router:router-compose` 无 `testDebugUnitTest` 任务名差异，用 `:router:router-compose:test` 或先 `./gradlew :router:router-compose:tasks` 确认。

- [ ] **Step 7: Commit**

```bash
git add router/router-compose
git commit -m "feat(router): add Compose/Navigation two-level dispatch bridge

NavGraphHost + ComposeAdapter decide in-graph navigate vs cross-activity
launch, with zero Compose/navigation dependency.

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 9 — :app Demo（跨模块 KSP 端到端验证）

### Task 5: 接入 :app 并验证 KSP 生成的注册表

**Files:**
- Modify: `app/build.gradle.kts`（应用 ksp 插件 + 依赖 router-runtime/router-ksp + 测试依赖）
- Create: `app/src/main/java/com/deep/foresight/common/demo/DemoTargetActivity.kt`
- Test: `app/src/test/java/com/deep/foresight/common/demo/GeneratedRoutingTest.kt`

- [ ] **Step 1: 改 `app/build.gradle.kts`（仅追加）**

`plugins { ... }` 加：`alias(libs.plugins.ksp)`。`dependencies { ... }` 追加：

```kotlin
    implementation(project(":router:router-runtime"))
    ksp(project(":router:router-ksp"))
    testImplementation(libs.robolectric)
```

并在 `android { ... }` 内加（若无）：`testOptions { unitTests.isIncludeAndroidResources = true }`。其它现有配置一律不动。

- [ ] **Step 2: 加 `@Route` 目标 `DemoTargetActivity.kt`**

```kotlin
package com.deep.foresight.common.demo

import android.app.Activity
import com.deep.foresight.router.annotation.Param
import com.deep.foresight.router.annotation.Route

@Route("app://demo/target")
class DemoTargetActivity : Activity() {
    @JvmField @Param("id") var id: String = ""
}
```

- [ ] **Step 3: 失败测试 `GeneratedRoutingTest.kt`（不手动 register，靠 KSP 生成的注册表）**

```kotlin
package com.deep.foresight.common.demo

import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import android.app.Activity

class LauncherActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class GeneratedRoutingTest {
    @Test fun routes_via_ksp_generated_registry_without_manual_register() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        val host = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

        // 注意：未调用 XbotRouter.register；路由表来自 KSP 生成 + ServiceLoader 聚合
        XbotRouter.routeBlocking("app://demo/target?id=99", host)

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应通过生成的注册表路由到 DemoTargetActivity", started)
        assertEquals(DemoTargetActivity::class.java.name, started.component?.className)
        assertEquals("99", started.getStringExtra("id"))
    }
}
```

- [ ] **Step 4: 跑测试确认失败 → 再确认通过**

先确认失败（生成/聚合未生效时）：
Run: `./gradlew :app:testDebugUnitTest --tests "*.GeneratedRoutingTest"`
若失败原因是「未生成注册表」，确认 ksp 已应用且 `DemoTargetActivity` 带 `@Route`；KSP 默认 `routerModuleId=App` 会生成 `Router_App_Registry` + `META-INF/services`。修正后重跑：
Expected: PASS（证明跨模块 KSP 注册 + ServiceLoader 聚合端到端可用）

- [ ] **Step 5: 整体构建校验**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add app/build.gradle.kts app/src/main/java/com/deep/foresight/common/demo/ \
        app/src/test/java/com/deep/foresight/common/demo/
git commit -m "feat(app): demo XbotRouter with KSP-generated registry end-to-end

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 6: 全量校验

- [ ] **Step 1: 全 router 模块 + app 测试**

Run: `./gradlew :router:router-runtime:testDebugUnitTest :router:router-ksp:test :router:router-compose:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug --console=plain`
Expected: BUILD SUCCESSFUL，全部测试 PASS

- [ ] **Step 2: 现有版本零改动确认**

Run: `grep -nE '^agp = |^kotlin = |^compileSdk = ' gradle/libs.versions.toml`
Expected: `9.1.0` / `2.2.0` / `35`（未变）

---

## Plan 4 完成标准（DoD）

- `XbotRouter.route(uri).navigationForResult(activity) { code, data -> }` 能发起 ACTIVITY 目标求结果。
- `XbotRouter.registerAdapter(type, adapter)` 可插拔；`router-compose` 的 `XbotComposeRouter.install()` 接入 `ComposeAdapter`。
- `ComposeAdapter` 两级跳转：栈顶是宿主→`navigateInGraph`，否则起宿主 Activity 带 `EXTRA_ROUTE_URI`；零 Compose/navigation 依赖。
- `:app` 用 KSP 生成的注册表（未手动 register）路由到 `@Route` Activity，证明跨模块 KSP + ServiceLoader 端到端。
- 现有版本/构建环境零改动。

## 收官后（可选增强，非必须）

`RouterNavHost` @Composable 便捷封装（需引入 Compose 编译器配置，按需再做）；per-route fallback URL；分组懒加载；动态化下发重映射表。

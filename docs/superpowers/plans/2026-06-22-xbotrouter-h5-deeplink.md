# XbotRouter H5 入口 + 外部深链 Implementation Plan — Plan 3

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development 或 superpowers:executing-plans。步骤用 `- [ ]` 勾选。

**Goal:** 打通「H5→原生」与「外部深链→原生」两条入口，让 H5 页面与浏览器/扫码/Push/AppLink 都能走同一套 `XbotRouter` 路由表拉起原生页。

**Architecture:** 两个入口都只是 `XbotRouter.route(uri).navigation()` 的薄包装，落在 `:router:router-runtime`。`RouterJsBridge` 提供 `@JavascriptInterface` 方法与 scheme 拦截助手，可挂到接入方现有 WebView；`RouterDeepLinkActivity` 解析 `intent.data` 后路由并结束自身。不自带 WebView 容器、不做通用 JS↔Native 调用。

**Tech Stack:** 同前。**不改任何现有版本/构建环境**；本计划不新增任何依赖或插件。

**前置（Plan 1+2 已完成，分支 `feature/xbotrouter`）：** `XbotRouter`（object）已有 `init(app)`、`register(pattern, target, type=ACTIVITY)`、`route(uri): Navigation`、`routeBlocking`、`service`、`setNotFoundHandler`、`inject`；`Navigation.navigation(context: Context? = null)` 内部 `scope.launch(Dispatchers.Main.immediate)` 调 Dispatcher；无 context 时 ActivityAdapter 用 `TopActivityTracker.top` 并对非 Activity context 加 `FLAG_ACTIVITY_NEW_TASK`。`TopActivityTracker` 由 `init` 安装，`onActivityResumed` 时更新栈顶。

**约束：** 不改 build 文件/版本；不碰其它模块；每个任务结束 `git commit`，message 末尾加 `Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`。

---

## File Structure

```
router/router-runtime/src/main/java/com/deep/foresight/router/
  h5/RouterJsBridge.kt                 (新增)
  deeplink/RouterDeepLinkActivity.kt   (新增)
router/router-runtime/src/test/java/com/deep/foresight/router/
  h5/RouterJsBridgeTest.kt             (新增, Robolectric)
  deeplink/RouterDeepLinkActivityTest.kt (新增, Robolectric)
```

---

## Phase 6 — H5 入口 + 外部深链

### Task 1: RouterJsBridge（H5→原生）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/h5/RouterJsBridge.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/h5/RouterJsBridgeTest.kt`

- [ ] **Step 1: 失败测试 `RouterJsBridgeTest.kt`**

```kotlin
package com.deep.foresight.router.h5

import android.app.Activity
import android.os.Looper
import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class H5Host : Activity()
class H5Target : Activity()

@RunWith(RobolectricTestRunner::class)
class RouterJsBridgeTest {
    @Test fun js_route_call_navigates_to_native() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://h5/target", H5Target::class.java)
        val host = Robolectric.buildActivity(H5Host::class.java).setup().get() // 成为栈顶

        RouterJsBridge().route("app://h5/target?x=1")
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull("应拉起原生目标", started)
        assertEquals(H5Target::class.java.name, started.component?.className)
        assertEquals("1", started.getStringExtra("x"))
    }

    @Test fun handleUrl_returns_true_only_for_matching_scheme() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://h5/target", H5Target::class.java)
        Robolectric.buildActivity(H5Host::class.java).setup()
        val bridge = RouterJsBridge()

        assertTrue(bridge.handleUrl("app://h5/target"))
        assertFalse(bridge.handleUrl("https://example.com"))
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouterJsBridgeTest"`
Expected: FAIL（RouterJsBridge 未定义）

- [ ] **Step 3: 实现 `RouterJsBridge.kt`**

```kotlin
package com.deep.foresight.router.h5

import android.webkit.JavascriptInterface
import com.deep.foresight.router.XbotRouter

/**
 * H5→原生 桥。两种用法：
 * 1) `webView.addJavascriptInterface(RouterJsBridge(), RouterJsBridge.DEFAULT_JS_NAME)`，
 *    H5 调 `window.XbotRouter.route("app://...")`。
 * 2) 在 `WebViewClient.shouldOverrideUrlLoading` 里调 `handleUrl(url)`，命中本 scheme 即路由。
 *
 * 只做路由分发，不做通用 JS↔Native 方法调用。
 */
class RouterJsBridge(private val scheme: String = "app") {

    @JavascriptInterface
    fun route(uri: String) {
        XbotRouter.route(uri).navigation()
    }

    /** 命中本 scheme 则路由并返回 true（表示已被本桥消费）。 */
    fun handleUrl(url: String): Boolean {
        if (!url.startsWith("$scheme://")) return false
        XbotRouter.route(url).navigation()
        return true
    }

    companion object {
        const val DEFAULT_JS_NAME = "XbotRouter"
    }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouterJsBridgeTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/h5/RouterJsBridge.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/h5/RouterJsBridgeTest.kt
git commit -m "feat(router): add RouterJsBridge for H5-to-native routing

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: RouterDeepLinkActivity（外部深链）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/deeplink/RouterDeepLinkActivity.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/deeplink/RouterDeepLinkActivityTest.kt`

- [ ] **Step 1: 失败测试 `RouterDeepLinkActivityTest.kt`**

```kotlin
package com.deep.foresight.router.deeplink

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import com.deep.foresight.router.XbotRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class DeepLinkTarget : Activity()

@RunWith(RobolectricTestRunner::class)
class RouterDeepLinkActivityTest {
    @Test fun parses_intent_data_and_routes_then_finishes() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://deep/target", DeepLinkTarget::class.java)

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("app://deep/target?id=42"))
        val controller = Robolectric.buildActivity(RouterDeepLinkActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()

        val deepLinkActivity = controller.get()
        val started = shadowOf(deepLinkActivity).nextStartedActivity
        assertNotNull("应路由到目标", started)
        assertEquals(DeepLinkTarget::class.java.name, started.component?.className)
        assertEquals("42", started.getStringExtra("id"))
        assertTrue("深链中转页应结束自身", deepLinkActivity.isFinishing)
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouterDeepLinkActivityTest"`
Expected: FAIL（RouterDeepLinkActivity 未定义）

- [ ] **Step 3: 实现 `RouterDeepLinkActivity.kt`**

```kotlin
package com.deep.foresight.router.deeplink

import android.app.Activity
import android.os.Bundle
import com.deep.foresight.router.XbotRouter

/**
 * 外部深链中转页。接入方在自己 manifest 给本 Activity（或其子类）配 intent-filter
 * （scheme / App Link / 浏览器 / 扫码 / Push 跳转），它解析 intent.data → 路由 → 结束自身。
 */
open class RouterDeepLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent?.data?.toString()
        if (!data.isNullOrEmpty()) {
            XbotRouter.route(data).navigation(this)
        }
        finish()
    }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouterDeepLinkActivityTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/deeplink/RouterDeepLinkActivity.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/deeplink/RouterDeepLinkActivityTest.kt
git commit -m "feat(router): add RouterDeepLinkActivity for external deep links

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 3: 全量校验

- [ ] **Step 1: 全 router-runtime 测试**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --console=plain`
Expected: BUILD SUCCESSFUL，全部测试 PASS（含此前 16 个 + 本计划新增 3 个 = 19）

- [ ] **Step 2: 现有 app 不受影响**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL（`:net` 独立编译既有失败，与本计划无关）

---

## Plan 3 完成标准（DoD）

- `RouterJsBridge().route("app://...")` 与 `handleUrl(url)` 能让 H5 触发原生路由；`handleUrl` 仅对本 scheme 返回 true。
- `RouterDeepLinkActivity` 解析 `intent.data` 路由到目标并 `finish()`。
- 现有版本/构建环境零改动；`:app` 构建正常。

## 留给 Plan 4（Compose 桥 + 结果回调 + Demo）

`navigationForResult`（Activity Result API + headless fragment，需先抽 `IntentFactory`）、`router-compose` 的 `NavGraphHost`/`RouterNavHost`/图内两级跳转（需引入 Compose 构建配置与 navigation-compose）、`:app` 四链路 Demo（`@Route` Activity + Application.init + 跨 Activity/参数/Provider/H5/深链联调）。

# XbotRouter 性能与能力增强 Implementation Plan — Plan 6

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 给 XbotRouter 加：① Root/Group 两级懒加载（启动只加载分组目录，命中某组才实例化该组节点）；② `Navigation` 传对象能力（Parcelable/Serializable/Bundle）；③（可选·靠后）正则路由匹配。同时把 `RouteRegistry` 契约完全替换为 `RouteRoot`/`RouteGroup`。

**Architecture:** Phase 1 仅改 `router-runtime` 的 `Navigation` builder（运行时，零 KSP）。Phase 2 在 `core` 新增 `RouteGroup`/`RouteRoot` 契约，`RouteTable` 把「按组暂存 RouteEntry」换成「按组暂存 loader 闭包」，`RouteRootLoader` 经 ServiceLoader 只加载各模块 Root 目录并把每个 group→loader 注册进表，首次 `match` 到该组才反射实例化 Group 类；KSP 由「生成单个 Registry」改为「每 group 一个 Group + 一个 Root 目录」。Phase 3（可选）给 `@Route`/`RouteEntry` 加 `regex` 标志，`RouteTable` 增正则匹配分支。

**Tech Stack:** Kotlin + KSP 2.2.10-2.0.2（kctfork 单测）+ Robolectric（router-runtime 单测）+ ServiceLoader。AGP/Kotlin/SDK 版本零改动。

**前置/分支说明（重要）：** 最新 router 代码（含 Phase A 的 Compose 代码生成与 `RouteSymbolProcessor` 里的 `escaped()` 辅助、`Item` 的 `hostClassName/graphRoute` 字段、`buildItem`）在分支 `feature/xbotrouter-demo`（tip 约 `7e27ad1`），**尚未合入 `main`**。本计划的 KSP 改动基于该处理器状态。故 Task 0 从 `feature/xbotrouter-demo` 切出新分支（而非 main），否则会丢失 Compose 代码生成并与之冲突。

**约束：** 每个 Task 末尾 `git commit`，message 末尾加
`Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>`。

**③ 不在本计划**：云端下发重映射/禁用（强制改跳不发版）已由 `RemapTable` + `XbotRouter.setRemap` 满足（见 spec `docs/superpowers/specs/2026-06-23-xbotrouter-perf-enhancements-design.md`），不实现。

---

## File Structure

**Phase 1（仅 router-runtime）**
- Modify `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt` — `Navigation` 加 `withParcelable/withSerializable/withBundle`。
- Test `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationExtrasTest.kt`（新建）。

**Phase 2（router-runtime + router-ksp，完全替换 RouteRegistry）**
- Create `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteGroup.kt`
- Create `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRoot.kt`
- Create `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRootLoader.kt`
- Delete `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistry.kt`
- Delete `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt`
- Modify `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteTable.kt` — 按组 loader 懒加载
- Modify `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt` — `init` 用 `RouteRootLoader`
- Test 迁移：`FakeTestRegistry.kt`→`FakeTestRoot.kt`；services 文件改名；`RouteRegistryLoaderTest.kt`→`RouteRootLoaderTest.kt`；重写 `LazyGroupTest.kt`
- Modify `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt` — 生成 Root+Group
- Modify `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt` — 断言改为 Root/Group

**Phase 3（可选）**
- Modify `router/router-annotations/src/main/java/com/deep/foresight/router/annotation/Route.kt` — 加 `regex`
- Modify `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteEntry.kt` — 加 `regex`
- Modify `RouteTable.kt`（正则分支）、`RouteSymbolProcessor.kt`（emit `regex`）
- Test `router/router-runtime/src/test/java/com/deep/foresight/router/core/RegexMatchTest.kt`（新建）

---

## Task 0: 切工作分支

- [ ] **Step 1: 从含最新 router 代码的分支切出**

```bash
cd /Users/licong/Documents/android/CommonLibs
git checkout feature/xbotrouter-demo
git checkout -b feature/xbotrouter-enhancements
git rev-parse --abbrev-ref HEAD
```
Expected: `feature/xbotrouter-enhancements`

---

## Phase 1 — 传对象能力（②）

### Task 1: Navigation 传对象 builder

**Files:**
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationExtrasTest.kt`

- [ ] **Step 1: 写失败测试 `NavigationExtrasTest.kt`**

```kotlin
package com.deep.foresight.router

import android.app.Activity
import android.os.Parcel
import android.os.Parcelable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ExtrasHostActivity : Activity()
class ExtrasTargetActivity : Activity()

data class DemoUser(val name: String) : Parcelable {
    constructor(p: Parcel) : this(p.readString() ?: "")
    override fun writeToParcel(dest: Parcel, flags: Int) { dest.writeString(name) }
    override fun describeContents() = 0
    companion object CREATOR : Parcelable.Creator<DemoUser> {
        override fun createFromParcel(p: Parcel) = DemoUser(p)
        override fun newArray(size: Int) = arrayOfNulls<DemoUser>(size)
    }
}

@RunWith(RobolectricTestRunner::class)
class NavigationExtrasTest {
    @Test fun passes_parcelable_and_serializable_to_target() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://demo/extras", ExtrasTargetActivity::class.java)
        val host = Robolectric.buildActivity(ExtrasHostActivity::class.java).setup().get()

        XbotRouter.route("app://demo/extras")
            .withParcelable("user", DemoUser("Ada"))
            .withSerializable("count", 7)
            .navigation(host)
        shadowOf(host.mainLooper).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals(DemoUser("Ada"), started.getParcelableExtra<DemoUser>("user"))
        assertEquals(7, started.getSerializableExtra("count"))
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NavigationExtrasTest"`
Expected: FAIL（编译错误：`withParcelable`/`withSerializable` 未定义）。

- [ ] **Step 3: 在 `XbotRouter.Navigation` 内加方法**

在 `XbotRouter.kt` 的 `Navigation` 类里，已有 `withInt` 之后加：
```kotlin
        fun withParcelable(key: String, value: android.os.Parcelable) = apply { extras.putParcelable(key, value) }
        fun withSerializable(key: String, value: java.io.Serializable) = apply { extras.putSerializable(key, value) }
        fun withBundle(bundle: Bundle) = apply { extras.putAll(bundle) }
```
（`extras` 已是 `Navigation` 私有 `Bundle`；分发链 `IntentFactory.create` 已 `putExtras(options.extras)`，无需改其它。）

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.NavigationExtrasTest"`
Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt router/router-runtime/src/test/java/com/deep/foresight/router/NavigationExtrasTest.kt
git commit -m "feat(router): Navigation can pass Parcelable/Serializable/Bundle extras

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 2 — Root/Group 两级懒加载（①）

> 本阶段跨模块、紧耦合：删除 `RouteRegistry` 会同时影响 `RouteTable`/loader/测试夹具/KSP。Task 2 一次性完成 **router-runtime** 侧迁移（结束时 `:router:router-runtime:testDebugUnitTest` 全绿）；Task 3 完成 **router-ksp** 侧（结束时 `:router:router-ksp:test` 全绿）。两者之间 `:app` 因生成代码引用旧 `RouteRegistry` 会短暂不可编译，由 Task 3 + Task 4 修复并全量验收——这是跨模块迁移不可避免的中间态，勿在 Task 2 末尾构建 `:app`。

### Task 2: router-runtime 迁移到 Root/Group

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteGroup.kt`, `.../core/RouteRoot.kt`, `.../core/RouteRootLoader.kt`
- Delete: `.../core/RouteRegistry.kt`, `.../core/RouteRegistryLoader.kt`
- Modify: `.../core/RouteTable.kt`, `.../XbotRouter.kt`
- Delete: `router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRegistry.kt`
- Create: `router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRoot.kt`
- Delete: `router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry`
- Create: `router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRoot`
- Modify/Rename test: `.../core/RouteRegistryLoaderTest.kt` → `.../core/RouteRootLoaderTest.kt`; rewrite `.../core/LazyGroupTest.kt`

- [ ] **Step 1: 新建核心契约 `RouteGroup.kt`**

```kotlin
package com.deep.foresight.router.core

/** 一个分组（group，按 host 段）的节点集合。KSP 为每个非空 group 生成一个实现。 */
interface RouteGroup {
    fun routes(): List<RouteEntry>
}
```

- [ ] **Step 2: 新建核心契约 `RouteRoot.kt`**

```kotlin
package com.deep.foresight.router.core

/**
 * 一个模块的路由目录：group 名 -> 该 group 的 RouteGroup 实现类 FQN（字符串）。
 * 用 FQN 而非 Class 引用，确保加载 Root 时不触发 Group 类加载——这是按组懒加载的关键。
 * KSP 每模块生成一个实现并写入 META-INF/services 供 ServiceLoader 发现。
 */
interface RouteRoot {
    fun groups(): Map<String, String>
}
```

- [ ] **Step 3: 重写 `RouteTable.kt`（按组 loader 懒加载）**

整体替换为：
```kotlin
package com.deep.foresight.router.core

class RouteTable {
    private val exact = HashMap<String, RouteEntry>()
    private val patterns = ArrayList<RouteEntry>()
    private val pendingGroupLoaders = HashMap<String, MutableList<() -> List<RouteEntry>>>()

    data class Match(val entry: RouteEntry, val pathParams: Map<String, String>)

    fun register(entry: RouteEntry) {
        if (entry.pattern.contains('{')) patterns.add(entry) else exact[entry.pattern] = entry
    }

    fun registerAll(entries: List<RouteEntry>) = entries.forEach(::register)

    /** 懒注册：按 group 暂存「能产出该组节点的 loader」，首次 match 命中该 group 才调用 loader 灌入索引。 */
    fun registerLazyGroup(group: String, loader: () -> List<RouteEntry>) {
        pendingGroupLoaders.getOrPut(group) { ArrayList() }.add(loader)
    }

    internal fun pendingGroups(): Set<String> = pendingGroupLoaders.keys.toSet()

    private fun loadGroupIfPending(group: String) {
        pendingGroupLoaders.remove(group)?.forEach { loader -> loader().forEach(::register) }
    }

    private fun groupOf(s: String): String {
        val i = s.indexOf("://")
        val rest = if (i >= 0) s.substring(i + 3) else s
        val slash = rest.indexOf('/')
        return if (slash >= 0) rest.substring(0, slash) else rest
    }

    fun match(routeKey: String): Match? {
        loadGroupIfPending(groupOf(routeKey))
        exact[routeKey]?.let { return Match(it, emptyMap()) }
        for (e in patterns) {
            val params = matchPattern(e.pattern, routeKey) ?: continue
            return Match(e, params)
        }
        return null
    }

    private fun matchPattern(pattern: String, key: String): Map<String, String>? {
        val ps = pattern.split('/')
        val ks = key.split('/')
        if (ps.size != ks.size) return null
        val out = HashMap<String, String>()
        for (i in ps.indices) {
            val seg = ps[i]
            if (seg.length >= 2 && seg[0] == '{' && seg.last() == '}') {
                out[seg.substring(1, seg.length - 1)] = ks[i]
            } else if (seg != ks[i]) {
                return null
            }
        }
        return out
    }
}
```

- [ ] **Step 4: 新建 `RouteRootLoader.kt` 并删除 `RouteRegistryLoader.kt`**

新建：
```kotlin
package com.deep.foresight.router.core

import java.util.ServiceLoader

object RouteRootLoader {
    fun loadInto(
        table: RouteTable,
        classLoader: ClassLoader = RouteRootLoader::class.java.classLoader!!
    ) {
        ServiceLoader.load(RouteRoot::class.java, classLoader).forEach { root ->
            root.groups().forEach { (group, fqn) ->
                table.registerLazyGroup(group) {
                    (Class.forName(fqn).getDeclaredConstructor().newInstance() as RouteGroup).routes()
                }
            }
        }
    }
}
```
然后删除 `RouteRegistryLoader.kt` 与 `RouteRegistry.kt`：
```bash
git rm router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistry.kt
```

- [ ] **Step 5: 改 `XbotRouter.init` 用 `RouteRootLoader`**

在 `XbotRouter.kt`：把 `import com.deep.foresight.router.core.RouteRegistryLoader` 改为 `import com.deep.foresight.router.core.RouteRootLoader`；把 `init` 里的 `RouteRegistryLoader.loadInto(table)` 改为 `RouteRootLoader.loadInto(table)`。

- [ ] **Step 6: 迁移测试夹具**

删除 `FakeTestRegistry.kt`：
```bash
git rm router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRegistry.kt
```
新建 `router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRoot.kt`：
```kotlin
package com.deep.foresight.router

import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteGroup
import com.deep.foresight.router.core.RouteRoot
import com.deep.foresight.router.core.RouteType

class FakeTestGroup : RouteGroup {
    override fun routes(): List<RouteEntry> = listOf(
        RouteEntry("app://live/room", RouteType.ACTIVITY, "com.demo.RoomActivity")
    )
}

class FakeTestRoot : RouteRoot {
    override fun groups(): Map<String, String> = mapOf(
        "live" to "com.deep.foresight.router.FakeTestGroup"
    )
}
```
删除旧 services 文件并新建：
```bash
git rm router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry
```
新建 `router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRoot`，内容一行：
```
com.deep.foresight.router.FakeTestRoot
```

- [ ] **Step 7: 重命名/改写 `RouteRegistryLoaderTest` → `RouteRootLoaderTest`**

```bash
git rm router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteRegistryLoaderTest.kt
```
新建 `router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteRootLoaderTest.kt`：
```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertNotNull
import org.junit.Test

class RouteRootLoaderTest {
    @Test fun loads_roots_via_service_loader_and_lazy_resolves_group() {
        val table = RouteTable()
        RouteRootLoader.loadInto(table)
        // Root 目录已加载；首次 match 触发 group 懒实例化
        assertNotNull(table.match("app://live/room"))
    }
}
```

- [ ] **Step 8: 重写 `LazyGroupTest.kt`（用 loader 闭包，验证「命中才实例化」）**

整体替换为：
```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyGroupTest {
    private fun entry(p: String) = RouteEntry(p, RouteType.ACTIVITY, "T")

    @Test fun group_loader_invoked_only_on_first_match() {
        val t = RouteTable()
        var liveCalls = 0
        var shopCalls = 0
        t.registerLazyGroup("live") { liveCalls++; listOf(entry("app://live/room")) }
        t.registerLazyGroup("shop") { shopCalls++; listOf(entry("app://shop/home")) }
        assertTrue(t.pendingGroups().containsAll(setOf("live", "shop")))
        assertEquals("注册阶段不应实例化任何组", 0, liveCalls)

        assertNotNull(t.match("app://live/room"))
        assertEquals("live 命中一次", 1, liveCalls)
        assertEquals("shop 未命中不实例化", 0, shopCalls)
        assertFalse("命中后 live 不再 pending", t.pendingGroups().contains("live"))
        assertTrue("shop 仍 pending", t.pendingGroups().contains("shop"))
    }
}
```

- [ ] **Step 9: 跑 router-runtime 全部单测**

Run: `./gradlew :router:router-runtime:testDebugUnitTest`
Expected: PASS（`LazyGroupTest`/`RouteRootLoaderTest`/`RouteTableTest`/`XbotRouterRobolectricTest`/`NotFoundRobolectricTest`/`RegisterAdapterTest`/`DispatcherInterceptorTest`/`NavigationForResultTest`/`RemapDispatchTest`/`FallbackDispatchTest`/`ParamInjectRuntimeTest`/`NavigationExtrasTest` 等全绿）。若有用例依赖旧 `FakeTestRegistry`/services 仍报错，确认夹具与 services 文件已正确迁移。

- [ ] **Step 10: 提交**

```bash
git add router/router-runtime
git commit -m "refactor(router): replace RouteRegistry with Root/Group two-level lazy loading

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

### Task 3: KSP 生成 Root + 每组 Group

**Files:**
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Modify: `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt`

- [ ] **Step 1: 改写 `RouteProcessorTest.kt` 两个测试为 Root/Group 断言（先让其失败）**

把 `generates_registry_with_route_entry` 整体替换为：
```kotlin
    @Test fun generates_root_and_group_with_route_entry() {
        val src = SourceFile.kotlin(
            "Sample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            class LoginGuard
            @Route("app://live/room", interceptors = [LoginGuard::class], fallback = "app://web")
            class RoomActivity
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            kspProcessorOptions = mutableMapOf("routerModuleId" to "Demo")
            inheritClassPath = true
        }
        compilation.compile()
        val genDir = File(compilation.kspSourcesDir, "kotlin")
        val group = genDir.walkTopDown().firstOrNull { it.name == "Router_Demo_live_Group.kt" }
        val root = genDir.walkTopDown().firstOrNull { it.name == "Router_Demo_Root.kt" }
        assertTrue("应生成 Router_Demo_live_Group.kt", group != null)
        assertTrue("应生成 Router_Demo_Root.kt", root != null)
        val g = group!!.readText()
        assertTrue(g.contains(": RouteGroup"))
        assertTrue(g.contains("app://live/room"))
        assertTrue(g.contains("demo.LoginGuard"))
        assertTrue(g.contains("fallback = \"app://web\""))
        val r = root!!.readText()
        assertTrue(r.contains(": RouteRoot"))
        assertTrue(r.contains("\"live\" to \"com.deep.foresight.router.generated.Router_Demo_live_Group\""))
    }
```
把 `generates_compose_entry_for_function_target` 整体替换为：
```kotlin
    @Test fun generates_compose_entry_in_group() {
        val src = SourceFile.kotlin(
            "ComposeSample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            class MainActivity
            @Route(path = "app://live/room", host = MainActivity::class, graphRoute = "room")
            fun RoomScreen() {}
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            useKsp2()
            symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
            kspProcessorOptions = mutableMapOf("routerModuleId" to "Compose")
            inheritClassPath = true
        }
        compilation.compile()
        val genDir = File(compilation.kspSourcesDir, "kotlin")
        val group = genDir.walkTopDown().firstOrNull { it.name == "Router_Compose_live_Group.kt" }
        assertTrue("应生成 Router_Compose_live_Group.kt", group != null)
        val g = group!!.readText()
        assertTrue("应为 COMPOSE 类型", g.contains("RouteType.COMPOSE"))
        assertTrue("应带 hostClassName", g.contains("hostClassName = \"demo.MainActivity\""))
        assertTrue("应带 graphRoute", g.contains("graphRoute = \"room\""))
        assertTrue("应记录函数 className", g.contains("\"demo.RoomScreen\""))
    }
```
（`stubAnnotation()` 私有方法保持不变。）

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-ksp:test --tests "com.deep.foresight.router.ksp.RouteProcessorTest"`
Expected: FAIL（当前仍生成 `Router_Demo_Registry.kt`，找不到 Group/Root 文件）。

- [ ] **Step 3: 改 `RouteSymbolProcessor.kt`：用 `writeRootAndGroups` 替换 `writeRegistry`**

在 `process()` 里把 `if (items.isNotEmpty()) writeRegistry(items)` 改为 `if (items.isNotEmpty()) writeRootAndGroups(items)`。
删除原 `writeRegistry(items)` 方法，新增以下两个方法（放在原 `writeRegistry` 位置）：
```kotlin
    private fun writeRootAndGroups(items: List<Item>) {
        val moduleId = options["routerModuleId"] ?: "App"
        val pkg = "com.deep.foresight.router.generated"
        val byGroup: Map<String, List<Item>> = items.groupBy { groupOf(it.pattern) }
        val groupClassByGroup = LinkedHashMap<String, String>()

        byGroup.forEach { (group, groupItems) ->
            val groupClass = "Router_${moduleId}_${sanitizeGroup(group)}_Group"
            groupClassByGroup[group] = "$pkg.$groupClass"
            codeGenerator.createNewFile(Dependencies(false), pkg, groupClass, "kt").use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                    w.write("package $pkg\n\n")
                    w.write("import com.deep.foresight.router.core.RouteEntry\n")
                    w.write("import com.deep.foresight.router.core.RouteGroup\n")
                    w.write("import com.deep.foresight.router.core.RouteType\n\n")
                    w.write("class $groupClass : RouteGroup {\n")
                    w.write("    override fun routes(): List<RouteEntry> = listOf(\n")
                    groupItems.forEach { item ->
                        val ic = item.interceptors.joinToString(", ") { "\"${it.escaped()}\"" }
                        val fb = if (item.fallback.isEmpty()) "null" else "\"${item.fallback.escaped()}\""
                        val host = item.hostClassName?.let { "\"${it.escaped()}\"" } ?: "null"
                        val gr = item.graphRoute?.let { "\"${it.escaped()}\"" } ?: "null"
                        w.write("        RouteEntry(\"${item.pattern.escaped()}\", RouteType.${item.type}, \"${item.className.escaped()}\", hostClassName = $host, graphRoute = $gr, interceptorClassNames = listOf($ic), fallback = $fb),\n")
                    }
                    w.write("    )\n")
                    w.write("}\n")
                }
            }
        }

        val rootClass = "Router_${moduleId}_Root"
        codeGenerator.createNewFile(Dependencies(false), pkg, rootClass, "kt").use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                w.write("package $pkg\n\n")
                w.write("import com.deep.foresight.router.core.RouteRoot\n\n")
                w.write("class $rootClass : RouteRoot {\n")
                w.write("    override fun groups(): Map<String, String> = mapOf(\n")
                groupClassByGroup.forEach { (group, fqn) ->
                    w.write("        \"${group.escaped()}\" to \"${fqn.escaped()}\",\n")
                }
                w.write("    )\n")
                w.write("}\n")
            }
        }

        codeGenerator.createNewFileByPath(
            Dependencies(false),
            "META-INF/services/com.deep.foresight.router.core.RouteRoot",
            ""
        ).use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { it.write("$pkg.$rootClass\n") }
        }
    }

    private fun groupOf(pattern: String): String {
        val i = pattern.indexOf("://")
        val rest = if (i >= 0) pattern.substring(i + 3) else pattern
        val slash = rest.indexOf('/')
        return if (slash >= 0) rest.substring(0, slash) else rest
    }

    private fun sanitizeGroup(group: String): String =
        group.map { if (it.isLetterOrDigit() || it == '_') it else '_' }.joinToString("").ifEmpty { "root" }
```
（保留 `Item`/`buildItem`/`writeParamInjectors`/`readerLine`/`inferTypeFromSupers`/`String.escaped()` 不变。`escaped()` 已存在于本文件。）

- [ ] **Step 4: 跑 router-ksp 全部测试**

Run: `./gradlew :router:router-ksp:test`
Expected: PASS（`generates_root_and_group_with_route_entry`、`generates_compose_entry_in_group`、`ParamInjectorProcessorTest.generates_param_injector` 全绿）。

- [ ] **Step 5: 提交**

```bash
git add router/router-ksp
git commit -m "feat(router-ksp): generate RouteRoot + per-group RouteGroup classes

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

### Task 4: 全量验收（含 :app 端到端懒加载）

**Files:** 无（仅验证）

- [ ] **Step 1: 全量构建 + 单测**

Run: `./gradlew :router:router-runtime:testDebugUnitTest :router:router-ksp:test :router:router-compose:testDebugUnitTest :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL，全部测试 PASS。重点确认 `:app` 编译通过（其 KSP 生成代码现在引用 `RouteRoot`/`RouteGroup`）且既有 `GeneratedRoutingTest` 仍绿（经 `init()`→`match` 懒加载路由到 `DemoTargetActivity`）。

- [ ] **Step 2: 核对 :app 生成产物为 Root/Group**

Run: `ls app/build/generated/ksp/debug/kotlin/com/deep/foresight/router/generated/`
Expected: 含 `Router_App_Root.kt` 与若干 `Router_App_<group>_Group.kt`（如 `Router_App_demo_Group.kt`、`Router_App_service_Group.kt`），不再有 `Router_App_Registry.kt`。
Run: `cat app/build/generated/ksp/debug/kotlin/com/deep/foresight/router/generated/Router_App_Root.kt`
Expected: `class Router_App_Root : RouteRoot`，`groups()` 含 `"demo"`、`"service"`（compose 屏的 group 也是其 host 段，本 demo 为 `"demo"`）等条目。
Run: `cat app/build/generated/ksp/debug/kotlin/com/deep/foresight/router/generated/META-INF/services/com.deep.foresight.router.core.RouteRoot 2>/dev/null || find app/build/generated/ksp/debug -name 'com.deep.foresight.router.core.RouteRoot'`
Expected: 存在且内容为 `com.deep.foresight.router.generated.Router_App_Root`。

- [ ] **Step 3: 完成**

至此 Phase 1+2 落地。Phase 3（正则）按需在 Task 5 继续，或就此结束。

---

## Phase 3 —（可选 · 靠后）正则路由匹配（④）

> 仅在用户确认要做时实施。默认 `regex = false`，不选则零影响。

### Task 5: 正则匹配支持

**Files:**
- Modify: `router/router-annotations/src/main/java/com/deep/foresight/router/annotation/Route.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteEntry.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteTable.kt`
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/RegexMatchTest.kt`

- [ ] **Step 1: 写失败测试 `RegexMatchTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegexMatchTest {
    @Test fun matches_regex_with_named_groups() {
        val t = RouteTable()
        t.register(RouteEntry("app://promo/(?<act>[a-z0-9]+)/detail", RouteType.ACTIVITY, "T", regex = true))
        val m = t.match("app://promo/spring/detail")!!
        assertEquals(mapOf("act" to "spring"), m.pathParams)
    }

    @Test fun regex_does_not_break_exact_and_param() {
        val t = RouteTable()
        t.register(RouteEntry("app://user/{id}", RouteType.ACTIVITY, "T"))
        t.register(RouteEntry("app://promo/.*", RouteType.ACTIVITY, "P", regex = true))
        assertEquals(mapOf("id" to "9"), t.match("app://user/9")!!.pathParams)
        assertEquals("P", t.match("app://promo/anything/here")!!.entry.className)
        assertNull(t.match("app://nope/x"))
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RegexMatchTest"`
Expected: FAIL（`RouteEntry` 无 `regex` 参；`RouteTable` 无正则分支）。

- [ ] **Step 3: `RouteEntry` 加 `regex` 字段**

`RouteEntry.kt` 在 `fallback` 之后加：
```kotlin
    val regex: Boolean = false
```
即：
```kotlin
data class RouteEntry(
    val pattern: String,
    val type: RouteType,
    val className: String,
    val hostClassName: String? = null,
    val graphRoute: String? = null,
    val interceptorClassNames: List<String> = emptyList(),
    val fallback: String? = null,
    val regex: Boolean = false
)
```

- [ ] **Step 4: `RouteTable` 加正则分支**

在 `RouteTable` 类里加字段与名字提取，并改 `register`/`match`：
```kotlin
    private val regexEntries = ArrayList<Pair<Regex, RouteEntry>>()
```
`register` 改为：
```kotlin
    fun register(entry: RouteEntry) {
        when {
            entry.regex -> regexEntries.add(Regex(entry.pattern) to entry)
            entry.pattern.contains('{') -> patterns.add(entry)
            else -> exact[entry.pattern] = entry
        }
    }
```
在 `match` 的 `for (e in patterns) { ... }` 之后、`return null` 之前加：
```kotlin
        for ((re, e) in regexEntries) {
            val mr = re.matchEntire(routeKey) ?: continue
            return Match(e, extractNamedGroups(e.pattern, mr))
        }
```
并加私有方法：
```kotlin
    private fun extractNamedGroups(pattern: String, mr: MatchResult): Map<String, String> {
        // 用 minSdk24 安全的方式：扫描 pattern 里的 (?<name>) 顺序，对应位置捕获组取值。
        // 约定：正则路由的捕获组应全部命名，且不混入未命名捕获组。
        val names = NAME_RE.findAll(pattern).map { it.groupValues[1] }.toList()
        if (names.isEmpty()) return emptyMap()
        val out = HashMap<String, String>()
        names.forEachIndexed { idx, name -> mr.groupValues.getOrNull(idx + 1)?.let { out[name] = it } }
        return out
    }

    private companion object {
        val NAME_RE = Regex("\\(\\?<([A-Za-z][A-Za-z0-9_]*)>")
    }
```
> 说明：Android `minSdk 24` 下按名取命名组（`MatchNamedGroupCollection`）需 API 26，故用「扫描模式里命名组顺序 + 按位置取 `groupValues`」规避。约定正则路由的捕获组全部命名、无额外未命名捕获组（满足深链营销场景）。

- [ ] **Step 5: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RegexMatchTest"`
Expected: PASS。

- [ ] **Step 6: `@Route` 加 `regex` 参 + KSP 透传**

`Route.kt` 注解加参（放在 `fallback` 之后）：
```kotlin
    val regex: Boolean = false
```
`RouteSymbolProcessor.kt`：在 `Item` 加 `val regex: Boolean`；`buildItem` 里读取：
```kotlin
        val regex = ann.arguments.firstOrNull { it.name?.asString() == "regex" }?.value as? Boolean ?: false
```
并把 `regex` 传入 `Item(...)`；在 `writeRootAndGroups` 的 `RouteEntry(...)` 生成行末尾（`fallback = $fb` 之后）追加 `, regex = ${item.regex}`。

- [ ] **Step 7: 全量验收**

Run: `./gradlew :router:router-runtime:testDebugUnitTest :router:router-ksp:test :app:assembleDebug`
Expected: BUILD SUCCESSFUL，全绿。

- [ ] **Step 8: 提交**

```bash
git add router/router-annotations router/router-runtime router/router-ksp
git commit -m "feat(router): optional regex route matching with named groups

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Self-Review（计划自检）

- **Spec 覆盖**：Phase 1（②传对象）=Task 1；Phase 2（①Root/Group 完全替换）=Task 2(runtime)+Task 3(ksp)+Task 4(验收)；Phase 3（④正则·可选）=Task 5；③ 评估为已满足、不实现，spec/plan 均说明。✅
- **占位符**：无 TBD/TODO；每个代码步给出完整代码与确切命令。✅
- **类型一致**：`RouteGroup.routes()`/`RouteRoot.groups()`/`RouteTable.registerLazyGroup(group, loader)`/`pendingGroups()`/`RouteRootLoader.loadInto`/KSP `groupOf`/`sanitizeGroup`/`writeRootAndGroups` 命名前后一致；`RouteTable.groupOf` 与 KSP `groupOf` 逻辑一致以保证 group 键对齐；Phase 3 `RouteEntry.regex` 默认 false 不破坏既有构造与手建 `RouteEntry`（测试夹具/ComposeAdapterTest）。✅
- **跨模块中间态**：已在 Phase 2 开头显式说明 Task 2 与 Task 3 之间 `:app` 短暂不可编译，Task 4 全量验收兜底。✅

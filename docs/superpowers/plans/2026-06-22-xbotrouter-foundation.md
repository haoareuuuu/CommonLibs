# XbotRouter 基础骨架 + 核心路由 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 搭出 XbotRouter 的 4 模块模板，并实现一个可用的 URL 路由器：纯 Kotlin 核心（解析/匹配/拦截器/注册聚合）+ KSP 注解自动注册 + Activity/Fragment 分发 + DSL 兜底。

**Architecture:** 统一 `scheme://host/path?query` 路由表；核心层纯 Kotlin（JVM 可单测），不依赖 Android；KSP 为每个模块生成 `RouteRegistry` 实现并写 `META-INF/services`，运行期用 `ServiceLoader` 聚合，零 dex 扫描；分发器按 `RouteType` 路由到可插拔适配器，跨 Activity 用系统 Intent。

**Tech Stack:** Kotlin 2.2.0 / AGP 9.1.0 / compileSdk 35 / minSdk 24；KSP（新增插件，对齐 Kotlin 2.2.0）；kotlin-jvm（新增插件，供纯 JVM 模块用）；JUnit 4 + kotlinx-coroutines-test + Robolectric + kctfork(kotlin-compile-testing-ksp) 测试。

**约束（来自 spec）：** 不改任何现有编译环境与版本号；只在 `libs.versions.toml` 新增条目；新增插件仅 `com.google.devtools.ksp` 与 `org.jetbrains.kotlin.jvm`（纯 JVM 模块与 KSP 处理器必需，均为新增、不改现有）。

> 参考 spec：`docs/superpowers/specs/2026-06-22-universal-app-router-design.md`

---

## File Structure

新增（全部位于工程顶层容器目录 `router/`）：

```
router/router-annotations/            (kotlin-jvm 纯 JVM)
  build.gradle.kts
  src/main/java/com/deep/foresight/router/annotation/Route.kt
  src/main/java/com/deep/foresight/router/annotation/Param.kt
  src/main/java/com/deep/foresight/router/annotation/Interceptor.kt
router/router-ksp/                    (kotlin-jvm KSP 处理器)
  build.gradle.kts
  src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessorProvider.kt
  src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt
  src/main/resources/META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider
  src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt
router/router-runtime/                (android-library，含核心 + 门面 + 适配器)
  build.gradle.kts
  src/main/AndroidManifest.xml
  src/main/java/com/deep/foresight/router/core/UriParser.kt
  src/main/java/com/deep/foresight/router/core/RouteRequest.kt
  src/main/java/com/deep/foresight/router/core/RouteType.kt
  src/main/java/com/deep/foresight/router/core/RouteEntry.kt
  src/main/java/com/deep/foresight/router/core/RouteRegistry.kt
  src/main/java/com/deep/foresight/router/core/RouteResult.kt
  src/main/java/com/deep/foresight/router/core/RouteInterceptor.kt
  src/main/java/com/deep/foresight/router/core/RealInterceptorChain.kt
  src/main/java/com/deep/foresight/router/core/RouteTable.kt
  src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt
  src/main/java/com/deep/foresight/router/internal/TopActivityTracker.kt
  src/main/java/com/deep/foresight/router/adapter/NavOptions.kt
  src/main/java/com/deep/foresight/router/adapter/RouteAdapter.kt
  src/main/java/com/deep/foresight/router/adapter/ActivityAdapter.kt
  src/main/java/com/deep/foresight/router/adapter/FragmentAdapter.kt
  src/main/java/com/deep/foresight/router/Dispatcher.kt
  src/main/java/com/deep/foresight/router/XbotRouter.kt
  src/test/java/com/deep/foresight/router/core/UriParserTest.kt
  src/test/java/com/deep/foresight/router/core/RouteTableTest.kt
  src/test/java/com/deep/foresight/router/core/InterceptorChainTest.kt
  src/test/java/com/deep/foresight/router/core/RouteRegistryLoaderTest.kt
  src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry
  src/test/java/com/deep/foresight/router/FakeTestRegistry.kt
  src/test/java/com/deep/foresight/router/XbotRouterRobolectricTest.kt
router/router-compose/                (android-library 占位壳，Compose 桥在 Plan 2)
  build.gradle.kts
  src/main/AndroidManifest.xml
```

修改：
- `settings.gradle.kts`（新增 include）
- `gradle/libs.versions.toml`（新增条目）

---

## Phase 0 — 模板骨架

### Task 1: 版本目录 + settings 注册 4 模块

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `settings.gradle.kts`

- [ ] **Step 1: 创建特性分支**（当前仓库在 `main` 且尚无 commit，先建分支再开工）

```bash
git checkout -b feature/xbotrouter
```
Expected: `Switched to a new branch 'feature/xbotrouter'`

- [ ] **Step 2: 在 `gradle/libs.versions.toml` 的 `[versions]` 末尾新增（不改任何现有行）**

```toml
ksp = "2.2.0-2.0.2"
robolectric = "4.14.1"
coroutinesTest = "1.7.3"
kctfork = "0.7.0"
```

- [ ] **Step 3: 在 `[libraries]` 末尾新增**

```toml
ksp-symbol-processing-api = { group = "com.google.devtools.ksp", name = "symbol-processing-api", version.ref = "ksp" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutinesTest" }
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }
kctfork-ksp = { group = "dev.zacsweers.kctfork", name = "ksp", version.ref = "kctfork" }
```

- [ ] **Step 4: 在 `[plugins]` 末尾新增**

```toml
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
kotlin-jvm = { id = "org.jetbrains.kotlin.jvm", version.ref = "kotlin" }
```

- [ ] **Step 5: 在 `settings.gradle.kts` 末尾追加 include（保留现有 4 行 include 不动）**

```kotlin
include(":router:router-annotations")
include(":router:router-ksp")
include(":router:router-runtime")
include(":router:router-compose")
```

- [ ] **Step 6: 校验 KSP 版本能解析**（若 `2.2.0-2.0.2` 解析失败，去 https://github.com/google/ksp/releases 找对齐 Kotlin 2.2.0 的最新 `2.2.0-x.y.z` 改 `ksp` 版本号）

Run: `./gradlew help --offline || ./gradlew help`
Expected: BUILD SUCCESSFUL（此时还没有模块 build 文件，`:router` 容器项目为空，正常）

- [ ] **Step 7: Commit**

```bash
git add gradle/libs.versions.toml settings.gradle.kts
git commit -m "build: register xbotrouter modules and add ksp/kotlin-jvm plugins

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 2: router-annotations 模块 + 三个注解

**Files:**
- Create: `router/router-annotations/build.gradle.kts`
- Create: `router/router-annotations/src/main/java/com/deep/foresight/router/annotation/Route.kt`
- Create: `router/router-annotations/src/main/java/com/deep/foresight/router/annotation/Param.kt`
- Create: `router/router-annotations/src/main/java/com/deep/foresight/router/annotation/Interceptor.kt`

- [ ] **Step 1: 写 `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-library`
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}
```

- [ ] **Step 2: 写 `Route.kt`**

```kotlin
package com.deep.foresight.router.annotation

import kotlin.reflect.KClass

/**
 * 标注一个可路由目标：Activity / Fragment / @Composable / Provider 实现类。
 *
 * @param path 完整路由，如 "app://live/room"，支持路径参数 "app://user/{id}"
 * @param host 图内目标（Compose/Fragment）的宿主 Activity，默认 Unit 表示无宿主（独立 Activity 或 Provider）
 * @param graphRoute 图内 route id（配合 host）
 * @param interceptors 该路由专属拦截器类
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class Route(
    val path: String,
    val host: KClass<*> = Unit::class,
    val graphRoute: String = "",
    val interceptors: Array<KClass<*>> = []
)
```

- [ ] **Step 3: 写 `Param.kt`**

```kotlin
package com.deep.foresight.router.annotation

/** 标注需从路由参数注入的字段；name 为空时取字段名。Plan 2 实现 KSP 注入。 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.BINARY)
annotation class Param(val name: String = "")
```

- [ ] **Step 4: 写 `Interceptor.kt`**

```kotlin
package com.deep.foresight.router.annotation

/** 标注全局/可发现拦截器。priority 越小越先执行。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class Interceptor(val priority: Int = 0, val global: Boolean = true)
```

- [ ] **Step 5: 编译校验**

Run: `./gradlew :router:router-annotations:assemble`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add router/router-annotations
git commit -m "feat(router): add annotation module (Route/Param/Interceptor)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 3: router-runtime 模块壳

**Files:**
- Create: `router/router-runtime/build.gradle.kts`
- Create: `router/router-runtime/src/main/AndroidManifest.xml`

- [ ] **Step 1: 写 `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.deep.foresight.router"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    api(project(":router:router-annotations"))
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.appcompat)
}
```

- [ ] **Step 2: 写 `src/main/AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

- [ ] **Step 3: 编译校验**

Run: `./gradlew :router:router-runtime:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add router/router-runtime
git commit -m "feat(router): add runtime module shell

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 4: router-ksp 模块壳（含 no-op 处理器，先跑通注册）

**Files:**
- Create: `router/router-ksp/build.gradle.kts`
- Create: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessorProvider.kt`
- Create: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Create: `router/router-ksp/src/main/resources/META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider`

- [ ] **Step 1: 写 `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    implementation(libs.ksp.symbol.processing.api)
    implementation(project(":router:router-annotations"))

    testImplementation(libs.junit)
    testImplementation(libs.kctfork.ksp)
}
```

- [ ] **Step 2: 写 `RouteSymbolProcessor.kt`（先 no-op，Task 13 填实现）**

```kotlin
package com.deep.foresight.router.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated

class RouteSymbolProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>
) : SymbolProcessor {
    override fun process(resolver: Resolver): List<KSAnnotated> = emptyList()
}
```

- [ ] **Step 3: 写 `RouteSymbolProcessorProvider.kt`**

```kotlin
package com.deep.foresight.router.ksp

import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider

class RouteSymbolProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        RouteSymbolProcessor(environment.codeGenerator, environment.logger, environment.options)
}
```

- [ ] **Step 4: 写服务发现文件 `src/main/resources/META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider`**

```
com.deep.foresight.router.ksp.RouteSymbolProcessorProvider
```

- [ ] **Step 5: 编译校验**

Run: `./gradlew :router:router-ksp:assemble`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Commit**

```bash
git add router/router-ksp
git commit -m "feat(router): add ksp processor module shell

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 5: router-compose 占位壳（保证模板 4 模块齐全）

**Files:**
- Create: `router/router-compose/build.gradle.kts`
- Create: `router/router-compose/src/main/AndroidManifest.xml`

- [ ] **Step 1: 写 `build.gradle.kts`（Plan 2 再加 Compose 依赖与桥接代码）**

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.deep.foresight.router.compose"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    api(project(":router:router-runtime"))
}
```

- [ ] **Step 2: 写 `src/main/AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

- [ ] **Step 3: 编译校验全部模块**

Run: `./gradlew :router:router-compose:assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add router/router-compose
git commit -m "feat(router): add compose module shell (bridge in Plan 2)

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 1 — 核心层（纯 Kotlin，TDD）

> 以下类都放在 `router-runtime` 的 `com.deep.foresight.router.core` 包，**不 import 任何 android.* **，跑在 JVM 单测里。

### Task 6: UriParser（TDD）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/UriParser.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/UriParserTest.kt`

- [ ] **Step 1: 写失败测试 `UriParserTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Test

class UriParserTest {
    @Test fun parses_scheme_host_path_query() {
        val p = UriParser.parse("app://live/room?id=123&from=push")
        assertEquals("app", p.scheme)
        assertEquals("live", p.host)
        assertEquals("/room", p.path)
        assertEquals(mapOf("id" to "123", "from" to "push"), p.query)
        assertEquals("app://live/room", p.routeKey)
    }

    @Test fun parses_host_only_without_path() {
        val p = UriParser.parse("app://settings")
        assertEquals("settings", p.host)
        assertEquals("", p.path)
        assertEquals("app://settings", p.routeKey)
    }

    @Test fun decodes_query_values() {
        val p = UriParser.parse("app://web?url=https%3A%2F%2Fa.com%2Fx")
        assertEquals("https://a.com/x", p.query["url"])
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.UriParserTest"`
Expected: FAIL（UriParser 未定义）

- [ ] **Step 3: 写实现 `UriParser.kt`**

```kotlin
package com.deep.foresight.router.core

import java.net.URLDecoder

data class ParsedUri(
    val scheme: String,
    val host: String,
    val path: String,
    val query: Map<String, String>
) {
    /** 用于匹配的归一化 key：scheme://host/path（不含 query） */
    val routeKey: String get() = "$scheme://$host$path"
}

object UriParser {
    fun parse(uri: String): ParsedUri {
        val schemeSep = uri.indexOf("://")
        require(schemeSep > 0) { "非法 uri，缺少 scheme://: $uri" }
        val scheme = uri.substring(0, schemeSep)
        var rest = uri.substring(schemeSep + 3)
        val queryStart = rest.indexOf('?')
        val query: Map<String, String>
        if (queryStart >= 0) {
            query = parseQuery(rest.substring(queryStart + 1))
            rest = rest.substring(0, queryStart)
        } else {
            query = emptyMap()
        }
        val slash = rest.indexOf('/')
        val host = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else ""
        return ParsedUri(scheme, host, path, query)
    }

    private fun parseQuery(q: String): Map<String, String> =
        q.split('&').filter { it.isNotEmpty() }.associate {
            val i = it.indexOf('=')
            if (i >= 0) decode(it.substring(0, i)) to decode(it.substring(i + 1))
            else decode(it) to ""
        }

    private fun decode(s: String): String = URLDecoder.decode(s, "UTF-8")
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.UriParserTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/UriParser.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/UriParserTest.kt
git commit -m "feat(router): add UriParser

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 7: 核心数据类型（RouteType/RouteEntry/RouteRegistry/RouteResult/RouteRequest）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteType.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteEntry.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistry.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteResult.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRequest.kt`

> 这些是声明型类型，正确性由后续 Task（9/10/11）的测试间接覆盖；本任务只需编译通过。

- [ ] **Step 1: 写 `RouteType.kt`**

```kotlin
package com.deep.foresight.router.core

enum class RouteType { ACTIVITY, FRAGMENT, COMPOSE, PROVIDER }
```

- [ ] **Step 2: 写 `RouteEntry.kt`**

```kotlin
package com.deep.foresight.router.core

/**
 * 一条路由记录。className/hostClassName 用 FQN 字符串保存，
 * 以便核心层保持无 android 依赖；Android 适配器在分发时用 Class.forName 解析。
 */
data class RouteEntry(
    val pattern: String,
    val type: RouteType,
    val className: String,
    val hostClassName: String? = null,
    val graphRoute: String? = null,
    val interceptorClassNames: List<String> = emptyList()
)
```

- [ ] **Step 3: 写 `RouteRegistry.kt`**

```kotlin
package com.deep.foresight.router.core

/** 每个业务模块由 KSP 生成一个实现，并写入 META-INF/services 供 ServiceLoader 发现。 */
interface RouteRegistry {
    fun routes(): List<RouteEntry>
}
```

- [ ] **Step 4: 写 `RouteRequest.kt`**

```kotlin
package com.deep.foresight.router.core

/** 一次路由请求（不可变核心字段 + 运行期 extras）。 */
class RouteRequest internal constructor(
    val uri: String,
    val scheme: String,
    val host: String,
    val path: String,
    val query: Map<String, String>,
    val pathParams: Map<String, String>,
    val extras: MutableMap<String, Any?>
) {
    val routeKey: String get() = "$scheme://$host$path"

    fun withPathParams(params: Map<String, String>): RouteRequest =
        RouteRequest(uri, scheme, host, path, query, params, extras)

    companion object {
        fun of(uri: String): RouteRequest {
            val p = UriParser.parse(uri)
            return RouteRequest(uri, p.scheme, p.host, p.path, p.query, emptyMap(), mutableMapOf())
        }
    }
}
```

- [ ] **Step 5: 写 `RouteResult.kt`**

```kotlin
package com.deep.foresight.router.core

sealed class RouteResult {
    data class Success(val request: RouteRequest, val entry: RouteEntry) : RouteResult()
    data class Redirect(val request: RouteRequest) : RouteResult()
    data class Intercepted(val reason: String) : RouteResult()
    object NotFound : RouteResult()
    data class Failure(val cause: Throwable) : RouteResult()
}
```

- [ ] **Step 6: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteType.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteEntry.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistry.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteResult.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRequest.kt
git commit -m "feat(router): add core route types

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 8: RouteTable 匹配（静态 + 路径参数，TDD）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteTable.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteTableTest.kt`

- [ ] **Step 1: 写失败测试 `RouteTableTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteTableTest {
    private fun entry(pattern: String) =
        RouteEntry(pattern, RouteType.ACTIVITY, "com.x.Target")

    @Test fun matches_exact() {
        val t = RouteTable()
        t.register(entry("app://live/room"))
        val m = t.match("app://live/room")!!
        assertEquals("app://live/room", m.entry.pattern)
        assertEquals(emptyMap<String, String>(), m.pathParams)
    }

    @Test fun matches_path_param() {
        val t = RouteTable()
        t.register(entry("app://user/{id}"))
        val m = t.match("app://user/42")!!
        assertEquals("app://user/{id}", m.entry.pattern)
        assertEquals(mapOf("id" to "42"), m.pathParams)
    }

    @Test fun exact_wins_over_pattern() {
        val t = RouteTable()
        t.register(entry("app://user/{id}"))
        t.register(entry("app://user/me"))
        assertEquals("app://user/me", t.match("app://user/me")!!.entry.pattern)
    }

    @Test fun returns_null_when_no_match() {
        val t = RouteTable()
        t.register(entry("app://a/b"))
        assertNull(t.match("app://a/b/c"))
    }
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouteTableTest"`
Expected: FAIL（RouteTable 未定义）

- [ ] **Step 3: 写实现 `RouteTable.kt`**

```kotlin
package com.deep.foresight.router.core

class RouteTable {
    private val exact = HashMap<String, RouteEntry>()
    private val patterns = ArrayList<RouteEntry>()

    data class Match(val entry: RouteEntry, val pathParams: Map<String, String>)

    fun register(entry: RouteEntry) {
        if (entry.pattern.contains('{')) patterns.add(entry) else exact[entry.pattern] = entry
    }

    fun registerAll(entries: List<RouteEntry>) = entries.forEach(::register)

    fun match(routeKey: String): Match? {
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

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouteTableTest"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteTable.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteTableTest.kt
git commit -m "feat(router): add RouteTable matching

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 9: 拦截器链（协程，TDD）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteInterceptor.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RealInterceptorChain.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/InterceptorChainTest.kt`

- [ ] **Step 1: 写失败测试 `InterceptorChainTest.kt`**

```kotlin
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
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.InterceptorChainTest"`
Expected: FAIL（RouteInterceptor/RealInterceptorChain 未定义）

- [ ] **Step 3: 写 `RouteInterceptor.kt`**

```kotlin
package com.deep.foresight.router.core

interface RouteInterceptor {
    val priority: Int get() = 0

    suspend fun intercept(chain: Chain): RouteResult

    interface Chain {
        val request: RouteRequest
        suspend fun proceed(request: RouteRequest): RouteResult
    }
}
```

- [ ] **Step 4: 写 `RealInterceptorChain.kt`**

```kotlin
package com.deep.foresight.router.core

class RealInterceptorChain(
    private val interceptors: List<RouteInterceptor>,
    private val index: Int,
    override val request: RouteRequest,
    private val terminal: suspend (RouteRequest) -> RouteResult
) : RouteInterceptor.Chain {
    override suspend fun proceed(request: RouteRequest): RouteResult {
        if (index >= interceptors.size) return terminal(request)
        val next = RealInterceptorChain(interceptors, index + 1, request, terminal)
        return interceptors[index].intercept(next)
    }
}
```

- [ ] **Step 5: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.InterceptorChainTest"`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteInterceptor.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/core/RealInterceptorChain.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/InterceptorChainTest.kt
git commit -m "feat(router): add coroutine interceptor chain

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 10: ServiceLoader 聚合注册表（TDD）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRegistry.kt`
- Test: `router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteRegistryLoaderTest.kt`

- [ ] **Step 1: 写测试用假注册表 `FakeTestRegistry.kt`**

```kotlin
package com.deep.foresight.router

import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRegistry
import com.deep.foresight.router.core.RouteType

class FakeTestRegistry : RouteRegistry {
    override fun routes(): List<RouteEntry> = listOf(
        RouteEntry("app://live/room", RouteType.ACTIVITY, "com.demo.RoomActivity")
    )
}
```

- [ ] **Step 2: 写服务文件 `src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry`**

```
com.deep.foresight.router.FakeTestRegistry
```

- [ ] **Step 3: 写失败测试 `RouteRegistryLoaderTest.kt`**

```kotlin
package com.deep.foresight.router.core

import org.junit.Assert.assertNotNull
import org.junit.Test

class RouteRegistryLoaderTest {
    @Test fun loads_registries_via_service_loader() {
        val table = RouteTable()
        RouteRegistryLoader.loadInto(table)
        assertNotNull(table.match("app://live/room"))
    }
}
```

- [ ] **Step 4: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouteRegistryLoaderTest"`
Expected: FAIL（RouteRegistryLoader 未定义）

- [ ] **Step 5: 写实现 `RouteRegistryLoader.kt`**

```kotlin
package com.deep.foresight.router.core

import java.util.ServiceLoader

object RouteRegistryLoader {
    fun loadInto(
        table: RouteTable,
        classLoader: ClassLoader = RouteRegistryLoader::class.java.classLoader!!
    ) {
        ServiceLoader.load(RouteRegistry::class.java, classLoader).forEach { registry ->
            table.registerAll(registry.routes())
        }
    }
}
```

- [ ] **Step 6: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.RouteRegistryLoaderTest"`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/RouteRegistryLoader.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/FakeTestRegistry.kt \
        router/router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry \
        router/router-runtime/src/test/java/com/deep/foresight/router/core/RouteRegistryLoaderTest.kt
git commit -m "feat(router): aggregate registries via ServiceLoader

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 2 — KSP 处理器生成注册表

### Task 11: 处理器生成 RouteRegistry 实现 + META-INF/services（TDD）

**Files:**
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
- Test: `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt`

> KSP 处理器依赖核心类型的 FQN（字符串），不直接依赖 router-runtime，避免循环。生成的类实现 `com.deep.foresight.router.core.RouteRegistry`，在消费方编译期产出。

- [ ] **Step 1: 写失败测试 `RouteProcessorTest.kt`**（用 kctfork 编译一段带 `@Route` 的源码，断言生成内容）

```kotlin
package com.deep.foresight.router.ksp

import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspSourcesDir
import com.tschuchort.compiletesting.symbolProcessorProviders
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RouteProcessorTest {
    @Test fun generates_registry_with_route_entry() {
        val src = SourceFile.kotlin(
            "Sample.kt",
            """
            package demo
            import com.deep.foresight.router.annotation.Route
            @Route("app://live/room")
            class RoomActivity
            """.trimIndent()
        )
        val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
            sources = listOf(src, stubAnnotation())
            symbolProcessorProviders = listOf(RouteSymbolProcessorProvider())
            kspArgs["routerModuleId"] = "Demo"
            inheritClassPath = true
        }
        val result = compilation.compile()
        val generated = File(compilation.kspSourcesDir, "kotlin")
            .walkTopDown().firstOrNull { it.name == "Router_Demo_Registry.kt" }
        assertTrue("应生成 Router_Demo_Registry.kt", generated != null)
        val text = generated!!.readText()
        assertTrue(text.contains("app://live/room"))
        assertTrue(text.contains("com.deep.foresight.router.core.RouteRegistry"))
    }

    private fun stubAnnotation() = SourceFile.kotlin(
        "RouteAnno.kt",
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
        """.trimIndent()
    )
}
```

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-ksp:test --tests "*.RouteProcessorTest"`
Expected: FAIL（未生成文件）

- [ ] **Step 3: 写实现，替换 `RouteSymbolProcessor.kt`**

```kotlin
package com.deep.foresight.router.ksp

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import java.io.OutputStreamWriter

class RouteSymbolProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val options: Map<String, String>
) : SymbolProcessor {

    private data class Item(val pattern: String, val className: String, val type: String)

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val symbols = resolver
            .getSymbolsWithAnnotation("com.deep.foresight.router.annotation.Route")
            .filterIsInstance<KSClassDeclaration>()
            .toList()
        if (symbols.isEmpty()) return emptyList()

        val items = symbols.mapNotNull { decl ->
            val ann = decl.annotations.firstOrNull { it.shortName.asString() == "Route" } ?: return@mapNotNull null
            val path = ann.arguments.firstOrNull { it.name?.asString() == "path" }?.value as? String
                ?: return@mapNotNull null
            val fqn = decl.qualifiedName?.asString() ?: return@mapNotNull null
            Item(path, fqn, inferType(decl))
        }
        if (items.isEmpty()) return emptyList()

        val moduleId = options["routerModuleId"] ?: "App"
        val className = "Router_${moduleId}_Registry"
        val pkg = "com.deep.foresight.router.generated"

        codeGenerator.createNewFile(Dependencies(false), pkg, className, "kt").use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { w ->
                w.write("package $pkg\n\n")
                w.write("import com.deep.foresight.router.core.RouteEntry\n")
                w.write("import com.deep.foresight.router.core.RouteRegistry\n")
                w.write("import com.deep.foresight.router.core.RouteType\n\n")
                w.write("class $className : RouteRegistry {\n")
                w.write("    override fun routes(): List<RouteEntry> = listOf(\n")
                items.forEach { item ->
                    w.write("        RouteEntry(\"${item.pattern}\", RouteType.${item.type}, \"${item.className}\"),\n")
                }
                w.write("    )\n")
                w.write("}\n")
            }
        }

        codeGenerator.createNewFileByPath(
            Dependencies(false),
            "META-INF/services/com.deep.foresight.router.core.RouteRegistry",
            ""
        ).use { os ->
            OutputStreamWriter(os, Charsets.UTF_8).use { it.write("$pkg.$className\n") }
        }

        return emptyList()
    }

    private fun inferType(decl: KSClassDeclaration): String {
        val supers = decl.superTypes
            .mapNotNull { it.resolve().declaration.qualifiedName?.asString() }
            .toList()
        return when {
            supers.any { it.contains("Activity") } -> "ACTIVITY"
            supers.any { it.contains("Fragment") } -> "FRAGMENT"
            else -> "PROVIDER"
        }
    }
}
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-ksp:test --tests "*.RouteProcessorTest"`
Expected: PASS

> 若 kctfork 在 KSP2 下报错，在测试 `KotlinCompilation` 加 `languageVersion = "2.0"` 或在 `gradle.properties` 的消费方启用 `ksp.useKSP2=true` 不影响此单测；kctfork 0.7.0 默认走 KSP1 引擎即可通过。

- [ ] **Step 5: Commit**

```bash
git add router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt \
        router/router-ksp/src/test/java/com/deep/foresight/router/ksp/RouteProcessorTest.kt
git commit -m "feat(router): generate RouteRegistry + service file via KSP

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Phase 3 — 分发 + 适配器（Android，Robolectric）

### Task 12: TopActivityTracker

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/internal/TopActivityTracker.kt`

- [ ] **Step 1: 写实现 `TopActivityTracker.kt`**

```kotlin
package com.deep.foresight.router.internal

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference

object TopActivityTracker : Application.ActivityLifecycleCallbacks {
    private var topRef: WeakReference<Activity>? = null
    val top: Activity? get() = topRef?.get()

    fun install(app: Application) {
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityResumed(activity: Activity) { topRef = WeakReference(activity) }
    override fun onActivityPaused(activity: Activity) {
        if (topRef?.get() === activity) topRef = null
    }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
```

- [ ] **Step 2: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/internal/TopActivityTracker.kt
git commit -m "feat(router): track top activity via lifecycle callbacks

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 13: 适配器接口 + NavOptions + ActivityAdapter

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/NavOptions.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/RouteAdapter.kt`
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/ActivityAdapter.kt`

- [ ] **Step 1: 写 `NavOptions.kt`**

```kotlin
package com.deep.foresight.router.adapter

import android.os.Bundle

class NavOptions(
    val flags: Int = 0,
    val extras: Bundle = Bundle()
)
```

- [ ] **Step 2: 写 `RouteAdapter.kt`**

```kotlin
package com.deep.foresight.router.adapter

import android.content.Context
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest

/** 把一条匹配到的路由落地到具体 UI；返回 true 表示已处理。 */
interface RouteAdapter {
    fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean
}
```

- [ ] **Step 3: 写 `ActivityAdapter.kt`**

```kotlin
package com.deep.foresight.router.adapter

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

class ActivityAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val target = Class.forName(entry.className)
        val ctx = context ?: TopActivityTracker.top ?: return false
        val intent = Intent(ctx, target).apply {
            request.query.forEach { (k, v) -> putExtra(k, v) }
            request.pathParams.forEach { (k, v) -> putExtra(k, v) }
            putExtras(options.extras)
            if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (options.flags != 0) addFlags(options.flags)
        }
        ctx.startActivity(intent)
        return true
    }
}
```

- [ ] **Step 4: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/adapter/NavOptions.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/adapter/RouteAdapter.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/adapter/ActivityAdapter.kt
git commit -m "feat(router): add adapter interface and ActivityAdapter

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 14: FragmentAdapter（简单容器替换）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/adapter/FragmentAdapter.kt`

> Plan 1 提供「把目标 Fragment 加到由 `options.extras` 指定的容器 id」这一最基础能力；NavHost/图内跳转在 Plan 2（Compose 桥）覆盖。

- [ ] **Step 1: 写实现 `FragmentAdapter.kt`**

```kotlin
package com.deep.foresight.router.adapter

import android.content.Context
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.deep.foresight.router.core.RouteEntry
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.internal.TopActivityTracker

/** options.extras 里放 int 键 "router_container_id" 指定容器；缺省返回 false。 */
class FragmentAdapter : RouteAdapter {
    override fun dispatch(context: Context?, request: RouteRequest, entry: RouteEntry, options: NavOptions): Boolean {
        val activity = (context as? FragmentActivity) ?: (TopActivityTracker.top as? FragmentActivity) ?: return false
        val containerId = options.extras.getInt(KEY_CONTAINER_ID, 0)
        if (containerId == 0) return false
        val fragment = (Class.forName(entry.className).getDeclaredConstructor().newInstance() as Fragment).apply {
            arguments = options.extras
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(containerId, fragment)
            .commitAllowingStateLoss()
        return true
    }

    companion object { const val KEY_CONTAINER_ID = "router_container_id" }
}
```

- [ ] **Step 2: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/adapter/FragmentAdapter.kt
git commit -m "feat(router): add basic FragmentAdapter

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 15: Dispatcher（匹配 → 拦截器链 → 主线程分发）

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt`

- [ ] **Step 1: 写实现 `Dispatcher.kt`**

```kotlin
package com.deep.foresight.router

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.adapter.RouteAdapter
import com.deep.foresight.router.core.RealInterceptorChain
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
    private val globalInterceptors: List<RouteInterceptor>
) {
    suspend fun dispatch(context: Context?, request: RouteRequest, options: NavOptions): RouteResult {
        val match = table.match(request.routeKey) ?: return RouteResult.NotFound
        val withParams = request.withPathParams(match.pathParams)
        val interceptors = globalInterceptors.sortedBy { it.priority }

        val chain = RealInterceptorChain(interceptors, 0, withParams) { req ->
            val adapter = adapters[match.entry.type]
                ?: return@RealInterceptorChain RouteResult.Failure(
                    IllegalStateException("无适配器: ${match.entry.type}")
                )
            withContext(Dispatchers.Main) {
                if (adapter.dispatch(context, req, match.entry, options)) {
                    RouteResult.Success(req, match.entry)
                } else {
                    RouteResult.Failure(IllegalStateException("分发失败: ${match.entry.className}"))
                }
            }
        }
        return chain.proceed(withParams)
    }
}
```

- [ ] **Step 2: 编译校验**

Run: `./gradlew :router:router-runtime:compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/Dispatcher.kt
git commit -m "feat(router): add Dispatcher wiring table/interceptors/adapters

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 16: XbotRouter 门面 + Robolectric 端到端测试

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/XbotRouterRobolectricTest.kt`

- [ ] **Step 1: 写失败测试 `XbotRouterRobolectricTest.kt`**

```kotlin
package com.deep.foresight.router

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class RouteHostActivity : Activity()
class RouteTargetActivity : Activity()

@RunWith(RobolectricTestRunner::class)
class XbotRouterRobolectricTest {
    @Test fun routes_to_registered_activity_via_dsl() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://demo/target", RouteTargetActivity::class.java)

        val host = Robolectric.buildActivity(RouteHostActivity::class.java).setup().get()

        XbotRouter.routeBlocking("app://demo/target?id=9", host)

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals(RouteTargetActivity::class.java.name, started.component?.className)
        assertEquals("9", started.getStringExtra("id"))
    }
}
```

> 纯 `android.app.Activity` 无需 AppCompat 主题，避免 Robolectric `setup()` 报主题缺失；`RuntimeEnvironment.getApplication()` 免引 `androidx.test.core`。

- [ ] **Step 2: 跑测试确认失败**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.XbotRouterRobolectricTest"`
Expected: FAIL（XbotRouter 未定义）

- [ ] **Step 3: 写实现 `XbotRouter.kt`**（`routeBlocking` 供测试与同步场景；生产用 `route().navigation()`）

```kotlin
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
```

- [ ] **Step 4: 跑测试确认通过**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "*.XbotRouterRobolectricTest"`
Expected: PASS

- [ ] **Step 5: 跑全部单测**

Run: `./gradlew :router:router-runtime:testDebugUnitTest`
Expected: PASS（所有 core + Robolectric 测试通过）

- [ ] **Step 6: Commit**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/XbotRouterRobolectricTest.kt
git commit -m "feat(router): add XbotRouter facade with end-to-end routing

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

### Task 17: 全量校验

- [ ] **Step 1: 全模块编译 + 测试**

Run: `./gradlew :router:router-annotations:assemble :router:router-ksp:test :router:router-runtime:testDebugUnitTest :router:router-compose:assembleDebug`
Expected: BUILD SUCCESSFUL，所有测试 PASS

- [ ] **Step 2: 确认现有模块未受影响**

Run: `./gradlew :app:assembleDebug :net:assembleDebug`
Expected: BUILD SUCCESSFUL（构建环境/版本未变）

- [ ] **Step 3: 最终 commit（如有未提交的收尾）**

```bash
git status
git add -A
git commit -m "chore(router): foundation phase complete

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>" || echo "nothing to commit"
```

---

## Plan 1 完成标准（DoD）

- 4 个模块全部存在、可编译；现有 `:app` / `:net` 等不受影响。
- 核心层（UriParser / RouteTable / 拦截器链 / ServiceLoader 聚合）有通过的 JVM 单测。
- KSP 能从 `@Route` 生成 `RouteRegistry` 实现 + `META-INF/services`（kctfork 单测通过）。
- `XbotRouter.init()` + DSL `register()` + `route().navigation()` 能把 `app://...` 落到目标 Activity（Robolectric 单测通过）。
- 全程未修改 AGP/Kotlin/SDK 等现有版本；仅新增 KSP / kotlin-jvm 插件与若干测试依赖条目。

## 留给 Plan 2（扩展）

Provider 服务路由、`@Param` KSP 注入、单路由拦截器解析、降级/404 handler、`navigationForResult`（Activity Result API）、`RouterJsBridge`（H5→原生）、`RouterDeepLinkActivity`（外部深链）、`router-compose` 的 `NavGraphHost`/`RouterNavHost`/图内两级跳转、`:app` 四链路 Demo。

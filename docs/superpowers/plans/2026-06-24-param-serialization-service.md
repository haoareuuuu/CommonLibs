# @Param 复杂类型注入 + SerializationService Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让 `@Param` 注入支持 Parcelable / Serializable / 普通 POJO（JSON）三类复杂类型，并提供对称的 `Navigation.withObject`，序列化交给业务方注入的 `SerializationService`。

**Architecture:** router-runtime 新增零依赖的 `SerializationService` 接口，`XbotRouter` 通过 setter 持有实例并暴露 public `deserializeParam` 给生成代码（跨模块不能用 internal）。`Navigation.withObject` 用该 service 把对象序列化为 JSON 存入 extras。router-ksp 的 `RouteSymbolProcessor` 按字段类型的父类型分类，生成不同读取行。

**Tech Stack:** Kotlin、KSP（KSP2，`useKsp2()`）、JUnit4、Robolectric、kotlin-compile-testing（`com.tschuchort.compiletesting`）。

**Spec:** `docs/superpowers/specs/2026-06-24-param-serialization-service-design.md`

---

## File Structure

- **Create** `router/router-runtime/src/main/java/com/deep/foresight/router/core/SerializationService.kt`
  — 零依赖序列化接口（`parseObject` + `toJson`）。
- **Modify** `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
  — 加 `serializationService` 字段、`setSerializationService`、public `deserializeParam`、`Navigation.withObject`。
- **Modify** `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`
  — `readerLine` 重构为按 `KSType` 分类（基础 / Parcelable / Serializable / POJO）。
- **Modify (test)** `router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt`
  — POJO 注入 + 无 service 容错。
- **Create (test)** `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationWithObjectTest.kt`
  — `withObject` 序列化往返 + 无 service fail-fast。
- **Modify (test)** `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt`
  — 三类复杂字段生成正确读取行。

---

## Task 1: SerializationService 接口 + XbotRouter 注册 + 运行时 POJO 注入契约

**Files:**
- Create: `router/router-runtime/src/main/java/com/deep/foresight/router/core/SerializationService.kt`
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt`

- [ ] **Step 1: 创建 SerializationService 接口**

创建 `router/router-runtime/src/main/java/com/deep/foresight/router/core/SerializationService.kt`：

```kotlin
package com.deep.foresight.router.core

/**
 * 序列化服务：由业务方提供实现（如 Gson 封装），router 自身不依赖任何 JSON 库。
 * 用于 @Param 普通 POJO 字段的注入反序列化，以及 Navigation.withObject 的序列化。
 */
interface SerializationService {
    /** JSON 反序列化为对象；失败或不支持时返回 null。 */
    fun <T> parseObject(json: String, clazz: Class<T>): T?

    /** 对象序列化为 JSON 字符串。 */
    fun toJson(instance: Any): String
}
```

- [ ] **Step 2: 写失败测试（运行时 POJO 注入 + 无 service 容错）**

编辑 `router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt`，
在文件顶部 import 区补充 `import org.junit.Assert.assertNull` 和
`import com.deep.foresight.router.core.SerializationService`，
并在现有 `InjectTarget_ParamInjector` 之后、`ParamInjectRuntimeTest` 类之前加入以下声明：

```kotlin
data class Profile(val nick: String, val age: Int)

class ProfileTarget {
    @JvmField var profile: Profile? = null
}

// 模拟 KSP 生成物：POJO 字段走 deserializeParam
class ProfileTarget_ParamInjector : ParamInjector {
    override fun inject(target: Any, extras: Bundle?) {
        if (extras == null) return
        val t = target as ProfileTarget
        extras.getString("profile")?.let { j ->
            XbotRouter.deserializeParam(j, Profile::class.java)?.let { t.profile = it }
        }
    }
}

// 约定 JSON 形如 "nick|age"，避免在测试里引 Gson
class FakeSerializationService : SerializationService {
    @Suppress("UNCHECKED_CAST")
    override fun <T> parseObject(json: String, clazz: Class<T>): T? {
        val parts = json.split("|")
        return Profile(parts[0], parts[1].toInt()) as T
    }
    override fun toJson(instance: Any): String {
        val p = instance as Profile
        return "${p.nick}|${p.age}"
    }
}
```

在 `ParamInjectRuntimeTest` 类内部追加两个测试方法：

```kotlin
@Test fun injects_pojo_via_serialization_service() {
    XbotRouter.setSerializationService(FakeSerializationService())
    val target = ProfileTarget()
    val extras = Bundle().apply { putString("profile", "Ada|30") }
    XbotRouter.injectFrom(target, extras)
    assertEquals(Profile("Ada", 30), target.profile)
}

@Test fun pojo_injection_skips_when_no_service() {
    XbotRouter.setSerializationService(null)
    val target = ProfileTarget()
    val extras = Bundle().apply { putString("profile", "Ada|30") }
    XbotRouter.injectFrom(target, extras)
    assertNull(target.profile)
}
```

- [ ] **Step 3: 运行测试，确认编译失败（红）**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "com.deep.foresight.router.ParamInjectRuntimeTest"`
Expected: 编译失败，提示 `setSerializationService` / `deserializeParam` 未解析。

- [ ] **Step 4: 在 XbotRouter 加字段 + setter + deserializeParam**

编辑 `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`：

在 import 区加入：
```kotlin
import com.deep.foresight.router.core.SerializationService
```

在 `private var notFoundHandler: NotFoundHandler? = null`（约 36 行）下一行加入字段：
```kotlin
@Volatile private var serializationService: SerializationService? = null
```

在 `setRemap` 方法（约 60 行）之后加入：
```kotlin
/** 注册（或传 null 注销）序列化服务，用于 @Param 复杂类型注入与 withObject。 */
fun setSerializationService(svc: SerializationService?) { serializationService = svc }

/** 供生成的 ParamInjector 调用：JSON→对象；未注册 service 或失败返回 null。 */
fun <T> deserializeParam(json: String, clazz: Class<T>): T? =
    serializationService?.parseObject(json, clazz)
```

- [ ] **Step 5: 运行测试，确认通过（绿）**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "com.deep.foresight.router.ParamInjectRuntimeTest"`
Expected: PASS（3 个测试全绿）。

- [ ] **Step 6: 提交**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/core/SerializationService.kt \
        router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/ParamInjectRuntimeTest.kt
git commit -m "feat(router): SerializationService + deserializeParam for @Param POJO injection

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 2: Navigation.withObject（发送侧）

**Files:**
- Modify: `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt:107-117`
- Test: `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationWithObjectTest.kt`

- [ ] **Step 1: 写失败测试**

创建 `router/router-runtime/src/test/java/com/deep/foresight/router/NavigationWithObjectTest.kt`：

```kotlin
package com.deep.foresight.router

import android.app.Activity
import com.deep.foresight.router.core.SerializationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ObjHostActivity : Activity()
class ObjTargetActivity : Activity()
data class ObjUser(val name: String)

class WithObjFakeService : SerializationService {
    override fun <T> parseObject(json: String, clazz: Class<T>): T? = null
    override fun toJson(instance: Any): String = (instance as ObjUser).name
}

@RunWith(RobolectricTestRunner::class)
class NavigationWithObjectTest {
    @Test fun withObject_serializes_into_extras_string() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.setSerializationService(WithObjFakeService())
        XbotRouter.register("app://demo/obj", ObjTargetActivity::class.java)
        val host = Robolectric.buildActivity(ObjHostActivity::class.java).setup().get()

        XbotRouter.route("app://demo/obj")
            .withObject("user", ObjUser("Ada"))
            .navigation(host)
        shadowOf(host.mainLooper).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals("Ada", started.getStringExtra("user"))
    }

    @Test fun withObject_throws_when_no_service() {
        XbotRouter.setSerializationService(null)
        try {
            XbotRouter.route("app://demo/obj").withObject("user", ObjUser("Ada"))
            fail("应抛 IllegalStateException")
        } catch (e: IllegalStateException) {
            // 预期
        }
    }
}
```

- [ ] **Step 2: 运行测试，确认编译失败（红）**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "com.deep.foresight.router.NavigationWithObjectTest"`
Expected: 编译失败，提示 `withObject` 未解析。

- [ ] **Step 3: 在 Navigation 加 withObject**

编辑 `router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt`，
在 `withBundle`（约 116 行）之后加入：

```kotlin
fun withObject(key: String, value: Any) = apply {
    // Navigation 是 XbotRouter object 的内部类，可直接读私有 serializationService。
    val svc = serializationService
        ?: error("SerializationService 未注册，无法 withObject(\"$key\")")
    extras.putString(key, svc.toJson(value))
}
```

- [ ] **Step 4: 运行测试，确认通过（绿）**

Run: `./gradlew :router:router-runtime:testDebugUnitTest --tests "com.deep.foresight.router.NavigationWithObjectTest"`
Expected: PASS（2 个测试全绿）。

- [ ] **Step 5: 提交**

```bash
git add router/router-runtime/src/main/java/com/deep/foresight/router/XbotRouter.kt \
        router/router-runtime/src/test/java/com/deep/foresight/router/NavigationWithObjectTest.kt
git commit -m "feat(router): Navigation.withObject serializes via SerializationService

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 3: KSP 生成器复杂类型分类

**Files:**
- Modify: `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt:135-177`
- Test: `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt`

- [ ] **Step 1: 写失败测试**

编辑 `router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt`，
在 `ParamInjectorProcessorTest` 类内追加一个测试方法（注意要把 `android.os.Parcelable`
作为 stub source 传入，因为 router-ksp 是纯 JVM 测试、classpath 上没有 android.jar）：

```kotlin
@Test fun generates_complex_type_readers() {
    val src = SourceFile.kotlin(
        "Full.kt",
        """
        package demo
        import com.deep.foresight.router.annotation.Route
        import com.deep.foresight.router.annotation.Param
        class Addr(val city: String) : android.os.Parcelable
        class Meta(val k: String) : java.io.Serializable
        class Profile(val nick: String)
        @Route("app://user/full")
        class FullActivity {
            @JvmField @Param var addr: Addr? = null
            @JvmField @Param var meta: Meta? = null
            @JvmField @Param var profile: Profile? = null
        }
        """.trimIndent()
    )
    val compilation = com.tschuchort.compiletesting.KotlinCompilation().apply {
        sources = listOf(src, stubAnnotations(), stubParcelable())
        useKsp2()
        symbolProcessorProviders = mutableListOf(RouteSymbolProcessorProvider())
        inheritClassPath = true
    }
    compilation.compile()
    val gen = File(compilation.kspSourcesDir, "kotlin")
        .walkTopDown().firstOrNull { it.name == "FullActivity_ParamInjector.kt" }
    assertTrue("应生成 FullActivity_ParamInjector.kt", gen != null)
    val text = gen!!.readText()
    assertTrue("Parcelable 分支", text.contains("getParcelable<demo.Addr>(\"addr\")"))
    assertTrue("Serializable 分支", text.contains("getSerializable(\"meta\") as? demo.Meta"))
    assertTrue("POJO 分支", text.contains("deserializeParam(j, demo.Profile::class.java)"))
}

private fun stubParcelable() = SourceFile.kotlin(
    "AndroidStub.kt",
    """
    package android.os
    interface Parcelable
    """.trimIndent()
)
```

- [ ] **Step 2: 运行测试，确认失败（红）**

Run: `./gradlew :router:router-ksp:test --tests "com.deep.foresight.router.ksp.ParamInjectorProcessorTest"`
Expected: `generates_complex_type_readers` FAIL —— 现有生成器对非基础类型输出
`// 不支持的类型 ...`，三个 `contains` 断言不满足。

- [ ] **Step 3: 重构 readerLine 为按 KSType 分类**

编辑 `router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt`。

在 import 区加入：
```kotlin
import com.google.devtools.ksp.getAllSuperTypes
```
（`KSType`、`KSClassDeclaration` 已在现有 import 中。）

在 `writeParamInjectors` 里，把现在的：
```kotlin
val typeName = p.type.resolve().declaration.simpleName.asString()
w.write(readerLine(field, key, typeName))
```
改为：
```kotlin
w.write(readerLine(field, key, p.type.resolve()))
```

把现有的 `readerLine(field, key, typeName)` 整个函数替换为下面两个函数：
```kotlin
private fun readerLine(field: String, key: String, type: KSType): String {
    val decl = type.declaration
    basicReaderLine(field, key, decl.simpleName.asString())?.let { return it }
    val fqn = decl.qualifiedName?.asString() ?: decl.simpleName.asString()
    val supers: Set<String> = (decl as? KSClassDeclaration)
        ?.getAllSuperTypes()
        ?.mapNotNull { it.declaration.qualifiedName?.asString() }
        ?.toSet()
        ?: emptySet()
    return when {
        "android.os.Parcelable" in supers ->
            "        (extras.getParcelable<$fqn>(\"$key\"))?.let { t.$field = it }\n"
        "java.io.Serializable" in supers ->
            "        (extras.getSerializable(\"$key\") as? $fqn)?.let { t.$field = it }\n"
        else ->
            "        extras.getString(\"$key\")?.let { j -> com.deep.foresight.router.XbotRouter.deserializeParam(j, $fqn::class.java)?.let { t.$field = it } }\n"
    }
}

private fun basicReaderLine(field: String, key: String, typeName: String): String? = when (typeName) {
    "String" -> "        extras.getString(\"$key\")?.let { t.$field = it }\n"
    "Int" -> "        t.$field = extras.getInt(\"$key\", t.$field)\n"
    "Long" -> "        t.$field = extras.getLong(\"$key\", t.$field)\n"
    "Boolean" -> "        t.$field = extras.getBoolean(\"$key\", t.$field)\n"
    "Float" -> "        t.$field = extras.getFloat(\"$key\", t.$field)\n"
    "Double" -> "        t.$field = extras.getDouble(\"$key\", t.$field)\n"
    else -> null
}
```

说明：基础类型先判（顺序很重要 —— `String` 也实现 `Serializable`，必须先命中基础分支）；
之后按 `getAllSuperTypes` 判 Parcelable / Serializable；其余按 POJO 走 `deserializeParam`。
生成代码全部用全限定名引用，不需要给目标类所在包新增 import。

- [ ] **Step 4: 运行测试，确认通过（绿）**

Run: `./gradlew :router:router-ksp:test --tests "com.deep.foresight.router.ksp.ParamInjectorProcessorTest"`
Expected: PASS（含原有 `generates_param_injector` 与新增 `generates_complex_type_readers`）。

- [ ] **Step 5: 提交**

```bash
git add router/router-ksp/src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt \
        router/router-ksp/src/test/java/com/deep/foresight/router/ksp/ParamInjectorProcessorTest.kt
git commit -m "feat(router-ksp): @Param injects Parcelable/Serializable/POJO complex types

Co-Authored-By: Claude Opus 4.8 <noreply@anthropic.com>"
```

---

## Task 4: 全量回归

- [ ] **Step 1: 跑 router 全模块测试**

Run: `./gradlew :router:router-ksp:test :router:router-runtime:testDebugUnitTest`
Expected: 全绿，无回归（含 `ParamInjectorProcessorTest`、`ParamInjectRuntimeTest`、`NavigationWithObjectTest`、`NavigationExtrasTest` 等）。

- [ ] **Step 2: 若有失败按 systematic-debugging 处理**

不要为了让测试通过而弱化断言；定位真实原因后修复。

---

## Notes / 已知边界

- 不支持泛型容器（`List<Foo>` 等）；这类字段会落入 POJO 分支并以 `Foo::class.java` 反序列化，
  对泛型不正确 —— 文档已在 spec 标为非目标，需要时再加 `TypeToken` 方案。
- `Bundle.getParcelable<T>(key)` 在 API 33+ 标记为 deprecated，仅产生告警、可正常编译运行；
  本次不引入 `getParcelable(key, clazz)` 新重载以兼容低 minSdk。
- `Char`/`Short`/`Byte` 等未列入基础类型表，会落入 POJO 分支（与改动前同样不被支持），超出本次范围。

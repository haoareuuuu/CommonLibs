# XbotRouter

XbotGo 自建的通用 Android URL 路由库。统一 `scheme://host/path?query` 路由表，KSP 注解自动注册 + DSL 兜底，桥接 AndroidX Navigation 而非替代它，同时支持 Activity / Fragment / Compose / Provider 服务、H5 打通与外部深链。

## 能力一览

| 分类 | 能力 |
|---|---|
| 核心 | URL 路由表（含路径参数 `/{id}`）· KSP 注解自动注册 · DSL 手动注册兜底 · 跨模块 ServiceLoader 聚合 |
| 目的地 | Activity · Fragment · Compose（Navigation 图内/跨 Activity 两级跳转）· Provider 无 UI 服务 |
| 扩展 | 协程拦截器（全局 / 单路由）· `@Param` 参数注入（基础类型 + Parcelable/Serializable + 普通 POJO 自动 JSON 反序列化）· 可插拔适配器 |
| 健壮/动态 | 全局 404 · per-route fallback · 服务端下发重映射/禁用表 · 按 group 懒加载 |
| 接入面 | H5→原生 JSBridge · 外部深链中转页 · 结果回调（Activity Result API） |

## 模块

| 模块 | 说明 | 接入方依赖 |
|---|---|---|
| `:router:router-annotations` | `@Route` / `@Param` / `@Interceptor` | 由 router-runtime 传递，一般无需直接依赖 |
| `:router:router-ksp` | KSP 处理器（仅编译期） | `ksp(...)` |
| `:router:router-runtime` | 核心 + 门面 `XbotRouter` + 适配器 + H5/深链/结果回调 | `implementation(...)` |
| `:router:router-compose` | Compose/Navigation 两级跳转桥（可选） | 用 Compose 时 `implementation(...)` |

包名统一 `com.deep.foresight.router`。

---

## 接入配置（重要 · AGP 9 限定）

本工程是 **AGP 9.1.0 内置 Kotlin（实际 Kotlin 2.2.10）**。在任何**使用 KSP 注解**的安卓模块里，需要以下配置，否则 KSP 生成的 `META-INF/services` 不会被打包、`ServiceLoader` 运行时发现不到路由。

**1. 根 `gradle.properties`（一次性）**

```properties
# 放开 AGP 9 内置 Kotlin 对 KSP 用 kotlin.sourceSets 的限制（google/ksp#2729）
android.disallowKotlinSourceSets=false
```

**2. 消费模块 `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application) // 或 android.library
    alias(libs.plugins.ksp)
}

android {
    // 把 KSP 生成的资源按变体接进 java 资源，确保 META-INF/services 被打包/上 classpath
    listOf("debug", "release").forEach { variant ->
        sourceSets.named(variant) {
            resources.srcDir("build/generated/ksp/$variant/resources")
        }
    }
}

dependencies {
    implementation(project(":router:router-runtime"))
    ksp(project(":router:router-ksp"))
    // 用 Compose 时：
    implementation(project(":router:router-compose"))
}
```

> KSP 版本须对齐 AGP 内置 Kotlin（`ksp = "2.2.10-2.0.2"`）。`kotlin-android` 插件在 AGP 9 内置 Kotlin 下不能显式 apply；compose-compiler 插件可共存。

---

## 快速开始

**1. 初始化（Application）**

```kotlin
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        XbotRouter.init(this)        // ServiceLoader 聚合各模块 KSP 生成的路由表
        XbotComposeRouter.install()  // 用 Compose 时接入 ComposeAdapter
    }
}
```

**2. 标注目标**

```kotlin
@Route("app://user/profile")
class ProfileActivity : AppCompatActivity() {
    @JvmField @Param("id") var userId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        XbotRouter.inject(this)      // 把 intent extras 注入 @Param 字段
    }
}
```

**3. 发起路由**

```kotlin
XbotRouter.route("app://user/profile?id=42").navigation()
XbotRouter.route("app://user/profile?id=42")
    .withFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    .navigation(context)
```

---

## 用法

### 复杂对象传递（`@Param` 自动反序列化 + SerializationService）

`@Param` 不止支持基础类型，复杂类型按下表自动注入。普通 POJO 经一个**业务方提供**的 `SerializationService` 做 JSON 互转（router 自身零 JSON 依赖）。

| 字段类型 | 发送侧 | 接收侧（`@Param` 自动注入） |
|---|---|---|
| `Int/Long/Boolean/Float/Double/String` | `withInt/withString/...` | 直接读 extras |
| `Parcelable` | `withParcelable` | `getParcelable`（原生传递） |
| `Serializable` | `withSerializable` | `getSerializable`（原生传递） |
| 普通 POJO | `withObject` | `getString` → `SerializationService.parseObject` 反序列化 |

```kotlin
// 1. App 启动时注册序列化实现（如 Gson 封装；接口在 com.deep.foresight.router.core）
class GsonSerializationService(private val gson: Gson = Gson()) : SerializationService {
    override fun <T> parseObject(json: String, clazz: Class<T>): T? =
        runCatching { gson.fromJson(json, clazz) }.getOrNull()   // 失败返回 null
    override fun toJson(instance: Any): String = gson.toJson(instance)
}
XbotRouter.setSerializationService(GsonSerializationService())

// 2. 发送侧：withObject 把对象序列化进 extras（未注册 service 抛 IllegalStateException）
data class User(val name: String, val tags: List<String>)
XbotRouter.route("app://demo/object")
    .withObject("user", User("Ada", listOf("vip")))
    .navigation(context)

// 3. 接收侧：@Param POJO 字段自动反序列化注入
@Route("app://demo/object")
class ObjectActivity : AppCompatActivity() {
    @JvmField @Param("user") var user: User? = null
    override fun onCreate(s: Bundle?) { super.onCreate(s); XbotRouter.inject(this) }
}
```

> 注入侧软失败（service 未注册或解析失败时保留字段默认值，不崩溃）；发送侧 `withObject` 硬失败（未注册 service 直接抛异常，尽早暴露配置问题）。
> **限制**：字段本身是泛型容器（如 `var tags: List<Foo>`）暂不支持——会按裸 `List::class.java` 反序列化丢失元素类型；这类需自行手动取参。POJO 内部嵌套的泛型字段（如上例 `User.tags`）不受影响，能整体还原。

### 求结果跳转（Activity Result API）

```kotlin
XbotRouter.route("app://pay/checkout?amount=100")
    .navigationForResult(activity) { resultCode, data ->
        if (resultCode == Activity.RESULT_OK) { /* ... */ }
    }
```

### Provider 服务路由（跨模块解耦）

```kotlin
@Route("app://service/user")
class UserServiceImpl : IUserService { /* ... */ }

val user: IUserService? = XbotRouter.service("app://service/user")
```

### 拦截器（协程；登录/权限/AB/埋点）

```kotlin
@Interceptor(priority = 10)              // 全局；priority 越小越先执行
class LoginInterceptor : RouteInterceptor {
    override suspend fun intercept(chain: RouteInterceptor.Chain): RouteResult {
        if (!loggedIn()) return RouteResult.Intercepted("need login")
        return chain.proceed(chain.request)
    }
}

// 单路由拦截器
@Route("app://vip/center", interceptors = [VipInterceptor::class])
class VipActivity : Activity()

// 运行期加全局拦截器
XbotRouter.addInterceptor(LoginInterceptor())
```

### 降级 / 404 / 动态重映射

```kotlin
// 单路由 fallback：分发失败时自动跳降级路由
@Route("app://live/room", fallback = "app://web?url=...")
class RoomActivity : Activity()

// 全局 not-found
XbotRouter.setNotFoundHandler { req -> openWeb(req.uri) }

// 服务端下发重映射 / 禁用（动态化降级）
XbotRouter.setRemap(mapOf(
    "app://buggy/page" to "app://web?url=...",  // 临时改跳 H5
    "app://blocked"    to null                  // 禁用：当作未匹配
))
```

### H5 → 原生

```kotlin
// 方式一：JS 接口。H5 调 window.XbotRouter.route("app://...")
webView.addJavascriptInterface(RouterJsBridge(), RouterJsBridge.DEFAULT_JS_NAME)

// 方式二：拦截 scheme
webView.webViewClient = object : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean =
        RouterJsBridge().handleUrl(req.url.toString())   // 命中本 scheme 才消费
}
```

### 外部深链（浏览器 / 扫码 / Push / AppLink）

接入方在自己 manifest 给 `RouterDeepLinkActivity`（或其子类）配 intent-filter，它解析 `intent.data` → 路由 → 结束自身。

```xml
<activity android:name="com.deep.foresight.router.deeplink.RouterDeepLinkActivity"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="app" />
    </intent-filter>
</activity>
```

### Compose（单 Activity + Navigation Compose / 混合架构）

宿主 Activity 持有 `NavControllerHost`（实现 `NavGraphHost`），用 `RouterNavHost` 包裹 NavHost 自动注册 NavController：

```kotlin
class MainActivity : ComponentActivity() {
    private val navHost = NavControllerHost()
    // 让 ComposeAdapter 能找到本宿主：常见做法是栈顶宿主实现 NavGraphHost
    // （可让 Activity 实现 NavGraphHost 并委托给 navHost）

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RouterNavHost(host = navHost, startDestination = "home") {
                composable("home") { HomeScreen() }
                composable("room") { RoomScreen() }
            }
        }
    }
}

// Compose 目标声明宿主 + 图内 route
@Route(path = "app://live/room", host = MainActivity::class, graphRoute = "room")
@Composable fun RoomScreen() { /* ... */ }
```

分发规则：栈顶就是宿主 → `navController.navigate(graphRoute)`（图内跳转）；否则起宿主 Activity 并带上 deep link uri（宿主 `onCreate` 读取后自行入图）。

---

## 发布与引用（Maven）

四个模块均已接入 `maven-publish`，发布到内网 Nexus（含 sources jar），坐标 `com.deep.foresight.common:<artifact>:1.0.0`：

| artifactId | 类型 | 引用方式 |
|---|---|---|
| `router-annotations` | jar | 由 runtime 传递，一般无需直接依赖 |
| `router-ksp` | jar | `ksp(...)` |
| `router-runtime` | aar | `implementation(...)` |
| `router-compose` | aar | 用 Compose 时 `implementation(...)` |

外部工程从 Nexus 引用（替代 `project(...)`）：

```kotlin
repositories {
    maven {
        url = uri("https://nexus.xbotgo.cn/repository/maven-releases/")
        isAllowInsecureProtocol = true
    }
}
dependencies {
    implementation("com.deep.foresight.common:router-runtime:1.0.0")
    ksp("com.deep.foresight.common:router-ksp:1.0.0")
    implementation("com.deep.foresight.common:router-compose:1.0.0") // 可选
}
```

发布（按模块）：`./gradlew :router:router-runtime:publish`；本地验证不上传：`...:publishToMavenLocal`。

## 设计与计划

- 设计 spec：`docs/superpowers/specs/2026-06-2*-*.md`
- 实现计划（TDD）：`docs/superpowers/plans/2026-06-2*-xbotrouter-*.md`、`...-param-serialization-service.md`

## 测试

```bash
./gradlew :router:router-runtime:testDebugUnitTest \
          :router:router-ksp:test \
          :router:router-compose:testDebugUnitTest
```

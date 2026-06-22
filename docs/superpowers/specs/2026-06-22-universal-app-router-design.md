# 通用 App 路由库设计（自建薄层）

- 日期：2026-06-22
- 状态：设计待评审
- 适用工程：`common`（多模块通用库；新模块包名统一 `com.deep.foresight.*`，与 `:app` 的 `com.deep.foresight.common` 一致。注：旧 `:net` 模块用的是历史包名 `com.blink.net`，本库不沿用）

## 1. 背景与目标

现有开源路由（ARouter / WMRouter）基本停更，且都是 APT + 运行时 dex 扫描的老技术，没有 Compose / Navigation 支持。本工程是渐进式迁移中的混合架构：

- 主流程：单 Activity + Navigation Compose
- 独立模块（直播 / 拍摄）：各自起 Activity 壳，壳内再用 Navigation Compose 或直接渲染单个 Compose Screen
- 仍有大量传统 View / Fragment 页面

目标：自建一个**轻量、可控、零外部路由依赖**的通用路由库，满足：

1. 统一的 URL 路由（`scheme://host/path?query`），native / H5 / 外部深链共用一套表
2. 同时支持 Activity / Fragment / Compose(Navigation) / 无 UI 的 Provider 服务
3. 与 H5 打通（H5→原生）、支持外部深链（浏览器 / 扫码 / Push / AppLink）
4. 保留扩展能力（拦截器、服务路由、参数注入、降级 / 404）

核心设计原则：**不重造回退栈**。跨 Activity 用系统 Intent，图内跳转委托给 AndroidX `NavController`。路由库只做「URL → 目的地」的匹配与分发，与 Navigation 协作而非替代它。

## 2. 范围

**做（In scope）**

- URL 解析、匹配（含路径参数）、`RouteRequest` / `RouteEntry` 模型
- 两级跳转分发：跨 Activity（含深链入图） + 图内 `NavController` 跳转
- KSP 注解自动注册 + `ServiceLoader` 跨模块聚合 + DSL 手动注册兜底
- 拦截器链（协程）、Provider 服务路由、`@Param` 参数注入、结果回调、降级 / 404
- H5→原生 JS 入口（挂到接入方现有 WebView）
- 外部深链入口（解析 `Intent.data` → 路由）

**不做（Out of scope，YAGNI）**

- 不自带 WebView 容器页（接入方已有自己的 WebView）
- 不做「原生→打开 http 网页落到 WebView」的自动落地
- 不做通用 JS ↔ Native 方法调用桥（只做「H5 触发路由」）
- 不做运行时 dex 扫描

## 3. 约束

- **不修改现有编译环境**：AGP 9.1.0 / Kotlin 2.2.0 / compileSdk 35 / minSdk 24 / targetSdk 35 / JVM args 等现有配置一律不动。
- **保留版本号**：`gradle/libs.versions.toml` 现有条目原样不动；新依赖只新增条目。
- 允许新增 `com.google.devtools.ksp` Gradle 插件（版本对齐 Kotlin 2.2.0，形如 `2.2.0-2.0.x`），属新增、不改现有版本。

## 4. 总体架构与模块划分

三种入口统一收口到纯 Kotlin 核心，核心经「解析 → 匹配 → 拦截器 → 分发」四步，落地到可插拔适配器。注册来源在编译期 / 运行期喂给匹配表。

所有模块放在工程顶层的 `router/` 容器目录下（`router/` 本身不是 Gradle 模块，只作归类，Gradle 会自动创建空容器项目 `:router`）。

| 模块（Gradle path） | 目录 | 类型 | 依赖 | 职责 |
|---|---|---|---|---|
| `:router:router-annotations` | `router/router-annotations` | 纯 Kotlin/Java | 无 Android | `@Route` `@Param` `@Interceptor` 注解，给 KSP 与业务共用 |
| `:router:router-ksp` | `router/router-ksp` | KSP 处理器（仅编译期） | annotations | 扫描注解，生成各模块 `RouteRegistry` 实现 + `META-INF/services` 聚合入口 + 参数注入代码 |
| `:router:router-runtime` | `router/router-runtime` | Android Library（运行时，含公共门面 `XbotRouter`） | annotations | 核心（URL / 匹配 / 拦截器 / 注册表 / 分发）+ Activity / Fragment 适配器 + Provider + 深链入口 + JS 入口 + DSL 门面 |
| `:router:router-compose` | `router/router-compose` | Android Library（可选） | router-runtime + navigation-compose | Navigation-Compose 适配器（`RouterNavHost`、图内跳转桥）。不用 Compose 的接入方不依赖此模块 |

品牌 / 公共门面类名：`XbotRouter`（公司产品 XbotGo）。基础包名：`com.deep.foresight.router`（子包 `.annotation` `.ksp` `.core` `.adapter` `.provider` `.h5` `.deeplink` `.compose`）。核心逻辑放在 `com.deep.foresight.router.core` 包内、保持无 Android 依赖（纯 Kotlin），以便 JVM 单测。

## 5. URL 模型与 RouteRequest

统一格式：`scheme://host/path?query`，例：`app://live/room?id=123&from=push`。

`RouteRequest`（不可变）字段：

- `uri: String` / 解析出的 `scheme` `host` `path`
- `query: Map<String, String>`（自动解析的查询参数）
- `extras: Bundle`（运行期附加：传对象、flags、转场动画、requestCode 等）
- `options`（启动 flags / `ActivityOptions` / 动画）
- 可选回调（结果回调、拦截/降级回调）

构造走 Builder/DSL：
```kotlin
XbotRouter.route("app://live/room?id=123")
  .with("payload", obj)         // 附加对象
  .withFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
  .navigation(context)          // 触发；无返回值
```

## 6. 注册机制（KSP 为主 + DSL 兜底，零 dex 扫描）

- 业务在 Activity / Composable provider 函数 / Fragment / Provider 类上标 `@Route(...)`。
- `:router-ksp` 为**每个模块**生成一个 `RouteRegistry` 实现类（列出该模块所有路由），并写入 `META-INF/services/com.deep.foresight.router.core.RouteRegistry` 资源。
- 运行期 `XbotRouter.init(app)` 用 `ServiceLoader.load(RouteRegistry::class.java)` 收集全部模块注册表，合并进 `RouteTable`。**无需中心列表、模块间零直接依赖、不扫 dex、R8 友好。**
- 性能可选项：按 group（host 段）分表，首次访问该 group 才实例化对应 registry（启动更快）。
- DSL 兜底：`XbotRouter.register("app://web", WebActivity::class)`，用于动态路由、服务端下发的降级 / 重映射。

注解示例：
```kotlin
@Route("app://user/profile")
class ProfileActivity : AppCompatActivity() {
    @Param("id") var userId: String = ""        // KSP 生成注入
}

@Route(path = "app://live/room", host = LiveActivity::class, graphRoute = "room")
@Composable
fun RoomScreen(args: RoomArgs) { /* ... */ }

@Route("app://service/user")
class UserServiceImpl : IUserService
```

## 7. 匹配与 RouteEntry

- `RouteTable` 用 path 模板匹配：支持静态路径与路径参数 `/user/{id}`；优先精确匹配，再模式匹配。
- 命中得到 `RouteEntry`：
  - `type`: `ACTIVITY` | `FRAGMENT` | `COMPOSE` | `PROVIDER`
  - `target`: 目标 class / 工厂 / Composable 引用
  - 元数据：`hostActivity`（图内目标的宿主）、`graphRoute`（图内 route）、所需拦截器、是否需登录、降级 URL 等

## 8. 两级跳转分发（核心难点）

`Dispatcher` 按 `RouteEntry.type`：

- **ACTIVITY**：构造 Intent（注入 query 到 extras + flags/options）→ `startActivity`；需返回值走 Activity Result API。
- **COMPOSE / 图内目标**：注册时声明「宿主 Activity + 图内 route」。分发时：
  - 若**栈顶 Activity 就是宿主**且实现了 `NavGraphHost`（暴露 `NavController`）→ 直接 `navController.navigate(graphRoute, args)`（图内跳转）。
  - 否则 → `startActivity(宿主Activity)`，把目标 URI 放进 Intent；宿主在 `onCreate` 把 URI 交给自己的 `NavController` 落到正确起始目的地（跨 Activity 深链入图）。
- **FRAGMENT**：交给宿主的 `FragmentManager` / `NavHostFragment`，模型同上。
- **PROVIDER**：无 UI，返回服务实例。

支撑设施：

- 轻量 `ActivityLifecycleCallbacks` 维护「栈顶 Activity」弱引用，用于判断目标宿主是否在栈顶。
- 宿主 Activity 通过 `RouterNavHost`（Compose）/ 注册 API 把自己的 `NavController` 暴露给路由库。
- **桥接 Navigation，不替代**：图内跳转最终调用的是接入方真实的 `NavController`。

## 9. 扩展能力

- **拦截器**：全局 + 单路由，按 `priority` 排序；基于协程 `suspend`。可放行 / 重定向（返回新 `RouteRequest`，如未登录跳登录）/ 中止。典型：登录校验、权限、AB、埋点。
  ```kotlin
  @Interceptor(priority = 10)
  class LoginInterceptor : RouteInterceptor {
      override suspend fun intercept(chain: Chain): RouteResult { /* ... */ }
  }
  ```
- **Provider 服务路由**：`XbotRouter.service(IUserService::class)` 跨模块拿实例，解耦模块直接依赖。
- **参数自动注入**：`@Param("id")` → KSP 生成代码，从 Intent extras / nav args 类型安全取值。
- **结果回调**：`navigationForResult(activity) { result -> }`，基于 Activity Result API（不用废弃的 `startActivityForResult`）。
- **降级 / 404**：全局 not-found handler + 单路由 fallback + 可被服务端下发的「重映射 / 禁用表」（动态化钩子）。

## 10. H5 与深链入口

- **H5→原生 JS 入口**：`RouterJsBridge` 小桥，可挂到接入方现有 WebView（`@JavascriptInterface` 或拦截 `shouldOverrideUrlLoading` 的 scheme）。H5 调 `app://...` → 进同一套 `XbotRouter.route()`。只做路由，不做通用 JS↔Native 调用。
- **外部深链入口**：`RouterDeepLinkActivity`（或工具方法）解析进来的 `Intent.data`（浏览器 / 扫码 / Push / AppLink）→ `XbotRouter.route()`。AppLink/scheme 由接入方在自己 manifest 配置，库提供解析与分发。

## 11. 错误处理 / 线程 / 降级

- `XbotRouter.route()` 可在任意线程调用；UI 分发自动切主线程；拦截器跑在协程上。
- 匹配失败 → 全局 not-found handler；有 fallback 则跳 fallback；都没有则回调 error，不崩溃。
- 拦截器中止 / 重定向 → 通过 `RouteResult` 回调通知调用方。

## 12. 测试策略

- **核心层**（URL 解析、匹配、拦截器链、注册表合并）纯 Kotlin、无 Android 依赖 → 快速 JVM 单元测试（JUnit，已配）。
- **适配器层**用 Robolectric / instrumentation 测试。
- 提供可注入的 `Dispatcher` / `top-activity provider` 抽象，便于在测试中替身。

## 13. 公共 API 速览

```kotlin
XbotRouter.init(application)                                   // ServiceLoader 聚合注册表
XbotRouter.route("app://live/room?id=123").navigation(context)
XbotRouter.route(uri).navigationForResult(activity) { result -> }
val user = XbotRouter.service(IUserService::class)             // 服务路由
XbotRouter.register("app://web", WebActivity::class)           // DSL 兜底
XbotRouter.addInterceptor(LoginInterceptor())                  // 运行期加全局拦截器
XbotRouter.setNotFoundHandler { req -> /* 404 / 降级 */ }
```

## 14. 构建改动清单

**新增（不改任何现有条目）**

- `libs.versions.toml`：新增 `ksp` 插件条目（`com.google.devtools.ksp`，版本对齐 Kotlin 2.2.0）；新增 `navigation-compose` 库条目（仅 `:router-compose` 用）。
- `settings.gradle.kts`：`include(":router:router-annotations", ":router:router-ksp", ":router:router-runtime", ":router:router-compose")`（Gradle 自动创建空容器项目 `:router`，该目录无需 `build.gradle.kts`）。
- 四个新模块各自的 `build.gradle.kts`，复用现有 `compileSdk 35 / minSdk 24 / targetSdk 35 / JavaVersion.VERSION_11`。

**明确不改**

- AGP / Kotlin / compileSdk / minSdk / targetSdk / JVM args 等现有版本与配置。
- `gradle/libs.versions.toml` 现有条目。

## 15. 目录结构（模板）

```
router/                                      (容器目录，非 Gradle 模块)
  router-annotations/                        :router:router-annotations
    src/main/java/com/deep/foresight/router/annotation/{Route, Param, Interceptor}.kt
  router-ksp/                                :router:router-ksp
    src/main/java/com/deep/foresight/router/ksp/RouteSymbolProcessor.kt (+Provider)
    src/main/resources/META-INF/services/...SymbolProcessorProvider
  router-runtime/                            :router:router-runtime
    src/main/java/com/deep/foresight/router/
      XbotRouter.kt                          (公共门面)
      core/{RouteRequest, RouteEntry, RouteTable, RouteRegistry, InterceptorChain, Dispatcher}.kt
      adapter/{ActivityAdapter, FragmentAdapter}.kt
      provider/Provider.kt
      h5/RouterJsBridge.kt
      deeplink/RouterDeepLinkActivity.kt
      internal/TopActivityTracker.kt
    src/test/java/...                        (核心层 JVM 单测)
  router-compose/                            :router:router-compose
    src/main/java/com/deep/foresight/router/compose/{RouterNavHost, NavGraphHost, ComposeAdapter}.kt
```

## 16. 里程碑（粗粒度，实现计划另行拆解）

1. 模板骨架：四模块 + 构建配置 + 注解定义
2. 核心层：URL 解析 / 匹配 / RouteTable / 拦截器链（纯 Kotlin + 单测）
3. KSP 处理器：生成 registry + ServiceLoader 聚合 + 参数注入
4. 适配器：Activity（含结果回调） → Fragment → Compose/Navigation 桥
5. Provider 服务路由 + 降级 / 404
6. H5 JS 入口 + 外部深链入口
7. Demo（在 `:app` 里跑通跨 Activity、图内、H5、深链四条链路）
```

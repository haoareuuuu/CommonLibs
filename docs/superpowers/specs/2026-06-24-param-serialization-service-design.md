# @Param 复杂类型注入 + SerializationService 设计

日期：2026-06-24
模块：`router/router-runtime`、`router/router-ksp`、`router/router-annotations`

## 背景

当前 `@Param` 注解的 KSP 生成器（`RouteSymbolProcessor.readerLine`）只处理 6 种基础类型
（Int / Long / Boolean / Float / Double）+ String。其它类型一律生成
`// 不支持的类型 X，跳过 field`，业务方必须自己 `extras.getString(key)` 再手动
`Gson.fromJson`。

对齐 ARouter 的能力：结合一个 `SerializationService`，路由可以把传入的 JSON 字符串
自动反序列化成对应的 Object 注入字段；Parcelable / Serializable 字段走原生传递。

本设计实现该能力。

## 目标

- `@Param` 字段支持 Parcelable、Serializable、普通 POJO（JSON）三类复杂类型的自动注入。
- 发送侧提供对称的 `Navigation.withObject(key, obj)`。
- router 保持零第三方依赖：序列化由业务方注入的 `SerializationService` 实现（如 Gson）。

## 非目标（YAGNI）

- 不支持泛型容器类型（如 `List<Foo>`、`Map<K,V>`）的自动注入。需要时再加 `TypeToken` 方案。
- router 自身不引入 Gson 或任何 JSON 库。
- 不改动全局降级 / 兜底逻辑（已有 `RemapTable` + 路由级 fallback + `NotFoundHandler` 满足现状）。

## 设计

### 1. 新增接口 `SerializationService`

位置：`router-runtime`，`com.deep.foresight.router.core`（与 `RemapTable`、`NotFoundHandler`、
`RouteInterceptor` 等核心抽象同包）。

```kotlin
interface SerializationService {
    /** 注入侧：JSON 反序列化为对象。失败或不支持返回 null。 */
    fun <T> parseObject(json: String, clazz: Class<T>): T?

    /** 发送侧：对象序列化为 JSON 字符串。 */
    fun toJson(instance: Any): String
}
```

业务方在 App 启动时提供实现（典型为 Gson 封装）。router 不依赖任何 JSON 库。

### 2. `XbotRouter` 注册与暴露

```kotlin
@Volatile private var serializationService: SerializationService? = null

/** 注册（或传 null 注销）序列化服务。 */
fun setSerializationService(svc: SerializationService?) { serializationService = svc }

/** 供生成的 ParamInjector 调用：JSON→对象；未注册 service 或失败返回 null。 */
fun <T> deserializeParam(json: String, clazz: Class<T>): T? =
    serializationService?.parseObject(json, clazz)
```

注意：生成的 `ParamInjector` 位于业务模块（如 `:app`），与 router-runtime 是不同的
Gradle 编译模块，**无法访问 `internal` 成员**。因此对外暴露 public 的 `deserializeParam`
供生成代码按全限定名调用，`serializationService` 字段本身保持 private。
`setSerializationService` 接受 null 以支持注销与测试复位。

### 3. 发送侧 `Navigation.withObject`

加入 `Navigation` builder（与 `withString` / `withParcelable` 等并列）：

```kotlin
fun withObject(key: String, value: Any) = apply {
    // Navigation 是 XbotRouter object 的内部类，可直接读私有字段。
    val svc = serializationService
        ?: error("SerializationService 未注册，无法 withObject(\"$key\")")
    extras.putString(key, svc.toJson(value))
}
```

**Fail-fast**：未注册 service 时直接抛 `IllegalStateException`——这是启动期配置错误，
应尽早暴露，而非静默丢参数。`withObject` 把对象序列化为 JSON 后以 String 存入 extras，
与注入侧 POJO 分支读取方式对称。

### 4. KSP 生成器分支（核心改动）

文件：`router-ksp` 的 `RouteSymbolProcessor`。

当前 `writeParamInjectors` 只把字段类型的 `simpleName` 传给 `readerLine`。改为解析出
字段的 `KSType`，取其全限定名并用 `getAllSuperTypes()` 判定父类型，按如下顺序生成读取代码：

| 字段类型 | 生成的读取行 |
|---|---|
| 6 种基础类型 + String | 现状不变 |
| 实现 `android.os.Parcelable` | `(extras.getParcelable<Fqn>("key"))?.let { t.field = it }` |
| 实现 `java.io.Serializable` | `(extras.getSerializable("key") as? Fqn)?.let { t.field = it }` |
| 其它 POJO | `extras.getString("key")?.let { j -> com.deep.foresight.router.XbotRouter.deserializeParam(j, Fqn::class.java)?.let { t.field = it } }` |

判定顺序：先基础类型 → Parcelable → Serializable → POJO（兜底）。
`Fqn` 为字段类型的全限定名。生成代码以全限定名引用 `com.deep.foresight.router.XbotRouter`，
不向目标类所在包新增 import 负担。

### 5. 错误处理策略

- **注入侧容错**：service 为 null、或 `parseObject` 返回 null、或类型不匹配时，
  生成代码通过 `?.let { ... }` 自然跳过，保留字段默认值，不抛异常。
  与现有 `XbotRouter.injectFrom` 吞 `ClassNotFoundException` 的容错风格一致。
- **发送侧 fail-fast**：`withObject` 在 service 未注册时抛异常（见第 3 节）。

## 测试

- **KSP 层**（`ParamInjectorProcessorTest`）：
  对含 Parcelable 字段、Serializable 字段、普通 POJO 字段的目标类，分别断言生成的
  `_ParamInjector` 源码包含正确的读取行（getParcelable / getSerializable as? / parseObject）。
- **Runtime 层**（`ParamInjectRuntimeTest`）：
  - 注入一个假的 `SerializationService`，给 extras 放入 JSON 字符串，验证 POJO 字段被正确还原。
  - service 未注册时，POJO 字段保留默认值且不崩溃。
- **`withObject` 往返**：注册假 service，`withObject` 序列化后从 extras 读回 JSON，验证内容正确；
  未注册 service 时 `withObject` 抛 `IllegalStateException`。

## 关键取舍（brainstorm 已确认）

- 零第三方依赖：序列化交给业务方注入的 `SerializationService`。
- 注册方式：专用 setter（`setSerializationService`），生成代码走 `XbotRouter.serialization`。
- 类型范围：原生优先（Parcelable / Serializable）+ 单对象 JSON；不支持泛型容器。
- 发送侧：提供对称的 `withObject`。

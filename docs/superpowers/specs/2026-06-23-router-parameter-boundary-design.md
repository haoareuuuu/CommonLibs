# Router 参数边界与分发一致性设计

- 日期：2026-06-23
- 状态：待实现前审阅
- 关联：`router/README.md`、`docs/superpowers/specs/2026-06-22-universal-app-router-design.md`

## 背景

当前 Router 同时提供 URI 参数传递和 `@Param` 生成式字段注入。Demo 通过在目标 Activity 的 `onCreate()` 中显式调用 `XbotRouter.inject(this)` 展示后者。该调用是 Android 生命周期约束下的必要入口：minSdk 24 无法用公开生命周期 API 稳定地在所有 Activity 的 `onCreate()` 前完成全局注入。

因此，本次不引入生命周期反射、字节码改写或必需基类来实现“完全自动注入”。Router 的主职责收敛为把路由参数完整、一致地传递到目标；业务页面自行从 Android/Navigation 参数容器读取。`@Param` 保留为兼容能力，但不再作为首选方案扩展。

## 目标与非目标

目标：

- 对 Activity、Fragment、Compose 统一传递路径参数、query 和显式 extras。
- 让错误的 Compose 注解配置在 KSP 编译期失败，而非运行时分发失败。
- 将 Demo 与 README 的首选参数用法改为业务侧手动读取。
- 补齐以上行为的可执行回归测试。

非目标：

- 删除现有 `@Param`、`ParamInjector` 或 `XbotRouter.inject` 公共 API。
- 提供全局隐式注入、字节码插桩或强制 `RouterActivity` 基类。
- 扩展新的复杂对象参数序列化协议。

## 方案

### 统一参数容器

分发前按同一优先级构建目标参数：URI query、路径参数、再由 `with*` extras 覆盖同名值。Activity 继续使用 Intent extras；Fragment 创建独立 `Bundle` 作为 arguments；Compose 使用同一 `Bundle` 传给 `NavGraphHost` 或宿主 Intent。不得直接把调用方的 `NavOptions.extras` 作为 Fragment arguments，避免遗漏 URI 参数或产生共享可变状态。

Compose 跨 Activity 分发同时应用 `NavOptions.flags`，行为与 Activity 分发对齐。

### KSP Compose 校验

`@Route` 标在函数上只表示 Compose 目标。处理器必须验证函数带有 `androidx.compose.runtime.Composable` 注解，并且 `host` 不是默认 `Unit::class`、`graphRoute` 非空。不满足条件时通过 KSP 报错并使编译失败。类目标仍按现有 Activity、Fragment、Provider 推断规则处理。

参数注入器的生成与是否存在 `@Route` 解耦：只要模块存在 `@Param` 属性，就应生成对应注入器，并避免 KSP 多轮处理重复生成。

### Demo 与文档

新增一个普通 Activity 路由样例，使用 `intent.getStringExtra()` 手动读取：

- 路径参数，例如 `app://demo/manual/42` 的 `id`；
- query，例如 `?source=query`；
- `withString("label", "extra")` 传递的显式 extra。

该样例不使用 `@Param`，也不调用 `inject()`。首页菜单清楚标注为推荐用法。现有自动注入示例保留，用于说明兼容能力；菜单和目标页文案必须准确区分 query 与 extras。README 的快速开始改为手动读取，并在兼容章节说明 `@Param` 需要目标在生命周期中显式调用 `inject`。

## 验证

- Fragment adapter 单测覆盖 query、路径参数与显式 extras 的合并及覆盖优先级。
- Compose adapter 单测覆盖跨 Activity 启动时的 flags。
- KSP 测试断言合法 Compose 声明编译成功，并断言缺少 `@Composable`、host 或 graphRoute 的声明编译失败。
- KSP 测试覆盖仅使用 `@Param` 时也会生成注入器。
- App unit test 或 Robolectric 测试验证手动读取 Demo 参数；`assembleDebug` 验证 KSP 生成与 Demo 整体编译。

## 风险与取舍

- `@Param` 仍是公开兼容 API，不能在本次删除；文档以手动取参降低新增使用方的耦合。
- Compose 图内目的地仍由接入方的 Navigation graph 定义；KSP 只能验证注解完整性，不能静态验证 graphRoute 确实注册在该 NavController。
- 不隐式注入意味着业务可在任意时机、以平台原生方式读取参数，生命周期和重建语义更清晰。

# XbotRouter 性能与能力增强设计（Plan 6）

日期：2026-06-23
状态：待实现（是否实施由用户逐项决定）
关联：`router/README.md`、`docs/superpowers/specs/2026-06-22-universal-app-router-design.md`、`docs/superpowers/plans/2026-06-23-xbotrouter-enhancements.md`（Plan 5）

## 背景与目标

对标 ARouter/WMRouter，补齐 XbotRouter 的若干能力/性能短板。经探查与用户确认后，**收敛后的范围**如下（按交付阶段）：

- **Phase 1 — 传对象能力（②，缩小版）**：`Navigation` 当前只有 `withString/withInt`，无法把对象塞进路由。新增 `withParcelable/withSerializable/withBundle`。**不做** SerializationService/JSON 自动反序列化——接收端由业务层自行 `intent.getXxxExtra(...)` 取值（用户偏好）。
- **Phase 2 — Root/Group 两级懒加载（①）**：把现有「`init()` 时 ServiceLoader 实例化所有 `RouteRegistry` 并 `routes()` 一次性分配所有 `RouteEntry`」改为 ARouter 式两级结构：`init()` 只加载各模块的 Root 目录（group→GroupClass FQN），某 group 首次被 `match` 命中时才反射实例化该 group 的节点。**完全替换** `RouteRegistry` 契约为 `RouteRoot`/`RouteGroup`。
- **Phase 3 —（可选，靠后）正则匹配（④）**：在现有 `{id}` 段匹配之外支持正则路由（命名捕获组→`pathParams`）。标记为可选阶段，用户决定是否实施。

**明确不做（③ 已满足，见下）**。

## ③ 全局降级 / 云端重定向 —— 评估结论：现状已满足，不实现

用户描述的需求：「云端动态下发一张路由映射重定向表；当某原生页出严重 Bug 时，不发版直接把 `app://native/pay` 强制重定向到 `app://web/pay`。」

现状已完全覆盖：
- `RemapTable`（`router-runtime/.../core/RemapTable.kt`）持有 `Map<String, String?>`，`resolve(routeKey)` 返回 `To(uri)` / `Disabled` / `None`。
- `Dispatcher.dispatch`（`Dispatcher.kt:30`）在匹配前先 `remapTable.resolve`：`To` → 以新 uri 递归分发（强制重定向）；`Disabled`（值为 `null`）→ 当作 `NotFound`（禁用）。
- 门面 `XbotRouter.setRemap(map)` 供运行期/云端下发整张表。

因此「云端下发重定向/禁用、不发版改跳」**已可用**。与 ARouter `DegradeService` 仅剩的差异是：一个在分发 **Failure**（而非仅 `NotFound`）时触发的全局降级钩子。用户描述的场景不需要它，故本设计**不纳入**。若日后需要，可作为独立小增强：把 `setNotFoundHandler` 泛化为 `DegradeService { onLost(request); onFailure(request, cause) }` 并在 `Dispatcher` 的 `Failure` 分支回调——此处仅记录，不在本计划范围。

---

## Phase 1：传对象能力（②）

**改动面：仅 `router-runtime`，不动 KSP。**

`XbotRouter.Navigation`（`XbotRouter.kt`）新增三个 builder 方法，写入其私有 `extras: Bundle`：

```kotlin
fun withParcelable(key: String, value: android.os.Parcelable) = apply { extras.putParcelable(key, value) }
fun withSerializable(key: String, value: java.io.Serializable) = apply { extras.putSerializable(key, value) }
fun withBundle(bundle: Bundle) = apply { extras.putAll(bundle) }
```

无需改分发链：`IntentFactory.create` 已 `putExtras(options.extras)`；`FragmentAdapter` 用 `options.extras` 作 `arguments`；`ComposeAdapter` `putAll(options.extras)`。故对象自动随各类型目标流转，接收端自行取值。

**接口契约：** 每个方法返回 `this`（链式）；`extras` 仍由 `NavOptions(flags, extras)` 承载。

**测试（TDD，Robolectric）：** 注册一个 ACTIVITY 路由，`route(uri).withParcelable("p", parcelable).navigation(activity)` → idle 主 looper → 断言 `shadowOf(activity).nextStartedActivity.getParcelableExtra("p")` 等于传入对象；`withSerializable` 同理。

**单元边界：** 该阶段独立、最小，不依赖 Phase 2。

---

## Phase 2：Root/Group 两级懒加载（①）

### 现状差距
`RouteRegistryLoader.loadInto`（`core/RouteRegistryLoader.kt`）`ServiceLoader.load(RouteRegistry)` 会**实例化每个模块的 Registry 并调用 `routes()`**，把全部 `RouteEntry` 一次性建出来。`RouteTable` 现有的 `registerAllLazy/pendingByGroup` 只延迟了「插入索引」，并未延迟「对象分配」。真正的懒加载要延迟到「按 group 首次命中才实例化该 group 的节点」。

### 新核心契约（`router-runtime`，包 `com.deep.foresight.router.core`）
```kotlin
/** 一个分组（group）的节点集合。KSP 每个 group 生成一个实现。 */
interface RouteGroup { fun routes(): List<RouteEntry> }

/** 一个模块的「目录」：group 名 -> 该 group 的 RouteGroup 实现类 FQN（字符串，避免提前加载类）。 */
interface RouteRoot { fun groups(): Map<String, String> }
```
> 用 FQN 字符串而非 `Class`/`KClass` 引用，确保 Root 加载时**不触发** Group 类加载——这是懒加载的关键。

### group 的定义
沿用 `RouteTable.groupOf` 现有语义：路由 key `scheme://host/path` 中 `://` 之后、第一个 `/` 之前的部分（即 host 段）。例：`app://live/room`→`live`，`app://demo/kotlin/{id}`→`demo`。

### 运行时改动
**`RouteTable`：** 用「按 group 的懒加载器」替换原 `pendingByGroup`（RouteEntry 列表）：
```kotlin
private val pendingGroupLoaders = HashMap<String, MutableList<() -> List<RouteEntry>>>()

fun registerLazyGroup(group: String, loader: () -> List<RouteEntry>) {
    pendingGroupLoaders.getOrPut(group) { ArrayList() }.add(loader)
}
internal fun pendingGroups(): Set<String> = pendingGroupLoaders.keys.toSet()
private fun loadGroupIfPending(group: String) {
    pendingGroupLoaders.remove(group)?.forEach { loader -> loader().forEach(::register) }
}
```
`match()` 开头仍 `loadGroupIfPending(groupOf(routeKey))`（已有）。`register/registerAll/match/matchPattern` 等保持不变。删除旧的 `registerLazy(entry)`/`registerAllLazy(entries)`。
> 反射放在 loader（由下面的 RootLoader 注入），`RouteTable` 自身不依赖反射，便于纯单测（测试可直接传 lambda）。

**`RouteRootLoader`（替换 `RouteRegistryLoader`）：**
```kotlin
object RouteRootLoader {
    fun loadInto(table: RouteTable, classLoader: ClassLoader = RouteRootLoader::class.java.classLoader!!) {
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

**`XbotRouter.init`：** `RouteRegistryLoader.loadInto(table)` → `RouteRootLoader.loadInto(table)`（其余不变）。

### KSP 改动（`RouteSymbolProcessor`）
`writeRegistry` 改为 `writeRootAndGroups`：
1. 把 `items` 按 `groupOf(pattern)` 分组（KSP 内实现与 `RouteTable.groupOf` 同逻辑的私有函数）。
2. 每个 group 生成一个 `Router_<ModuleId>_<SanitizedGroup>_Group : RouteGroup`，`routes()` 返回该组 `RouteEntry` 列表（行格式与现有一致，含 `hostClassName/graphRoute/interceptorClassNames/fallback`，字符串走现有 `escaped()`）。`SanitizedGroup` = group 中非 `[A-Za-z0-9_]` 替换为 `_`（仅用于类名；map 的 key 用原始 group 串）。
3. 生成一个 `Router_<ModuleId>_Root : RouteRoot`，`groups()` 返回 `mapOf("<group>" to "<groupClassFqn>", ...)`。
4. `META-INF/services/com.deep.foresight.router.core.RouteRoot` 写入 `<pkg>.Router_<ModuleId>_Root`（替换原 `...RouteRegistry` 文件）。
5. `@Param` 注入器生成逻辑**保持不变**。

### 完全替换（迁移清单）
删除 `core/RouteRegistry.kt`、`core/RouteRegistryLoader.kt`；新增 `core/RouteGroup.kt`、`core/RouteRoot.kt`、`core/RouteRootLoader.kt`。需同步更新（编译/测试必过）：
- `router-runtime` 测试夹具 `FakeTestRegistry.kt` → `FakeTestRoot`（`RouteRoot`）+ `FakeTestGroup`（`RouteGroup`，含 `app://live/room`）。
- 测试 services 文件 `router-runtime/src/test/resources/META-INF/services/com.deep.foresight.router.core.RouteRegistry` → 重命名为 `...core.RouteRoot`，内容指向 `FakeTestRoot`。
- `RouteRegistryLoaderTest.kt` → `RouteRootLoaderTest.kt`（断言 Root→Group 懒加载：未命中前 group 仅在目录里、`routes()` 未被调用；命中后才实例化）。
- `LazyGroupTest.kt` → 改用 `registerLazyGroup(group) { ... }`，断言 `pendingGroups()` 与命中后出栈。
- `router-ksp` 的 `RouteProcessorTest.kt` → 断言生成 `Router_<Mod>_Root`（含 `groups()` 映射）与对应 `Router_<Mod>_<group>_Group`（含 `RouteType.COMPOSE`/host/graphRoute 等既有断言迁移到 Group 文件），services 文件为 `RouteRoot`。
- 任何依赖测试 services 夹具经 `init()` 路由的用例（如 `XbotRouterRobolectricTest`）随夹具迁移后应仍通过。
- `:app`（Demo，已由用户完成）：KSP 会改生成 Root/Group，`GeneratedRoutingTest` 经 `init()`+`match` 懒加载后应仍通过——验收时确认。

### 数据流
`init()` → `RouteRootLoader` ServiceLoad 所有 `RouteRoot` → 向 `RouteTable` 注册「group→loader」目录（**不实例化任何 Group/节点**）。首次 `route("app://live/...")` → `match` → `loadGroupIfPending("live")` → 反射实例化 `live` 组的 Group 类、`routes()`、`register` 进精确/模式索引 → 正常分发。其余未命中的 group 始终不被实例化。

---

## Phase 3（可选 · 靠后）：正则匹配（④）

**默认不实施，待用户在计划阶段决定。**

设计要点：
- `@Route` 增参 `regex: Boolean = false`（`router-annotations`）。
- `RouteEntry` 增字段 `regex: Boolean = false`；KSP 读取并生成。
- `RouteTable`：group 懒加载注册时，`entry.regex == true` 的条目编译为 `Regex` 存入按 group 的 `regexEntries`；`match` 顺序：精确 → `{id}` 模式 → 正则（`matchEntire(path)`，命名捕获组 `(?<name>...)` → `pathParams`）。保持 `{id}` 快路径不退化。
- 不引入字典树（trie）：当前规模线性扫描足够；trie 为后续纯性能优化，YAGNI。

示例：`@Route("app://promo/(?<act>[a-z0-9]+)/detail", regex = true)` 命中 `app://promo/spring/detail` → `pathParams["act"]="spring"`。

---

## 测试策略
- Phase 1：`router-runtime` Robolectric——对象随 Intent/arguments 流转。
- Phase 2：`router-ksp` kctfork——Root+Group 生成与 services；`router-runtime` 纯单测——`RouteTable` 按 group 懒实例化（loader 仅命中才被调用，可用计数 lambda 验证）、`RouteRootLoaderTest` 端到端懒加载；既有 runtime/app 测试迁移后全绿。
- Phase 3：`router-ksp` 生成 `regex=true` 条目；`router-runtime` 正则命中 + 命名组提取。
- 全程不改 AGP/Kotlin/SDK 版本。

## 风险 / 取舍
- **迁移面较广**：Root/Group 完全替换涉及 7 个主源 + 多个测试夹具/ services 文件；务必保证既有 runtime 与 app 测试迁移后全绿（验收门槛）。
- **反射实例化 Group**：`Class.forName(fqn).newInstance()` 要求 Group 类有公开无参构造（KSP 生成的类天然满足）；R8/Proguard 下需保活——`RouteGroup`/`RouteRoot` 实现由 ServiceLoader/反射加载，应加 keep 规则（在 `consumer-rules.pro`/`proguard-rules.pro` 记一笔；当前 demo `isMinifyEnabled=false` 不受影响，但库需注明）。
- **group 粒度**：以 host 段为 group，符合现有 `groupOf` 与懒加载语义；若某 host 下路由极多仍是一组整体加载——与 ARouter 的 group 粒度一致，可接受。
- **Phase 3 注解变更**：`@Route` 增 `regex` 参不破坏既有用法（默认 false）；属可选，未选则零改动。

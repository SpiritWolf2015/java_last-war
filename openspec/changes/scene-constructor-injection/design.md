## 背景与范围裁定

用户裁定（2026-11-24）：大工程组五项全部实施，每项独立 openspec change + 单独本地 commit，按依赖顺序逐批验证；本 change 为第 4 项。其余一项（all-in-one 真实链路）另开 change。

装配链实证：`SceneRuntimeBootstrap.start()` 显式构造进程级单例；5 个 `Scene*Configuration` 是显式工厂清单；`ProcessGraphEntry.initializeGraph()` 构造 `ProcessSingletonSeed` 交给 `DaggerBattleRootComponent.builder()`；`ProcessSingletonModule` 用 `@Provides` 把 seed 中单例暴露给 Dagger 图；`MessageHandlerScanner` 只从显式注册表取 handler 实例、不反射 `new`。因此 35 处构造器 `@Inject`（战斗级对象，Dagger 图构造）保持不动，缺口只在 45 个由工厂 `new` 的进程级对象。

## 决策 1：字段 `@Inject` 清零与双构造

- 45 个类逐一移除 `import javax.inject.Inject` 与字段级 `@Inject`。
- 每类保留 / 新增 `public Xxx()` 无参构造：兼容 `src/test` 214 处反射注入（历史测试直接 `new` 后用 `setField` 写字段）。
- 每类新增 `public Xxx(依赖...)` 带参构造，显式赋值原本 `@Inject` 的字段；字段 SHALL NOT 改 `final`（否则反射注入失效）。
- 新构造器 **SHALL NOT 标 `@Inject`**：这些进程级对象由显式工厂构造，不进 Dagger 图；标了反而会被 Dagger 误当作可注入点。
- 落点遵循 `.codebuddy/rules/BattleSession拆分开发规则.md`：这 45 个类分属 `service/`（ProcessService / InBattleService）、`handler/`（控制器）、`config/`（配置管理器）、`battle/*AppService` 等既有包，本 change 不新增类、不改包，只改造构造形态，SHALL NOT 触碰 `BattleSession`。

## 决策 2：工厂与装配入口按依赖传参

- 5 个 `Scene*Configuration`（`SceneServiceConfiguration` / `SceneMiscConfiguration` / `SceneRuntimeConfiguration` / `SceneConfigManagerConfiguration` / `SceneHandlerConfiguration`）约 45 个工厂方法：把原来的 `new Xxx()` 改为 `new Xxx(依赖...)`，依赖以方法参数传入。
- `SceneRuntimeBootstrap.start()` 按拓扑顺序一次性构造进程级依赖（`ConfigPayloadCodec` → 配置管理器 → `EnhancedBattleSessionManager` / `GateServerManager` → 各 `*AppService` / `*Service` → handlers → `ProcessGraphEntry`），全程复用同一实例变量，SHALL NOT 重复 `new` 同一单例。
- `List<SimpleMessageHandler> handlers` 里除 3 个无依赖 handler（`finishBattleResponseHandler` / `notifySsGameSwitchHandler` / `gsToSsHeartbeatHandler`）保持无参调用外，其余均按依赖传参；`gateServerHandler` 复用以保持注册链唯一。
- `processGraphEntry(...)` 调用改为复用已构造的实例变量，SHALL NOT 在参数里再 `new` 一遍。

## 决策 3：配置值精确注入

- `SceneProcessConfig` 保留无参构造（默认 `miniBattleObjNum=0`，兼容历史测试），新增 `public SceneProcessConfig(long miniBattleObjNum)`。
- `SceneRuntimeBootstrap.start()` 用 `configXml.longConfig(config, "lastwar.battle.mini-battle-obj-num", 112L)` 读值，构造 `new SceneProcessConfig(miniBattleObjNum)`，SHALL NOT 由业务类直接读 Spring 配置、SHALL NOT 用 `@Value` 回退。

## 决策 4：措辞订正

5 个 `Scene*Configuration` 与 `SceneRuntimeBootstrap` 的 6 处 Javadoc：「决策 10 / 字段上的 `@Inject` 无注入来源 / 登记后续 change 补构造注入」SHALL 订正为「工厂按依赖参数构造注入 / 字段上 SHALL NOT 残留 `@Inject` / 无参构造仅兼容历史测试」。符合 `Java代码格式规范.md` 规则 29（改代码必须同步改注释）。

## 决策 5：验收测试与真红

新建 `SceneConstructorInjectionTest`（`src/test`，A10 形态豁免但仍一文件一主体、显式 for 循环、无 lambda / 方法引用 / 匿名类）。三个 scenario：

- **S1**：全库字段型 `@Inject` 清零（`countFieldInject` 跳过构造器 `@Inject`），45 个类都具备无参与带参构造器。
- **S2**：5 个工厂 SHALL NOT 以无参 `new` 构造这 45 个类；`SceneRuntimeBootstrap` 精确注入 `miniBattleObjNum`、复用 `gateServerHandler`、仅 3 个无依赖 handler 保持无参调用；缺口措辞清零。
- **S3**：`SceneProcessConfig(112L)` 精确注入且无参构造默认 0；`SceneConfigManagerConfiguration.skillConfigManager(codec)` / `SceneHandlerConfiguration.askSelectHeroHandler(enhanced)` / `SceneServiceConfiguration.battleService(...)` 产出对象用反射断言持有真实依赖（Mockito mock）。

**真红验证**：分别给某个类恢复字段 `@Inject`（S1）、把 `new SceneProcessConfig(miniBattleObjNum)` 改回无参（S2）、把 `skillConfigManager` 改回不传 codec（S3），对应 scenario SHALL FAIL；恢复后 GREEN。

## Architecture Principles Compliance

| # | 判定 |
|---|------|
| 1 SRP | 满足：装配职责集中在 `SceneRuntimeBootstrap`，业务类只持有依赖、不自行反查 |
| 2 OCP | 满足：依赖通过构造器参数传入，新增依赖不改业务类内部查找逻辑 |
| 3 LSP | 满足：双构造不改变类的对外行为契约，历史测试直接 `new` 仍成立 |
| 4 DIP | 满足：业务类依赖接口 / 具体依赖经构造参数注入，SHALL NOT 容器反查 |
| 5 ISP | 满足：不新增接口方法；35 处构造器 `@Inject` 契约不变 |
| 6 LoD | 满足：`SceneRuntimeBootstrap` 统一构造并传递，业务类只与直接依赖交互 |
| 7 CARP | 满足：组合持有依赖，无新增继承层次 |
| 8 A1 BattleSession | 不适用：本 change 不触碰 `BattleSession` |
| 9 A2 业务单例与配置 | 满足：无 Spring 注解 / `getInstance()` / 容器反查；`miniBattleObjNum` 构造期从 XML 读取后经构造器注入 |
| 10 A3 VirtualExecutors | 不适用：不新增异步 / 线程 |
| 11 A4 Nacos / 配置兜底 | 满足：不改服务发现路径，SHALL NOT 加静态 / 本地兜底 |
| 12 A5 路由唯一归属 | 不适用：复用 `gateServerHandler` 反而强化注册链唯一 |
| 13 A6 完整复刻与死代码 | 满足：无 C++ 移植语义；70 处无注入来源字段全部收口，SHALL NOT 留桩 |
| 14 A7 battle ID | 不适用 |
| 15 A8 线格式 | 不适用 |
| 16 A9 只读外部源码 | 满足：所有写入落在 `java_last-war/` 内 |
| 17 A10 一文件一主体 | 满足：不新增生产类；新增测试类单一顶层类型，显式 for 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch |
| 18 A10 P1/P5/P6 | 满足：新增构造器 / 方法签名属 P1 结构变更；本次按停服更新处理，patch 前由 diff 审查阻断 |

## Open Questions

- 无。构造注入形态、保留无参构造的理由、装配拓扑与验收方式均按实测与用户裁定确定。

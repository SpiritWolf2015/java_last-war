# Design（中心服最后 2 条构造边收口）

## Context（实证）

第 18 步基线剩 33 条时，central 侧 2 条逐条复核：

| 构造边 | 上下文 | 判定 |
|---|---|---|
| `BattleAchievementFacade\|AchievementManager` | `@Singleton` 门面的 `private final` 字段初始化；`AchievementManager implements ProcessService`、无 `@Inject` | C 类：门面已由 `CentralRuntimeComponent.battleAchievementFacade()` 构造，字段 `new` 是第二套实例 |
| `CentralProcessGraphEntry\|CentralActorExecutor` | `initializeGraph()` 中先 `new ActorCommandSink(globalActor)`，再 `new CentralActorExecutor(actorCommandSink)`；`CentralActorExecutor implements Executor, ProcessService` | 图初始化后才派生的运行期命令通道，但根组件图可表达 |

## Decisions

### D1 C 类改注入（不增具名例外）

`AchievementManager` 的构造器本来是隐式无参，补 `@Inject` 后即成为图内 binding；
`BattleAchievementFacade` 的 `@Inject` 构造器接收它，字段改为构造器赋值。
`CentralRuntimeComponent.battleAchievementFacade()` 的 provision 链不变，
`BattleAchievementFacade.init()` 与 `getAchievementManager()` 语义不变。

SHALL NOT 保留无参兼容构造器并在其中 `new AchievementManager()`：
那会在同一文件重新引入第 18 步违规构造边。2 个定向测试改为显式传入
`new AchievementManager()`，测试目录不在 `src/main/java` 判定面。

### D2 图初始化后派生值可由根组件 @Provides 表达

上批 design D4 曾把 `CentralActorExecutor` 判为「编译期图无法表达」，
本批复核后订正：`CentralRootComponent` 在 `initializeGraph()` 里构建，
`CentralSingletonModule` 已有 `@Provides @Singleton CentralGlobalActorRuntime`；
同一图内新增
`@Provides @Singleton DispatchCommandSink provideDispatchCommandSink(CentralGlobalActorRuntime)`，
由 `globalActor` 构造 `ActorCommandSink`（无契约的 bootstrap 兼容类，
不进第 18 步判定面，也不进第 4 步 `BUSINESS_SUFFIXES`），
即可让 `@Inject CentralActorExecutor(DispatchCommandSink)` 在图内解析。

`CentralRootComponent` 新增两个 provision，图入口改为
`commandSink = component.dispatchCommandSink()` 与
`actorExecutor = component.actorExecutor()`；两者经同一 `@Singleton` binding
保持同源，`getActorCommandSink()` 供启动壳注入入站 handler 的语义不变，
`CentralProcessGraphSmokeTest` 的三处 `setActorExecutor` 断言仍成立。

因此本批 SHALL NOT 走 S19 增补 `RUNTIME_OWNER_CREATIONS`：
第九批 design 判据 3 明确排除「`@Singleton` 类的第二套实例」，
而 `CentralActorExecutor` 现已由根组件图唯一构造。

### D3 门禁口径

- 第 4 步：`AchievementManager` / `CentralActorExecutor` 成为 `inject@` 构造点，
  均为 `ProcessService` / process 合规；`DispatchCommandSink` 的 `provides@` 锚点
  走 `is_interface()` 豁免；`ActorCommandSink` 不是契约类也不是业务后缀。
  实测 `points=347 compliant=289 exempt=58 allowlisted=0 violations=0`。
- 第 18 步：hits 与 allowlist 同降 2 条（33 → 31），无 `UNDECLARED_DI_NEW` /
  `STALE`；有限具名例外 20 条、`NAMED_ASSEMBLY_FACTORIES` 4 条不变，
  语义锁计数锁与真红无需改动。
- `mvnw.cmd -pl central-server -am compile` 由 Dagger 注解处理器校验根组件
  新增 binding 与两个 `@Inject` 构造器的可解析性。

### D4 后续路径

central 侧基线清零后，剩余 31 条 = scene 30 条（23 runtime-owner + 7 assembly）
+ gate 1 条（`GateServerConnector`）。后续子批 SHALL 按第九批 design 的
B/C/D 三类逐类收口：`@Singleton` / `@BattleScope` 类的兜底分支改注入、
一次性 `new` 按 A9 判定或改注入、构造期子对象改图构造；
SHALL NOT 靠扩有限具名例外集合绕过。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：门面与桥接执行器都只依赖窄接口、构造职责归编译期图、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
`BattleAchievementFacade` 构造器签名变化属 P1 结构变更，发布走停服更新。

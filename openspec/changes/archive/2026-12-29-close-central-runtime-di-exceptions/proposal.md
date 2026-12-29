# Proposal

## Why

里程碑 B / M2-5 第十二个子批：上批把 10 条有参构造边收进
`CentralBusinessComponent` 后，central 侧只剩 2 条基线，且形态各异：

- `BattleAchievementFacade|AchievementManager|runtime-owner`：第九批 design 的
  C 类（字段初始化的一次性 `new`）。`AchievementManager` 是 `ProcessService`、
  无 `@Inject`，由 `@Singleton` 门面在字段上直接构造第二套进程级实例。
- `CentralProcessGraphEntry|CentralActorExecutor|assembly`：上批 design D4 指出的
  时序难题——`DispatchCommandSink` 的唯一实现 `ActorCommandSink` 在
  `initializeGraph()` 构建 `CentralRootComponent` 之后才由 `globalActor` 派生，
  看似「编译期图无法表达」，只能另批论证具名例外。

实证复核推翻了「只能走具名例外」：`CentralRootComponent` 的
`CentralSingletonModule` 已有 `@Provides @Singleton CentralGlobalActorRuntime`，
同一图内可再以 `@Provides` 从 `globalActor` 派生 `DispatchCommandSink`，
进而由 `@Inject` 构造 `CentralActorExecutor`。因此两条都能收口到编译期图，
`RUNTIME_OWNER_CREATIONS` 有限具名例外 SHALL NOT 为本批增补。

## What Changes

- `AchievementManager` 加 `@Inject` 无参构造；`BattleAchievementFacade` 的
  `@Inject` 构造器改为接收 `AchievementManager`，字段去掉 `new`；
  2 个定向测试改传 `new AchievementManager()`（测试目录不在第 18 步判定面）。
- `CentralSingletonModule` 新增 `@Provides @Singleton DispatchCommandSink`
  （由 `globalActor` 构造 `ActorCommandSink`）；`CentralActorExecutor` 构造器加
  `@Inject`；`CentralRootComponent` 新增 `dispatchCommandSink()` / `actorExecutor()`
  两个 provision；`CentralProcessGraphEntry.initializeGraph()` 改用图 provision，
  命令通道与桥接执行器经同一 `@Singleton` binding 保持同源。
- 基线销 2 条（33 → 31），central 侧清零；具名例外仍 20 条不变，
  主 spec 新增 S26 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「中心服剩余运行期构造边 SHALL 由编译期图注入或根组件 @Provides 转发收口」Requirement 与 S26 Scenario。

## Impact

- 代码：6 个生产文件 + 2 个定向测试；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步 `points=347 compliant=289 exempt=58 allowlisted=0 violations=0`；
  第 18 步 hits 与 allowlist 同降 2 条；第 3 步 16 条 / 第 13 步 8 条 /
  第 14 步 refs=155 / 第 15、16、17 步保持绿。
- **BREAKING**：`BattleAchievementFacade` 构造器由无参变为 1 参，属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁与装配收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-29）

- M2-5 第十二个子批，销 2 条（33 → 31）；全 18 步 exit=0（hits=31 / allowlist=31）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

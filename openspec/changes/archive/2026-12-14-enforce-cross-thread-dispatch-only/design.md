# Design

## Context

- **投递链现状**：进程级入口 → `BattleMessageGatewayImpl.submitMessage`（`:59`，外线程时入 `BattleInbox`）
  → `BattleActorRuntime.drainOneFrame`（`:108-133`，owner 虚拟线程）→ `BattleMessageGatewayImpl.processBattleMessage`
  → `BattleMessageRouter.route` → `@BattleScope` handler → `@BattleScope` message service
  → **进程级 app service** → `BattleCommandExecutor.executeInBattle`（`:35`，`userId` 反查）
  → `session.submitCommand` → `BattleThreadContext.submitCommand`（`:69-87`，`isInBattleThread()` 为真时内联执行）。
  跨线程收口已在第一段完成，app service 里的是第二次线程边界判定，恒为内联。
- **五服务的 DI 作用域**（`ProcessSingletonModule.java:45-161`）：`BattleService`、`BattleGoodsService`、
  `BattleRecoveryAppService`、`BattleSpecialActionAppService`、`BattleCombatAppService`、
  `BattleEntryAppService`、`BattlePhaseAppService` 全由 `@Provides` 从 `ProcessSingletonSeed` 取出，
  是 `BattleRootComponent` 的 `@Singleton` 进程级对象；`BattleSession` 由
  `BattleSessionModule.provideBattleSession` 以 `@BattleScope` 绑定在每场 `BattleComponent` 子组件，
  `BattleComponent.Factory.create(@BindsInstance BattleSeed)` 派生。**`@Singleton` 不能反向依赖
  子组件作用域对象**。
- **依赖现状**：`BattleAssembler`（`:94-163`）手动 `new` 出 `BattleGoodsRuleService`、
  `BattleNotifyService`、`BattleUnitCombatService`、`BattleCapabilityBundle` 等战斗级 service，
  经 `session.attachServices(assembler)` 挂到根对象；`BattleContextModule` 已把一批 L0 只读窄接口
  纳入 `@BattleScope` 编译期图。即「战斗级依赖由编译期图注入」的通道已经存在。
- **现有门禁**：`check_all.py` 12 步；`check_thread_ownership_no_lock.py` 的 `scope_of()`（`:89-94`）
  按模块 + 包路径判 battle / tcpsession / process，但它管的是并发保护 API，不管投递 API 的线程归属。
- **两处语义锁**：`BattleActorRuntimeTest.submitCommandInsideBattleThreadShouldExecuteImmediately`
  断言同线程内联；`BattleThreadGateNoDuplicationTest` 锁 `BattleThreadContext` / `BattleSession`
  的 `submitCommand` 签名。

## Goals / Non-Goals

**Goals:**

- 用一条静态门禁把「投递只发生在跨线程边界」钉死，新增同线程投递在提交前被拦。
- 给出五服务收口的正确 DI 方向：**按 `@BattleScope` 子域 service + 编译期图注入实际依赖**，
  不把 `BattleSession` 根对象注入或传递给进程级 app service。
- 本轮只做批 1（提案 + 门禁 + 注入点），change 保持活动直到批 2 完成。

**Non-Goals:**

- 本轮不改任何 Java 生产源码、不动 `BattleCommandExecutor`、不删 API、不销基线中的存量违规项。
- 批 2 之前不改 `BattleActorRuntimeTest` / `BattleThreadGateNoDuplicationTest` 两处语义锁的断言目标。
- 不扩 `check_thread_ownership_no_lock.py` 的并发 API 判据，两者互不替代。

## Decisions

### D1 · CI 判据：入口白名单 + 只减不增基线

- **决定**：新增 `scripts/ci/check_cross_thread_dispatch.py`，扫描 8 个模块 `src/main/java` 里
  `submitCommand` / `offerCommand` / `executeInBattle` 的调用点；每个命中文件 SHALL 登记在
  `scripts/ci/cross_thread_dispatch_allowlist.txt`，条目形如
  `<模块>/<相对 src/main/java 路径>|<scope>|<thread-origin>|<reason>`。
  未登记、登记项与实际调用点不符（`STALE`）、或 `thread-origin` 缺失即报 `VIOLATION` / `STALE` 并失败。
- **为什么不用纯作用域推断**：`scope_of()` 只能按包路径分 battle / process，无法表达
  「`battle/` 包内的 `EnhancedBattleSessionManager` 确实在连接线程上发起 FinishBattle 命令」这类
  真实跨线程入口；用户已裁定用白名单逐文件论证线程归属，与
  `thread_ownership_allowlist.txt` / `layer_hygiene_allowlist.txt` 的既有惯例一致。
- **只减不增**：基线 `STALE` 强制销项；新增同线程投递 SHALL NOT 靠追加条目放行。
  批 2 每销掉一批同线程调用点，即从基线删除对应条目，最终只保留确属跨线程的入口。
- **真红自测**：脚本配 `--self-test`，用临时树构造「未登记调用点 / STALE 条目 / 无 thread-origin /
  合法跨线程入口」四类具名断言，防止判据被改空；形态参照 `check_layer_hygiene.py` 的 37 组自测。

### D2 · 五服务收口方向：子域 service + DI 注入，SHALL NOT 注入 `BattleSession`

- **决定（批 2 实施，本轮只定稿）**：把 5 个进程级 app service 的 `runXxx(BattleSession session, ...)`
  业务逻辑迁到 `@BattleScope` 的子域 service，由 `BattleComponent` 编译期图注入它实际依赖的
  窄接口 / 子域服务（`BattleGoodsRuleService`、`BattleNotifyService`、`BattleCapabilityBundle` 等）；
  `@BattleScope` 的 message service / handler 直接注入该子域 service 并调用，签名不带 `BattleSession`、
  不带 `userId` 反查。`ProcessSingletonModule` 的 5 个 `@Provides`、`ProcessSingletonSeed` 的对应字段、
  `SceneMiscConfiguration` / `SceneServiceConfiguration` 的显式工厂方法、
  `BattleCommandExecutor`、约 20 个具名 `*Action` 类与 `ConsumerBattleCommandAdapter` 一并删除。
- **依据**：用户明确指出「BattleService 类之间已经可以正常使用 DI 框架依赖注入，为什么要和
  `BattleSession` 类搞在一起」。核实后确认：五服务是 `@Singleton`，`BattleSession` 是 `@BattleScope`
  子组件出口，把根对象注入 / 传给进程级单例既作用域颠倒、又超出 `BattleSession拆分开发规则.md`
  第 2 节「根对象只做线程边界 / 系统装配 / facade」的职责白名单。
  `BattleAssembler` 已 `new` 出全部战斗级依赖、`BattleContextModule` 已在图里提供 L0 窄接口，
  「service 之间靠 DI 注入」是现成通道，不需要根对象当中介。
- **备选（已否决）**：让 `@BattleScope` 的 message service 注入本场 `BattleSession` 后直接调
  `runXxx`。否决理由：项目里虽有 `BattlePlayerStateMessageService` / `BattleMovementMessageService`
  注入根对象的历史先例，但那是 `2026-11-06` 之前的过渡形态；新增代码 SHALL NOT 扩大根对象依赖面（A1）。
- **备选（已否决）**：五服务保留进程级，仅删 `executeInBattle` 反查、改注入 `BattleService`。
  否决理由：进程级单例仍需在方法参数里拿到本场运行态，最终还是会回到「传 session / 反查」，
  只是换个形式。

### D3 · API 收敛与五服务收口 SHALL 同批（编译耦合）

- **决定**：删 `BattleThreadContext.submitCommand` 的 `isInBattleThread()` 内联分支、删
  `BattleSession.submitCommand`（`:1096`）与 `BattleActorRuntime.submitCommand`（`:88`）两个转发壳，
  只留 `offerCommand` 纯入队；同步改写两处语义锁与 `.codebuddy/rules/BattleSession拆分开发规则.md`
  第 5 节（现行文字把 `submitCommand` 列为收口点）。该组改动归入**批 2**。
- **耦合实证**：`BattleCommandExecutor.java:45` 与 `:59` 正是 `session.submitCommand(
  new ConsumerBattleCommandAdapter(action))`。删转发壳而不删 executor 会直接编译失败；
  删 executor 而不删转发壳则 `submitCommand` 仍有内联能力、门禁仍会报存量违规。
  用户选定的「删内联分支 + 转发壳，只留纯入队」与五服务收口 SHALL 是同一个编译单元内的一次改动。
- **批次调整说明**：Q3 原定「本轮 = 提案 + CI 门禁 + API 收敛，五服务收口下一批」，
  基于上述耦合改为「本轮 = 提案 + CI 门禁；批 2 = 五服务收口 + API 收敛」，
  保持「拆子批、每批独立回归与本地 commit、change 保持活动」的节奏不变。

### D4 · 强制执行点（五处）

按「文档类约束必须有强制执行点」的既有反馈，本轮同步接入：
`scripts/ci/check_all.py` 第 13 步、`openspec/config.yaml` 的 context / rules、
`.codebuddy/workflows/change-review.js` 的评审维度、只读评审 agent 检查表、
`scene-server` 的 `*ContractTest` 源码锁（锁定接线与判据形态，随第 9 步执行）。
SHALL NOT 只写规范文档。

### D5 · 实施订正（2026-12-14 批 2）：D2 的 DI 落地形态

- **实测推翻 D2 的前提**：`BattleAssembler.java:240-310` 把 `BattleCapabilityBundle` /
  `BattleNotifyService` / `BattleGoodsRuleService` 等战斗级 service 全部手动 `new`，
  `BattleContextModule` 只提供 L0 只读窄接口；逐项注入「实际依赖的窄接口 / 子域服务」
  需把整条装配链 Dagger 化，远超收口五服务范围。用户据此拍板「改 `@BattleScope` 注入本场
  `BattleSession`」。
- **落地**：五个服务加 `@BattleScope` + `@Inject` 构造器注入本场 `BattleSession`（与
  `BattlePlayerStateMessageService` / `BattleMovementMessageService` 的既有形态一致，
  来源 `2026-11-06` D3），`runXxx` 去掉 session 参数并入公开入口，删
  `battleCommandExecutor` 字段 / 15 个具名 `*Action` / `ConsumerBattleCommandAdapter` /
  `BattleCommandExecutor` / 5 个 `@Provides` / 5 个 seed 字段与显式工厂方法。
  **作用域由「进程级 `@Singleton`」摆正为「战斗级 `@BattleScope`」**，方法签名不带
  `BattleSession`，用户否决的「`@Singleton` 反向依赖子作用域对象」未发生。
- **少量装配期 new 点**：`BattleLifecycleAccessImpl` 以本场 session 构造
  `BattleRecoveryAppService`；`BattleSpawnSystem` 复用的 `applyAbsorbFpChanges` 是无状态属性
  规则，抽为 `AbsorbFpChangeService` 独立类，避免把根对象依赖扩散进刷怪系统。
- **同线程投递销项**：`BattlePlayerStateMessageService` 9 处 `submitCommand` 改直接调用
  （删 9 个 `*Command`）；`BattleMovementAppService` 3 处改为由
  `BattleMovementMessageService` 传入本场 session 后直接调 `runXxx`（删 3 个 `*Command`）。
- **API 收敛**：删 `BattleThreadContext.submitCommand` 内联分支、
  `BattleSession.submitCommand` / `BattleActorRuntime.submitCommand` 转发壳，只留
  `offerCommand` 纯入队（保留 `isRunning()` 保护）；全部跨线程调用点改 `offerCommand`。
  两处语义锁与 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节同步改写。

## Risks / Trade-offs

- **[风险] 白名单误放行了实际同线程的入口** → 每条 `thread-origin` SHALL 写明线程来源与判定依据；
  批 2 逐条复核并销项，最终基线只留确属跨线程的入口；`--self-test` 真红锁定判据不被改空。
- **[风险] 静态判据是词法扫描，跨行调用 / 深层包装可能漏报** → 与 `check_layer_hygiene.py` 同口径，
  保守检测；判据口径在 design / spec 中写实，SHALL NOT 声称等价完整 Java 解析器。
- **[权衡] 批 1 不销任何基线项，门禁当前绿灯靠基线覆盖存量** → 这是「只减不增 ratchet」的既定形态：
  先钉死新增违规，再由批 2 逐批销项，与项目既有 5 个门禁的推进方式一致。
- **[风险] 批 2 改动面大（5 service + 20 Action + 2 语义锁 + 装配 + 测试）** → 独立回归与本地 commit，
  必要时在批 2 内再拆子批；本轮不预造过渡态或兼容桥接。

## Migration Plan

批 1 无部署 / 回滚步骤（纯门禁与文档）。批 2 的 API 删除属 `JVM热更友好编码规范.md` 3.2 的
P1 结构变更，随常规停服更新生效；patch 发布前 SHALL 阻断并改为停服更新。

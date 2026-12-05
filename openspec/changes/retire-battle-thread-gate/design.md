# Design（2026-12-05 · D4 门禁退场 / 彻底迁到承载者）

## 立项实测（2026-12-05，动手前）

| 项 | 实测 |
|---|---|
| 门禁方法 | `BattleSession` 28 处 `gateHelper.guardVoid(`、33 处 `gateHelper.`；另有 2 处 `runVoid`、2 处 `guardBoolean` |
| 门禁语义 | `BattleThreadGateHelper.guardVoid(shouldSkip, command)` = **参数校验** + `runVoid` 线程判定 + 命令投递；`shouldSkip` 不可随门禁一起删 |
| 28 个方法 | `setPlayerIsAi` / `updateAltarHeldNpcIcon` / `sendReconnect*Snapshots`(3) / `bindPlayerHeroObjGuid` / `initHeroRuntime` / `updateHeroPos` / `setWantUseSkill` / `refreshWantUseSkillMoveTarget` / `clearWantUseSkill` / `setMoveByPath` / `clearMoveByPath` / `setAutoAttack` / `clearAutoAttack` / `setStandAttack` / `clearStandAttack` / `registerUnit` / `unregisterUnit` / `bindChildSightObject` / `unbindChildSightObject` / `registerCommonWildMonsterSpawnPoint` / `setCommonWildMonsterLevelDelay` / `enableGuideBornSoldierByStep` / `disableGuideBornSoldierByCloseStep` / `addEffect` / `setLockedTarget` / `setPlayerObserver` |
| 同步执行体落点 | `playerMembershipService` / `playerRuntimeService` / `worldLifecycleService` / `spawnSystem` / `heroAiQueryService` / `notifyService` / `effectManager` / `getCapabilityBundle()` / `HeroAiStateUtils` 静态工具 / `GameUnitUtils` |
| 调用点 | 按接收者统计 `session.` 约 1199 处、涉及 145 个文件（含 `TestCapabilitySource` 的桥接委托）；`service.` / `space.` / `playerRuntimeService.` 等同名调用不在迁移范围 |
| 命令类 | 36 个 `battle/manager/*Command.java`，全库 53 个；除 `BattleCommand` 基类（152 处引用，actor 命令通道）外，仅被 `BattleSession` 的 `new XxxCommand(...)` 使用 |
| helper 引用 | `BattleThreadGateHelper` 仅被 `BattleSession` / `BattleThreadContext`（import）/ `BattleThreadGateNoDuplicationTest` 引用 |
| 现有装配 getter | 已有 `getPlayerRuntimeService` / `getEffectManager` / `getSpawnSystem` / `getNotifyGateway` / `getPartialGateway` / `getSpaceService` / `getReconnectSnapshotService` / `getPlayerRegistry` 等；需补 `getWorldLifecycleService` / `getHeroAiQueryService` / `getNotifyService` / `getPlayerMembershipService` |
| 强源码锁 | `BattleThreadGateNoDuplicationTest`（断言 28 / 33 计数、helper 与 context 存在、`battle/world/` 零门禁模板）、`BattleFacadeBehaviorParityTest`（断言 28 / 33 计数）、`BattlePartialCapabilityGatewayParityTest`（断言 `gateHelper.guardVoid(` 存在） |
| 规则与执行点 | `.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节「所有 battle 写操作必须由 BattleSession 线程门禁收口」；执行点 `.codebuddy/agents/{architecture-reviewer,java-implementer}.md` |
| 现行主 spec | `battle-session-real-slimming` 的「线程门禁 SHALL 保留在根对象白名单职责」requirement 与「门禁退场与回归兜底」/「白名单职责保留」scenario |

## 用户裁定

「彻底迁到承载者」：28 个方法整体迁到对应承载者 / service，根对象删除 facade 方法
（132 public 再降），同步大改对象图、调用点与测试；接受规模远超 D4 字面。

## 决策

### D1 · 新增能力域窄接口与单一承载者

新建 `BattleCommandAccess`（28 方法）与 `BattleCommandAccessImpl`
（`implements BattleCommandAccess, InBattleService`，唯一字段 `final BattleSession session`，
经 `session.getXxx()` 装配 getter 延迟解引用真实 service）——与 B1 的 5 个 GAP 承载者同构，
满足主 spec「能力域承载者 SHALL 职责单一且早构造解环」的形状约束。
方法体 = 原根对象方法体去掉 `gateHelper.guardVoid(...)` 投递分支，**保留 `shouldSkip`
参数校验**（改写为 `if (shouldSkip) { return ...; }`），其余同步执行体逐字不变。

理由：28 个方法跨 8 类 service，若分散补到 15 个既有窄接口会同时改 8 个接口 + 8 个承载者
且破坏既有接口的方法数契约（源码锁 `DECLARED_METHOD_COUNTS`）；集中到 1 个「战斗命令入口」
能力域更内聚、可回归，也符合 D4「由对应承载者直接委托到 service」。

### D2 · bundle 扩到第 16 个能力域

`BattleCapabilityBundle` 增 `BattleCommandAccess commandAccess` 字段、implements
`BattleCommandAccess`，补 28 个单行委托方法；`BattleAssembler` 在早构造区创建
`commandAccess = new BattleCommandAccessImpl(session)` 并作为第 16 个实参注入 bundle。
`TestCapabilitySource` 与 `TestBundles.from(...)` 同步补接口 / 字段 / 委托。

### D3 · 根对象收敛与死代码清理

`BattleSession` 删 28 个 facade 方法、`gateHelper` 字段及其构造、补所需装配 getter；
删除 36 个门禁 `*Command` 类与 `BattleThreadGateHelper`。
**保留** `BattleCommand` 基类、`BattleThreadContext.submitCommand` 与
`BattleActorRuntime` 的 actor 命令通道（那是跨线程 command 通道，不是 D4 的门禁投递）。

### D4 · 调用点迁移（编译日志驱动）

`session.xxx(...)` → `session.getCapabilityBundle().xxx(...)`，仅对 `BattleSession`
接收者形态迁移；`service.` / `space.` / `playerRuntimeService.` 等同名调用不动。
`TestCapabilitySource` 中 B3 留下的 `session.xxx` 桥接委托改为 `bundle().xxx`。
按 `mvn test-compile` 日志「文件 + 行号 + 符号」循环收敛，避免正则误伤方法名与窄接口变量。

### D5 · 规则、agent 与源码锁真红

`.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节改为「battle 逻辑层单虚拟线程
actor 内直接委托 service；跨线程 SHALL 只经并发队列投递命令」，删除
「所有 battle 写操作必须由 BattleSession 线程门禁收口」；同步 2 个 agent 检查表。
3 个源码锁演进为 B4 终态：断言根对象零 `gateHelper.` / 零 `guardVoid(`、
`battle/manager/` 无门禁命令类、helper 文件不存在、承载者零门禁模板，
以真红验证「回添门禁或命令类即 FAIL」；SHALL NOT 删除断言或降低强度。

### D6 · 主 spec 反转

MODIFIED `battle-session-real-slimming` 的「线程门禁」requirement 为
「线程门禁 SHALL 退场并收敛到能力域承载者」，保留 scenario 名称
「门禁退场与回归兜底」；「白名单职责保留」scenario 补记 28 个命令入口已迁出。

### D7 · 分批（连续执行，逐批 commit）

1. 立项与基线；2. 新建窄接口 / 承载者 / bundle 扩字段（先保证可编译）；
3. 根对象删方法 + 补 getter；4. 调用点迁移与测试收敛；
5. 删命令类 / helper + 规则 / agent / 源码锁 / spec 同步；
6. 全量回归 + 12 步门禁 + 归档同步主 spec。

## Risks / Trade-offs

- **[参数校验]** `guardVoid` 的 `shouldSkip` 是唯一的入参校验，随门禁一起删会造成
  行为回归；D1 明确逐字保留，靠全量回归兜底。
- **[行为等价性]** 单 actor 归属下 `shouldEnqueueToBattleThread()` 本不触发，去掉异步
  投递不改变 owner 线程内的执行顺序；协议 / 战斗数值 / C++ 对齐结论逐字不变。
- **[调用点扩散]** 约 1199 处 `session.` 调用、145 个文件，按编译日志驱动循环收敛，
  SHALL NOT 一次性正则全量改写后统一验证。
- **[bundle 规模]** 213 → 241 方法，仍在 `Java源文件规模规范.md` 的 2000 有效行内。
- **[CRLF/编码]** 既有 Java 纯 CRLF → 用 Python 按原行尾构造追加；新文件 UTF-8 无 BOM + LF。
- **[JVM 热更]** 删 36 个类 + 28 个方法属结构变更，走停服更新，非 patch。

## 架构原则对照

- SRP / A1：根对象只做 DI 根 / 生命周期 / 线程边界 / 装配 getter；28 个命令入口由
  单一能力域承载者承接；跨线程只经并发队列投递命令。
- OCP / DIP：调用方依赖 `BattleCommandAccess` 窄接口，不依赖根对象具体方法。
- A10：一文件一主体、无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch。
- 线程归属：in-battle 单 actor，零额外加锁。

## Migration Plan

1. 逐批实施，每批编译 + 定向回归；任一环节 RED 即停在该批定位根因。
2. 全部完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
3. 仅本地 commit，不 push。

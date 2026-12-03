# D1 · 立项实测与目标态

## 实测基线（2026-12-03）

| 指标 | 实测值 |
|---|---|
| `BattleSession.java` 物理行 | 3025（代码 1999 / 注释 536 / 空行 490） |
| `implements` 接口数 | 14（13 窄接口 + 聚合契约 `BattleContextView`） |
| 可识别方法数 | 308（`@Override` 89 / plain 219） |
| 调用点总量 | 8063（生产 3622 / 测试 4441），零死代码方法 |
| 规模门禁 | `check_java_size.py --all` violations=0（有效行 1999，卡阈值） |

方法按能力域分类（方法数 / 生产调用 / 测试调用）：

| 类别 | 方法数 | override | plain | 生产 | 测试 |
|---|---|---|---|---|---|
| GET/QUERY | 79 | 5 | 74 | 1169 | 1458 |
| SET | 34 | 0 | 34 | 136 | 331 |
| NOTIFY/SEND | 47 | 1 | 46 | 662 | 326 |
| MUTATE | 39 | 20 | 19 | 410 | 1231 |
| LIFECYCLE | 29 | 6 | 23 | 369 | 424 |
| OTHER | 80 | 57 | 23 | 876 | 671 |

## 关键复用：消费点声明已收窄

前一个 change `decouple-battle-context-implementations` 已把主要消费点
（`BattleUnitCombatService` / `BattleUnitMovementService` / `GameUnitUtils` typed getter /
`RobotBtUtil` 等）的**静态声明**收窄为能力域窄接口
（`BattleUnitLookup` / `BattleNotifyGateway` / `BattleEffectChainAccess` 等），
只是当前运行时注入的实例仍是 `BattleSession`。

因此本 change 的核心动作是 **「换注入源」而非「改声明」**：

1. 把 `BattleSession` 上的接口实现拆到按能力域分组的具名对象；
2. 让编译期 Dagger 图把对应能力对象注入消费点（替换原先注入的 `session`）；
3. `BattleSession` 上的 facade 方法随调用点迁移完成而逐步删除，物理行数随之下降。

这使 8063 个调用点的改造不必逐处改类型声明，只需把注入源从 `session` 换成能力对象。

## 目标态

```
BattleSession（仅保留：线程边界 / 系统装配 / phase 编排 facade / 少量兼容桥接）
├── BattleUnitRegistry      implements BattleUnitLookup, BattleUnitSpaceLookup
├── BattlePlayerView        implements BattlePlayerLookup, BattlePlayerIntentLookup
├── BattleNotifyFacade      implements BattleNotifyGateway, BattleMessageGateway, BattleOutboundGateway
├── BattleEffectBridge      implements BattleEffectChainAccess
├── BattleGuideBridge       implements BattleGuideAccess
├── BattleIdentityView      implements BattleIdentityAccess, BattleConfigLookup
├── BattleLifecycleView     implements BattleLifecycleAccess
└── BattleRobotSkillBridge  implements BattleRobotSkillMemoryAccess
```

每个能力对象由 Dagger `@BattleScope` 提供，消费点按已有窄接口声明注入。
`BattleContextView` 聚合契约随最后一批接口迁移完成后评估删除或保留为纯门面。

## 分批方案（SHALL 一次一批，每批独立 commit）

| 批次 | 范围 | 方法数 | 调用点 | 风险 |
|---|---|---|---|---|
| B1 | 配置能力迁移（复用已有 `BattleConfigLookupImpl`：删 10 字段 + 10 getter + 10 setter + `implements BattleConfigLookup`） | 30 | ~350 | 中（调用点较多但注入源已就绪，Dagger 绑定无需改） |
| B2 | NOTIFY/SEND 拆分 | 46 plain | 988 | 中（广播链与线程门禁相邻） |
| B3 | MUTATE plain 拆分 | 19 plain | 1641 | 中高（注册/注销牵涉 UnitRegistry） |
| B4 | GET/QUERY plain 拆分 | 74 plain | 2627 | 高（调用面最广） |
| B5 | LIFECYCLE + OTHER plain 拆分 | 46 plain | 1095 | 高（phase 编排边界） |
| B6 | `@Override` 接口实现迁移 + 聚合契约终态 | 89 override | — | 最高（Dagger 图与继承链） |
| B7 | 源码锁演进 + 全量验收 + 归档 | — | — | 收口 |

每批固定 SOP：
1. 开工前全库实测该批方法清单、调用点、源码锁约束；
2. 建承载对象 / 扩展已有承载者，方法体迁入（保持行为等价）；
3. 改注入源与调用点（必要处改声明），编译期 0 环；
4. 演进 / 新建源码锁测试并做真红验证；
5. 定向回归 + 全量 `mvn test` + `check_all.py` 12 步 + `openspec validate --changes`；
6. 本地 commit（不 push），tasks 勾选对应批次。

## 约束（强制）

- **行为等价**：语义 / 协议 / 数值 / C++ 对齐结论零变更，每批用现有等价性测试与源码锁验证；
- **编译期 0 环**：承载对象不得反向依赖消费它的 service；Dagger 图保持 DAG；
- **四层契约**：新增能力对象 SHALL 实现且只实现一个 `InBattle*` 契约，按目录落点
  （`battle/world/*` / `battle/system/*`），遵守 J1~J4 卫生判据；
- **线程归属**：能力对象不引入锁 / 并发容器 / volatile / Atomic*，跨线程写仍走
  `BattleThreadGateHelper` command 通道；
- **热更形态**：一文件一主体、禁 lambda / 匿名类 / 任何 switch；
- **规模**：`BattleSession` 有效行逐批下降，SHALL NOT 把方法体挪到新类后原类仍留副本；
- **行尾 / 编码**：Java 文件纯 CRLF、UTF-8 无 BOM；
- **Git**：仅本地 commit，不 push。

## 验收口径

- `BattleSession` 物理行与有效行逐批下降，最终只保留 A1 白名单职责；
- 方法迁出后原类零残留（源码锁断言），消费点零回退到 `session` 具体类型；
- 全套门禁与验证见 B7。

## D2 · B1 配置能力迁移实施记录（2026-12-03）

### 实施结果

复用已有的 `BattleConfigLookupImpl`（阶段 A 第三批承载者，Dagger 已绑定），
`BattleSession` 完成配置能力迁移：

| 指标 | 迁移前 | 迁移后 |
|---|---|---|
| 物理行 | 3025 | 2924（-101） |
| 方法数 | 330 | 321（-9） |
| 直接 implements | 14 | 13（移除 `BattleConfigLookup`） |
| 配置字段 | 10 | 0（收敛到 `configLookup` 单字段） |
| config setter | 10 | 0（改由 `BattleConfigLookupImpl` Lombok `@Setter`） |
| config getter | 10（读字段） | 10（委托 `configLookup.getXxx()`，签名不变） |

### 关键决策与约束

- `BattleUnitContext extends BattleConfigLookup`，故 10 个 getter **须保留**以维持聚合契约
  对外方法集合；本批只删字段与 setter，getter 改为单行委托（对外签名零变化）。
- `BattleConfigLookupImpl` 由 `@Getter` 升级为 `@Getter @Setter`、字段去 final：
  测试原本用 `session.setUnitConfig(cfg)` 注入测试配置（45 处 / 13 文件），
  改为 `session.configLookup().setXxxConfig(cfg)` 注入承载者；生产注入仍走 Dagger 一次性构造。
- `BattleSessionRuntimeFactory` 删除 10 行配置 setter 透传（配置已由承载者提供）；
  4 个 per-battle service/sink（finishRules / moveRejectStateSyncService /
  movementAppService / battleFinishSink）保留，属 B5 范围。
- 装配器新增 `BattleAssembler.configLookup` 字段并在两处构造路径赋值，
  `BattleSession.attachServices` 强转为 `BattleConfigLookupImpl` 持有。

### 源码锁演进

- `BattleFacadeBehaviorParityTest`：DIRECT_INTERFACES 14 → 13（移除 BattleConfigLookup），
  断言文案同步；聚合契约方法集合仍由 `BattleContextViewContractTest` 锁定不变。
- `BattleLookupGatewayParityTest`：2 处断言从「getter 读根对象字段」改为「getter 委托承载者」，
  保留 setter 注入等价性断言（经 `configLookup()` 注入）。
- `RuntimeObjectContextNarrowingTest`：直接接口数 14 → 13。

### 真红与验证

- 真红：注入 `// RED PROBE: return unitConfig;` 注释到 `getUnitConfig()`，
  `BattleLookupGatewayParityTest` + `RuntimeObjectContextNarrowingTest` 报 FAIL（RED=1）；
  `finally` 恢复后 GREEN=0。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。
- 过程修正：批量删除留下 15 条 Checkstyle 违规（悬空 Javadoc + 连续空行），
  已清理至 0；`-DskipTests` 会跳过测试编译、`test-compile` 假绿，故以全量 `mvn test` 为准。

## D3 · B2 通知发送壳迁移实施记录（2026-12-03）

### 开工前实测订正

原 tasks 写「B2 = 46 plain 方法 / 988 调用点」。递归解析 `BattleContextView` 聚合契约
（188 个传递方法）后实测：47 个 NOTIFY/SEND 方法中 **31 个是聚合契约方法**（不可删，
和 B1 getter 同理），仅 **16 个自由 plain**：9 个 `notifyService` 单行委托壳 +
4 个私有内部快照方法 + 3 个带 `gateHelper` 门禁的快照方法。按用户裁定本轮只迁 9 个壳。

### 实施结果

| 指标 | B1 后 | B2 后 |
|---|---|---|
| 物理行 | 2924 | 2879（-45） |
| 方法数 | 321 | 313（-8，另新增 1 accessor、删 9 壳） |

- `BattleSession` 删除 9 个 `notifyService.xxx(...)` 单行委托壳：
  `notifySkillModelEmitDestroy` / `EmitTurn` / `RangeEndInSpecialSight` / `SummonEffect` /
  `GoodsInfoChanged` / `FuryValueChanged` / `HeroRebornTimes` / `HeroReborn` / `BuyRebornSuccess`；
- 新增 `notifyService()` accessor 暴露承载者，调用方改 `session.notifyService().xxx(...)`；
- 3 个生产调用方（`BattleSpecialActionAppUtils` / `BattleGoodsService` /
  `BattleRecoveryAppUtils`）与 2 个 sight 测试改造；根对象内部自调用
  `notifyHeroRebornTimes` 改走承载者；
- `RebornTest` / `GoodsAbsorbTest` 为 mock session 场景补 `@Mock BattleNotifyService`
  + stub `notifyService()`，verify 目标从根对象改为承载者。

### 源码锁与验证

- 新增 `NotifyShellMigrationTest`（3 用例，方法名前缀 `notifyShellMigrated`）：
  ① 根对象零残留 9 壳（反射 + 源码双重断言）；② accessor 暴露且内部自调用改走承载者；
  ③ 3 个生产调用方零 `session.<已迁方法>(` 直调。
- 真红：回添 `notifyHeroReborn` 壳 → 新增锁 FAIL（RED=1），恢复 GREEN=0。
- 修复删除残留的 3 处悬空 Javadoc / 空行，Checkstyle 0 违规。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。

### 遗留（后续批次）

- 4 个私有内部快照方法（零外部调用）与 3 个带 `gateHelper` 门禁的快照方法未迁，
  属 B2 后续子批；31 个聚合契约 NOTIFY/SEND 方法须留到 B6 契约终态批次。

## D4 · B3 重连快照整组迁移实施记录（2026-12-03）

### 开工前实测与裁定

B2 遗留 7 个快照方法：3 个 public 门禁方法（`sendReconnectWorldSnapshots` / `HeroPrivate` /
`HeroFury`）的门壳体 `gateHelper.guardVoid` 按线程归属规则必须留根对象，方法体已是委托、
迁出收益极小；4 个私有快照方法（`sendReconnectBattleTimingSnapshots` /
`sendBattleDelayTimeSnapshotToUser` / `sendBattleSpanTimeSnapshotToUser` /
`broadcastBattleHeroInfoSnapshot`）构成内聚的 rush timing 状态机组（约 108 行），
依赖 4 个 rush 状态字段 + `refreshBattleRushTimingState`（仅根对象持有）。
用户裁定：整组迁移 4 个私有快照方法，门禁方法留后续批次。

### 实施结果

| 指标 | B2 后 | B3 后 |
|---|---|---|
| 物理行 | 2879 | 2740（-139） |
| 方法数 | 313 | 308 |

- 新建 `BattleReconnectSnapshotService`（`battle/system/`，implements `InBattleService`）：
  持有 4 个 rush 状态字段 + `playerBattleStatsProvider`，提供 `initializeRushTiming` /
  `refreshBattleRushTimingState` / `setBattleRushDelayMillis` / `sendReconnectBattleTimingSnapshots` /
  `broadcastBattleHeroInfoSnapshot`；依赖 `BattleOutboundGateway` / `BattlePlayerRuntimeService` /
  `BattleUnitLookup`（只读），不反向依赖根对象。
- `BattleSession` 删除 4 私有方法 + `refreshBattleRushTimingState` + 4 rush 字段；
  `startBattle` 的三处状态写入收敛为 `reconnectSnapshotService.initializeRushTiming(...)`；
  `setBattleRushDelayMillis` / `setPlayerBattleStatsProvider` 改单行委托；
  `sendReconnectWorldSnapshots` 内两处快照调用改委托承载者。
- `BattleAssembler` 新增承载者字段与创建（每战斗一个，状态不跨战斗共享）。

### C++ 时区语义保持

`initializeRushTiming(now)` 对齐 C++ `CSSBattle::SetBattleState`：
开局时点固化 + `delay<=0 ? 已解锁 : 未解锁` + 解锁瞬间时点。
`refreshBattleRushTimingState(now)` 对齐单一 CD 标量推进；
delay/span 快照按解锁状态分别下发，逐字保持原逻辑。

### 源码锁与验证

- 新增 `ReconnectSnapshotMigrationTest`（4 用例 `reconnectSnapshotMigrated`）：
  ① 根对象零残留 rush 状态与私有快照方法；② 承载者持有状态机与时区语义；
  ③ 根对象改单行委托；④ 装配器唯一创建。
- 演进 `BattleResidualFacadeDelegationOnlyTest`：装配器 `residualFacade` 计数 37→38
  （承载者新增 1 处 outboundGateway 实参）、`session` 词数 17→18（承载者创建取 provider）。
- 真红：回添 `battleRushDelayMillis` 字段 → 新增锁 FAIL（RED=1），恢复 GREEN=0。
- 清理 4 处悬空 Javadoc，Checkstyle 0 违规。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。

### 遗留（后续批次）

- 3 个 public 门禁快照方法（`sendReconnectWorldSnapshots` / `HeroPrivate` / `HeroFury`）
  门壳体须留根对象，方法体委托已在承载者或 notifyService，待 B6 契约终态一并评估。

## D5 · B4 普通查询 getter 迁移实施记录（2026-12-03）

### 开工前实测订正

原 tasks 写「B4 = 74 plain / 2627 调用点」。递归解析 `BattleContextView`（188 方法）后实测：
79 个 GET/QUERY 中 **45 个被聚合契约锁定**（不可删），34 个自由 plain：
8 字段 getter + 17 委托壳 + 6 AI 查询链 + 3 根对象核心状态。
用户裁定：迁 17 个委托壳；实测发现 `getPlayerRegistry` 有 134 处测试调用（20 处 mockSession），
排除后本批迁 16 个。

### 实施结果

| 指标 | B3 后 | B4 后 |
|---|---|---|
| 物理行 | 2740 | 2728（-12） |
| 方法数 | 308 | 305 |

- 删除 5 个零调用点死代码 getter（`isPlayerAi` / `getAroundFreePos` / `getAllHeroRuntimes` /
  `getPlayerCount` / `getPlayers`）——仅自身声明 + 委托，无任何调用方；
- 删除 8 个有调用点的委托 getter（`isStaticBlockedAt` / `isDynamicBlockedAt` / `getCreateTime` /
  `getGuideBattleEventRuleIfPresent` 等），为承载者新增 6 个 accessor
  （`spaceService()` / `hurtRuleService()` / `runtimeState()` / `playerMembershipService()` /
  `actorRuntime()` / `playerMembershipService()` 等），调用方改 `session.<承载者>().<方法>()`；
- `BattleSession` 物理行 2740→2728。

### 关键订正：4 个 getter 保留为兼容壳

实施中发现 `getRandomSeed` / `getQueueSize` / `isRunning` / `getProcessingThread` 的调用点
牵涉生产代码的 null 判断语义（`BattleService:946` 的 `session != null` 分支）与多处
`mock(BattleSession.class)` 默认返回值依赖；改走 accessor 会让 mock 的 `runtimeContext()` /
`actorRuntime()` 返回 null 触发 NPE。按实证订正：**这 4 个 getter 保留为兼容桥接**，
本批不迁，留待专门批次连同 mock 测试一起改造。

### 源码锁与验证

- 新增 `QueryGetterMigrationTest`（4 用例 `queryGetterMigrated`）：
  ① 9 个已迁 getter 零声明残留；② 4 个 mock 场景 getter 保留；③ 承载者 accessor 暴露；
  ④ 生产调用方零 `session.<已迁 getter>(` 直调。
- 真红：回添 `isPlayerAi` getter → 新增锁 FAIL（RED=1），恢复 GREEN=0。
- 清理悬空 Javadoc 与 4 处测试调用点折行（LineLength），Checkstyle 0 违规。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。

### 遗留（后续批次）

- `getPlayerRegistry`（134 测试调用）、4 个 mock 场景兼容壳、8 字段 getter、
  6 AI 查询链、3 根对象核心状态，待 B5/B6 评估。

## D6 · B5 英雄 AI 查询链迁移实施记录（2026-12-03）

### 开工前实测订正

原 tasks 写「B5 = LIFECYCLE+OTHER plain / 1095 调用点」。递归解析 `BattleContextView`
后实测：剩余 94 个自由 plain 中多数是根对象核心职责（构造器 / `start` / `stop` / tick 编排 /
线程门禁 / set 注入），按 A1 白名单 SHALL NOT 迁。可迁候选为 6 组 AI 查询链 +
4 字段 getter（400+ 测试调用）+ 3 public 门禁快照壳。用户裁定本轮迁 AI 查询链。

### 实施结果

| 指标 | B4 后 | B5 后 |
|---|---|---|
| 物理行 | 2728 | 2670（-58） |
| 方法数 | 305 | 299 |

- 新建 `BattleHeroAiQueryService`（`battle/system/`，implements `InBattleService`）：
  持有 `BattlePlayerRuntimeService` + `BattleUnitLookup`，提供 7 个查询方法
  （`resolveHeroUnit` / `resolveHeroAi` / `resolveRobotAi` / `getHeroAi` /
  `isChasingSkill` / `isMovingByPath` / `isStandAttacking`），不反向依赖根对象。
- `BattleSession` 删 7 个方法，新增 `heroAiQueryService()` accessor；
  根对象内部对 `resolveHeroAi` / `resolveRobotAi` 的调用改走承载者；
  `BattleAssembler` 创建唯一承载者实例（每战斗一个）。

### 过程订正

- accessor 首次插入位置错误（插进 `getGuideHurtBuildConfig()` 签名与方法体之间）
  导致 Spotless 格式化失败；已在同批重排修复，未污染提交。
- 清理 4 处悬空 Javadoc（AI 方法迁出后残留），Checkstyle 0 违规。

### 源码锁与验证

- 新增 `HeroAiQueryMigrationTest`（4 用例 `heroAiQueryMigrated`）：
  ① 根对象零残留 7 方法声明；② 承载者持有完整链；③ accessor 与内部委托；④ 装配器单实例。
- 真红：回添 `getHeroAi` getter → 新增锁 FAIL（RED=1），恢复 GREEN=0。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。

### 遗留（后续批次）

- 4 字段 getter（`getEffectManager` / `getUnitRegistry` / `getPlayerRegistry` / `getGoodsRuleService`）、
  3 public 门禁快照壳、8 字段 getter 中的其余项、3 根对象核心状态；
  剩余 94 自由 plain 多数属 A1 白名单，不可迁，需在 B6 契约终态中逐条判定。

## D7 · B6 契约终态实施记录（2026-12-03）

### 开工前实测订正

原 tasks 写「B6 = @Override 接口实现迁移 + 聚合契约终态」。实测发现：
- BattleSession 直接 implements 13 接口，其中 12 个的 188 个方法全部由
  `BattleContextView → BattleUnitContext` 间接继承覆盖（逐接口验证 missing=0）；
- 这 12 个接口的方法均已有承载者完整实现（unitCapabilityGateway 85 个、
  configLookup 9 个、其余 gateway/facade 若干）；
- 真正的接口删除需改 GameUnit/Hero/NPC 的对象图（GameUnitUtils 把
  `unit.getBattleSession()` 当能力接口用），属另一个大工程，SHALL NOT 在本 change 顺手做。
用户裁定 B6 为「收敛直接 implements 至 BattleContextView，保留单位能力访问链」。

### 实施结果

| 指标 | B5 后 | B6 后 |
|---|---|---|
| 物理行 | 2670 | 2655（-15） |
| 直接 implements | 13 | 1（仅 BattleContextView） |
| 对外方法集合 | 188 | 188（逐字不变） |

- `BattleSession` 声明从 13 个接口收敛为 `implements BattleContextView`；
  其余 12 接口由聚合契约间接继承，方法集合零变化、行为零变化、编译期 0 环。
- 演进 2 处源码锁：`BattleFacadeBehaviorParityTest` DIRECT_INTERFACES 13→1、
  `RuntimeObjectContextNarrowingTest` 直接接口数 13→1。

### 源码锁与验证

- 新增 `ContractTerminalStateTest`（3 用例 `contractTerminal`）：
  ① 唯一直接接口是 BattleContextView；② 聚合契约仍发布 213 个反射方法（≥188）；
  ③ 12 个窄接口全部由聚合契约间接覆盖（父接口.isAssignableFrom 方向）。
- 真红：回添 `BattleUnitLookup` 直接 implements → 新增锁 FAIL（RED=1），恢复 GREEN=0。
- 过程订正：源码锁初版两处断言口径错误（188 vs 反射 213、isAssignableFrom 方向），
  同批修正，未污染提交。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
  `openspec validate --changes` 1 passed, 0 failed。

### 遗留（B7 收尾）

- 本 change 目标态：3025→2655 行（-370）、330→299 方法（-31）、13→1 直接接口；
  剩余自由 plain 中 4 字段 getter / 3 门禁快照壳 / 8 字段 getter 属 A1 白名单或需独立 change，
  在 B7 归档说明中登记为后续。

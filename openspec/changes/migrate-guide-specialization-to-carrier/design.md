# Design（2026-12-05 · GuideBattleSession 特化判定迁移）

## 立项实测（2026-12-05，动手前）

| 项 | 实测 |
|---|---|
| `GuideBattleSession` 覆写 | 4：`supportsGuideBattleSpecialization()`（public boolean）+ `processSpecializedHeartbeat` / `processSpecializedTimeout` / `onBattleFinished`（包级 void） |
| 根对象入口 | `BattleSession:592` `supportsGuideBattleSpecialization()` 返回 false；`BattleSession:999/1004` guide step 门禁与告警 |
| 装配期调用 | `BattleSessionModule:64` 按 `session.supportsGuideBattleSpecialization()` 决定是否 `enableGuideBattleEventRule()` |
| 承载者现状 | `BattleGuideAccessImpl:26-28` 委托回 `session.supportsGuideBattleSpecialization()`；早构造于 `BattleAssembler:190` |
| 已走窄接口的调用点 | `BattleSpawnSystem:367`（`guide.supportsGuideBattleSpecialization()`）、`BattleCapabilityBundle:1178`（`guideAccess.supports...`）、`BattleGuideEventService` / `BattleUnitEventBridgeService` 注入 `BattleGuideAccess` |
| 生命周期钩子调用 | `BattleLifecycleCoordinator:89/95/96` 经 `session.onBattleFinished()` / `processSpecializedHeartbeat` / `processSpecializedTimeout` |
| 建战入口 | `BattleSessionModule:56` 按 `seed.getBattleType() == SceneBattleType.GUIDE1` 创建 `GuideBattleSession`；测试侧 `BattleSessions.createGuide` 强转 |
| 相关测试 | `BattleSessionGuideSpecializationTest`（3 用例）、`BattleSessionRuntimeFactoryTest`、`BattleDiSmokeTest:131`、`SolderWaveSpawnTest:214`、`BattlePartialCapabilityGatewayParityTest:205` 源码锁、`TestCapabilitySource:1878` |
| 现行主 spec | `battle-session-real-slimming` 的「白名单职责保留」scenario 要求 `GuideBattleSession` 生命周期钩子 SHALL 保留 |

## 用户裁定

按 D5 只迁标志：3 个生命周期钩子保留在 `BattleSession` 继承链（A1 白名单「少量多态」），
`GuideBattleSession` 保留为薄子类；不做「彻底去子类」（不删 `GuideBattleSession`、
不改 `BattleSessionModule` 的建战分支、不 MODIFIED 主 spec 的钩子结论）。

## 决策

### D1 · 标志承接，装配期按实例类型写入

`BattleGuideAccessImpl` 增加 `private final boolean guideSpecialized`，构造签名改为
`BattleGuideAccessImpl(BattleSession session, boolean guideSpecialized)`；
`BattleAssembler` 早构造时传 `session instanceof GuideBattleSession`。
`supportsGuideBattleSpecialization()` 返回该标志，删除 `session.supports...()` 委托。

理由：D5 原文「装配期按 `GuideBattleSession` 实例类型写入」；`BattleAssembler` 持有
`BattleSeed`，也可按 `seed.getBattleType()` 写，但按实例类型写可让测试侧
`BattleSessions.createGuide` 与生产共用同一判定源，且不需要给 `BattleGuideAccess` 增加
第二个能力域。标志是构造期一次写入、运行期只读的普通引用，不引入锁 / volatile / 并发容器。

### D2 · 三处根对象判定调用点换源

| 调用点 | 换源 |
|---|---|
| `BattleSession.handleGuideStepComp` 门禁与 LOGGER 参数 | `getCapabilityBundle().supportsGuideBattleSpecialization()` |
| `BattleSessionModule:64` | `assembler.guideAccess.supportsGuideBattleSpecialization()`（装配器已早构造并暴露该字段） |
| `BattleGuideAccessImpl` 自身 | 返回标志（D1） |

`BattleSession.supportsGuideBattleSpecialization()` 与 `GuideBattleSession` 覆写删除后，
全库 SHALL NOT 再出现 `session.supportsGuideBattleSpecialization()` 形态。
`BattleSpawnSystem` / `BattleCapabilityBundle` 已走 `BattleGuideAccess`，行为逐字不变。

### D3 · 生命周期钩子与建战分支保留

`processSpecializedHeartbeat` / `processSpecializedTimeout` / `onBattleFinished` 3 个钩子、
`GuideBattleSession` 的 3 个观测 getter、`BattleSessionModule` 的 GUIDE1 建战分支
全部保留。主 spec「白名单职责保留」scenario 仅补一句「特化判定由承载者标志承接」，
SHALL NOT 改写钩子保留结论。

### D4 · 源码锁真红纪律

`BattlePartialCapabilityGatewayParityTest:205` 的
`assertTrue(source.contains("supportsGuideBattleSpecialization()"), "GuideBattleSession 覆写入口 SHALL 保留")`
演进为「回添根对象覆写入口即 FAIL」的反向断言 + 对 `BattleGuideAccessImpl` 标志的源码锁。
`BattleSessionGuideSpecializationTest` 的 `session.supports...()` 断言改为经
`session.getCapabilityBundle().supports...()`（能力域集合委托到承载者）；
`BattleSessionRuntimeFactoryTest` 同理。SHALL NOT 删除断言或降低强度。

### D5 · 分批（连续执行，逐批 commit）

单批实施（实测改动面约 10 个文件）：实测 → 改代码 → 源码锁真红 → 定向测试 →
全量 `mvn test`（8 模块）→ `python scripts/ci/check_all.py`（12 步）→
`openspec validate --changes` → 本地 commit → 归档同步主 spec → 本地 commit。

## Risks / Trade-offs

- **[装配顺序]** `guideAccess` 在 `BattleAssembler` 构造早期创建（早构造区），标志写入必须
  在 bundle 构造前完成；顺序不可换，否则 `BattleCapabilityBundle` 拿到未初始化标志。
- **[行为等价性]** guide step 门禁、出兵抑制（`BattleSpawnSystem`）、DI 冒烟与
  `BattleSessions.createGuide` 强转均依赖该判定；用
  `BattleSessionGuideSpecializationTest` / `SolderWaveSpawnTest` / `BattleDiSmokeTest`
  与全量回归兜底，协议 / 战斗数值逐字不变。
- **[CRLF/编码]** 既有 Java 文件纯 CRLF → 用 Python 按原行尾构造追加；新文件 UTF-8 无 BOM + LF。
- **[JVM 热更]** 删除方法属结构变更，按 `JVM热更友好编码规范.md` 走停服更新，非 patch。

## 架构原则对照

- SRP：`BattleGuideAccessImpl` 只承接引导战能力域；`BattleSession` 只做根 / 生命周期 /
  线程边界 / 装配，不再承接特化判定。
- OCP / DIP：判定由可注入的窄接口承载者提供，调用方依赖 `BattleGuideAccess` 而非子类覆写。
- A1：3 个钩子保留在白名单，其余能力判定下沉到承载者；A10 一文件一主体、无 lambda /
  switch；线程归属 in-battle 单 actor，零额外加锁。

## Migration Plan

1. 单批实施，逐项验证；任一环节 RED 即停在该批定位根因，SHALL NOT 用基线放行。
2. 全部完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
3. 仅本地 commit，不 push。

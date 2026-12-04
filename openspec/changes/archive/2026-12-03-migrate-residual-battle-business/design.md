# D1 · 立项实测与目标态

## 实测基线（2026-12-03）

`BattleSession.java`：物理 2656 行 = 代码 1757 / 注释 470 / 空行 429；
277 方法（229 个 ≤3 行薄方法 / 48 个 >3 行）。

48 个 >3 行方法分类：GATE 30 / ASSEMBLY 4 / PHASE 3 / BUSINESS 15。

## 关键判定：为什么有些业务方法必须留

- **`isAddEffectsFromCfg4ArgsOverridden`**：用 `getClass().getMethod(...)` 检测
  `GuideBattleSession` 是否覆写 `addEffectsFromCfg`。迁到承载者后 `getClass()` 变成承载者类型，
  永远检测不到子类覆写 —— 多态语义丢失，SHALL 留根对象。
- **`handleGuideStepComp`**：是消息入口（controller 角色），依赖
  `supportsGuideBattleSpecialization()` 多态判断，且 `BattleSession` 作为 `@MessageHandler`
  的委托目标；SHALL 留根对象。
- **30 个 GATE 方法**：`gateHelper.guardVoid/runVoid` 是线程边界（A1 白名单），
  方法体本身是 Command 投递样板，SHALL 留根对象。

## 目标态

新建 `BattleSightRegistrationService`（`battle/system/`，implements `InBattleService`）：

- 持有 `BattlePlayerRuntimeService` / `BattleUnitLookup` / `SightSystem`（均窄接口）；
- 承载 `addAllPlayersToSight()` / `addUserToSightForReconnect(long playerGuid)`；
- 不反向依赖战斗根对象。

`addHeroAssist` 的归属：其依赖 `resolvePlayerGuidByHeroObjGuid`（根对象私有）、
`playerBattleStatsProvider`、`unitEventBridgeService`、`battleUnicastOutbound`。
经实测，它更接近"助攻通知"能力，迁到 `BattleNotifyService`（已持有 outbound、
playerLookup 等）或新建小承载者；具体在 B2 实施时按依赖最小原则定。

## 分批

| 批次 | 范围 | 收益 |
|---|---|---|
| B1 | 2 个视野注册方法迁 `BattleSightRegistrationService` | ~50 行 |
| B2 | `addHeroAssist` 迁承载者 | ~40 行 |
| B3 | 源码锁 + 验收 + 归档 | — |

每批固定 SOP：实测 → 迁方法 → 改调用点/装配 → 源码锁真红 → 全量验证 → 本地 commit。

## 约束

- 行为等价、协议/数值/C++ 对齐结论零变更；
- 编译期 0 环、四层契约、线程归属零额外加锁、热更形态（一文件一主体/无 lambda/无 switch）；
- Java 纯 CRLF、UTF-8 无 BOM；
- 仅本地 commit，不 push。

## D2 · B1 视野注册方法迁移

- 新建 `BattleSightRegistrationService`（`battle/system/`，implements `InBattleService`），
  持有 `BattlePlayerRuntimeService` / `BattleUnitLookup` / `SightSystem` 三个窄接口，
  承接 `addAllPlayersToSight()` 与 `addUserToSightForReconnect(long)` 的实现体。
- `BattleSession` 两方法改为单行委托，内部调用点 `startBattle` / `sendReconnectWorldSnapshots`
  保持原签名；新增 `sightRegistrationService()` accessor。
- `BattleAssembler` 创建唯一承载者实例，编译期 0 环；B1 全量 `mvn test` 通过。

## D3 · B2 addHeroAssist 迁移

- 新建 `BattleHeroAssistService`（`battle/system/`，implements `InBattleService`），
  持有 `BattlePlayerLookup` / `BattleUnitLookup` / `BattleUnitEventBridgeService` /
  `BattleUnicastOutbound`，暴露 `setPlayerBattleStatsProvider` 供装配期同步战绩提供者。
- 承载 `addHeroAssist` 的助攻计算、`unitEventBridgeService.recordAssist`、
  `GSToGC.HeroAssist` 构造与单播，行为与 C++ `CSSHero::CalculateAssit` 对齐不变。
- `BattleSession.addHeroAssist` 改单行委托，新增 `heroAssistService()` accessor；
  `setPlayerBattleStatsProvider` 同步增设对承载者的注入。
- `BattleAssembler` 在 `unitEventBridgeService` 之后创建 `heroAssistService`，
  避免构造参数拿到 null；`BattleResidualFacadeDelegationOnlyTest` 的 `residualFacade`
  计数由 38 调整为 39（新增 1 处 `getBattleUnicastOutboundInternal()` 实参）。

## D4 · 源码锁与真红

- 新增 `ResidualBusinessMigrationTest`（3 个测试），锁定：
  - `addHeroAssist` 业务 token（`GSToGC.HeroAssist.newBuilder()` / `setAssist(` /
    `playerBattleStatsProvider.apply(`）在根对象零残留、承载者齐全；
  - 两个视野方法只有单行委托，`sightSystem.addUserToSight(` 在根对象零残留、承载者恰好 2 处；
  - 装配器各创建唯一承载者实例。
- 真红验证：临时在 `BattleSession.addHeroAssist` 回添 4 个业务 token，源码锁 2 个断言
  按预期失败；恢复后回绿（3/3 通过）。
- 修复 stale 本地仓库 POM：`common:1.0.0` 的 picocli 缺 version 导致单模块
  `-pl scene-server` 编译找不到 protobuf；`mvn -pl common -am install -DskipTests`
  重装后消失（非代码问题）。

## D5 · B3 验收与归档

- 全量 `mvn test` 通过（BUILD SUCCESS）；`python scripts/ci/check_all.py` 12 步全绿
  （ALL CHECKS PASSED）；`openspec validate --changes` 通过（1 passed）。
- `BattleSession` 物理 2656 → 2571（-85），有效代码 1757 → 1697（-60）；
  三个残留业务实现体的根对象方法体均只剩单行委托，行为等价。
- 收尾清理 checkstyle 2 处悬空 Javadoc（已迁方法注释残留）与 1 处缩进错位，门禁复跑全绿。
- 归档后同步 delta spec；所有 commit 留在本地，未 push。

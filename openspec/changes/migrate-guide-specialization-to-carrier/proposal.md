# Proposal: 迁移 GuideBattleSession 特化判定到能力域承载者

## Why

归档 change `2026-12-05-slim-battle-session-unit-graph` 的 design D5 明确把
`GuideBattleSession` 的多态收敛列为 B4 后续项：
`supportsGuideBattleSpecialization()` 由 `BattleGuideAccessImpl` 的 guide 标志（装配期按
`GuideBattleSession` 实例类型写入）承接，3 个生命周期钩子按 A1 白名单保留在继承链。
B 归档时该项以「测试侧覆写桥接保留」收口，未改生产子类；本 change 补齐这一步。

现状实测：`BattleGuideAccessImpl.supportsGuideBattleSpecialization()` 仍委托回
`session.supportsGuideBattleSpecialization()`，判定权落在继承链的 `@Override` 上；
`BattleSessionModule` 与 `BattleSession.handleGuideStepComp` 也直接调用根对象覆写入口，
与「能力判定由具名承载者承接」的目标态不一致。

用户 2026-12-05 裁定：本轮按 D5 只迁标志（推荐），连续做完、不中途打断，
可拆多个本地 commit，最后归档，仅本地 commit **SHALL NOT `git push`**。

## What Changes

- `BattleGuideAccessImpl` 增加 `final boolean guideSpecialized`，由 `BattleAssembler`
  早构造时按 `session instanceof GuideBattleSession` 写入；`supportsGuideBattleSpecialization()`
  返回该标志，SHALL NOT 再委托回根对象。
- 删除 `GuideBattleSession.supportsGuideBattleSpecialization()` 覆写与
  `BattleSession.supportsGuideBattleSpecialization()` 入口；`GuideBattleSession` 保留为
  仅含 3 个 A1 白名单生命周期钩子的薄子类。
- 迁移 3 处根对象判定调用点：`BattleSessionModule`（装配期启用 guide rule）、
  `BattleSession.handleGuideStepComp`（guide step 门禁与告警）、
  `BattleGuideAccessImpl` 自身；`BattleSpawnSystem` / `BattleCapabilityBundle` 已走
  `BattleGuideAccess`，无需改动。
- 演进锁定旧写法的源码锁与相关测试（回添根对象覆写入口即 FAIL），
  保持 `GuideBattleSession` 生命周期钩子行为逐字不变。

## Capabilities

### New Capabilities

- `guide-specialization-carrier`：引导战特化判定由能力域承载者标志承接，装配期写入，
  生命周期钩子保留在根对象白名单，行为等价由回归兜底。

### Modified Capabilities

- `battle-session-real-slimming`：演进「白名单职责保留」scenario，把特化判定从
  `GuideBattleSession` 覆写改为 `BattleGuideAccessImpl` 标志承接；其余 scenario 名称与
  结论逐字不变。

## Impact

- 仅 `scene-server` 的 `battle/di/` / `battle/manager/` / `battle/world/` 少量生产文件与
  `src/test` 相关测试；不改协议、线格式、战斗数值与 C++ 对齐结论。
- 纯 Java 结构重构，不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
  **不同步**对应服务器知识库（归档说明注明理由）。
- 部署形态：停服更新（结构变更，非 patch 热更）。

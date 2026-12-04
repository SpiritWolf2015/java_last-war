# 迁移 BattleSession 残留业务实现体

## Why

`shrink-battle-session-facade` 归档后，`BattleSession` 仍有 **1757 有效行**（物理 2656），
277 方法中 229 个是 ≤3 行薄方法，但 48 个 >3 行方法里混着真正的业务实现体。
归档 design D7 声称"剩余方法均为 A1 白名单职责"，实测该结论不准确——
`addHeroAssist`（40 行，内联助攻计算 + `HeroAssist` 协议构造 + 单播）等方法
并非线程边界/装配/薄转发，而是可迁的业务实现。

本 change 承接用户裁定：把这些残留业务实现体迁到承载者，继续瘦身根对象。

## 实测证据（2026-12-03）

48 个 >3 行方法分类：

| 类别 | 数量 | 处置 |
|---|---|---|
| GATE（`gateHelper.guardVoid/runVoid` + Command 投递） | 30 | 留（A1 线程边界） |
| ASSEMBLY/LIFECYCLE（构造器/attachServices/start/stop） | 4 | 留 |
| PHASE/TICK（process*Born 委托 spawnSystem） | 3 | 留 |
| BUSINESS/OTHER + PROTOCOL/BUSINESS | 15 | 逐条判定 |

15 个业务候选中逐条实测：
- **`addHeroAssist`（40 行）**：助攻数计算 + `unitEventBridgeService.recordAssist` +
  `GSToGC.HeroAssist` 构造 + 单播 → **迁**
- **`addAllPlayersToSight`（27 行）**：遍历玩家表 → 取单位阵营 → `sightSystem.addUserToSight`
  → **迁**
- **`addUserToSightForReconnect`（24 行）**：重连时取英雄阵营 → `sightSystem.addUserToSight`
  → **迁**
- `isAddEffectsFromCfg4ArgsOverridden`（20 行）：反射检测 `getClass()` 子类覆写，
  换承载者会丢失多态语义 → **留**
- `handleGuideStepComp`（13 行）：消息入口（controller 角色）+ 依赖 `supportsGuideBattleSpecialization()`
  多态 → **留**
- 其余 10 个：setter / 单行重载转发 / 2 行委托 → 留（薄方法）

## What Changes

- 新建 `BattleSightRegistrationService`（implements `InBattleService`）承载 2 个视野注册方法；
- `addHeroAssist` 迁到合适承载者（助攻计算 + 通知）；
- `BattleSession` 删这 3 个方法体，改单行委托；
- 改内部调用点（`startBattle` / `sendReconnectWorldSnapshots`）与装配点；
- 不改变战斗语义、协议、线格式、数值或 C++ 对齐结论。

## Non-Goals

- 不迁 30 个 GATE 方法（线程边界属 A1 白名单）；
- 不迁反射自检测与引导步骤入口（多态/controller 职责，已在 design 登记理由）；
- 不执行 `git push`（仅本地 commit）。

## Capabilities

### New Capabilities

- `battle-residual-business-migration`：残留业务实现体迁移与根对象瘦身的可回归契约。

## Impact

- 涉及模块：`scene-server`；
- 门禁：编译期 0 环、四层契约、线程归属、热更形态、规模门禁、CRLF、源码锁真红。

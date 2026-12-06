# Proposal（补齐泉水范围生命/法力恢复）

## Why

用户反馈「我的英雄血量不满回到初始位置，也就是在泉水范围内不会恢复血量、魔法值」。
C++ 侧 `CSSGameUnit::CheckRecover`（`SSGameUnit.cpp:107-174`）在英雄处于出生点
500 范围内时，每秒额外补 `MaxHP * 20 / 100` 与 `MaxMP * 20 / 100`（`RecoverHurt`），
这是泉水快速回血机制。Java 侧 `BattleUnitCombatService.recoverHealth/recoverMana`
只有基础恢复率（默认 1 点/秒）与 Java 自造的受伤延迟（5000ms / 3000ms），
**完全没有泉水加成**。运行日志实证（`battleId=89100/89200`）大量
`Unit xxx restored 1 HP`，说明基础恢复在跑但每秒仅 1 点，对上千 MaxHP 的英雄
肉眼不可见，且受伤后还要等 5 秒才启动 ⇒ 表现为「泉水里不回血」。

## What Changes

- 在 `BattleSystemConsts` 新增泉水判定半径与恢复比例常量（对齐 C++ 的 500 与 20%）。
- `BattleUnitCombatService.recoverHealth/recoverMana` 增加泉水判定
  （英雄 + 出生点已初始化 + XZ 平面严格小于 500），在泉水内：
  - 绕过 Java 自造的 `healthRecoverDelay` / `manaRecoverDelay`（C++ 无此门禁）；
  - 在基础恢复率上追加 `MaxHP * 0.20` / `MaxMP * 0.20`（每秒 20% 上限），
    复用既有 accumulator 与 `restoreHealth/restoreMana` 下行链。
- 不改基础恢复链、tick 接线、`BattleSession`、协议与线程模型。
- 定向测试 + 真红 + 运行实证（gate 日志 `NotifyHPChange`(26) / `NotifyMPChange`(27)
  在泉水内显著增长，scene 日志 `restored` 不再恒为 1）。

## Capabilities

### New Capabilities
- `battle-spring-recovery`：泉水范围内英雄生命/法力恢复契约。

### Modified Capabilities
无。

## Impact

- `scene-server`：`BattleSystemConsts` / `BattleUnitCombatService` + 新增测试；
  不改协议、不改线程模型、不改 `BattleSession`、不改 Unity/C++ 只读源。
- 本轮只修用户指定的泉水恢复；#4 我方箭塔实例化/攻击留后续批次。

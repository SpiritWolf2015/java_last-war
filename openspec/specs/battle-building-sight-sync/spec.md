# battle-building-sight-sync Specification

## Purpose

约束建筑类 NPC 的视野同步：按 C++ CSSNPC::IfNotNeedSynSight 抑制 GOAppear/DisappearInfo，同时保留 HPMP 等状态快照，使客户端由地图场景预置的建筑不被错误地动态创建。

## Requirements

### Requirement: 建筑类 NPC SHALL 被抑制在视野出现/消失同步之外（对齐 C++ IfNotNeedSynSight）
视野通知出口 SHALL 按 C++ `CSSNPC::IfNotNeedSynSight` 判定：`eNPCCate == eNPCCate_Building(3)` 且 `eNPCCateChild` 非 `eNPCChild_Summon(20)` / `eNPCChild_Summon_End(30)` 的 NPC SHALL NOT 出现在 `GOAppear` 与 `DisappearInfo` 中。

#### Scenario: 静态建筑不进 GOAppear（D1）

- **WHEN** 视野系统按 `MapObjCfg` 加载的 14 个静态建筑进入 watcher 视野
- **THEN** `GOAppear.info` SHALL NOT 包含这些建筑（客户端由地图场景预置，靠 `ReplaceID` 关联）
- **AND THEN** SHALL NOT 触发客户端 `can not find the resourceMonsters/Jianta_B` 与 `Handle Error msgid: 12`

#### Scenario: 建筑仍收到状态快照（D2）

- **WHEN** 被抑制的建筑进入视野
- **THEN** `NotifyHPInfo` / `NotifyMPInfo` / HeroInfo / SummonLife / State / AltarIcon 快照 SHALL 按既有链路继续下发，对齐 C++ `OnAppearInSight` 中 `SendHPMPMsg` / `SyncState` / `CheckGUnitNPCICO` 的无条件调用

#### Scenario: 抑制判定与召唤物例外（D3）

- **WHEN** `NpcUtils.isNotNeedSynSight` 判定某 NPC
- **THEN** 仅当 `npcCate == 3` 且 `npcCateChild != 20 && != 30` 时返回 true
- **AND THEN** 配置缺失、英雄、野怪、士兵、召唤建筑 SHALL NOT 被抑制

# battle-static-building-spawn Specification

## Purpose

定义战斗开局静态建筑创建与祭坛定位的契约：开局 SHALL 按 MapObjCfg 创建静态建筑并注册进战斗世界且只创建一次；祭坛兵入口 SHALL 能按协议传来的 objIdx 找到祭坛 NPC。

## Requirements

### Requirement: 战斗开局 SHALL 按 MapObjCfg 创建静态建筑并注册进战斗世界

SHALL 在战斗进入 `IN_PROGRESS`（对齐 C++ 全员 `bIfLoadComplete` 之后的 `SSBattle.cpp:324`）时，
调用 `LoadMapConfigNpc` 的 Java 等价实现，按 `map/SS_MapObjConfig.xml` 中该 mapId 的条目
创建基地 / 箭塔 / 祭坛 / 商店等静态 NPC 并 `registerUnit`；SHALL NOT 只在测试路径调用该方法。

#### Scenario: 开局创建静态建筑
- **WHEN** 战斗进入 `IN_PROGRESS` 且 bootstrap 执行
- **THEN** 该 mapId 下的静态 NPC SHALL 全部被创建并注册
- **AND** 日志 SHALL 出现静态建筑创建数量与基地登记记录

#### Scenario: 基地被登记
- **WHEN** 创建的静态 NPC 子类型为基地（`npcCate == 3 && npcCateChild == 11`）
- **THEN** 它 SHALL 被登记进基地集合（对齐 C++ `m_BuildingBaseSet`，`SSBattle.cpp:1460-1463`）
- **AND** 非基地建筑（箭塔 / 祭坛 / 商店）SHALL NOT 被登记为基地

#### Scenario: 只创建一次
- **WHEN** bootstrap 因 reenter 被再次触发
- **THEN** SHALL NOT 重复创建静态建筑

### Requirement: 祭坛兵入口 SHALL 能按协议传来的 objIdx 找到祭坛 NPC

SHALL 用创建端同源的组装方式查祭坛单位，SHALL NOT 直接拿协议传来的裸 objIdx 当单位表 key；
`reportAltarStrawSolder` 拿到的 `altarId` 是配置域的裸 objIdx，而静态建筑在单位表中的 key 是
`(battleId << 32) | objIdx`。

#### Scenario: 按 objIdx 查祭坛
- **WHEN** 收到祭坛兵上报，`altarId` 为该地图配置里的祭坛 objIdx
- **THEN** SHALL 找到对应的祭坛 NPC 单位
- **AND** 其余使用裸 objIdx 的祭坛配置口径 SHALL NOT 被改变

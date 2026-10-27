## ADDED Requirements

### Requirement: 光源半径 SHALL 为 3000 世界单位（对齐 C++ GetLightDistance）

SHALL 使用与 C++ `SSGameUnit.h:154` 相同的 3000 世界单位作为单位光源/视野半径，
SHALL NOT 把半径钳制到 200（那是已废弃的 `SSightTool.h:20` 格子边长 `c_SightCellSize`，不是视野半径）。

#### Scenario: 3000 距离内可见
- **WHEN** 单位距离 watcher 所在阵营任一光源小于 3000 世界单位
- **THEN** 该单位 SHALL 对 watcher 可见并下发 GOAppear

#### Scenario: 超出 3000 不可见
- **WHEN** 敌对单位距离超过 3000 世界单位
- **THEN** SHALL NOT 下发 GOAppear（走近后才出现，与 C++ 一致）

### Requirement: 同阵营单位 SHALL 对同阵营 watcher 永久可见

SHALL 实现与 C++ `SSightMgr.cpp:79-81` / `:238-241` 等价的 owner 旁路：
阵营 sight 内的单位对本阵营所有 watcher 可见，不做距离判定、不因距离移除。

#### Scenario: 本方基地远超 3000
- **WHEN** 本方基地距离 watcher 超过 3000
- **THEN** 基地 SHALL 仍然可见（同阵营旁路）

#### Scenario: 敌方建筑超出距离
- **WHEN** 敌方建筑距离超过 3000
- **THEN** SHALL NOT 可见（只有走近才可见）

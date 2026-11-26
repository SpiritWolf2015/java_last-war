# battle-reconnect-hero-info Specification

## Purpose
定义断线重连下发的英雄信息（`heroid` / `ifselected`）与出场 `GOAppear.obj_type_id` 的单一来源契约：由 `BattleHeroTypeAssigner` 自动分配出的 heroTypeId SHALL 在 bootstrap 战斗世界时回写 `BattleUserInfo.characterTypeId`，真人自选与分配结果为 0 的座位 SHALL NOT 被覆盖，避免 AI 座位重连读到 0 与出场不一致；`ifselected` 对齐 C++ `bIfHeroChoosed` 语义。

## Requirements

### Requirement: 自动分配出的 heroTypeId SHALL 回写到 BattleUserInfo
凡由 `BattleHeroTypeAssigner` 自动分配出 heroTypeId 的座位，SHALL 在 bootstrap 战斗世界时把该值写回对应
`BattleUserInfo.characterTypeId`，使出场（`GOAppear.obj_type_id`）与重连读到同一来源；
真人自选的 `characterTypeId > 0` SHALL NOT 被覆盖，分配结果为 0（OB 位或异常）SHALL NOT 写入。

#### Scenario: AI 座位被写回

- **WHEN** 某座位 `characterTypeId` 为空（AI 或未选英雄的真人），且分配结果为非 0
- **THEN** 该座位 `BattleUserInfo.characterTypeId` SHALL 等于分配结果
- **AND** 同一单位 `GOAppear.obj_type_id` SHALL 与之相等

#### Scenario: 真人自选不被覆盖

- **WHEN** 真人玩家 `characterTypeId > 0`
- **THEN** 该值 SHALL NOT 被分配结果覆盖

#### Scenario: 分配结果为 0 时不写入

- **WHEN** 座位是 OB，或分配结果为 0
- **THEN** `characterTypeId` SHALL NOT 被写入（保持原值）

### Requirement: 重连下发的 heroid SHALL 与出场 obj_type_id 一致
断线重连时，`NotifyReconnectInfo.ReconnectInfo.heroid` SHALL 等于该单位出场
`GOAppear.AppearInfo.obj_type_id`，SHALL NOT 出现 0 与真实值不一致的情况。

#### Scenario: AI 座位重连拿到真实 heroid

- **WHEN** AI 座位（未主动选英雄）断线重连
- **THEN** `ReconnectInfo.heroid` SHALL 等于其出场时的 `obj_type_id`（非 0）
- **AND** `ifselected` SHALL 为 true（AI 入场即已确定英雄，与 C++ 语义一致）

#### Scenario: 真人重连保持自选英雄

- **WHEN** 真人玩家选择 12345 后断线重连
- **THEN** `ReconnectInfo.heroid` SHALL 为 12345
- **AND** `ifselected` SHALL 为 true

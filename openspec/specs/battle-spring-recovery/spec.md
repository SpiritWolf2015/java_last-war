# battle-spring-recovery Specification

## Purpose

对齐 C++ `CSSGameUnit::CheckRecover` 的泉水加成：出生点 500 半径内每秒额外恢复 20% 最大生命与法力，绕过 Java 自造的恢复延迟，并经既有 HPChange/MPChange 下行链同步客户端。

## Requirements

### Requirement: 泉水范围内英雄 SHALL 每秒恢复 20% 最大生命与法力
服务端 SHALL 对齐 C++ `CSSGameUnit::CheckRecover` 的泉水加成，使回到出生点的英雄能快速回满生命与法力，并经既有 HPChange/MPChange 下行链同步客户端。

#### Scenario: 泉水内生命恢复速率（D1）

- **WHEN** 英雄出生点已初始化、当前位置在出生点 500 半径内（XZ 平面平方距离严格小于半径平方）且当前生命未满
- **THEN** SHALL 在基础恢复率之外追加 `MaxHP * 0.20` 每秒，绕过 Java 自造的 `healthRecoverDelay`
- **AND THEN** SHALL 经 `restoreHealth` 与 `notifyHealthRestored` 下发 `HPChange`(26)、reason 为 `RecoverHurt`，且 clamp 到 `MaxHP`

#### Scenario: 泉水内法力恢复速率（D2）

- **WHEN** 英雄在出生点 500 半径内且当前法力未满
- **THEN** SHALL 在基础恢复率之外追加 `MaxMP * 0.20` 每秒，绕过 Java 自造的 `manaRecoverDelay`
- **AND THEN** SHALL 经 `restoreMana` 与 `notifyManaRestored` 下发 `MPChange`(27)、reason 为 `RecoverHurt`

#### Scenario: 泉水外与出生点未初始化（D3）

- **WHEN** 英雄在出生点 500 半径外，或 `bornPosInitialized` 为 false，或基础恢复率不大于 0
- **THEN** SHALL NOT 追加泉水加成，基础恢复率与 `healthRecoverDelay` / `manaRecoverDelay` 保持既有语义
- **AND THEN** SHALL NOT 对非英雄单位触发泉水判定

#### Scenario: 常量与承载位置（D4）

- **WHEN** 声明泉水判定半径与恢复比例常量
- **THEN** SHALL 放在 `BattleSystemConsts` 顶层常量类，值分别为 500 与 0.20，对齐 C++ `CanWatch(500, ...)` 与 `MaxHP * 20 / 100.0f`
- **AND THEN** SHALL NOT 在声明 `InBattleService` 契约的 `BattleUnitCombatService` 新增 static final 常量，也不改 tick 接线或 `BattleSession`

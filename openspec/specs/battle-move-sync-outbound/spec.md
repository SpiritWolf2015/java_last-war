# battle-move-sync-outbound Specification

## Purpose

战斗内移动同步回推的装配契约：EnhancedBattleSessionManager SHALL 由显式工厂构造注入 GateServerManager，watcher 单播出口 SHALL NOT 因依赖缺失静默丢弃 NotifyGameObjectRunState 与 NotifyGameObjectFreeState。

## Requirements

### Requirement: 战斗移动同步回推 SHALL 拥有可用的 Gate 出口
`EnhancedBattleSessionManager` SHALL 由显式工厂构造注入 `GateServerManager`，其 watcher 单播出口 SHALL NOT 因依赖缺失静默丢弃 `NotifyGameObjectRunState` / `NotifyGameObjectFreeState`。

#### Scenario: 单播出口装配（D1）

- **WHEN** 启动壳装配战斗会话运行时
- **THEN** `EnhancedBattleSessionManager` SHALL 持有非 null 的 `GateServerManager`
- **AND THEN** `sendToUser` SHALL 能把移动同步消息投递到目标 Gate channel
- **AND THEN** 门禁测试 SHALL 以「移除注入」验证真红

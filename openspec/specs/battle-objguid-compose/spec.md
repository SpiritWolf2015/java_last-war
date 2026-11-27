# battle-objguid-compose Specification

## Purpose

定义战斗内 objguid 组合与出生冷却的契约：objguid SHALL 恒为正数（避免 battleId 高位符号位溢出），出生失败时 SHALL 推进冷却、SHALL NOT 每帧重试，且 objguid SHALL 保持唯一。

## Requirements

### Requirement: 战斗内 objguid SHALL 恒为正数

objguid SHALL 由 battleId 高位与低位序号组装而成，组装结果 SHALL 恒为正数（符号位恒为 0）；
SHALL NOT 直接用 `(battleId << 32)` —— battleId 是毫秒时间戳，其低 32 位的 bit31 每 2^31 ms（约 24.86 天）
翻转一次，会把符号位污染成 1。

#### Scenario: battleId 高位符号位被置位时
- **WHEN** battleId 的低 32 位 bit31 为 1（例如 1793153183242）
- **THEN** 生成的 objguid SHALL 仍为正数
- **AND** 英雄 / 静态建筑 / 小兵 SHALL 都能正常 `registerUnit` 进入战斗世界

#### Scenario: objguid 唯一性
- **WHEN** 同一场战斗内连续生成多个 objguid
- **THEN** 它们 SHALL 互不相同，且静态建筑的低位 SHALL 可还原为配置 objIdx

### Requirement: 出生失败时 SHALL 推进冷却，SHALL NOT 每帧重试

出兵逻辑在任何失败分支（配置缺失 / 非法兵种 / 非法 objguid / 创建失败）SHALL 推进下一次出生冷却；
SHALL NOT 在同一帧或下一帧立即重试。

#### Scenario: 创建失败
- **WHEN** 某条兵线创建小兵失败
- **THEN** SHALL 按单只间隔推进冷却后再尝试
- **AND** 失败日志 SHALL 带真实原因，且 SHALL NOT 每帧重复打印

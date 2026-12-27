# Spec Delta

## ADDED Requirements

### Requirement: X3 存量 SHALL 按批次销项到 dao 具名入口

`close-cross-family-pojo-batch-b` 处理的 4 个 X3 大文件 SHALL 把跨族 pojo 调用与 `new` 异族 pojo
替换为 dao 具名入口，SHALL NOT 改判据口径或新增判据例外；对应只减不增基线条目 SHALL 销项。

#### Scenario: S18 后 4 个大文件 SHALL 可回归

- **WHEN** 扫描 `BattleUnitMovementService` / `DamageService` / `AiBehaviorService` / `NpcService`
- **THEN** 这些源码 SHALL 无 X3 违规，基线对应条目 SHALL 已销项

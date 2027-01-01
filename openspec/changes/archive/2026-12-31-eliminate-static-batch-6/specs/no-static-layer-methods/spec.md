# Spec Delta

## ADDED Requirements

### Requirement: 调用方自身含 static 方法时 SHALL 与被调用 dao 一并改实例方法

四层类的 static 方法收口 SHALL 按「被调用 dao + 自身含 static 方法的调用方」
同批处理：调用方内部互相静态调用的 helper 一并改实例方法，调用方的调用方
SHALL 经 `@Inject` 构造器持有其实例，SHALL NOT 在 static 上下文里反向取图内实例。
`@BattleScope` 与 Process 族共用的调用方注入同族 unscoped `ProcessService`
属合法形态，SHALL NOT 新增第 14 步跨族引用或抬高 `readonly-snapshot` 计数。

#### Scenario: S8 静态调用链整体实例入口 SHALL 可回归

- **WHEN** 把 `ProcessAStarPathResultWriteDao.create` 或 `AStarPathFinder`
  的任一入口改回 `static`，或让 `BattleUnitMovementService` 调用点回退为
  `ClassName.findPath(...)` 形式
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` 或
  `STATIC_METHODS_INCREASE`，第 14 步 SHALL 保持零违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

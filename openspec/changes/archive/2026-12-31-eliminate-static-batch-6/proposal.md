# Proposal

## Why

里程碑 S-6 第六批：S-4 归档说明指出 `ProcessGameObjectQueryDao` / `ProcessNpcQueryDao`
等剩余 `Process*QueryDao` / `*WriteDao` 仍因「调用方自身有 static 方法、互相静态调用、
`@BattleScope` 与 Process 族共用」无法套用 S-4 / S-5 的「只改 dao + 调用方注入」形态，
SHALL 用专门子批逐类收口。本批选最小闭环 `ProcessAStarPathResultWriteDao`（1 方法）
及其唯一调用方 `AStarPathFinder`（`ProcessService`，8 个 static 方法），
一次实证上述三类形态的解法，销 2 条基线（67 → 65，702 → 693 方法）。

## What Changes

- `ProcessAStarPathResultWriteDao.create` 改实例方法，类改 `final`；
  `AStarPathFinder` 的 `findPath` 与 7 个内部 helper 一并改实例方法，
  经 `@Inject` 构造器持有 dao，7 处 `create` 调用改实例形式，
  内部 helper 互相调用不再需要静态上下文。
- `AStarPathFinder` 已被 `NavigationService`（`InBattleService`，`@BattleScope`）
  以字段注入并调用 `pathFinder.findPath(...)`；剩余唯一静态调用点
  `BattleUnitMovementService`（`@BattleScope`，`implements ProcessService`）
  补 `@Inject` 构造参数 `AStarPathFinder`，把 `ClassName.findPath(...)` 改为实例形式。
  同族注入不新增第 14 步跨族引用，`cross_scope_dependency_allowlist.txt` 计数零变化。
- 4 处测试创建点 `new AStarPathFinder()` 补 `new ProcessAStarPathResultWriteDao()`；
  测试中 `finder.findPath(...)` 原已为实例接收者形式，改实例方法后语义不变。
- 验证 `@BattleScope` 组件注入 unscoped `ProcessService` 的既有先例
  （`NavigationService` 已注入 `AStarPathFinder`），不改契约声明、不改包路径。

## Impact

- 第 19 步 `files=65 methods=693 allowlist=65 violations=0`；
  第 14 步 `AStarPathFinder` 仍为 `readonly-snapshot` 且 `refs=2` 不变；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-6：实证「调用方自身有 static 方法 / 互相静态调用」的解法是与被调用 dao
  同批改实例方法并由调用方的调用方注入实例，SHALL NOT 只改 dao 后在
  static 上下文里反向取实例。
- `@BattleScope` 与 Process 族共用的调用方（`BattleUnitMovementService`）
  经同族 `@Inject` 注入 unscoped `AStarPathFinder` 可行，
  Dagger 已有 `NavigationService` 注入同型的先例。
- `ProcessGameObjectQueryDao`（`GameObjectService` 8 static / 37 调用点）、
  `ProcessGameUnitQueryDao`（438 调用点）、`ProcessHeroQueryDao`（131 调用点）
  等大扇入类仍按「专门子批逐类收口」推进，SHALL NOT 一次性全量改写。

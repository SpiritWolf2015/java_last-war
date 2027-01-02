# Proposal

## Why

样板 change `migrate-position-query-dao-scope` 的 D4 给出「其余 19 个 `Process*Dao`
按同一模式迁移」的批量推广清单。本轮按该清单做只读批量试点（临时改动后逐字回退），
结果**推翻了批量可达性**：迁移 17 个无命名冲突的 dao（`ProcessDao` → `InBattleDao`、
移包到 `battle/world/`、去掉 `Process` 前缀、同步 154 处以上引用）后编译通过，
但两道只减不增门禁出现无法登记的连锁违规：

- 第 14 步 J10：7 个 `UNDECLARED_CROSS_SCOPE_TARGET`
  （`BattleInfoQueryDao` refs=8、`BattleUserInfoQueryDao` refs=6、
  `DamageResultQueryDao` refs=2、`GameUnitRuntimeQueryDao` refs=16、
  `HeroQueryDao` refs=10、`NpcQueryDao` refs=10、`PassiveEffectConfigQueryDao` refs=2），
  根因是 `scene-server/process/` 下的 `ProcessService` 以字段 / 构造参数持有战斗族 dao；
  `readonly_reasons()` 把 `public void updateXxx` 判为 `public-void`，这些 dao
  无法靠「发布后只读化」消除违规，而 `cross_scope_dependency_allowlist.txt`
  只剩 `GameUnit|11|4|owner-thread-writable` 且只减不增。
- 第 17 步 X1：2 处（`AStarPathResultWriteDao.create` / `WorldPointWriteDao.create`），
  因 `AStarPathResult` / `WorldPoint` 声明 `ProcessPojo`，dao 改为 `InBattleDao` 后
  返回类型变成异族 pojo。
- 另有 5 个 `@Singleton` 组件（`BattleServiceComponent` / `SceneMiscComponent` 等）
  报 `Dagger/IncompatiblyScopedBindings`：这些 dao 部分由进程级组件提供，
  **不能一刀切加 `@BattleScope`**，与样板 `PositionQueryDao` 只被 `BattleComponent`
  引用的情形不同。

## What Changes

- 新建本审计 change，记录批量试点的实证数据、三条不可行根因与真实前置条件；
  **不修改任何生产代码、门禁脚本、基线或主 spec**（试点改动已逐字回退，
  工作区仅本 change 目录）。
- 归档文字按「只增不改留档」冻结：`migrate-position-query-dao-scope/design.md`
  D4 原文不改写，本 change 作为订正记录与之并存并互相指向。

## Capabilities

无（纯论证与只读试点，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：零改动；5 个 `.proto` 与只读外部源码零改动。
- 门禁：零改动，全 20 步与全库测试保持绿。
- 文档：仅新增本 change 的规划产物；无 C++ 语义变更，不适用知识库回写。

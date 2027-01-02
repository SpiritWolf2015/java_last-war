# Tasks（里程碑 J10 / J10-11 BattleService 收口）

- [x] 1.1 实证 6 条跨族引用、7 个编排入口调用面、死字段与内存模拟。
- [x] 1.2 新建 `BattleServiceAccess` 与 provider，替换 2 个持有者类型、
  删 `BattleCombatAppService` 死字段并同步测试，销 1 条基线（20 → 19），
  同步 17 处语义锁与 Checkstyle 空行。
- [x] 1.3 全 19 步、全库测试、`openspec validate` 通过后同步主 spec S20、
  里程碑 tasks、归档并本地 commit（未 push）。

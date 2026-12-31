# Tasks（里程碑 J10 / J10-5 record 对齐）

- [x] 1.1 实证 `WorldPoint` 改契约后的第 14 / 15 / 17 步连锁，
  确认 P3 record 误报与 X1 工厂迁移两处前置动作。
- [x] 1.2 补 P3 record 例外、两个具名真红、语义锁用例清单与五处执行点文字，
  `--self-test` 15 用例全绿。
- [x] 1.3 新建 `ProcessWorldPointWriteDao`，迁工厂调用、
  删 `BattleValueFactoryDao.worldPoint`，`WorldPoint` 对齐 `ProcessPojo`，
  销第 3 步 1 条基线（13 → 12）并同步计数锁。
- [x] 1.4 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

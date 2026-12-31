# Tasks（里程碑 J10 / J10-4 剩余三类对齐）

- [x] 1.1 实证 3 个类临时对齐后第 3、14、15、17 步的连锁反应，
  确认只需销项与语义锁同步、无需改判据。
- [x] 1.2 3 个类改 `ProcessPojo`，销第 3 步 3 条基线（16 → 13），
  同步 `MessageHandlerManagerScopeContractTest` 计数锁。
- [x] 1.3 `BattleLayerContractTest` 三档清单与形态锁同步，
  主 spec `thread-ownership-no-lock` 新增 S7。
- [x] 1.4 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

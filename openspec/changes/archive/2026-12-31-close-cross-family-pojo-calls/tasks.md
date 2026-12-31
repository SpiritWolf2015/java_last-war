# Tasks（里程碑 J10 / J10-3 调用点预收口）

- [x] 1.1 复现 32 处违规明细（31 X3 + 1 X1），核对 `Process*QueryDao` 既定模式
  与 X1 的「dao 契约族必须与 pojo 契约族一致」约束。
- [x] 1.2 新建 4 个 dao 并补 `isSuccess`，把 31 处 X3 收口到 dao 具名入口；
  `AStarPathFinder` 工厂调用迁到 Process 族 dao，`BattleValueFactoryDao` 入口退场。
- [x] 1.3 `AStarPathResult` 对齐 `ProcessPojo` 消除 X1，销第 3 步 1 条基线
  （17 → 16）并同步语义锁；其余 3 个类保持原状。
- [x] 1.4 可达性实证：临时对齐剩余 3 个类后第 17 步零违规，逐字回退。
- [x] 1.5 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

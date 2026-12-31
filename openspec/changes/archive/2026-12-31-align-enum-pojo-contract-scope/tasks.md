# Tasks（里程碑 J10 / J10-2 第一子批）

- [x] 1.1 按 design Context 用内存模拟逐个评估 22 条改契约声明对
  第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE` 的影响，
  筛出零新增违规的 10 个候选。
- [x] 1.2 实证第 17 步 X3/X1 纯全量硬门禁，按贡献度与贪心回退定位
  零违规子集（5 个）、P3 排除 `WorldPoint`，其余如实留档。
- [x] 1.3 5 个类改 `ProcessPojo`，销 5 条第 3 步基线（22 → 17），
  同步 `MessageHandlerManagerScopeContractTest` 计数锁与主 spec S6。
- [x] 1.4 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

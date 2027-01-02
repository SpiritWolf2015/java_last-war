# Tasks（里程碑 J10 / J10-6 小扇入窄接口收口）

- [x] 1.1 实证 34 条登记目标的扇入 / 调用面与内存模拟，确认 5 条只产生 `STALE` 销项。
- [x] 1.2 新建 5 个无契约窄接口并让 5 个具名承载者 `implements`，
  补 `ProcessSingletonModule` / `BattleContextModule` 绑定与 `BattleAiNodeDeps` 字段。
- [x] 1.3 替换 6 个持有者的字段 / 构造参数类型，销 5 条基线（34 → 29）。
- [x] 1.4 全 19 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后同步主 spec S15、里程碑 tasks、归档并本地 commit（未 push）。

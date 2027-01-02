# Tasks（里程碑 J10 / J10-13 配置管理器只读快照化第二批）

- [x] 1.1 实证两个目标的只读缺口、register 外部调用面、TreeMap 有序语义与内存模拟。
- [x] 1.2 两类改构造期装载 + 逐层 `Map.copyOf` / `List.copyOf` 归一化 + `final` 类、
  public `register*` 降 private，显式保持有序查询语义，销 2 条基线（16 → 14）。
- [x] 1.3 全 19 步、全库测试、`openspec validate` 通过后同步主 spec S22、
  里程碑 tasks、归档并本地 commit（未 push）。

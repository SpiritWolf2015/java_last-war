# Tasks（里程碑 J10 / J10-12 配置管理器只读快照化首批）

- [x] 1.1 实证 10 个配置管理器的只读缺口、register 外部调用面、构造点形态与内存模拟。
- [x] 1.2 三个类改构造期装载 + `Map.copyOf` 归一化 + `final` 类、
  public `register` 降 private，同步 2 个语义锁测试，销 3 条基线（19 → 16）。
- [x] 1.3 全 19 步、全库测试、`openspec validate` 通过后同步主 spec S21、
  里程碑 tasks、归档并本地 commit（未 push）。

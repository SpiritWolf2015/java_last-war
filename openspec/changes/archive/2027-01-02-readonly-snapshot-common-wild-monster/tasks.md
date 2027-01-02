# Tasks（里程碑 J10 / J10-14 通用野怪配置只读快照化）

- [x] 1.1 实证只读缺口、register / applyToSession 调用面、构造点与内存模拟。
- [x] 1.2 改构造期装载 + 逐层 `Map.copyOf` 归一化 + `final` 类，
  public register 降 private，`applyToSession` 改带结果动作，销 1 条基线（14 → 13）。
- [x] 1.3 全 19 步、全库测试、`openspec validate` 通过后同步主 spec S23、
  里程碑 tasks、归档并本地 commit（未 push）。

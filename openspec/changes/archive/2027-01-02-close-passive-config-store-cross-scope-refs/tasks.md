# Tasks（里程碑 J10 / J10-22 被动技能配置表收口）

- [x] 1.1 实证 2 条在册 pojo 引用、copy-on-write 访问形态与内存模拟。
- [x] 1.2 新建 `PassiveSkillConfigStore` / Impl 与 provider，改管理器与
  8 处测试构造点，销 2 条基线（3 → 1）并同步语义锁。
- [x] 1.3 全 19 步、全库测试、`openspec validate` 通过后同步主 spec S31、
  勾选里程碑 tasks、归档本里程碑并本地 commit（未 push）。

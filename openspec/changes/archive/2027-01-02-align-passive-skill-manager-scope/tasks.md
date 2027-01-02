# Tasks（里程碑 J10 / J10-8 PassiveSkillManager 契约对齐）

- [x] 1.1 临时对齐契约实测第 3 / 14 步连锁，确认三个根因与可达路径。
- [x] 1.2 复用两个既有窄接口、补 2 个方法签名、删死字段与 cfgMgr 字段、
  对齐契约，补 `PassiveSkillMountAccess` 满足 dao 语义锁，同步测试构造点。
- [x] 1.3 销两条第 14 步基线、一条第 3 步基线与计数锁，
  全 19 步、全库测试、`openspec validate` 通过后同步主 spec S17、
  里程碑 tasks、归档并本地 commit（未 push）。

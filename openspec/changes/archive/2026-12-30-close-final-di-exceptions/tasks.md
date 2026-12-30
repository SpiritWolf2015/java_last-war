# Tasks（里程碑 B / M2-5 第二十四个子批）

- [x] 1.1 按 design Context 实证 4 条构造边的契约族、第 14 步跨族引用计数、
  21 处配置调用点分布与 Dagger 图解环约束，确定四条收口形态。
- [x] 1.2 落 D1：`PlayerRegistry` 图构造 + 后置 bind，`BattleContextModule` 透传。
- [x] 1.3 落 D2：`SightNotifyService` 图构造 + `SightSystem` 后置 bind，
  `BattleGraphInitializer` 接线，编译期图无环。
- [x] 1.4 落 D3 / D4：`BattleAiNodeDeps` 下传 `BattleConfigLookup`，
  14 个节点/工具与 4 个节点创建点、测试夹具同步改造，`RobotBtUtil` 两个 `new` 退场。
- [x] 1.5 销 4 条基线（4 → 0），`RUNTIME_OWNER_CREATIONS` / `NAMED_ASSEMBLY_FACTORIES`
  与第 14 步基线零变化；主 spec 新增 S39 Requirement 与子 change 产物。
- [x] 1.6 全 18 步、全库测试、`openspec validate --changes --strict` / `--specs`
  通过后归档并本地 commit（未 push）。

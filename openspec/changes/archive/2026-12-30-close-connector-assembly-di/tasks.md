# Tasks（里程碑 B / M2-5 第十七个子批）

- [x] 1.1 逐条核对 2 条 assembly 构造边的参数形态，确认可用
  `@Component.Builder` + `@BindsInstance` 表达且与 S14 一致（design Context）。
- [x] 1.2 新建 `GateConnectorComponent`，`GateServerConnector` 补 `@Inject`，
  `GateServerConfiguration` 改 provision 转发。
- [x] 1.3 新建 `SceneCfgSyncComponent`，`SceneCfgSyncService` 补 `@Inject`
  与 4 个对称 `@Named` 限定符，`SceneRuntimeBootstrap` 改子图 provision。
- [x] 1.4 基线销 2 条（20 → 18），gate 侧清零；Dagger 编译期图校验通过。
- [x] 1.5 主 spec 新增 S32 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

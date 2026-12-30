# Tasks（里程碑 B / M2-5 第十八个子批）

- [x] 1.1 逐条核对 2 条 assembly 构造边的参数契约形态，确认 6 个
  `binds@` 锚点均声明 `Process*` 契约、不触发 `no-layer-contract`（design Context）。
- [x] 1.2 新建两个逐工厂方法的编译期子图，两个被构造类补 `@Inject`
  有参构造并订正类注释。
- [x] 1.3 `SceneServiceConfiguration` 两个方法改 provision 转发，
  方法签名与 `SceneRuntimeBootstrap` 调用链零改动。
- [x] 1.4 基线销 2 条（18 → 16），第 4 / 18 步与 Dagger 编译期图实测绿。
- [x] 1.5 主 spec 新增 S33 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

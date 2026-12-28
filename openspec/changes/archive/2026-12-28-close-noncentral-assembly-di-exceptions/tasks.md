# Tasks（里程碑 B / M2-5 第三个子批）

- [x] 1.1 4 个 `XxxRuntimeBootstrap` 改 `@Inject` 无参构造 + 启动期 configure，
  `AllInOneRuntimeComponent` provision 转发，销 4 条。
- [x] 1.2 robot 两类去字段级 `@Inject` 改 `@Inject` 构造，2 个子图 provision 转发，销 3 条。
- [x] 1.3 `InMemoryGateTokenService` 改 `@Inject` 构造 + `configureTtl`，销 2 条；
  `ServerManager` 改 `@Inject` 构造退场 `@Provides`，销 1 条。
- [x] 1.4 按 A9 删除零引用空壳 `AIManager`，同步销契约作用域基线 1 条，销 1 条。
- [x] 1.5 验证全 18 步与全库测试、openspec validate；同步主 spec、归档并本地 commit（未 push）。

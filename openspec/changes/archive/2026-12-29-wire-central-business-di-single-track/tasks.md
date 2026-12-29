# Tasks（里程碑 B / M2-5 第十一个子批）

- [x] 1.1 逐条核对 10 条构造边的契约声明、构造器形态与参数类型，
  论证 `@BindsInstance` 接口绑定与运行期值限定符口径（design D1 / D2）。
- [x] 1.2 新建 `CentralBusinessComponent` 编译期子图（14 个绑定 + 10 个 provision），
  10 个 `ProcessService` 实现类补 `@Inject` 且保持构造器签名兼容。
- [x] 1.3 `CentralRuntimeBootstrap` 改为子图 provision 转发；
  `CentralServiceConfiguration` 按 A9 删除 `userStatusService(...)` 死方法。
- [x] 1.4 基线销 10 条（43 → 33），主 spec 新增 S25 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

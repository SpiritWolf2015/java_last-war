# Tasks（里程碑 B / M2-5 第十个子批）

- [x] 1.1 逐条核对 10 个 `Jdbc*Repository` 的契约声明、构造器与调用点，
  论证 `@BindsInstance` 运行期种子的锚点口径（design D1）。
- [x] 1.2 新建 `CentralRepositoryComponent` 编译期子图，10 个 `ProcessDao`
  实现类改 `DataSource` 构造器并标 `@Inject`。
- [x] 1.3 `CentralRuntimeBootstrap` 抽出 `dataSource(config)` 并改为 provision 转发；
  3 个定向测试按构造器形态适配。
- [x] 1.4 基线销 10 条（53 → 43），主 spec 新增 S24 Requirement 与子 change 产物；
  编译、定向测试、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

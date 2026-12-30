# Tasks（里程碑 B / M2-5 第二十二个子批）

- [x] 1.1 按第二十一批 design D3 实证结论确定「夹具先行迁移」路径，
  核对 622 处调用点分布与 `QuerySupport.access()` 能力域等价性（design Context）。
- [x] 1.2 `QuerySupport` 新增 `unitQuery()` 夹具，
  92 个测试文件 622 处统一替换并补 79 个 import。
- [x] 1.3 `GameUnitQueryService` 预埋 `bindAccessFallback(...)`，
  `BattleGraphInitializer` 构造期绑定；3 个静态方法与 6 条基线保持不变。
- [x] 1.4 实证 44 处静态形式调用点简单改法的阻断原因并完整回退，
  结论写入 design D3；编译期图与全库测试验证夹具迁移语义。
- [x] 1.5 主 spec 新增 S37 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

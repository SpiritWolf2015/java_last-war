# Tasks（里程碑 B / M2-5 第二十一个子批）

- [x] 1.1 逐条核对级联链上各类的契约族，确认 `BattleEffectFactory` 只以方法参数
  转发即可不新增跨族引用（design Context）。
- [x] 1.2 `DamageService` 补 `@Inject`，`BattleGraphInitializer` / `BattleEffectFactory` /
  `SkillEffectFactory` / `DamageEffect` 完成逐级 bind 下传。
- [x] 1.3 11 处测试构造与 `QuerySupport.factory()` 适配，编译期图校验通过。
- [x] 1.4 实证 `GameUnitQueryService` 6 条调用链迁移的阻断原因并完整回退，
  结论写入 design D3；基线销 1 条（11 → 10）。
- [x] 1.5 主 spec 新增 S36 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

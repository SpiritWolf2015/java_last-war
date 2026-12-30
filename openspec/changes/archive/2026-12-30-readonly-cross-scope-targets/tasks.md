# Tasks（里程碑 B / M2-5 第十六个子批）

- [x] 1.1 按 `readonly_reasons()` 逐条核对三个无状态 service 的方法与字段形态，
  确认 `HeroSkillChaseService` / `GridNavMapFactory` 可只读化、
  `HeroGoodsSlotService` 有写入方法不可只读化（design Context）。
- [x] 1.2 两个目标改为 `public final class` 并补类级 Javadoc 只读约束。
- [x] 1.3 三个 `InBattle*` 持有者改 `@Inject` 构造器注入并删掉手写 `new`，
  生产与测试调用点按新签名适配、超长行折行。
- [x] 1.4 跨族基线按 `READONLY_TARGET_REGISTERED` 销 1 条（46 → 45），
  单轨基线销 3 条（23 → 20），第 14 / 18 步与具名真红实测绿。
- [x] 1.5 主 spec 新增 S31 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

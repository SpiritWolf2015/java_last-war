# Tasks（里程碑 B / M2-5 第十九个子批）

- [x] 1.1 逐条核对 3 条 assembly 构造边参数在第 4 步的锚点形态，
  确认仅 `BattleHeroTypeAssigner` 需抽窄接口（design Context）。
- [x] 1.2 抽 `BattleHeroTypeAssignAccess` 并改 `BattleService` 依赖，
  验证反射断言与测试夹具零改动仍成立。
- [x] 1.3 新建 3 个逐工厂编译期子图，三个被构造类补 `@Inject`
  有参构造并订正类注释；3 个工厂方法改 provision 转发。
- [x] 1.4 基线销 3 条（16 → 13），assembly 分类清零；
  第 4 / 18 步与 Dagger 编译期图实测绿。
- [x] 1.5 主 spec 新增 S34 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。

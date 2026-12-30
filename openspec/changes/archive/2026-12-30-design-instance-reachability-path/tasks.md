# Tasks（里程碑 B / M2-5 第二十三个子批）

- [x] 1.1 按 design Context 实证 44 处调用点的三类宿主契约、J5 隐性上层窄接口、
  `daoDoesNotDependOnUpperLayers` 与第 14 步跨族判据，订正 D3 的「同族注入」结论。
- [x] 1.2 落 D3：新建 `BattleUnitAccessRouting`，三个 `BattleUnit*Service` /
  `DamageService` 按同族字段与后置 bind 拿 fallback，18 处调用点改同族静态路由。
- [x] 1.3 落 D4：`BattleEffectFactory` 下传 `accessFallback` 到 5 个运行期值对象，
  10 处调用点改实例委托，`PassiveEffectService.create` 签名同步。
- [x] 1.4 落 D2：`HeroAutoAttackService` / `BattleGoodsRuleService` 注入
  `GameUnitQueryService`，`GoodsSlotTable` 8 个具名入口改方法参数下传窄接口，
  16 处调用点改实例形式，能力域实现者传 `this`。
- [x] 1.5 落 D1：3 个能力域入口改实例方法委托 `accessFallback`，删 6 个 `new` 兜底；
  第 18 步基线销 6 条（10 → 4），`RUNTIME_OWNER_CREATIONS` 零变化。
- [x] 1.6 主 spec 新增 S38 Requirement / Scenario；全 18 步、全库测试、
  `openspec validate --changes --strict` / `--specs` 通过后归档并本地 commit（未 push）。

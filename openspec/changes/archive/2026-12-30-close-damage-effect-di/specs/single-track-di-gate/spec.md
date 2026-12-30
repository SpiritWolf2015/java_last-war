# Spec Delta

## ADDED Requirements

### Requirement: 运行期效果对象的伤害服务 SHALL 经逐级 bind 下传

`DamageService` SHALL 补 `@Inject` 无参构造，由 `BattleGraphInitializer` 的 `@Inject` 构造接收并在 `initialize()` 中经 `BattleEffectFactory.bindDamageService(...)` 下传给 `SkillEffectFactory`，再由 `createEffectInternal` 传入 `DamageEffect` 构造；`BattleEffectFactory` SHALL 只以方法参数转发，SHALL NOT 新增跨族字段。`GameUnitQueryService` 的 6 条静态兜底 SHALL 在测试夹具先行迁移前保持现状，SHALL NOT 靠造平行能力域实现或扩具名例外绕过。

#### Scenario: S36 伤害服务级联 bind SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复 `DamageEffect` 字段初始化，或让 `BattleEffectFactory` 以字段持有 `DamageService`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或第 14 步跨族违规并 FAIL，逐级 bind 恢复后 GREEN

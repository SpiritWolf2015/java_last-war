# close-damage-effect-di（里程碑 B / M2-5 第二十一个子批）

`DamageEffect` 的 `DamageService` 字段初始化改经
`BattleGraphInitializer` → `BattleEffectFactory` → `SkillEffectFactory`
逐级 bind 下传；单轨基线 11 → 10。另留档
`GameUnitQueryService` 6 条静态兜底调用链迁移的实证阻断结论，见 design.md。

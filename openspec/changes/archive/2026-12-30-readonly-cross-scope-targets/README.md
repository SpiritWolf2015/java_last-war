# readonly-cross-scope-targets（里程碑 B / M2-5 第十六个子批）

`HeroSkillChaseService` 与 `GridNavMapFactory` 按 J10 改为发布后只读目标
（final 类、无字段、无写入方法）后注入 3 个 `InBattle*` 持有者；
单轨基线 23 → 20，跨族基线 46 → 45，逐条论证见 design.md。

# close-same-family-di-exceptions（里程碑 B / M2-5 第十五个子批）

`SkillManager` / `PassiveSkillManager` 的无容器兜底 `new` 改由调用方提供配置表，
`GridNavMapFactory|GridNavMap` 按 S19 论证为具名承载者（21 → 22）；
基线 26 → 23，逐条论证见 design.md。

# Proposal

## Why

里程碑 S-27 第二十七批：收口 `BattleMathService`(7) /
`ProcessPositionQueryDao`(3) / `BattleUnitImpactService`(5) 三簇，
销 3 条基线（17 → 14，184 → 169 方法）。

## What Changes

- 三个类改实例方法 + `final`；`BattleMathService` 与 `BattleUnitImpactService`
  去掉 `@BattleScope` 变 unscoped（无状态纯函数），复用 S-26 的通道；
  `ProcessPositionQueryDao` 本就 unscoped。
- @Inject 调用方注入 dao / service；`RangeEffect` / `FlyEffect` / `HealEffect`
  经构造参数接收，由 `SkillEffectFactory` 的 `bindBattleMathService`
  与 `BattleEffectFactory` 委托链传递字段名；`AiBehaviorService` 由
  `BattleAiFactory` 传字段名；`EffectConfig` / `SkillConfig` /
  `GuideBattleEventRule` 由 `SkillConfigManager` / `BattleHurtRuleService`
  等持有者传字段名。
- `SkillConfigManager` 兼容构造显式置 null；`BattleHeroTypeAssignerWiringTest`
  与走无参构造的测试补构造参数与反射注入。

## Impact

- 第 19 步 `files=14 methods=169 allowlist=14 violations=0`；
  第 14 步 `refs=210 targets=70 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=381 compliant=308`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-27：三簇并行收口验证 unscoped 纯函数通道与 bind 委托链可复用；
  构造体内 `super(...)` 必须首句、业务包 `battle/target/` 创建点、
  语义锁构造签名与无参兼容构造反射注入是高频收尾坑。
- 剩余 14 类多为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

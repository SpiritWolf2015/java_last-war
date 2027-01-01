# Proposal

## Why

里程碑 S-21 第二十一批：收口 `AttributeService`(14)，销 1 条基线
（28 → 27，363 → 349 方法），验证「纯函数目标 final 只读豁免 +
装配期后置 bind 委托链」形态。

## What Changes

- `AttributeService` 14 个 static 纯函数改实例方法 + `final`；
  目标发布后只读，被 `DamageService` / `BattleUnitCombatService`
  （Process 族）持有时满足第 14 步 `readonly_reasons == []` 豁免，
  无需窄接口，实测 `refs=178 targets=64` 零违规。
- `SkillEffectFactory` 补 `bindAttributeService` 后置绑定与字段，
  `BattleEffectFactory` 在 `bindDamageService` 时一并委托绑定；
  `BattleEffectFactory` 经 `@Inject` 构造注入 `AttributeService`，
  `DamageEffect` 构造加参数，main 创建点只传字段名。
- 11 处调用点改实例形式，约 45 处创建点补参数与 import；
  修复构造体内 `super(...)` 必须为首句的编译形态。

## Impact

- 第 19 步 `files=27 methods=349 allowlist=27 violations=0`；
  第 14 步、第 18 步、第 11 步零违规；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-21：纯函数目标 `final` 化即可满足跨族只读豁免，不必引入窄接口；
  装配期后置 bind 链可复用既有 `bindDamageService` 委托点，
  避免在 `BattleGraphInitializer` 上新增构造参数与依赖环。
- 剩余 27 类多为含 @Singleton 进程组件调用方或多级静态调用网的簇，
  需继续按簇论证组件绑定与调用点迁移。

# Proposal

## Why

里程碑 S-7 第七批：收口 S-6 归档说明里列出的「干净同族」三组
`Process*QueryDao`——调用方均有 `@Inject` 构造、调用点不在 static 上下文、
创建点可控，可照 S-4 / S-5 形态销项。销 3 条基线
（65 → 62，693 → 686 方法），并把跨族只读豁免与 adapter 基线约束一并实证。

## What Changes

- 3 个 dao 的 7 个 `static` 入口改实例方法，类改 `final`：
  `ProcessPassiveSkillConfigQueryDao`(2)、`ProcessPassiveEffectConfigQueryDao`(4)、
  `ProcessAttributeTypeQueryDao`(1)。
- 4 个调用方经构造注入持有实例，17 处静态调用改实例形式：
  `PassiveSkillManager` / `SightNotifyService` 注入
  `ProcessPassiveSkillConfigQueryDao`；`PassiveSkillConfigManager` 注入
  `ProcessPassiveEffectConfigQueryDao`；`HeroAttribute` 注入
  `ProcessAttributeTypeQueryDao`。
- `HeroAttribute` 是 `InBattleService`，注入 `ProcessDao` 属新增跨族引用；
  目标 `final` 化且无字段 / 无写入方法，满足第 14 步 `readonly_reasons == []`
  的发布后只读豁免，SHALL NOT 抬高 `cross_scope_dependency_allowlist.txt` 计数。
  `HeroAttribute` 与 `PassiveSkillManager` 在
  `thread_ownership_contract_scope_allowlist.txt` 带 `adapter` 标记，
  本批只做构造参数适配、不改契约声明，仍命中错位判据且 SHALL NOT 借此销项。
- 14 处测试 / 夹具创建点补 dao 参数与 import（另含
  `GameUnitTest` 的子类 `super(...)` 调用）。`SceneConstructorInjectionTest`
  语义锁要求 `PassiveSkillConfigManager` 源码保留 `public ...()` 无参构造，
  故按 S-4 `BattleService` 先例：无参兼容构造显式置 null、
  `@Inject` 移到带 dao 参数的构造；全库零调用的
  `PassiveSkillConfigManager(ConfigPayloadCodec)` 删除，装配仍走
  `@Inject` 构造 + `configureCodec` 后置注入。

## Impact

- 第 19 步 `files=62 methods=686 allowlist=62 violations=0`；
  第 14 步 `refs=180 targets=62 allowlist=34 violations=0`
  （`ProcessAttributeTypeQueryDao refs=2 READONLY`，新增只读跨族目标按豁免不登记基线）；
  第 3 步 `contract-scope: declared=403 allowlist=12 violations=0`，
  adapter 基线条目数与计数零变化；全 19 步 exit=0、
  全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-7：干净同族三类收口完成，实证「调用方 @Inject 构造 + 创建点全量适配」
  对多调用方（4 个）/ 多创建点（14 处）形态同样可靠。
- 跨族只读豁免的精确口径：目标须 `final` 且 `readonly_reasons == []`，
  纯 getter dao 满足；带 `setXxx` 的 dao 若被异族持有则会触发
  `UNDECLARED_CROSS_SCOPE_TARGET`，须按 S-4 先例另作论证。
- 新增实证：`SceneConstructorInjectionTest` 的 39 类语义锁要求无参构造与
  带参构造并存，收口 `@Inject` 构造注入时 SHALL 把 `@Inject` 移到带参构造、
  保留无参兼容构造显式置 null，SHALL NOT 直接删无参构造。
- 剩余 `ProcessGameObjectQueryDao` / `ProcessNpcQueryDao` / 大扇入 dao 与
  `@BattleScope` 共用工厂仍按专门子批逐类收口，SHALL NOT 一次性全量改写。

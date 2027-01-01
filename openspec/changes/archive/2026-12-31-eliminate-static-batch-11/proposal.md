# Proposal

## Why

里程碑 S-11 第十一批：实证「跨族只读豁免」范式——纯函数枚举查找 / 协议转换
service 被 Process 族调用方持有时，目标 `final` 化且无字段 / 无写入方法可满足
第 14 步 `readonly_reasons == []`，不登记基线也不抬高计数。收口
`PassiveSkillTriggerTypeService`(1) 与 `BattleTypeService`(4)，销 2 条基线
（43 → 41，622 → 617 方法）。

## What Changes

- 两类改实例方法 + `final` + `@Inject` 无参构造（Dagger 各组件均可提供，
  修复 `BattleRootComponent` / `BattleMessageServiceComponent` /
  `SceneMiscComponent` 的 `MissingBinding`）。
- 3 个调用方经 `@Inject` 构造注入：`PassiveSkillConfigManager`、
  `BattleMessageService`、`RobotHeroBehaviorTreeService`；25 处创建点补参数与
  import；`PassiveSkillConfigManager` / `BattleMessageService` 的无参兼容构造
  显式置 null，3 处走无参构造的测试夹具保持原形态。
- 词法工具补充四类形态：`super(...)` 创建点、`javax.inject.Inject` import、
  同包 import 跳过、无参兼容构造置 null 与空参数创建点跳过。

## Impact

- 第 19 步 `files=41 methods=617 allowlist=41 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-11：InBattle 纯函数 service 被 Process 调用方持有的合规形态定型——
  目标 `final` 只读 + `@Inject` 无参构造 + 调用方构造注入，
  第 14 步不新增基线、Dagger 不报 MissingBinding。
- 撞第 14 步的「非只读跨族目标」与第 18 步的「main 里 new 三族实例」
  仍需专门子批论证窄接口或调用点迁移。

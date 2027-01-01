# Proposal

## Why

里程碑 S-28 第二十八批：收口 `UnitConfigManager`(9) / `SkillTypeService`(1) 两簇，
销 2 条基线（14 → 12，169 → 159 方法）。

## What Changes

- `UnitConfigManager` 的 9 个 `static` 方法改实例方法；`SkillTypeService` 的
  1 个 `static` 纯函数改实例方法 + `final`。
- `SkillTypeService` 补 `@Inject` 无参构造，由编译期图构造；`SkillConfigManager`
  经 `@Inject` 构造注入，并把字段名传给 `SkillConfig` 构造。
- `SkillConfig` 新增 `SkillTypeService` 字段与构造参数，两个构造用 `this(...)`
  委托；`getSkillType()` 改实例调用。
- 测试侧 60 个 `new SkillConfig(...)` 创建点（含全限定名写法）补
  `new SkillTypeService()` 参数与 import；`SkillConfigManager` 无参兼容构造显式置 null。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=12 methods=159 allowlist=12 violations=0`；
  第 14 步 `refs=212 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=382 compliant=309`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-28 验证「配置载体构造参数 + @Singleton 组件注入 + 测试创建点批量补齐」范式；
  跨行 / 全限定名创建点、Spotless 行尾与 120 行宽是高频收尾坑。
- 剩余 12 类多为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

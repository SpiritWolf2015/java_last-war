# Proposal

## Why

里程碑 S-29 第二十九批：收口被动技能配置簇
`PassiveEffectConfigService`(9) / `PassiveSkillConfigService`(15) /
`PassiveEffectConfigWriteDao`(8) / `PassiveSkillConfigWriteDao`(11)，
销 4 条基线（12 → 8，159 → 116 方法）。

## What Changes

- 四类改实例方法 + `final`，两个 `@BattleScope` dao 与 service 去 scope 变 unscoped 纯函数通道；
  service 经 `@Inject` 构造持有 dao 具名入口。
- 新增 `PassiveEffectConfigAccess` / `PassiveSkillConfigAccess` 两个无作用域契约窄接口，
  由 `BattleCapabilityModule` 与新建 `SceneMiscModule` 的 `@Provides` 绑定；
  `SceneMiscComponent` 显式挂 `modules = SceneMiscModule.class`。
- 跨族调用方 `PassiveSkillConfigManager` / `PassiveSkillManager` 改持窄接口，
  消除第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET`；
  `PassiveSkillInstance` 由 `BattleEffectFactory` 经构造参数取得窄接口。
- 测试侧新增 `PassiveConfigServices` 夹具承载共享实例，批量切换静态调用点、
  补齐 8 处 `new PassiveSkillConfigManager(...)` 与 3 处 `new BattleEffectFactory(...)`
  的构造参数及 import。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=8 methods=116 allowlist=8 violations=0`；
  第 14 步 `refs=210 targets=70 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=385 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-29 验证「整簇去 static + 窄接口跨族 + 两个作用域组件各挂 @Provides +
  测试夹具统一承载共享实例」范式；去 `static` 后 `public void` 会让
  `readonly_reasons` 由空变非空，跨族持有者 SHALL 同步切窄接口。
- 剩余 8 类多为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

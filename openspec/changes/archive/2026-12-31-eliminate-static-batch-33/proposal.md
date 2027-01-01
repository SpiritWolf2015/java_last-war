# Proposal

## Why

里程碑 S-33 第三十三批：收口 `BattleValueFactoryDao`(19)，销 1 条基线（3 → 2，69 → 50 方法）。

## What Changes

- 目标类改实例方法 + `final` + 去 `@BattleScope`，实现新增窄接口
  `BattleValueFactoryAccess`（19 个方法签名，含 3 组重载）。
- `BattleValueFactoryAccess` 的 `@Provides` 挂 `SceneMiscModule` 与
  `BattleCapabilityModule`；窄接口实现类为 `InBattleDao`，因此 `hidden_upper_interfaces`
  不把它登记为层间窄接口，任意层次的调用方持有均不触发 J5。
- 23 个调用方按 `@Inject` 构造 / 显式创建点两条路径注入窄接口；
  `UnitRegistry` 追加图构造参数并传给 `new SkillManager(...)`，
  `DefaultHatePolicy` 的早构造字段初始化器补 null 兜底参数。
- 测试侧新增 `BattleValueFactoryServices` 夹具，批量切换 118 处静态调用点与
  大量构造创建点；折行用字符串字面量掩码避开长日志模板。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=2 methods=50 allowlist=2 violations=0`；
  第 14 步 `refs=214 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=388 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-33 验证「最大扇入 dao 簇」范式：窄接口实现类为 dao 层可避开 J5，
  共享 module 的 `@Provides` 与测试夹具能覆盖 23 个调用方 / 118 处调用点。
- 批量脚本 SHALL 用字符串字面量掩码与顶层参数解析，SHALL NOT 按简单子串
  判断「参数已追加」——嵌套创建点会误判，源码字符串断言会被误改。
- 剩余 2 类为 `HeroService` / `HeroWriteDao`。

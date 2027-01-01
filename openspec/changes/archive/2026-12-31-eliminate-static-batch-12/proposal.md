# Proposal

## Why

里程碑 S-12 第十二批：修正跨族只读豁免的筛选口径——须按「去 static 后」
的源码计算 `readonly_reasons`（`public static void` 变 `public void` 后会被
`PUBLIC_VOID_RE` 命中），据此回退了 4 类误判批次，改收口
`ProcessConfigFactoryDao`(3)，销 1 条基线（41 → 40，617 → 614 方法）。

## What Changes

- `ProcessConfigFactoryDao` 改实例方法 + `final`（已有 `@Inject` 无参构造）；
  7 处静态调用改实例形式。
- 3 个 `@Inject` 调用方注入 dao：`DeploymentModeFactory`、`ServerStartup`、
  `BalanceRuntimeBootstrap`；两个显式工厂 impl 的无参构造改带 dao 参数
  （`MySQLDataAccessService` / `RedisCacheService`），`DeploymentModeFactory`
  的 `new X(config)` 具名例外创建点保持原形态。
- 第 15 步 P1 实证：`ProcessController`（`ServerStartup` /
  `BalanceRuntimeBootstrap`）运行期调用 dao 方法属越层；改为经
  `DeploymentModeFactory`（`ProcessService`）的 service 层委托取能力。
  第 18 步实证：兼容构造 SHALL NOT 在 main 里 `new` 三族实例，
  改由测试创建点注入 `DeploymentModeFactory`；测试与
  `ClusterModeServicesTest` 等创建点补参数与 import。
- 词法工具补充字符串字面量掩码、折行按文件行尾、无参兼容构造置 null。

## Impact

- 第 19 步 `files=40 methods=614 allowlist=40 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-12：筛选口径修正——`readonly_reasons` 须基于去 static 后的源码，
  含 `public void` / `setXxx` 的规则 service 不满足第 14 步只读豁免；
  仅纯 getter / 返回非 void 的纯函数目标可豁免。
- 显式工厂形态定型：main 里由具名例外工厂构造的调用方，SHALL 由工厂
  注入目标并传字段名，SHALL NOT 在 main 里 `new` 三族实例。
- 顺带修复 S-11 遗留回归：3 个走无参兼容构造的
  `BattleMessageService*Test` 补反射注入 `battleTypeService`，
  避免运行期 NPE；无参兼容构造的字段 SHALL 由测试夹具显式注入。
- 剩余 40 类多数仍需处理三类阻塞：基线 service 作为中间调用方、
  非只读跨族目标、ServiceLoader 无参构造约束，对应专门子批逐个论证。

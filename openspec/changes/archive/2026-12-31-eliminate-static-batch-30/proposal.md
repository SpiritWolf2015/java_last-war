# Proposal

## Why

里程碑 S-30 第三十批：收口 `UserNetInfoService`(2)，销 1 条基线（8 → 7，116 → 114 方法）。

## What Changes

- `UserNetInfoService` 去 `static` + `final` + `@BattleScope`，以 unscoped 纯函数通道
  由编译期图经既有 `@Inject` 无参构造提供给各作用域组件。
- 调用方 `EnhancedBattleSessionManager` / `BattleService` 经 `@Inject` 构造注入；
  `BroadcastToBattleCommand` / `SendToSingleUserCommand` 由创建者经构造参数传入。
  `BattleService` 无参兼容构造显式置 null。
- 测试侧补 2 处 `new EnhancedBattleSessionManager(...)` 参数、8 个无参构造夹具的
  反射注入，以及 `BattleHeroTypeAssignerWiringTest` 的构造签名锁。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=7 methods=114 allowlist=7 violations=0`；
  第 14 步 `refs=214 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=385 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-30 验证「只读 unscoped 纯函数目标可被 Process 族直接持有，无需窄接口」：
  `readonly_reasons` 只被 `public void` 与 mutator 形态命中，纯 boolean 判定不命中。
- 无参兼容构造置 null 后，命令对象在运行期拿到 null 会 NPE，
  走反射注入的历史测试夹具 SHALL 同步补字段；
  `BattleHeroTypeAssignerWiringTest` 的构造签名锁是固定收尾点。
- 剩余 7 类为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

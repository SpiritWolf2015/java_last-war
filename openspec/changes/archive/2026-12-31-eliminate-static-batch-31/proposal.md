# Proposal

## Why

里程碑 S-31 第三十一批：收口 `BattleInfoService`(12) / `BattleInfoWriteDao`(6)，
销 2 条基线（7 → 5，114 → 96 方法）。

## What Changes

- 两类改实例方法 + `final` + 去 `@BattleScope`；`BattleInfoService` 经 `@Inject`
  构造持有 dao 具名入口，并实现新增窄接口 `BattleInfoAccess`（12 方法签名）。
- `BattleInfoAccess` 的 `@Provides` 分别挂在 `SceneMiscModule`（进程级组件）与
  `BattleCapabilityModule`（战斗级图）；`SceneMiscModule` 由 7 个 `@Singleton`
  组件显式引用，另两个组件新增 `battleInfoAccess()` provision 方法。
- 10 个调用方按「`@Inject` 构造注入 / 显式工厂构造参数传递」两类收口：
  `BattleReconnectAssembler` / `BattleInfoStatsProvider` / `BattleSessionRuntimeFactory` /
  `AiHeroSelectTickSystem` 走显式工厂链，其余走编译期图。
- 测试侧新增 `BattleInfoServices` 夹具，批量切换 54 处 `new BattleInfoService(...)`
  与全部静态调用点，补齐构造参数、反射注入与
  `BattleHeroTypeAssignerWiringTest` 构造签名锁。
- 构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。

## Impact

- 第 19 步 `files=5 methods=96 allowlist=5 violations=0`；
  第 14 步 `refs=214 targets=71 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=386 compliant=310`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-02）

- S-31 验证「service 簇 + 多 `@Singleton` 组件共享窄接口 module + 显式工厂链
  provision 方法」范式；调用方均为 `ProcessService` 或无契约类，
  不含 `InBattlePojo` / `InBattleDao`，因此窄接口不触发 J5 隐性反向依赖。
- `HeroService` 簇因 `GoodsSlotTable`（`InBattleDao`）持有 service 实现类窄接口
  会触发 J5 硬门禁，本批先行跳过，留待专门的「方法参数传递」子批。
- 剩余 5 类为 `BattleUserInfoService` / `BattleUserInfoWriteDao` / `HeroService` /
  `HeroWriteDao` / `BattleValueFactoryDao`。

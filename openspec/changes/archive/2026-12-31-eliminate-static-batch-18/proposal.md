# Proposal

## Why

里程碑 S-18 第十八批：复用 S-17 大扇入形态，收口 `ProcessHeroQueryDao`(61)
与其静态链上的 `HeroGoodsSlotService`(9)，销 2 条基线
（33 → 31，501 → 431 方法）。

## What Changes

- `ProcessHeroQueryDao` 71→ 61 个 static 方法改实例方法；4 个同族 Process 调用方
  直接注入实现类型。
- `HeroGoodsSlotService` 9 个 static 方法改实例方法，实现新增窄接口
  `HeroGoodsSlotAccess` 并经 `@Inject` 构造注入 `ProcessHeroQueryDao`；
  `BattleCapabilityModule` 加 `@Provides @BattleScope` 绑定。
- `GoodsSlotTable`（InBattle）持有窄接口；5 个测试文件补
  `HERO_GOODS_SLOT_ACCESS` 常量承载者与 import；151 处 dao 调用点与
  19 处 service 调用点改实例形式，创建点补参数。
- 调用方与工厂均不产生跨族引用，第 14 步 `refs=174 targets=63` 零变化，
  第 18 步 `hits=0`。

## Impact

- 第 19 步 `files=31 methods=431 allowlist=31 violations=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-18：验证「同族大扇入 dao + 基线中间 service + 跨族窄接口」组合可一次收口，
  无需工厂注入（无 mainNew）；测试侧静态调用面用大写常量承载者收口。
- 第 11 步 J5 实证：`InBattleDao` 持有「无契约、实现类声明 Service」的窄接口
  属隐性反向依赖；`GoodsSlotTable` 改为由方法参数接收窄接口，
  `BattleGoodsRuleService`（InBattleService）注入并传入，J5 与第 14 步同时满足。
- 无参兼容构造的新字段 SHALL 由走该构造的测试显式反射注入；
  断言构造签名的语义锁（`BattleHeroTypeAssignerWiringTest`）SHALL 同步补参数。
- 剩余 31 类按同形态继续按簇推进。

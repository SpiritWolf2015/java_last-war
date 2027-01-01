# Proposal

## Why

里程碑 S-25 第二十五批：收口 `ProcessGameObjectQueryDao`(11) /
`GameObjectWriteDao`(6) / `GameObjectService`(8) 簇，销 3 条基线
（22 → 19，218 → 193 方法）。

## What Changes

- `ProcessGameObjectQueryDao` 11 个纯 getter 改实例方法 + `final`
  （发布后只读，被 @BattleScope 的 `GameObjectService` 持有时跨族豁免）；
  `GameObjectWriteDao` 6 个具名写入入口改实例方法。
- `GameObjectService implements InBattleService, GameObjectAccess`，8 个 static
  方法改实例方法，经 `@Inject` 构造注入上述两个 dao；
  `BattleCapabilityModule` 加 `@Provides @BattleScope GameObjectAccess` 绑定。
- 5 个 @BattleScope 调用方注入窄接口；`FlyEffect` / `RangeEffect` / `LinkEffect`
  经构造参数接收，`SkillEffectFactory` 新增 `bindGameObjectAccess` 后置绑定，
  由 `BattleEffectFactory` 注入并委托，三级工厂链只传字段名。
- `DefaultHatePolicy` 字段初始化器不 new 三族 dao，
  `battle/target/` 业务包的创建点单独补齐。

## Impact

- 第 19 步 `files=19 methods=193 allowlist=19 violations=0`；
  第 14 步 `refs=182 targets=66 allowlist=34 violations=0`、第 18 步 `hits=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-25：验证「基线中间 service + 两个同族/跨族 dao + 三级 effect 工厂 bind 链」
  可一次收口；显式工厂用 bind 委托而非构造参数，避免触碰 @Singleton 组件。
- 剩余 19 类多为 @Singleton 组件调用方簇与基线中间 service 链，继续按簇推进。

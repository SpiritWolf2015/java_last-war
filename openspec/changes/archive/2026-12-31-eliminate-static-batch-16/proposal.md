# Proposal

## Why

里程碑 S-16 第十六批：把 S-14/S-15 的只读窄接口范式扩展为「批量窄接口 +
基线中间类 + mainNew 解锁」组合，一次收口 `BattlePojoQueryDao`(3) 与
`NpcService`(11)，销 2 条基线（37 → 35，587 → 573 方法）。

## What Changes

- 新增 `BattlePojoAccess` / `NpcAccess` 两个无契约族窄接口；
  `BattlePojoQueryDao implements InBattleDao, BattlePojoAccess`、
  `NpcService implements ProcessService, NpcAccess`，14 个 static 方法改实例方法。
- `BattleCapabilityModule` 加 2 条 `@Provides @BattleScope` 绑定；
  `NpcService` 经 `@Inject` 构造注入 `BattlePojoAccess`。
- 9 个调用方（4 个 `BattlePojoAccess`、5 个 `NpcAccess`）切换窄接口类型，
  29 处调用点改实例形式；`BattleUnitEventBridgeService` 注入 `NpcAccess`
  并把 `createListener` 里的 `new NpcService(...)` 改为传字段名，
  消除此前 S-10 撞上的第 18 步 `UNDECLARED_DI_NEW`。
- **新实证**：目标去 `static` 后 `public void` / `setXxx` 由
  `PUBLIC_VOID_RE` / `MUTATOR_RE` 命中，`readonly_reasons` 不再为空，
  原本「只读豁免」的既有跨族引用会失效。本批把 5 个原本直接持有
  `NpcService` 的 InBattle 类连同 `AiBehaviorService` / `NpcAiKindService` /
  `RobotHasSelfAltarCondition` 一并切换为 `NpcAccess`，
  `refs` 由 184 降至 174、`targets` 由 64 降至 63。

## Impact

- 第 19 步 `files=35 methods=573 allowlist=35 violations=0`；
  第 14 步 `refs=174 targets=63 allowlist=34 violations=0`、
  第 18 步 `hits=0`、第 4 步 `points=370 compliant=304`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造签名与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-16：批量窄接口范式定型——每簇目标实现窄接口、`@Provides` 绑定、
  调用方与既有持有者统一切换窄接口类型；创建者注入窄接口并传字段名，
  可同时解锁第 14 步跨族引用与第 18 步 main 构造边。
- 窄接口 SHALL 覆盖通过字段调用的全部入口（不只静态调用点），
  否则编译期即报「找不到符号」。
- 剩余 35 类可按同形态继续按簇推进。

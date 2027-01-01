# Proposal

## Why

里程碑 S-15 第十五批（Vector3Service 窄接口子批）：复用 S-14 的只读窄接口范式，
收口 `Vector3Service`(12)——该目标含 `public-void:normalize` 与 `mutator:add` 等
非只读形态，被 `BattleUnitMovementService`（Process 族）持有会触发第 14 步跨族违规。
销 1 条基线（38 → 37，599 → 587 方法）。

## What Changes

- 新增 `battle/world/Vector3Access` 窄接口，按 ISP 只暴露调用方实际使用的
  `scale` 与 `normalize` 两个入口；`Vector3Service implements InBattleService, Vector3Access`，
  12 个 static 方法改实例方法，类内互调（`normalized` / `multiply` / `angleTo`）
  由静态上下文转为实例上下文。
- `BattleCapabilityModule` 加 `@Provides @BattleScope Vector3Access provideVector3Access(Vector3Service impl)`。
- `BattleUnitMovementService` 增加窄接口字段与构造参数，3 处静态调用改实例形式，
  `QuerySupport` 的 2 处创建点补 `new Vector3Service()` 与 import。
- `Vector3WriteDao` / `BattleValueFactoryDao` 仍是基线类，其静态入口在本批不变，
  由 `Vector3Service` 实例方法继续调用，留后续子批收口。

## Impact

- 第 19 步 `files=37 methods=587 allowlist=37 violations=0`；
  第 14 步 `refs=184 targets=64 allowlist=34 violations=0`、第 18 步 `hits=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：方法签名与构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-15：窄接口按 ISP 只声明实际调用入口（2 个），无需镜像目标类全部方法；
  目标类内部静态互调整簇改实例后编译期即可验证，无需额外注入。
- 同形态可继续用于 `PassiveEffectConfigService`、`HeroGoodsSlotService`、
  `CampRelationService` 等跨族非只读簇；每簇一个窄接口 + 一条 `@Provides` +
  调用方类型切换。

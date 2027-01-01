# Proposal

## Why

里程碑 S-14 第十四批（只读窄接口子批）：解决此前阻塞的核心课题——
InBattle 规则 service 含 `public void` / `setXxx`，被 Process 族调用方持有会触发
第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET`，而基线只减不增禁止登记。
用「只读窄接口 + 编译期 Dagger 绑定」形态收口 `GameUnitNotifyService`(7)，
销 1 条基线（39 → 38，606 → 599 方法），为后续同类簇提供范式。

## What Changes

- 新增 `battle/world/GameUnitNotifyAccess` 窄接口（无作用域契约、7 个通知入口），
  遵循 `BattleMovementAccess` 等既有窄接口风格与 H1 一文件一主体。
- `GameUnitNotifyService implements InBattleService, GameUnitNotifyAccess`，
  7 个 static 方法改实例方法；`BattleCapabilityModule` 加
  `@Provides @BattleScope GameUnitNotifyAccess provideGameUnitNotifyAccess(GameUnitNotifyService impl)`，
  沿用模块内既有「接口→实现绑定」先例，不手写 new 三层契约类。
- 两个 `@BattleScope` 调用方 `BattleUnitCombatService` /
  `BattleUnitMovementService` 的字段与构造参数类型改为窄接口，
  24 处静态调用改实例形式，3 处测试夹具创建点补 `new GameUnitNotifyService()`。
- 契约声明、包路径、三族作用域、Dagger scope 均不变；窄接口不声明契约族，
  第 14 步 `cross_refs` 不产生跨族边，实测 `refs=184 targets=64` 零变化。

## Impact

- 第 19 步 `files=38 methods=599 allowlist=38 violations=0`；
  第 14 步 `allowlist=34 violations=0`、第 18 步 `hits=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：方法签名与构造签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-14：只读窄接口范式定型——目标类保留 `InBattleService` 契约与 `@BattleScope`，
  额外实现无契约族的窄接口；`@Provides @BattleScope` 在 `BattleCapabilityModule`
  绑定接口到本场实现；跨族调用方只持有窄接口，第 14 步无新增引用边，
  Dagger 无 `MissingBinding`，第 18 步无新增构造边。
- 该范式可复用于其余「跨族非只读目标」簇（`Vector3Service`、
  `PassiveEffectConfigService`、`HeroGoodsSlotService` 等），
  每簇需一个窄接口 + 一条 `@Provides` 绑定 + 调用方类型切换。

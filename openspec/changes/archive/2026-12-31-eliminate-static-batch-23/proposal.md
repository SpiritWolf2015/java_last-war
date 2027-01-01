# Proposal

## Why

里程碑 S-23 第二十三批：复用 S-22 跨 scope 形态收口 `GameUnitWriteDao`(61)，
销 1 条基线（26 → 25，283 → 222 方法）。

## What Changes

- 新增 `GameUnitWriteAccess` 窄接口（58 个公开入口）；
  `GameUnitWriteDao implements InBattleDao, GameUnitWriteAccess`，61 个 static
  方法改实例方法；`BattleCapabilityModule` 加 `@Provides @BattleScope` 绑定。
- `BattlePhaseContextAccess` 补 `gameUnitWriteAccess()`，由
  `BattlePhaseContextAccessImpl` 注入并返回；`BattleService`（@Singleton）
  的 3 处调用经 `context` 方法参数访问，SHALL NOT 直接注入 @BattleScope 绑定。
- 5 个 @Inject 调用方注入窄接口；`BuffInstance` /
  `AttributeModificationRecord` / `AiBehaviorService` 经构造参数接收；
  `BattleEffectFactory` 与 `BattleAiFactory` 两级工厂注入窄接口并只传字段名。
- 80 处调用点改实例形式，创建点补参数与 import。

## Impact

- 第 19 步 `files=25 methods=222 allowlist=25 violations=0`；
  第 14 步 `refs=178 targets=64 allowlist=34 violations=0`、第 18 步 `hits=0`；
  全 19 步 exit=0、全库测试 exit=0、openspec validate 通过。
- **BREAKING**：构造与方法签名变化属 P1 / P6 结构变更，发布走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2027-01-01）

- S-23：S-22 跨 scope 形态可直接复用到第二个大簇，
  `BattlePhaseContextAccess` 成为 @Singleton 调用方访问 @BattleScope
  能力的统一通道，SHALL NOT 每簇各自新增组件绑定。
- 剩余 25 类多为基线中间 service 链与中小型跨族簇，继续按簇推进。

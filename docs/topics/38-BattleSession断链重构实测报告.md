---
status: current
owner: lastwar-docs
token: docs
updated: 2026-12-04
---

# BattleSession 断链重构实测报告

> 2026-12-04 实测。本轮只做调查与规划，不改代码、不开 change。
> 目标态（用户裁定）：`BattleSession` 只承接 DI 对象图根 + 生命周期 + 线程边界 + 装配，
> 不再作为 209 方法的万能能力出口。

## 1. 现状实测

| 指标 | 实测值 |
|---|---|
| `BattleSession` 物理行 | 2571 |
| 有效代码行 | 1697 |
| public 方法 | 290 |
| `implements` | `BattleContextView`（唯一直接接口） |
| `BattleContextView` 展开方法 | **209**（`BattleUnitContext` 14 窄接口 + `BattleGuideAccess` 7） |
| 万能源注入点 | **49**（`residualFacade` 41 + `session` 8） |
| 涉及 service/system | 约 20 个 |

`BattleContextView` 在生产代码中实际只被 **1 个字段**持有：
`BattleResidualCapabilityFacade.session`；其余引用全是契约自身与测试 mock。

## 2. 能力出口链路

```
BattleSession（implements BattleContextView，209 契约方法）
   └─ BattleResidualCapabilityFacade（99 个单行委托）
        └─ 作为构造实参注入约 15 个 service/system
```

这是四层架构重构后仍留有 1700 行有效代码的根因：**实现类已分层建好，
但装配层仍把万能适配器当作能力源，未切换到真实 service。**

## 3. 49 个注入点按窄接口分类

| 窄接口 | 注入处数 | 真实实现者 | 可否直接替换 |
|---|---|---|---|
| `BattleNotifyGateway` | 9 | `BattleNotifyGatewayImpl` | 可（但见 §5 环风险） |
| `BattleEffectChainAccess` | 8 | 仅 facade | 需补承载者 |
| `BattleUnitSpaceLookup` | 7 | 仅 facade | 需补承载者 |
| `BattleConfigLookup` | 8（session） | `BattleConfigLookupImpl` | 可 |
| `BattleOutboundGateway` | 4 | 无直接实现（`BattleNotifyGatewayImpl` 间接覆盖 16/16） | 需拆纯出口 |
| `BattleGuideAccess` | 3 | 仅 facade | 需补承载者 |
| `BattlePlayerIntentLookup` | 3 | 仅 facade | 需补承载者 |
| `BattleLifecycleAccess` | 2 | 仅 facade | 需补承载者 |
| `BattleMessageGateway` | 1 | `BattleMessageGatewayImpl` | 可 |
| `BattleSession` 具体类型 | 4 | — | 根对象消费者，收窄类型即可 |
| `BattleUnitContext` | 1 | 仅 session | 单位侧，需单独处理 |

## 4. 方法级覆盖分析（GAP 接口）

| 接口 | 方法数 | 现有最佳候选 | 覆盖 |
|---|---|---|---|
| `BattleEffectChainAccess` | 8 | `BattleEffectChainService` | 2/8（缺 `addEffect` + 5 个工厂 getter） |
| `BattleUnitSpaceLookup` | 11 | `BattleSpaceService` | 3/11（缺 `registerUnit` / `updateHeroPos` / `getNavMap` 等 8 个） |
| `BattleGuideAccess` | 7 | `BattleGuideEventService` | 0/7 |
| `BattleLifecycleAccess` | 9 | `BattleWorldLifecycleService` | 0/9 |
| `BattlePlayerIntentLookup` | 8 | 无 | 0/8 |

结论：5 个 GAP 接口无法用现有 service 直接替换，必须补建具名承载者或重组契约。

## 5. 循环依赖风险（关键约束）

`BattleNotifyGatewayImpl` 构造器依赖：

```
BattleNotifyGatewayImpl(SightSystem, BattleNotifyService, ActionStateSyncSystem,
                        SkillStateSyncSystem, BattleUnitEventBridgeService,
                        BattleOutbound, BattleUnicastOutbound)
```

而 `SightSystem` / `BattleNotifyService` 又依赖 `BattleOutboundGateway`。
若直接把这两个 service 的 facade 参数换成 `BattleNotifyGatewayImpl`，形成环：

```
BattleNotifyGatewayImpl → SightSystem → BattleNotifyGatewayImpl
```

**这正是万能 facade 当初存在的原因**：作为中立代理打破环。
因此断链的第一步必须是拆出**不依赖任何 service 的纯底层出口承载者**
（只包装 `BattleOutbound` + `BattleUnicastOutbound`），供 `SightSystem` /
`BattleNotifyService` 注入；高层 `BattleNotifyGatewayImpl` 继续依赖 service。

## 6. 断链方案（分层）

**第 1 层 · 拆纯出口（前置）**
- 新建 `BattleOutboundGatewayImpl`（只依赖 `BattleOutbound` / `BattleUnicastOutbound`），
  实现 `BattleOutboundGateway` 的 16 个方法；
- 把 `BattleNotifyGatewayImpl` 的 4 处 outbound 注入从 facade 切到该实现。

**第 2 层 · 已有真实实现的直接替换**
- `BattleConfigLookup`（8 处）→ `BattleConfigLookupImpl`；
- `BattleMessageGateway`（1 处）→ `BattleMessageGatewayImpl`；
- `BattleNotifyGateway`（9 处）→ 待第 1 层完成后按环风险逐处评估。

**第 3 层 · 补承载者**
- 按 §4 的 5 个 GAP 接口逐个新建具名承载者，每个只实现 1 个 `InBattle*` 契约；
- 改对应注入点，逐批跑定向回归。

**第 4 层 · 拆聚合契约**
- 单位侧（`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory`）从
  `BattleUnitContext` 改为注入实际需要的窄接口；
- `BattleSession` 去掉 `implements BattleContextView`；
- 删除 `BattleContextView` / `BattleUnitContext` 聚合契约。

**第 5 层 · 删门面**
- 删除 `BattleResidualCapabilityFacade`（99 委托）与相关源码锁；
- `BattleSession` 收敛为 DI 根 + 生命周期 + 34 个 GATE + 装配 + 少量多态逻辑。

## 7. 风险与验证

- 注入点 49 个，关联调用点约 8000 处，必须分批、每批独立回归；
- 测试侧大量 `mock(BattleContextView.class)`（仅 `BattleUnitEventBridgeServiceTest` 就 12+ 处），
  第 4 层需同步改测试桩；
- 每批固定 SOP：实测 → 改装配 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
  `check_all.py` 12 步 → 本地 commit（不 push）；
- 全程保持四层契约、线程零额外加锁、热更形态（H1/H2/H3）、编译期 0 环。

## 8. 预期收益

`BattleSession` 契约方法 209 → 0，有效代码预计从 1697 降到约 500-700 行，
最终只承担用户定义的「DI 对象图根 + 生命周期 + 线程边界 + 装配」职责。

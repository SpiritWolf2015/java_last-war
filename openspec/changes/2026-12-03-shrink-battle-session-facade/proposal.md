# BattleSession 真瘦身：拆分 facade 方法与能力接口实现

## Why

`BattleSession.java` 当前 **3025 物理行**（代码 1999 / 注释 536 / 空行 490），
`implements` **14 个接口**，330 个方法（脚本可识别 308 个：**89 @Override / 219 plain**）。
代码有效行 1999 刚好卡在 2000 门禁阈值内，但类的物理规模与接口数**未下降**。

用户 2026-12-03 指出：`BattleSession` 还是 3000+ 行、实现一大堆接口，前一个 change 的目标没达到。
实测 `proposal.md:8` 原文：上一轮 `refactor-battle-object-graph-composition`
把「不拆分 `BattleSession`（当时 2322 行）自身的体积」列为 **Non-Goal**，
因此门面方法只增不减（2523 → 3007 行）；而前一个 change
`decouple-battle-context-implementations` 只承诺「方法体迁移为单行委托、对外签名逐字保持」，
**从未承诺缩小类体积**。所以用户的判断成立：若目标是「类变小、接口变少」，确实没做——
它此前被明确划为非目标。

本 change 按用户新目标立项：**真正拆分方法、改调用点依赖声明**，
打破「调用方零改动 / 对外签名逐字保持」的承诺。

## 实测证据（2026-12-03，全库扫描）

| 类别 | 方法数 | @Override | plain | 生产调用 | 测试调用 |
|---|---|---|---|---|---|
| GET/QUERY | 79 | 5 | 74 | 1169 | 1458 |
| SET | 34 | 0 | 34 | 136 | 331 |
| NOTIFY/SEND | 47 | 1 | 46 | 662 | 326 |
| MUTATE | 39 | 20 | 19 | 410 | 1231 |
| LIFECYCLE | 29 | 6 | 23 | 369 | 424 |
| OTHER | 80 | 57 | 23 | 876 | 671 |
| **合计** | **308** | **89** | **219** | **3622** | **4441** |

- 零调用点（死代码）方法：**0 个** —— 每个方法都有生产或测试调用点，SHALL NOT 借「删死代码」减行；
- 高频调用点：`registerUnit` 493（生产 17 / 测试 476）、`unregisterUnit` 313（生产 8 / 测试 305）、
  `initialize` 230（生产 31 / 测试 199）、`getBattleId` 193（生产 147 / 测试 46）；
- 调用点总量 **8063 处**，分布上百个生产与测试文件 —— 必须分批，每批独立回归。

## What Changes

- 按能力域把 `BattleSession` 的 plain facade 方法拆到多个具名对象
  （如 `BattleStateView` / `BattleNotifyFacade` / `BattleUnitRegistryFacade` 等），
  每个对象实现对应窄接口；
- 调用方从「依赖 `BattleSession` 具体类型」改为「按能力域注入拆分后的对象」；
- 分批发育，每批：方法迁出 → 调用点改依赖 → 源码锁演进 → 定向 + 全量回归 → 本地 commit；
- `BattleSession` 最终只保留线程边界、系统装配、phase 编排 facade 与少量兼容桥接；
- 不改变战斗语义、协议、线格式、数值与 C++ 对齐结论。

## Non-Goals

- 不删任何有调用点的方法；不借「死代码清理」名义减行；
- 不改变 C++ 对齐语义、协议字段与战斗数值；
- 不在同一批同时拆多个能力域（避免调用点 diff 失控）；
- 不执行 `git push`（仅本地 commit，由用户手动推送）。

## Capabilities

### New Capabilities

- `battle-session-facade-slimming`：`BattleSession` 瘦身与能力对象拆分的可回归契约。

### Modified Capabilities

- `battle-context-implementation-segregation`：其「对外签名逐字保持 / 调用方零改动」承诺
  在本 change 中演进为「按能力域重新声明依赖」，归档 spec 需同步修订。

## Impact

- 涉及模块：`scene-server` 为主，`common` / `all-in-one` 的调用点视实测补充；
- 预计 6~7 批，每批独立本地 commit、不 push；
- 门禁：编译期 0 环、四层契约、线程归属、热更形态、规模门禁、CRLF、源码锁真红。

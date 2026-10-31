## Context

`EnhancedBattleSessionManager.createBattleWithId` 第一行是：

```java
BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId));
```

而 `BATTLE_ID_GENERATOR`（`:48`，`private static final AtomicLong`，初值 1000）在全库没有任何读取点
（`grep -rn BATTLE_ID_GENERATOR` 只有声明与这一处写入）。它同时带来两个问题：

1. 死代码：写了没人读。
2. 顺序错：它在判重分支之前执行，被拒绝的重复建战也会抬高水位。

C++ 对照（本轮实测）：

- SS 侧 `CSSBattleMgr::m_un64MaxBattleID` 只有构造初始化 `m_un64MaxBattleID(1)`
  （`SSBattleMgr.cpp:25`），全库无更新点 → **SS 不维护水位**。
- 上报给 CS 的 `maxbattleid` 现算：`SSBattleMgr_MsgPoster.cpp:25-34` 遍历 `m_cAllBattleMap` 取最大 battleId。
- 发号器在 CS：`CSBattleMgr.h:41 GenerateBattleID() { return ++m_un64MaxBattleID; }`；
  CS 还会用 SS 上报值抬自己的水位（`CSBattleMgr_SSMsg.cpp:42-44`）。
- Java 的对应物已存在：`central-server/.../battle/BattleIdGenerator`（`@Component("central-battleIdGenerator")`），
  `BattleManager.java:93` 取号、`BattleReconciliationService.java:45 raiseTo(...)` 抬水位。

结论：scene 侧这个静态水位既无 C++ 对应物，也无 Java 读取点。

## Goals / Non-Goals

**Goals:**

- 删除只写不读的自造水位字段与其在判重前的副作用。
- 用 spec 固化「battleId 发号与水位只归 CentralServer」，避免以后再在 scene 侧加回来。

**Non-Goals:**

- 不改 `createBattleWithId` 的判重语义与返回。
- 不重构 central-server 的 `BattleIdGenerator`。
- 不改动 `SyncAllBattleInfo` 对账链路（本次只删死字段，对账语义另议）。

## Decisions

**决策 1：直接删除，而不是「把 updateAndGet 挪到判重之后」。**
挪位置只能修掉「顺序错」，字段仍然是没人读的死代码，且仍无 C++ 对应物。
删除同时解决死代码与副作用两个问题，改动更小（删 2 处 vs 移动 1 处 + 保留死字段）。

**决策 2：新增 `battle-id-watermark` capability，而不是只删代码。**
删除本身不产生行为需求，但「scene 侧不得再有 battleId 发号器/水位」是需要长期保持的约束；
否则下次需要「当前最大 battleId」时，很容易照着旧写法再加一个静态 AtomicLong。

## Risks / Trade-offs

- **[风险] 将来某个功能需要 scene 本地生成 battleId**：
  → 缓解：C++ 语义下 battleId 由 CS 发号，Java 已有 `central-battleIdGenerator`；
  真有需要应在 central 侧扩展并同步改 spec，而不是在 scene 侧加静态水位。
- **[风险] 误删仍在使用的字段**：→ 缓解：删除前已 `grep -rn` 确认 `src/main` 与 `src/test` 零读取点；
  删除后跑全模块 `mvn test`。
- **[权衡] spec 为一条删字段动作新增一个 capability**：
  该约束面向未来（禁止重新引入），收益大于新增 capability 的成本。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「删除 scene 侧 battleId 水位」一件事 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `battle-id-watermark` spec 约束未来不得重新引入 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 触及 | scene 不再越权维护本属 central 的全局状态 |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | 不触碰 `BattleSession`；但消除了建战入口一处无意义全局副作用 |
| 9 | 无 `static INSTANCE`（A2） | 触及 | 删除一个 `private static final` 的进程级全局状态（虽非单例 getInstance 形态，同属应消除的静态全局态） |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 触及 | battleId 的归属唯一化：发号与水位只归 CentralServer |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 删除 C++ 无对应物的自造水位（SS 侧 `m_un64MaxBattleID` 从未更新） |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | 本 change 管的是 battleId（对账/发号），不是 battle 内 objguid |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. 删除 `EnhancedBattleSessionManager` 的 `BATTLE_ID_GENERATOR` 字段与其在 `createBattleWithId` 的写入。
2. 全模块编译 + `mvn test`。
3. `08-Java迁移代码对照表.md` 登记条目。
4. 回滚：纯删除型变更，回退 commit 即可。

## Open Questions

- `SyncAllBattleInfo` 对账时 Java 侧是否需要「当前最大 battleId」？
  若需要，应按 C++ 从现存战斗现算（spec 已约束），而不是恢复水位字段；具体对账链路另开议题。
- `AtomicLong` 的 import 删除后是否还有其它用途：编译会确认。

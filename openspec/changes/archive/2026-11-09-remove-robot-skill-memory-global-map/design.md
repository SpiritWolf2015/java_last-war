## Context

`RobotSkillMemory` 是 Java 侧自造的机器人行为树「轻量黑板」。C++ 原件无对应进程级全局表；按项目红线「移植不得自造 C++ 没有的全局结构，从对象反查所属战斗时按构造注入」，正确形态应是战斗级实例状态。本 change 已按方案一次实施完成并归档（见「实施结果」）。

### 违规证据（实测）

| 位置 | 内容 |
|---|---|
| `RobotSkillMemory.java:86` | `private static final ConcurrentHashMap<Long, Memory> MEM` |
| `:92` | `of(heroObjGuid)` → `MEM.computeIfAbsent(heroObjGuid, k -> new Memory())` |
| `:99` | `clear(heroObjGuid)` → `MEM.remove(heroObjGuid)` |
| `BattleSession.java:2190` | 战斗结束路径调 `RobotSkillMemory.clear(objGuid)` |
| 12+ 调用点 | `RobotBuyItemAction` / `RobotGameInStartTimeCondition` / `RobotHasCpToBuyItemCondition` / `RobotHasItemToBuyCondition` / `RobotHaveSkillByTypeCondition` / `RobotPrepareSkillCondition` / `RobotSkillHasCostCondition` / `RobotSkillInDistCondition` / `RobotSkillNotCdCondition` / `RobotSkillOutDistCondition` / `RobotSkillTypeCheckCondition` / `RobotUseSkillAction`，均 `RobotSkillMemory.of(unit.getObjectId())` |
| `Memory` 状态字段 | `lastPrepareAtMillis` / `selectedSkillId` / `candidateSkillIds` / `nextBuyItemIndex` / `lastBuyAtMillis` / `startWaitMillis` |

该字段由 `enforce-battle-layer-isolation` 新增的 `fourLayerClassesHoldNoCrossBattleState` 断言抓到（python 源码正则曾漏报），当前以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记。

## Decisions

### D1 · 目标形态：战斗级实例状态，按构造注入

把 `Memory` 集合从静态字段移入**本场战斗的对象图**（候选落点：`BattleSession` 或专门的 `battle/world` 战斗级 Registry，`@BattleScope`），由战斗对象在构造时注入到需要的节点 / 服务。`of(...)` / `clear(...)` 改为实例方法，键仍可用 objGuid，但容器生命周期与战斗一致，不同战斗互不共享。SHALL NOT 引入新的进程级静态反查表或给 objGuid 加全局前缀（红线）。

### D2 · 调用点改造

12+ 个 `Robot*Condition/Action` 目前是行为树节点，无战斗对象图引用。改造方向（实施批按可行性二选一，写入 tasks 前先实测）：
- ① 节点构造时注入状态访问接口（能力域窄接口），行为树工厂随战斗创建时装配；
- ② 由调用链上已有的战斗级上下文（如 `unit` 所属 battle 视图）取得状态，不新增全局入口。

改造 SHALL 保持 `of` / `clear` 的读写语义与节点行为不变，只换状态来源。

**实施选定候选②**：实测 `GameUnit` 已有 `getSession()` 返回 `BattleContextView`（由 `BattleSession` 统一实现），`RobotBtUtil.sessionOf(unit)` 已是节点反查上下文的既有惯例，且 12 个节点都有 `mem == null` 兜底、测试用真实 `BattleSession` 子类。故新建 `BattleRobotSkillMemoryAccess` 窄接口（`BattleContextView` 加 extends）、`BattleSession` 持有 `RobotSkillMemory` 实例、节点经 `RobotBtUtil.memoryOf(unit)` 访问——零节点构造签名改动，也不改 `BehaviorTree` / `RobotAiConfigManager` 的构造链。

### D3 · 清理钩子

`BattleSession:2190` 的 `clear(objGuid)` 改为对本场实例容器的清理，或直接依赖战斗销毁释放；SHALL NOT 再触碰进程级静态表。需实测该调用的时序（是否每单位结束都触发）以避免改变清理语义。

**实施实测**：`clear` 只在 `unregisterUnit` 路径调用一次；改为 `robotSkillMemory.clear(objGuid)`（本场实例容器），触发时序与语义不变。

### D4 · 门禁登记移除

修复完成后 SHALL 从 `BattleLayerContractTest.KNOWN_CROSS_BATTLE_STATE_GAPS` 移除 `RobotSkillMemory.MEM` 项；`assertStaticStateRegistrationsAreDeclared` 的防腐化校验会在登记失效时报错，形成双向约束。主 spec `battle-layer-isolation-gate` 的「已知缺口」口径同步复核。

### D5 · 一次改完的决策

定稿批原计划分 4 批。实施前实测确认：12 个节点全部直接调用 `RobotSkillMemory.of(...)`，删除静态 `MEM` 后这些方法立即不可用；项目规则禁止保留静态兼容桥接（「SHALL NOT 保留 getInstance() 过渡桥接」），因此**任何中间批次都无法独立编译**。故本轮把 D1–D4 一次性实施完成、单独本地 commit 后直接归档，不再保留活动批次。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / DIP | 状态容器从全局静态改为战斗级依赖，节点依赖窄接口而非静态入口 |
| A2 / A9 | 不新增进程级单例 / 全局反查入口，生命周期归战斗对象图 |
| 红线 | 不自造 C++ 没有的全局结构、不给 ID 加全局前缀、不留兼容桥接 |

## Risks / Trade-offs

- 行为树节点当前无战斗对象图引用，注入改造可能触及行为树工厂与节点构造签名，改动面比「只删静态表」大；D2 的两个候选需先全库实测调用链再定。
- 若 objGuid 在跨战斗场景复用，实例容器可彻底消除串扰，但 SHALL 实测现有 `BattleSession.clear` 的触发完整性。

## Non-Goals

不改客户端协议 / 数值 / C++ 对齐结论；不顺手做 P1-5 / P2-6 等其它候选；SHALL NOT 保留静态兼容桥接。

## 实施结果（2026-11-09）

- 新建 `battle/world/BattleRobotSkillMemoryAccess`（第 13 个能力域窄接口）；`BattleContextView` 加 extends 并同步 Javadoc 的 12→13；`BattleContextViewContractTest` 的 `CAPABILITY_INTERFACES` 清单与 11/12 个数字标注同步为 13（既有数字本就不一致，一并收敛）。
- `RobotSkillMemory`：删私有构造与静态 `MEM`，改为 `private final ConcurrentHashMap<Long, Memory> mem`，`of` / `clear` 改实例方法；保持 `implements InBattleService` 与 `SERVICE_CLASSES` 登记不变。
- `BattleSession`：字段初始化 `new RobotSkillMemory()`（沿用 `GameUnit.movement` 的战斗级状态先例，零 Dagger 改动）、实现 `robotSkillMemoryStore()`、`unregisterUnit` 的 clear 改走本场实例。
- 12 个节点改 `RobotBtUtil.memoryOf(unit)`；4 个节点测试的 17 处 `of` + 15 处 `clear` 改经 `session.robotSkillMemoryStore()`（真实 `BattleSession` 子类，零重构）。
- 门禁 `KNOWN_CROSS_BATTLE_STATE_GAPS` 清空（防腐化校验保留）；全库 `RobotSkillMemory.of(` / `clear(` / `MEM` 残留归零。

### 验证记录

- D6：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS。两次过程修正：① 4 个测试原直接静态调用 `of/clear`，改经 session 实例；② `BattleContextViewContractTest` 需登记新窄接口，同步清单后模块全量转绿。
- 回归（JDK 21）：定向 `Robot*Test,BattleContextViewContractTest,BattleLayerContractTest` **87 / 0 / 0**；模块全量 **1090 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（本批改动文件零新增 WARN）/ `git diff --check` / `openspec validate`（--changes 13/0、--specs 89/0）全通过。
- 22 个既有文件 / 86 增 66 删 + 1 个新增 Java 文件，行尾全纯 CRLF。
- 归档：同步 `robot-skill-memory-battle-scope` 主 spec、修 TBD Purpose；纯 Java 架构重构、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节**不适用** `SceneServerAnalysis` 回写。见最终本地 commit（不 push，由用户推送）。

## Context

`RobotSkillMemory` 是 Java 侧自造的机器人行为树「轻量黑板」。C++ 原件无对应进程级全局表；按项目红线「移植不得自造 C++ 没有的全局结构，从对象反查所属战斗时按构造注入」，正确形态应是战斗级实例状态。本 change 只定稿修复方案，不改 Java 代码、不归档。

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

### D3 · 清理钩子

`BattleSession:2190` 的 `clear(objGuid)` 改为对本场实例容器的清理，或直接依赖战斗销毁释放；SHALL NOT 再触碰进程级静态表。需实测该调用的时序（是否每单位结束都触发）以避免改变清理语义。

### D4 · 门禁登记移除

修复完成后 SHALL 从 `BattleLayerContractTest.KNOWN_CROSS_BATTLE_STATE_GAPS` 移除 `RobotSkillMemory.MEM` 项；`assertStaticStateRegistrationsAreDeclared` 的防腐化校验会在登记失效时报错，形成双向约束。主 spec `battle-layer-isolation-gate` 的「已知缺口」口径同步复核。

### D5 · 分批计划（后续实施批次）

1. 批 1：新建战斗级状态承载类 + `RobotSkillMemory` 改为实例方法，保留静态表做兼容过渡？——**禁止兼容桥接**（项目规则「SHALL NOT 保留 getInstance() 过渡桥接」），故每批 SHALL 直接切换整组调用点。
2. 批 2：12+ 节点按 D2 方案改注入，分组（技能条件 / 买道具 / 开局等待）逐批切换。
3. 批 3：`BattleSession` 清理钩子改造。
4. 批 4：删除静态表、移除门禁登记、全库残留归零、全量回归、同步主 spec、归档。

每批独立定向 / 模块 / 全模块回归 + 单独本地 commit；change 保持活动直到全部批次完成。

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

本轮不实施、不改 Java 代码 / 主 spec / 契约测试、不跑 mvn、不归档；不顺手做 P1-5 / P2-6 等其它候选。

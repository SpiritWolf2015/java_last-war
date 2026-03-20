## 背景与目标
当前 `scene-server` 采用“每场战斗一个虚拟线程”的模式：`BattleSession` 负责固定步长 tick（默认 50ms）驱动战斗世界。随着 C++ 场景服逻辑持续迁移，`BattleSession.java` 已超过 1500 行且仍在增长。

**目标（方案 A）**：在继续移植 C++ 逻辑之前，先把 `BattleSession` 拆分为若干业务模块（系统/域对象），并建立“战斗内写入边界”：所有战斗世界状态写入都在 battle 线程执行；battle 外线程只允许“投递命令”，由 battle 线程在 tick 中统一执行。当前演进结果是：`BattleSession` 继续收敛为上下文持有 + 对外 facade，线程/节拍器留在 `BattleActorRuntime`，而阶段状态机与总 tick 编排已进一步收口到 `BattleLifecycleCoordinator`。


---

## 现状诊断：`BattleSession` 当前承担的职责（导致体积膨胀的根因）
从当前 `BattleSession` 代码（`battle/manager/BattleSession.java`）可归纳为 6 大块：

1. **线程与节拍器（Kernel）**
   - `start()/stop()` 管理虚拟线程
   - `processBattleLogicLoop()` 固定步长 tick（sleep 校准）
   - `TICK_INTERVAL_MS`、tick 统计与 debug 观测

2. **输入消息队列与执行（Inbox / Executor）**
   - `submitMessage(...)` 将外部线程的消息入队
   - tick 内 drain 队列并回调 `BattleMessageProcessor` 执行业务

3. **战斗世界数据域（World / Registry）**
   - 玩家域：`players`、`playerToHeroObjGuid`、`heroObjGuidToPlayerGuid`
   - 单位域：`units`、静态反查 `unitToSession`
   - 运行时：`heroRuntimes`、锁定目标 `playerLockedTargetObjGuid`
   - 生成器：`summonObjGuidSeq`、`uniqueEffectIdSeq`

4. **系统调度（Systems）**
   - 单位心跳：`unit.processHeartbeat(...)` + `unit.heartBeat(...)`（buff/控制）
   - 技能：`SkillManager.heartBeat(...)`
   - 状态效果：`StatusEffectManager.updateEffects(...)`

5. **移动同步与 AOI/视野系统（Movement + AOI）**
   - 移动同步缓存 `unitMoveSyncStates`，定期发 `RunState/FreeState`
   - AOI/视野增量：`CssSightMgr` + `playerVisibleObjGuids`，单播 Appear/Disappear
   - 视野还包含 childSightObject 绑定/解绑逻辑

6. **机器人 AI（AI System）**
   - `playerIsAiRobot`、行为树 `playerRobotBehaviorTrees`，tick 内驱动

此外还有 **网络输出拼包** 与 **属性变更监听广播**（`GameUnitListener`）散落在同一类中。

---

## 主要痛点
- **职责混杂**：Kernel + World + Systems + Network Adapter 混在一个类里，任何新功能都倾向继续堆在 `BattleSession`。
- **线程边界不清晰**：虽然 tick 在 battle 线程执行，但 `BattleService` 等业务线程可能直接调用 `registerUnit/unregisterUnit/bind...` 等写方法，存在并发写入风险。
- **外部模块易“越权写入”**：当前外部代码可通过 `getUnit()` 取得对象引用并直接修改，难以保证线程封闭。
- **可测试性差**：没有清晰的系统边界，很难做模块级单测/回归。

---

## 方案 A 的核心原则：战斗内写入边界（Command Queue）
**原则**：战斗世界状态（单位、索引、可见集合、技能/效果状态等）的所有写入必须发生在 battle 线程。

落地方式：
- 引入 `BattleCommand`（命令）与 `BattleInbox`（命令队列）。
- 所有对战斗世界的“写操作”对外暴露为：
  - battle 线程内：直接执行
  - 非 battle 线程：自动入队（或提供显式 `submitCommand`）
- 输入消息（GC->GS->SS）仍可复用现有 `submitMessage` 队列模型，但建议长期统一为“消息也命令化”，让 tick 只 drain 一种队列。

收益：
- 并发风险显著降低（从“多线程共享对象”回到“单线程世界”）
- 模块拆分更顺滑：子系统不用担心外部并发写

---

## 推荐的模块划分（拆分后 BattleSession 只做编排）
### 1) `BattleSession`（Kernel/Orchestrator）
保留：
- 虚拟线程与 tick 驱动
- 阶段状态机（PREPARING/IN_PROGRESS/...）
- 统一上下文（battleId、时间源、navMap、outbound 适配、随机源）
- 子系统生命周期：init/start/stop/onTick

### 2) `BattleInbox`（输入层）
- `submitMessage(...)` / `submitCommand(...)`
- tick 内 `drainMessages(limit)` / `drainCommands(limit)`

### 3) `BattleWorld`（世界域）
- `PlayerRegistry`：玩家信息、玩家-英雄映射、锁定目标、AI 标记
- `UnitRegistry`：单位注册/注销、召唤物生命周期、unit->session 反查索引
- `HeroRuntimeStore`：HeroRuntime 位置/朝向等运行时数据

### 4) 系统层（每 tick onTick）
- `UnitHeartbeatSystem`：单位心跳 + buff/控制 + 技能/状态效果调度
- `MovementSyncSystem`：移动同步与发送策略
- `SightSystem`：AOI/视野增量、Appear/Disappear、childSightObject
- `AiSystem`：机器人行为树 tick（输出命令，不直接写单位）
- `TelemetrySystem`：debug/统计

### 5) 网络输出适配层（Adapter）
- `BattleOutboundFacade`：封装 broadcast/unicast，减少系统内部拼包散落。

---

## 迁移顺序（低风险渐进式）
1. **机械拆分**（低风险）：先把 `BattleMessageContext` / `BattlePlayer` / `HeroRuntime` / `UnitMoveSyncState` 等内部类挪到独立文件。
2. **引入 Command Queue**（关键）：为所有写操作建立“battle 线程执行”保护，非 battle 线程调用自动入队。
3. **拆 AOI/视野与移动同步**：这两块最成片、依赖清晰，拆出 `SightSystem` / `MovementSyncSystem`。
4. **拆世界对象管理**：抽 `BattleWorld/UnitRegistry` 收拢 Map 与生命周期。
5. **收口外部写入**：逐步把外部 `getUnit().startMove(...)` 类代码改为提交命令（或由消息处理器生成命令）。

---

## 风险点与控制措施
- **异步执行导致时序变化**：非 battle 线程调用写操作被入队后，状态生效点变成“下个 tick”。
  - 控制：对关键路径（例如 IN_PROGRESS bootstrap）可提供 `submitCommandAndWait`（仅用于启动流程）或在业务侧容忍 1 tick 延迟。
- **对象引用逃逸**：外部拿到 `GameUnit` 直接改。
  - 控制：中长期引入 `BattleApi`（读接口 + 命令写入），并对旧接口标 `@Deprecated`。
- **拆分过程编译风险**：多文件迁移容易漏 import / package。
  - 控制：每完成一阶段拆分就跑一次 lints/编译检查。

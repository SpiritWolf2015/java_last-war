## Why

battle 域的可变状态**没有成文的线程归属规则**：`BattleSession` 靠 14 个 `volatile` 字段兜底跨线程可见性，
但没人能说清每条字段由哪条线程写、哪条线程读、其中哪些 `volatile` 是真正必需的。

考古已确认三件事：

1. **战斗稳态逻辑确实是 battle actor 线程独占的**——所有 GC 驱动的业务都经
   `battleCommandExecutor.executeInBattle` 落到 `BattleSession-<battleId>` 线程，这一段没有并发，不需要 `volatile`。
2. **但生命周期与阶段推进完全在 battle 线程之外**，存在三条越界写入路径：CS 连接线程装配/刷新 runtime、
   `scene-battle-heartbeat` 1s 调度线程直接改 `BattleInfo`、CS/GS 连接线程 `endBattle` 写 `battleState`。
3. **`volatile` 只是创可贴，且贴错了地方**——`BattleInfo` 内部 20+ 字段零 `volatile` 却正是被心跳线程写的对象；
   `volatile` 引用只解决引用发布，既不解决对象内部字段的可见性，也不解决 check-then-act 竞态。

现在立规范的成本最低：越界写入路径还在增加（`refreshExistingRuntime` 是后加的），
而“该不该加 `volatile`”每次都要重新判断一遍。本次先把**规则**和**事实基线**固化，收口留后续 change。

## What Changes

- 新增 `battle-thread-ownership` capability：固化 battle 域可变状态的线程归属规则——
  哪些状态归 battle actor 线程独占、外部线程只能通过哪种通道写入、`volatile` 在什么条件下才允许使用且必须注明理由。
- 产出 battle 域 `volatile` 字段的**逐字段分类清单**（保留 / 冗余待删 / 应改为 command 收口），
  作为 spec 的事实基线附录，使后续删除动作有据可依。
- 登记**越界写入缺口清单**（装配刷新路径、心跳阶段推进路径、生命周期终止路径），标注真实风险等级与收口方向。
- 明确本次边界：**只审计 + 立规范**，不删 `volatile`、不改控制流、不改协议、不改运行时行为。

## Capabilities

### New Capabilities

- `battle-thread-ownership`：battle 域可变状态的线程归属规则——owner 线程定义、外部线程的唯一合法写入通道
  （battle command）、跨线程发布场景下 `volatile` 的使用准则与强制标注要求、以及越界写入的登记与收口要求。

### Modified Capabilities

- 无。`battle-state-management` 与 `battle-nav-map` 的既有需求（枚举取值、状态机语义、地图加载与兜底语义）
  本次均不变；本 change 只新增“这些状态由哪条线程写”的约束，两者关系在 Impact 中说明。

## Impact

- **架构原则 A1（线程边界与职责边界不得下沉）**：本次把“battle 写操作必须由线程门禁收口”从口头约定
  变成可判定的成文规则，并给出越界判定的具体清单。
- **架构原则 A3（异步与并发统一走 VirtualExecutors）**：battle actor 线程与每连接线程属于该规则的已知例外；
  本次明确这两类例外的**状态所有权边界**，不改动其创建方式。
- **`.codebuddy/rules/BattleSession拆分开发规则.md`**：与其第 5 节“所有 battle 写操作必须由线程门禁收口”同源，
  本次为其补充可核对的事实基线（谁在越界写）。
- **受影响代码（本次只读不改）**：`scene-server/.../battle/manager/{BattleSession,BattleSessionRuntimeFactory,
  EnhancedBattleSessionManager,BattleLifecycleCoordinator,BattleActorRuntime}.java`、
  `battle/model/BattleInfo.java`、`battle/service/BattleService.java`、`battle/heartbeat/BattleHeartbeatManager.java`。
- **不涉及 C++ 语义移植**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，不回写 `SceneServerAnalysis`。
- **无破坏性变更**：不改协议、不改对外行为、不删字段、不改控制流。

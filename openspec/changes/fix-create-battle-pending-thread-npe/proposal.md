# Proposal（修复 SS 装配期 owner 线程未启动导致的建战 NPE）

## Why

上一轮 `fix-sqlite-entity-table-bootstrap` 已生效：11:20:06 的日志出现
`Sent CreateBattle to SceneServer: battleId=1, ssId=1`，`no such table` 类报错归零。
但 CreateBattle 到达 SS 后仍失败，客户端依旧不进选择英雄 UI。`logs/scene-server.log:2518`：

```
ERROR BattleMessageService - Error handling create battle message for user: 2
java.lang.NullPointerException: Cannot invoke "java.lang.Thread.getName()" because the return value of
"BattleSession.getProcessingThread()" is null
  at EnhancedBattleSessionManager.addPlayerToBattle(EnhancedBattleSessionManager.java:176)
  at BattleMessageService.handleCreateBattle(BattleMessageService.java:147)
```

随后 `CreateBattleResponse,battleId=-1,success=false,message=Error creating battle`
→ CS 侧 `CreateBattle rejected by Scene, rolled back`；
客户端的 `AskEnterBattle` 又撞上 `Battle 1 is not running, ignoring message: 16386`，
`EnterBattle submit failed` 并回 `errorCode=2`。

根因是**日志语句的时序假设错误**：`handleCreateBattle` 的设计是
「`createBattleWithId` 建 pending-start session → 循环 `addPlayerToBattle` 写入全部玩家
→ 最后 `startBattle` 启动 owner 线程，靠 `Thread.start()` 发布边保证可见性」
（`BattleMessageService.java:152-154` 注释）。装配期 `BattleThreadContext.processingThread`
必然为 null，而 `addPlayerToBattle` 的 `LOGGER.info(..., thread={})` 直接调
`session.getProcessingThread().getName()` 取线程名，用于纯日志的字段把整条建战链路打断。
日志里 `Created new battle session (pending start)` 与 `Added player 恒云恶灵 to battle 1`
都发生在 NPE 之前，证实装配本身成功、只挂在最后一行日志上。

## What Changes

- `EnhancedBattleSessionManager.addPlayerToBattle` 的日志改为对 owner 线程做空值安全取值：
  未启动时记 `pending-start`，启动后记真实线程名；不改变装配 / 启动顺序、不加锁、
  不加可见性补丁、不提前启动线程。
- 新增门禁测试：用真实 `EnhancedBattleSessionManager` + 真实 `BattleSessionRuntimeFactory`
  复现「装配期加人 → 启动」时序，并用 `BattleMessageService.handleCreateBattle` 端到端
  断言建战成功（`CreateBattleResponse` 的成功路径）且 session 进入 running。
- 不改 `BattleMessageService` 的时序、`BattleThreadContext` 的线程绑定、proto / 线格式、
  上一轮补齐的 SQLite 实体表逻辑。

## Capabilities

### New Capabilities
- `create-battle-thread-start-order`：建战装配期 SHALL NOT 依赖尚未启动的 owner 线程，
  且全部状态写入完成后 SHALL 由 `startBattle` 启动 owner 线程。

## Impact

- 触碰的架构原则/约束：**A1 / 线程归属规则**（装配期在 owner 线程启动前写状态、
  由 `Thread.start()` 作唯一发布边，不改这个边界，也不引入锁 / volatile / 并发容器）；
  **A10**（改动文件仍一文件一主体，无 lambda / 匿名类 / 嵌套类 / switch，仅改日志取值表达式）；
  **检查项 19/20**（`EnhancedBattleSessionManager implements InBattleService` 不变，
  不新增 `static final` 常量，新增局部变量不构成 J1 违规；方法有效行数远低于 200）。
  其余 A2–A9 不涉及。
- 改动面：`scene-server` 1 个生产类（1 处日志语句）、1 个新增测试类，以及 openspec 产物。
- 验收：SS 日志 SHALL NOT 出现 `Error handling create battle message` 与
  `CreateBattleResponse ... success=false`；CS 侧 SHALL 收到 `ok=true` 并下发
  `BattleBaseInfo`，客户端 SHALL 进入选择英雄 UI。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。

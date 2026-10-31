## Why

`scene-server` 的 `network/broadcast` 包（`MessageBroadcaster` / `BroadcastQueue` / `BroadcastMessage` /
`BattlePlayerConnection`）是一个**自闭环、零外部使用、却长期运行一条虚拟线程**的死设施：

- `MessageBroadcaster` 是 `@Component`（`MessageBroadcaster.java:21`），被 `BattleService.java:81` `@Autowired`，
  并在 `@PostConstruct startBroadcaster()`（`:91-96`）里 `start()`。
- `start()` 起的线程是裸 `Thread.ofVirtual()`（`MessageBroadcaster.java:81`），循环 `dequeue()` + `Thread.sleep(10)`，
  进程生命周期内**每 10ms 空转一次**。
- 但全库生产代码**没有任何一处**调用它的入队/广播入口（`broadcastToAllPlayers` / `broadcastToBattle` /
  `addPlayerConnection` / `broadcastToUser`）：真实广播走的是
  `EnhancedBattleSessionManager.broadcastToBattle → gateServerManager.sendToGateServer`（对齐 C++ `PostMsgToGC`）。
- 包内另三个类也只被 `MessageBroadcaster` 自己引用，无任何外部调用点。

C++ 侧同样没有独立广播线程：广播是业务线程内联 `BroadMsgToGC` 完成的
（例如 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:145` 的 `SetBattleState` 内直接下发），
没有队列、没有广播线程、没有连接注册表这三层结构。

结论：这个包是 Java 自造且从未接线的设施。它同时带来两个持续成本——一条永久空转的虚拟线程，
以及「裸 `Thread.ofVirtual()`」在代码扫描中反复被判为违规（虽然它被
`.codebuddy/rules/虚拟线程使用规则.md` 的例外清单豁免，但豁免本身就是因为它的存在）。
删除它既对齐 C++，也让规则例外清单少一条需要维护的条目。

## What Changes

- **删除整个 `network/broadcast` 包**：`MessageBroadcaster` / `BroadcastQueue` / `BroadcastMessage` /
  `BattlePlayerConnection` 四个类（彼此闭环引用，无外部调用点）。
- **删除 `BattleService` 的注入与启动**：字段 `messageBroadcaster`（`:81`）与 `@PostConstruct startBroadcaster()`（`:91-96`）。
- **同步规则文本**：从 `.codebuddy/rules/虚拟线程使用规则.md` 的例外清单中移除
  「`BattleActorRuntime` / `MessageBroadcaster` 的长期线程」里的 `MessageBroadcaster`（该类不再存在）。
- 不改动真实广播链路（`EnhancedBattleSessionManager.broadcastToBattle`），不动协议。

## Capabilities

### New Capabilities

- `battle-message-broadcast`：战斗消息的广播送出方式——广播 SHALL 由持有战斗状态的业务线程内联送出，
  SHALL NOT 引入独立的广播线程、广播队列与广播侧连接注册表（对齐 C++ 业务线程内联 `BroadMsgToGC`）。

### Modified Capabilities

- 无。既有 spec 未约束广播送出机制。

## Impact

- **架构原则 A3（异步与并发统一走 `VirtualExecutors`）**：删除后不存在裸 `Thread.ofVirtual()` 的广播线程；
  规则例外清单中的 `MessageBroadcaster` 条目随之失效，需同步移除。
- **架构原则 A6（完整复刻 C++ 语义、禁止自造）**：删除 C++ 无对应物的自造广播设施。
- **运行时影响**：少一条每 10ms 空转的虚拟线程；真实广播路径不受影响（它本来就没走这个包）。
- **受影响文件**：删除 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/network/broadcast/`（4 个类）；
  修改 `battle/service/BattleService.java`（去注入与 `@PostConstruct`）；
  修改 `.codebuddy/rules/虚拟线程使用规则.md`（例外清单）。
- **测试**：`scene-server/src/test/.../benchmark/MessageBroadcasterBenchmark.java` 使用的是自己内部的
  `private static class MessageBroadcaster`（`:259`），不依赖被测包，无需改动，但需确认 `test-compile` 通过。
- **无 C++ 语义移植内容**（本 change 是删除自造设施），按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，
  归档说明需注明「无 C++ 语义变更，不同步 SceneServerAnalysis」；
  但 `08-Java迁移代码对照表.md` §15 中「广播线程」条目需更新为已处理。
- **无破坏性变更**：不改协议、不改对外行为。

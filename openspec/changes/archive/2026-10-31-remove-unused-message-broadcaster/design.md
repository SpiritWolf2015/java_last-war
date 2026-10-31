## Context

`network/broadcast` 包现状（2026-10-31 全量 grep 核实）：

- `MessageBroadcaster.java:21` 是 `@Component`，`:81` 用裸 `Thread.ofVirtual()` 起
  `BroadcastThread-<id>`，循环 `broadcastQueue.dequeue()` + `Thread.sleep(10)`（空转 10ms 轮询）。
- `BattleService.java:81` `@Autowired` 注入，`:91-96` 的 `@PostConstruct startBroadcaster()` 调 `start()`。
- **零调用点**：全库生产代码没有任何一处调用 `broadcastToAllPlayers` / `broadcastToBattle` /
  `addPlayerConnection` / `broadcastToUser` 等入队与广播入口。真实广播走
  `EnhancedBattleSessionManager.broadcastToBattle → gateServerManager.sendToGateServer`。
- 包内闭环：`BattlePlayerConnection`、`BroadcastQueue` 只被 `MessageBroadcaster` 引用；
  `BroadcastMessage` 只在该包内流转。删 `MessageBroadcaster` 后三者全部成为死类。

C++ 对照：`SceneServer` 没有广播线程/队列/连接注册表这三层结构，广播是业务线程内联 `BroadMsgToGC`
（`SSBattle.cpp:145` 的 `SetBattleState` 内直接 `BroadMsgToGC`；`PostMsgToGC` 系列直接经网络层发出）。

规则侧：`.codebuddy/rules/虚拟线程使用规则.md` 的例外清单把「`BattleActorRuntime` / `MessageBroadcaster`
的长期线程」列为不适用 `VirtualExecutors` 的位置——该例外是**因为这个类存在**才写的，删除类后条目应同步移除。

## Goals / Non-Goals

**Goals:**

- 删除自造、零调用点、且持续空转一条虚拟线程的广播设施。
- 对齐 C++：广播由业务线程内联送出，不引入独立广播线程与队列。
- 让规则例外清单少一条需要维护的条目。

**Non-Goals:**

- 不改动真实广播链路（`EnhancedBattleSessionManager.broadcastToBattle`）与协议。
- 不重构 `GateServerManager` / `UserNetRegistry` 的网络信息映射。
- 不为「将来可能需要批量广播」预留替代实现。

## Decisions

**决策 1：整包删除，而不是只删线程或改走 `VirtualExecutors`。**
备选一「改走 `VirtualExecutors`」被否决：规则例外明确写了 `MessageBroadcaster` 的长期线程
**不要强行改成 Executor**（`ExecutorService` 与它的 `start/join` 语义不匹配）；且改了也改变不了它零调用点的事实。
备选二「只删 `start()`，保留类」被否决：留下一个永不工作的 `@Component` 只会继续误导。
整包删除同时解决死代码、空转线程与规则例外三件事。

**决策 2：四个类一起删，不做逐个试探。**
`BattlePlayerConnection` / `BroadcastQueue` / `BroadcastMessage` 的**唯一**外部引用者就是 `MessageBroadcaster`，
删掉它之后三者必然成为零引用死类；分多次删除没有收益，反而留下中间态。

**决策 3：新增 `battle-message-broadcast` capability 而不是只删代码。**
删除本身不产生行为需求，但「广播必须内联送出、不得再引入广播线程/队列」是需要长期保持的约束；
否则下次有人看到「缺个广播器」就会照着 C++ 没有的形态再写一个。用 spec 固化判据，
与 `audit-battle-thread-ownership` 的线程归属规范形成互补。

## Risks / Trade-offs

- **[风险] 误删仍在使用的类**：→ 缓解：删除前用全库 grep（含 `src/test`）确认四个类零外部引用；
  `MessageBroadcasterBenchmark` 用的是自己的内部静态类（`:259`），已确认不依赖被测包。
- **[风险] 规则文本改动影响团队认知**：`.codebuddy/rules/虚拟线程使用规则.md` 随仓库分发，
  删除例外条目后若有人回看旧版本会困惑。
  → 缓解：改动局限在例外清单的一行，commit message 注明原因。
- **[权衡] 失去一个「现成的广播器」**：若将来真需要跨战斗批量广播，需要重新设计。
  → 接受：当前零使用，且 C++ 无对应物；需要时按队列化重新设计并同步改回规则。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「删除未被使用的广播设施」一件事 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `battle-message-broadcast` spec 约束未来不得再引入同类结构 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 触及 | 删除一批无人实现的广播接口与监听回调 |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | 不触碰 `BattleSession` |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 触及 | 删除裸 `Thread.ofVirtual()` 的广播线程；同步移除规则例外清单中的对应条目 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 删除 C++ 无对应物的自造广播设施（对齐 C++ 业务线程内联 `BroadMsgToGC`） |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议与线格式不变 |
| 16 | 只读外部源码（A9） | 不触及 | 本 change 不写入 `cpp_lastwar` / `unity_lastwar` |

## Migration Plan

1. 删除 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/network/broadcast/` 整个目录（4 个类）。
2. 删除 `BattleService` 的 `messageBroadcaster` 字段与 `startBroadcaster()`。
3. 更新 `.codebuddy/rules/虚拟线程使用规则.md` 的例外清单（移除 `MessageBroadcaster`）。
4. 全模块编译 + 测试，确认无残留引用。
5. 回滚：纯删除型变更，回退 commit 即可。

## Open Questions

- 是否需要同步清理 `docs/` 中提及 `MessageBroadcaster` 的描述（如 `CODEBUDDY.md` 与其它架构文档）？
  本 change 只处理 `openspec/` 与规则文本，文档提及项列为后续清理。
- `MessageBroadcasterBenchmark`（src/test）是否本身也该删（它测的是自己内部的类，与被测设施同名但无关）？
  本 change 不动它，仅在 tasks 中确认 `test-compile` 通过。

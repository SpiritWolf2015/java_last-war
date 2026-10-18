## Context

SceneServer 的消息注册表在 msgId 16387 上有两个注册者，后者静默覆盖前者：

```
15:49:32.977  Registered message handler: SceneReportGCMsgHandler (ID: 16387) in server: SceneServer
15:49:32.983  Registered message handler: AskMoveDirHandler       (ID: 16387) in server: SceneServer   ← 覆盖
```

`common/.../handler/MessageHandlerManager.java:41` 用 `handlers.put(messageId, handler)` 按 id 单一索引，无重复检测，后注册者无声胜出。

两个 proto 命名空间用了同一数值：`GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg = 16387`（GS→SS）与 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir = 16387`（GC→SS）。

`AskMoveDirHandler`(`scene-server/.../handler/AskMoveDirHandler.java`) 是「客户端直连 SceneServer」时代的残留，类注释即写明「处理 GC->SS MoveDir (16387) **直连**消息」，`getMessageId()` 返回 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE`，`handle()` 只接受 `GCToSS.MoveDir`。但当前架构下客户端只连 GateServer，SceneServer 只收 GateServer 的消息，且 `SceneServerDeserializerConfig.java:49` 已把 16387 反序列化为 `GSToSS.ReportGCMsg`。因此该 handler 收到的**永远不可能**是 `GCToSS.MoveDir`——它是死代码，却抢占了 `ReportGCMsgHandler`(`ReportGCMsgHandler.java:861`，`getMessageId()` 返回 16387) 的注册位。

后果（实测 15:50:42~15:51:06，每秒一条、共 20+ 条）：
`ERROR AskMoveDirHandler - Unexpected message type for AskMoveDir: class ...GSToSS$ReportGCMsg`

`ReportGCMsgHandler` 中的 `handleAskEnterBattle / handleTrySelectHero / handleSelectHero / handleSelectRunePage / handleLoadComplete / handleMoveDir / handleMovePos` 等整套二次分发从未被执行——进战斗、选英雄、加载完成、移动这条主链在 Java 侧从未真正跑通过。

C++ 侧不存在该问题：客户端不直连 SceneServer，`CGateSession` 只解 `GSToSS.ReportGCMsg`，再从 `othermsgid` 二次分发到 `OnMsgFromGC`。

约束：
- 不改动 proto 数值（客户端已出包，数值是契约）。
- 不改 `ReportGCMsgHandler` 的业务语义。
- 不重构注册表结构（由 change `split-server-vs-client-msg-routing` 负责）。

## Goals / Non-Goals

**Goals:**
- 让 msgId 16387 在 SceneServer 上唯一绑定到 `SceneReportGCMsgHandler`，恢复 Gate→Scene 转发链。
- 清掉 GC 直连时代残留的消息入口。
- 用一条断言把「16387 归属」锁进回归，防止再次被静默覆盖。

**Non-Goals:**
- 不改 proto，不改数值。
- 不为 `MessageHandlerManager` 加通用冲突检测（属 `split-server-vs-client-msg-routing`）。
- 不处理 CentralServer 侧 8193~8197 的重叠（同上）。
- 不修复 `ReportGCMsgHandler` 内部各分支的业务正确性（若 handleMoveDir 等本身有缺陷，属独立议题）。

## Decisions

**决策 1：整个删除 `AskMoveDirHandler`，而不是改它的 `getMessageId()` 或让它兼容两种入参类型。**
理由：已 grep 确认该类在 main 与 test 中**无任何外部引用**（仅自身定义、构造与 `getName()`）。它期望的 `GCToSS.MoveDir` 在当前架构下永远不会被反序列化出来，因此「兼容两种类型」只是在死代码上加分支；改成返回别的 id 则等于把它挪去占另一个坑。备选方案「保留类但去掉 `@MessageHandler`/`@Component`」会留下一个无用的 Spring bean 与两条构造依赖（`VirtualThreadBattleMessageHandler` / `EnhancedBattleSessionManager`），不如删干净。

**决策 2：删除前先确认 `ReportGCMsgHandler.handleMoveDir` 已覆盖移动业务。**
理由：`ReportGCMsgHandler.java:30` 定义 `MSG_ID_ASK_MOVE_DIR = 16387` 作为 **othermsgid**（解包后的真实 id），switch 中已分发到 `handleMoveDir(nsid, otherMsgBytes, ctx)`。必须实测该分支可跑通（此时玩家已进战斗、guid 已绑定），否则删除会造成移动功能缺口——而当前它压根没被执行过，无法凭代码静态确认。

**决策 3：不改 `ReportGCMsgHandler.getMessageId()`。**
理由：16387 本就是 `GSToSS.ReportGCMsg` 的正确值，需要让出位置的是 `AskMoveDirHandler`。

**决策 4：在 `ReportGCMsgHandlerRoutingTest` 补一条「16387 归属」断言，而不是只靠启动日志。**
理由：本次事故的根因是静默覆盖，定位成本极高（靠翻启动日志的注册顺序才找到）。加断言让回归能在第一时间发现再次覆盖。更彻底的 fail-fast 由 `split-server-vs-client-msg-routing` 提供。

**决策 5：不删除 `ReportGCMsgHandler` 内部的 `MSG_ID_ASK_MOVE_DIR` 常量与对应 case。**
理由：那是 `othermsgid` 语义（GC→SS 命名空间，解包后使用），与外层注册的 16387（GS→SS 命名空间）是两层东西，都正确。本 change 只清外层占位。

## Risks / Trade-offs

- [风险] 删除后若将来恢复「客户端直连 SceneServer」的调试通道需重建该类 → **缓解**：git 历史可恢复；且当前架构与 C++ 一致，客户端只连 GateServer。
- [风险] `ReportGCMsgHandler.handleMoveDir` 实际未打通，删除后移动彻底失效 → **缓解**：tasks 要求先跑 `ReportGCMsgHandlerRoutingTest` 验证该分支再删；即便如此，删除前的状态是「移动本来就 100% 不可用」，删除不会让情况变差。
- [风险] 修复后 `ReportGCMsgHandler` 首次真正收包，可能暴露其内部各分支的既有缺陷（大量 ERROR/异常）→ **缓解**：这是**预期且正面**的结果——此前这些分支从未被执行；tasks 要求在修完后做一次进战斗实连，把暴露的问题记为独立议题。

## Migration Plan

1. 跑现有 `ReportGCMsgHandlerRoutingTest` 建立基线。
2. grep 确认无外部引用；扫描 scene-server 中其他按 GCToSS 语义注册的 handler。
3. 删除 `AskMoveDirHandler`。
4. 补归属断言，重跑测试；重启确认启动日志中 16387 只出现一次。
5. 客户端实连验证（**依赖 `gs-reply-gc-ping-locally` 先合入**，否则大厅阶段就掉线，走不到进战斗）。

回滚：单文件删除，revert 即可。

## Open Questions

- scene-server 中是否存在其他按 `GCToSS.MsgNum` 语义注册的 handler（不止 `AskMoveDirHandler`）？tasks 中要求全量扫描 `getMessageId()` 返回值。
- `ReportGCMsgHandler` 恢复收包后，其内部分支（进战斗 / 选英雄 / 移动）各自的正确性如何？需实连后逐项确认，超出本 change 范围。

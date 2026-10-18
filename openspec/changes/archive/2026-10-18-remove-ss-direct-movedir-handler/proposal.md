## Why

SceneServer 的 msgId 16387 上同时注册了两个 handler，后者静默覆盖了前者，导致**所有** Gate→Scene 的客户端消息转发被丢弃。

`common/src/main/proto/` 中两个不同命名空间用了同一个数值：

| 数值 | `GSToSS.proto`(GS→SS) | `GCToSS.proto`(GC→SS) |
|---|---|---|
| 16385 | `eMsgToSSFromGS_AskPing` | `eMsgToGSToSSFromGC_AskPingSS` |
| 16386 | `eMsgToSSFromGS_AskRegiste` | `eMsgToGSToSSFromGC_AskEnterBattle` |
| **16387** | `eMsgToSSFromGS_ReportGCMsg` | `eMsgToGSToSSFromGC_AskMoveDir` |

`common/.../handler/MessageHandlerManager.java:41` 用 `handlers.put(messageId, handler)` 按 id 单一索引，后注册覆盖先注册。all-in-one-server.log 中的注册顺序：

```
15:49:32.977  Registered message handler: SceneReportGCMsgHandler (ID: 16387) in server: SceneServer
15:49:32.983  Registered message handler: AskMoveDirHandler       (ID: 16387) in server: SceneServer   ← 覆盖
```

于是每条 `GSToSS.ReportGCMsg` 都被送到 `AskMoveDirHandler`，而它只接受 `GCToSS.MoveDir`，输出 `ERROR AskMoveDirHandler - Unexpected message type for AskMoveDir: class ...GSToSS$ReportGCMsg` 后 return（实测 15:50:42~15:51:06 每秒一条、共 20+ 条）。真正该收包的 `scene-server/.../handler/ReportGCMsgHandler.java:861`(`getMessageId()` 返回 16387) 永远拿不到消息，其中的 `handleAskEnterBattle / handleTrySelectHero / handleSelectHero / handleLoadComplete / handleMoveDir` 等一整套分发全部成为死代码——进战斗、选英雄、加载完成、移动这条主链在 Java 侧从未真正跑通过。

`AskMoveDirHandler`(`scene-server/.../handler/AskMoveDirHandler.java`) 是「客户端直连 SceneServer」时代的残留：其类注释即写明「处理 GC->SS MoveDir (16387) **直连**消息」，`getMessageId()` 返回的是 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE`。但当前架构下客户端只连 GateServer，SceneServer 只收 GateServer 的消息，且 `SceneServerDeserializerConfig.java:49` 已把 16387 反序列化为 `GSToSS.ReportGCMsg`，因此该 handler 收到的**永远不可能**是 `GCToSS.MoveDir`——它是纯粹的死代码，却抢占了 `ReportGCMsgHandler` 的注册位。

## What Changes

- 移除 `AskMoveDirHandler` 在 `MessageHandler.ServerType.SCENE_SERVER` 下的注册（删除类或去掉 `@MessageHandler`/`@Component`）。删除前需确认：MoveDir 业务已由 `ReportGCMsgHandler` 的 `MSG_ID_ASK_MOVE_DIR = 16387`（作为 `othermsgid` 解包后）分支 `handleMoveDir` 覆盖，删除不产生功能缺口。
- 清理 `SceneServerDeserializerConfig` 中为「GC 直连」预留、实际不可达的反序列化条目（如有），避免同类残留再次占位。
- 不改动 `ReportGCMsgHandler` 的 `getMessageId()`：16387 本就是 `GSToSS.ReportGCMsg` 的正确值，需要让出位置的是 `AskMoveDirHandler`。

## Capabilities

### New Capabilities

- `scene-server-gate-forward-routing`: SceneServer 只接受 GateServer 经 `GSToSS.ReportGCMsg`(16387) 包装转发的客户端消息这一契约——GC→SS 命名空间不得在 SceneServer 注册表中占位，真实 msgId 一律从 `othermsgid` 解包后二次分发。

### Modified Capabilities

（无。）

## Impact

- `scene-server/src/main/java/.../sceneserver/handler/AskMoveDirHandler.java`（删除或去注册）；可能涉及 `config/SceneServerDeserializerConfig.java`。
- 行为影响：修复后 `ReportGCMsgHandler` 恢复收包，进战斗/选英雄/移动等主链首次真正可用；这是后续一切战斗逻辑验证的前置条件。
- 回归：`mvn -pl scene-server "-Dtest=ReportGCMsgHandlerRoutingTest" test` 必须重跑；建议在该测试中补一条断言——`MessageHandlerManager` 中 16387 解析到的 handler 必须是 `SceneReportGCMsgHandler`，防止回归时被再次覆盖。
- 与 change `split-server-vs-client-msg-routing` 的关系：本 change 是即单点止血，后者解决「同表混装两套命名空间」的 structural 根因。

## Context

Unity 客户端登录成功、进入大厅后每秒发一次 `AskPingSS`(16385)。Java 的 GateServer 当前把 16385 列入 `SceneMessageForwarder` 的 `@GcForward`，包装成 `GSToSS.ReportGCMsg`(16387) 转发给 SceneServer；gate-server 中只有 `AskPingSSDeserializer`(`GateServerDeserializerConfig.java:74`)，**没有任何 handler 向客户端回 `GSToGC.PingRet`**。而 SceneServer 侧 16387 被 `AskMoveDirHandler` 占用（见 change `remove-ss-direct-movedir-handler`），这些转发包被丢弃。净结果：大厅阶段 GS 的下行字节数为 0。

客户端 `unity_lastwar/Assets/Scripts/Common/NetworkManager.cs:228-236` 的 `m_RecvOverCount` 每帧 +1、仅在真收到数据时归零，超过 200 帧即 `Close()`。实测 session 1001 于 15:50:41.913 连上、15:50:46.972 断开，约 5 秒，随后陷入重连循环。

C++ 原件 `cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:93`：GS 本地解析 `AskPingSS`、构造 `GSToGC::PingRet`(`set_time` / `set_flag(1)`)、`PostToGameClient` 后 `return eNormal`。该 return 位于查 `m_User2SSInfoMap` **之前**，因此 ping 从不进入 `TransToSS`，且未绑定 SS 的玩家同样能收到回包。

约束：
- 只改服务端；Unity 客户端已出包，其行为视为既定事实。
- 不改动 `common/src/main/proto/`（消息结构不变）。
- Nacos `tcpReady` 门禁属既定架构，本次不动。
- 不引入 `IdleStateHandler` 等新心跳机制（源码中已被注释，应用层心跳是既定架构）。

## Goals / Non-Goals

**Goals:**
- 大厅阶段 GS 每秒产生下行，客户端不再触发 200 帧超时断线。
- ping 的应答职责归属与 C++ 一致：由 GS 本地应答，不绕行 SceneServer。
- 清掉 SceneServer 侧 16385 的死代码残留。

**Non-Goals:**
- 不解决 16387 注册冲突（由 `remove-ss-direct-movedir-handler` 负责）。本 change 即使单独合入也能止住掉线，但战斗主链仍需那个 change 才能打通。
- 不修改 Unity 客户端。
- 不为 `ReportGCMsgHandler`(scene) 补 16385 分支（见 proposal：无输入源）。
- 不改动 login-server / balance-server 的心跳行为。

## Decisions

**决策 1：GS 新增 handler 本地回包，而不是修通 GS→SS→GS 的 ping 链路。**
理由：C++ 原件即如此（return 在 `TransToSS` 之前）；ping 的语义是链路探活，绕一圈 SceneServer 只会增加延迟与故障面。备选方案「仍转发 SS、由 SS 回」被否决：SS 回包需要 `(gsid,nsid)→guid` 反查，而大厅阶段玩家尚未进战斗、根本没有 guid，必然失败。

**决策 2：回包不依赖任何玩家绑定状态，只用当前 ctx。**
理由：C++ 的 return 位于查 `m_User2SSInfoMap` 之前，意味着未绑定 SS 的玩家也必须收到回包。若实现成「先查 guid / nsid / 战斗会话再回包」，大厅阶段依然零下行，本修复完全失效——这是本 change 最容易做错的点，必须单测锁定。

**决策 3：用 `NetUtils.sendForwardMsg(clientCtx, msgId, payload)` 发送，与 `OrderPostToGCHandler` 保持一致。**
理由：`sendForwardMsg`（`NetUtils.java:69`）按 `[int32LE msgId][payload]` 写入，4 字节长度前缀由 pipeline 的 `LengthFieldPrepender` 补齐；`OrderPostToGCHandler.java:53` 已验证该路径可用。不另造发送通道。

**决策 4：`PingRet.msgid` 必须显式设置为 1。**
理由：C++ 用 `retMsg.msgid()` 取值，而 Java proto2 生成的 optional enum 默认值取枚举首个值——`GSToGC.MsgID` 的**首个值是 `eMsgToGCFromGS_Begin = 0`**（`GSToGC.proto:10-11`），不是 `eMsgToGCFromGS_GCAskPingRet = 1`。Java 侧若不显式 `setMsgid`，客户端会收到 msgId=0 的未知消息，等于没修。

**决策 5：16385 从 `@GcForward` 移除，而不是「本地回包 + 继续转发」双发。**
理由：双发会让 SceneServer 继续收到无意义的 ping（当前必然被丢），且令「ping 究竟谁负责」再次含糊。C++ 是单路径。

**决策 6：`SceneMessageForwarder.getMessageId()` 的默认值必须一并改掉。**
理由：它当前返回 16385（`SceneMessageForwarder.java:121`），是「该 handler 处理多个消息、默认 id 取列表首个」的写法。若只从注解列表删 16385 而不改默认返回值，`CURRENT_MSG_ID` 缺失时仍会按 16385 包装转发，形成隐蔽残留。


**决策 7：handler 必须在 `GateNettyServer.initializeHandlers()` 中显式 `getBean` 注册。**
理由：GateServer 的消息注册表并非由 `MessageHandlerScanner` 的注解扫描填充，而是 `GateNettyServer` 手工逐个 `applicationContext.getBean(...)` 注册（`SimpleLoginHandler` / `OrderPostToGCHandler` / `OrderPostToGCFromSSHandler` + `registerGcForwarders()`）。首轮实连验证即栽在这里：新 handler 已编译进 jar、包也在 `@ComponentScan` 范围内，但因未在 `initializeHandlers()` 注册而从未被执行（启动日志中 GateServer 仅 5 个 handler，无新 handler）。

## Risks / Trade-offs

- [风险] 客户端除 ping 外还依赖其他周期性下行，只补 ping 仍不够 → **缓解**：修复后实连观察；ping 每秒一次足以让 `m_RecvOverCount` 归零，若仍掉线则在 gate-server 加下行统计日志排查。
- [风险] 删除 16385 转发后，若有逻辑依赖「SS 收到 ping 刷新在线状态 / 超时剔除」→ **缓解**：已确认 C++ 的 `CSSUser::GCAskPing()`(`SSUser.cpp:50`) 全仓库无调用点；tasks 中要求再 grep 一次 scene-server 侧 16385 消费方。
- [风险] msgid 未显式设置导致客户端收到 msgId=0 → **缓解**：单测断言写出帧的前 4 字节（小端）等于 1。

## Migration Plan

1. 新增 `AskPingSSHandler` + 单测（不影响现有链路）。
2. 从 `SceneMessageForwarder` 移除 16385 并修正默认 `getMessageId()`。
3. 删除 `SceneServerDeserializerConfig` 的 16385 注册。
4. `mvn -pl gate-server -am test` + 客户端实连验证。

回滚：三处改动互相独立，均可单独 revert；删除的反序列化注册可一行恢复。

## Open Questions

- 客户端断线重连时发的 `AskReconnectGame` 在 `GCToCS` 中是 8194，与 `GSToCS.AskRegiste` 同值——属于 CentralServer 侧的重叠隐患，由 change `split-server-vs-client-msg-routing` 统一处理，本 change 不涉及。
- 是否存在除 16385 外、客户端在大厅阶段还期待的其他周期性下行？需实连验证后确认。

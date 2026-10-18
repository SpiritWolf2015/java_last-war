## Why

Unity 客户端登录成功、进入大厅后约 5 秒必然断线，随后陷入「Connect → EmsgTocsAskReconnect → recv data over 200 → Close」无限重连循环，点「人机对战」等按钮均无响应。

根因是客户端的心跳没有任何回包。客户端进大厅后每秒发一次 `AskPingSS`(16385)；C++ 的 GateServer 在 `cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:93` **自己**处理它并直接 `PostToGameClient(n32NSID, GSToGC::PingRet)`，然后 `return eNormal`——该 return 位于查 `m_User2SSInfoMap` 之前，因此 ping 从不转发给 SceneServer，客户端每秒都收到 PingRet。

Java 侧相反：16385 被 `gate-server/.../handler/SceneMessageForwarder.java:25` 的 `@GcForward` 列表收录，包装成 `GSToSS.ReportGCMsg`(16387) 转发给 SceneServer；而 gate-server 中只有 `AskPingSSDeserializer`(`GateServerDeserializerConfig.java:74`)，**没有任何 handler 回 `GSToGC.PingRet`(msgid=1)**。SceneServer 侧又因 16387 注册冲突（见 change `remove-ss-direct-movedir-handler`）把这些包全部丢弃。结果是 GS 在大厅阶段下行字节数为 0。

客户端 `unity_lastwar/Assets/Scripts/Common/NetworkManager.cs:228-236` 的 `m_RecvOverCount` 每帧 +1、仅在真收到数据时归零，超过 200 帧即判定超时并 `Close()`。日志文字 `recv data over 200` 容易被误读为「收包过多」，实为「连续 200 帧无下行」。gate-server 日志可印证：session 1001 于 15:50:41.913 连上、15:50:46.972 断开，约 5 秒。

## What Changes

- GateServer 新增 `AskPingSS`(16385) 的 handler，**本地**回复 `GSToGC.PingRet`：回显 `AskPingSS.time()`、`flag=1`，对齐 `GSKernel_MainThread_GCMsgHandler.cpp:93`。
- 该 handler **不得依赖玩家已绑定 SS / 已解析 guid**：C++ 的 ping 分支在查 `m_User2SSInfoMap` 之前就 return，大厅中尚未进战斗的玩家同样要收到回包，否则本修复无效。
- 把 16385 从 `SceneMessageForwarder` 的 `@GcForward` msgIds 中移除，GS 不再向 SceneServer 转发 ping。
- 删除 `scene-server/.../config/SceneServerDeserializerConfig.java:18` 的 `16385 // GC->SS Ping` 反序列化注册。它是移植 `cpp_lastwar/SceneServer/SSBattleMgr/SSUser.cpp:50` 的 `CSSUser::GCAskPing()` 时引入的，而该函数在 C++ 中**没有任何调用点**（全仓库仅定义与声明两处），属死代码残留；留着会误导后续维护者以为 SceneServer 仍需收 ping。
- 本 change **不**为 `ReportGCMsgHandler`(scene) 补 16385 分支：GS 既已本地回包且不再转发，SceneServer 侧没有 16385 的输入源，补上的 case 永远不可达。

## Capabilities

### New Capabilities

- `gc-ping-heartbeat`: GateServer 对 Unity 客户端 `AskPingSS`(16385) 的本地应答契约——由 GS 直接回 `GSToGC.PingRet`(1)、不转发 SceneServer、不依赖战斗会话绑定，以及客户端「连续 200 帧无下行即断开」的超时约束。

### Modified Capabilities

（无。现有 `openspec/specs/` 下的 capability 均不涉及心跳与 Gate 转发。）

## Impact

- `gate-server`: 新增 `AskPingSSHandler`；修改 `handler/SceneMessageForwarder.java`（移除 16385）；`config/GateServerDeserializerConfig.java` 的 16385 反序列化保留并改由新 handler 消费。
- `scene-server`: 修改 `config/SceneServerDeserializerConfig.java`（删除 16385 注册）。
- proto 无改动；Unity 客户端代码无改动（靠协议语义对齐修复）。
- 验证方式：客户端进大厅后不再出现 `recv data over 200`，gate-server 日志中不再出现每秒一条 16385 转发；可用 `mvn -pl gate-server -am test` + 客户端实连验证。`gate-server` 当前 0 个单测，需新增 `AskPingSSHandlerTest` 覆盖「未绑定 SS 时仍回 PingRet」这一关键场景。

## Why

`remove-ss-direct-movedir-handler` 修的是 16387 这一个点，但事故的结构性根因仍在：**同一张按 msgId 单一索引的 handler 注册表，同时装进了「客户端→服务器」与「服务器→服务器」两套数值完全重叠的命名空间**，且注册冲突时静默覆盖、无任何告警。

`common/.../handler/MessageHandlerManager.java:41` 的 `handlers.put(messageId, handler)` 不做重复检测，后注册者无声胜出——本次事故正是靠翻日志里的注册顺序才定位到。

重叠并非 SceneServer 独有，CentralServer 存在同构风险：

| 通道 | 枚举 | 数值段 | 已重叠值 |
|---|---|---|---|
| GS→SS | `GSToSS.MsgID` | 16385~16400 | 16385 / 16386 / **16387（已引爆）** |
| GC→SS | `GCToSS.MsgNum` | 16385~16550 | 同上 |
| GS→CS | `GSToCS.MsgID` | 8192~8200 | **8193 / 8194 / 8195 / 8196 / 8197** |
| GC→CS | `GCToCS.MsgNum` | 8191~8503 | 同上 |

CentralServer 目前**侥幸**尚未冲突（启动时各 msgId 均只有一个 handler 注册），但混淆已经写进代码：`gate-server/.../handler/CentralMessageForwarder.java:26` 的转发列表把 8195 注释为 `// eMsgToGSToCSFromGC_AskComleteUserInfo`（GC 语义），而它实际发出的是 `GSToCS.ReportGCMsg`（GS 语义，`CentralMessageForwarder.java:66`）——同值不同义。只要有人照 GC 语义为 CentralServer 新增一个 handler（例如 `AskComleteUserInfoHandler` 返回 8195），CentralServer 就会原样重演 SceneServer 的事故：`ReportGCMsgHandler`(`central-server/.../handler/ReportGCMsgHandler.java:120`，`return 8195`) 被覆盖，全部客户端转发包被丢弃，且同样只能靠翻日志发现。

C++ 侧不存在此问题，因为它按**连接来源**分派：GS 侧 `GSKernel_MainThread_GCMsgHandler.cpp` 处理客户端包，`TransToSS/TransToCS` 走独立的服务器间通道；SS 侧 `CGateSession` 只解 `GSToSS.ReportGCMsg`，从不把 GC 命名空间的 id 当作自己的入口。Java 侧丢掉了这一层区分。

## What Changes

- 为消息路由引入**来源维度**：handler 注册时声明其命名空间（如 `CLIENT`(GC→X) 与 `SERVER`(GS→X / SS→X / CS→X)），注册表改为按 `(namespace, msgId)` 索引；分发时按通道归属（客户端连接 vs 服务器间连接）选择命名空间。`MessageHandler` 注解与 `SimpleMessageHandler` 需相应扩展，`MessageHandlerScanner`/`MessageHandlerManager` 按新维度建表与查表。
- 启动自检 / fail-fast：扫描注册表，发现同一 `(server, namespace, msgId)` 被多个 handler 注册时**直接报错并列出冲突双方**，禁止当前的静默覆盖行为。
- 统一 `ReportGCMsg` 入口的命名与注释：`CentralMessageForwarder` 中按 GC 语义标注 8195 的注释改为 GS 语义，消除「同值不同义」的误导；`SceneMessageForwarder` 同步核对。
- 覆盖两组重叠值的显式登记与测试：SceneServer 的 16385/16386/16387，CentralServer 的 8193/8194/8195/8196/8197。
- 本 change 是结构性重构，不改任何业务语义；`remove-ss-direct-movedir-handler` 与 `gs-reply-gc-ping-locally` 是它的前置止血，可独立合入。

## Capabilities

### New Capabilities

- `message-peer-routing`: 服务器 handler 注册表的发送方隔离契约——按 proto 文件的发送方前缀（GC / GS / CS / SS / BS / LS）分表索引，注册冲突必须 fail-fast，服务器间消息按 sourceType 选择发送方，`ReportGCMsg` 包装入口的语义归属必须显式声明。

### Modified Capabilities

（无。现有 `openspec/specs/` 下的 capability 均为 sight / 广播相关，不涉及消息路由。）

## Impact

- `common`: `annotation/MessageHandler.java`、`handler/MessageHandlerManager.java`、`handler/SimpleMessageHandler.java`、`scanner/MessageHandlerScanner.java`、`handler/VirtualThreadServerFramework.java`、`handler/ServerSession.java`（分发查表处）——跨全部模块的高风险改动。
- `gate-server` / `scene-server` / `central-server` / `login-server` / `balance-server`: 各 `*Handler.getMessageId()` 需补命名空间声明；`*DeserializerConfig` 核对。
- `robot-client`: 同样使用 `MessageHandler` 注册表，需同步适配。
- 无 proto 改动，无客户端改动。
- 验证：新增 `MessageHandlerNamespaceConflictTest`（构造两个同 namespace+msgId 的 handler，断言启动/注册阶段报错）；全量 `mvn test` 回归（scene-server 163 个、central-server 9 个、common 3 个）。

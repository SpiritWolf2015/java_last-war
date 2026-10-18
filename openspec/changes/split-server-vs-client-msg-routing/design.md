## Context

当前每个服务器持有一张 `Map<Integer, SimpleMessageHandler>`（`common/.../handler/MessageHandlerManager.java:41`），按 msgId 单一索引，`handlers.put(messageId, handler)` **无重复检测、后注册静默覆盖**。这张表同时装进了「客户端→服务器」与「服务器→服务器」两套**数值完全重叠**的 proto 命名空间：

| 通道 | 枚举 | 数值段 | 已重叠值 |
|---|---|---|---|
| GS→SS | `GSToSS.MsgID` | 16385~16400 | 16385 / 16386 / **16387（已引爆）** |
| GC→SS | `GCToSS.MsgNum` | 16385~16550 | 同上 |
| GS→CS | `GSToCS.MsgID` | 8192~8200 | **8193 / 8194 / 8195 / 8196 / 8197** |
| GC→CS | `GCToCS.MsgNum` | 8191~8503 | 同上 |

SceneServer 侧已经出事：16387 被 `AskMoveDirHandler`（GC 语义、直连时代残留）覆盖掉 `SceneReportGCMsgHandler`（GS 语义），导致全部 Gate→Scene 转发被丢弃（见 change `remove-ss-direct-movedir-handler`）。

CentralServer 侧**尚未**冲突——启动时每个 msgId 只有一个 handler 注册——但混淆已经写进代码：`gate-server/.../handler/CentralMessageForwarder.java:26` 把 8195 注释为 `// eMsgToGSToCSFromGC_AskComleteUserInfo`（GC 语义），而它实际 `build()` 出的是 `GSToCS.ReportGCMsg`（GS 语义，`CentralMessageForwarder.java:66-72`）——同值不同义。只要有人照这条注释为 CentralServer 新增 handler，CentralServer 就会原样重演 SceneServer 的事故：`ReportGCMsgHandler`(`central-server/.../handler/ReportGCMsgHandler.java:120`，`return 8195`) 被覆盖，全部客户端转发包被丢弃，且同样只能靠翻启动日志发现。

C++ 侧不存在此问题，因为它按**连接来源**分派：GS 的 `GSKernel_MainThread_GCMsgHandler.cpp` 处理客户端包、`TransToSS/TransToCS` 走独立服务器间通道；SceneServer 的 `CGateSession` 只解 `GSToSS.ReportGCMsg`，从不把 GC 命名空间的 id 当作自己的入口。Java 侧丢掉了这一层区分。

约束：
- **proto 数值不可改**（Unity 客户端已出包，数值是线上契约）。
- 不改变任何业务语义，只改变路由的组织方式。
- 不重构 `ServerSession` 的「每连接一个虚拟线程」模型。
- Nacos `tcpReady` 门禁与服务器间连接建立时序属既定架构，不动。

## Goals / Non-Goals

**Goals:**
- handler 注册 MUST 声明命名空间（`CLIENT` / `SERVER`），注册表按 `(namespace, msgId)` 索引。
- 同命名空间内的 msgId 冲突 MUST 启动失败并列出冲突双方，杜绝静默覆盖。
- 显式登记并测试已知重叠数值段：SceneServer 的 16385/16386/16387，CentralServer 的 8193/8194/8195/8196/8197。
- 消除 `ReportGCMsg` 转发入口的语义误标。

**Non-Goals:**
- 不改 proto 数值，不改任何消息结构。
- 不解决「`ReportGCMsg` 解包后二次分发」这一层的设计（现有既定架构，`ReportGCMsgHandler` 的 switch 保持不变）。
- 不改动 `ReportGCMsgHandler` 的各业务分支。
- 不引入新的序列化/反序列化机制。
- 不改动 Nacos、不改线程模型。

## Decisions

**决策 1：按 proto 文件的发送方划分——引入 `MessagePeer` 枚举（`GC` / `GS` / `CS` / `SS` / `BS` / `LS`），注册表按 `(peer, msgId)` 索引。**

最初的设计是 `CLIENT` / `SERVER` 二分，已废弃：核实 proto 枚举后发现「服务器间」这一侧内部同样重叠，二分无法覆盖——

| 接收方 | 数值 | 发送方 A | 发送方 B |
|---|---|---|---|
| SceneServer | 16387 | `GSToSS.ReportGCMsg` | `CSToSS.NotifyUserInfo` |
| SceneServer | 16386 | `GSToSS.AskRegiste` | `CSToSS.AskRegisteRet` |
| CentralServer | 8195 | `GSToCS.ReportGCMsg` | `SSToCS.ReportBattleFinished` |
| CentralServer | 8194 | `GSToCS.AskRegiste` | `SSToCS.AskRegiste` |

即：即便修好了 GC 与 GS 的隔离，`CSToSS` 与 `GSToSS` 仍会抢同一个坑位，16387 事故换个对端还能再发生一次。按发送方划分与 proto 文件一一对应，天然无歧义。
理由：改动面最小、语义最直白，且与 C++「按连接来源分派」的隔离方式同构。
备选方案 A「给 GC→X 的 id 加偏移量（如 +100000）」被否决：proto 数值是客户端契约，不可改；加偏移会让 msgId 与协议文件脱节，抓包与日志对照变得困难。
备选方案 B「用消息类型（泛型/Class）区分」被否决：需要每个 handler 都声明消息类型，改造量远大于加一个枚举属性，且 `handle(Object message, ...)` 的现有签名就是弱类型的。

**决策 2：命名空间由注册方静态声明，分发时由通道归属选择。**
理由：同一 NettyServer 上，客户端连接与服务器间连接可通过 session/连接类型区分（`VirtualThreadServerFramework.ServerType` 与连接来源），分发点集中在 `ServerSession`，一处改动即可覆盖。

**决策 3：迁移分三步，先只读后改写。**
- 步骤一（检测）：`MessageHandlerManager` 注册时检测重复，冲突即抛 `IllegalStateException`，**不改索引结构**。这一步立刻能暴露现有与未来的隐患。
- 步骤二（索引）：加枚举属性、给全部 handler 标注、注册表改两级索引、`ServerSession` 按通道选命名空间。
- 步骤三（清理）：统一 `ReportGCMsg` 入口注释与常量引用，补重叠值测试。
理由：一次性改穿 common + 5 个模块风险过高；分步可在每步独立编译与测试，任一步失败都可单独回滚。

**决策 4：冲突时抛 `IllegalStateException` 并打印冲突双方的 handler 名称与类名，而不是 warn 后覆盖。**
理由：静默覆盖正是本次事故定位成本高昂的直接原因。这一取向与仓库既有约定一致——`NacosAwareConnector` 在 Nacos 关闭时也是直接抛 `IllegalStateException`、不留本地兜底：架构约束宁可启动失败，也不要带病运行。

**决策 5：`MessagePeer` 默认 `GS`。**

理由：服务器间消息多数来自 GateServer，漏标时会落到 `GS` 一侧，配合冲突检测更容易被发现，而不是悄悄吃掉消息。全部 handler 均已显式声明发送方，默认值只是兜底。
理由：现有 handler 绝大多数是服务器间消息（GS→SS / GS→CS / CS→GS / SS→GS）。默认 SERVER 让步骤二的标注工作量最小，且漏标时会落到"服务器间"这一更严格的一侧，配合冲突检测更容易被发现，而不是悄悄吃掉客户端消息。

**决策 6：不在本 change 中重排 proto 枚举。**
理由：数值是线上契约，重排需要客户端同步发版，成本与风险都不可接受；靠命名空间隔离即可在不动数值的前提下消除歧义。

## Risks / Trade-offs

- [风险] 跨 common + gate/scene/central/login/balance/robot 六个模块，改动面大 → **缓解**：分三步；每步独立编译 + 测试；步骤一不改变运行时行为。
- [风险] 标注遗漏导致 handler 落到错误命名空间、消息收不到 → **缓解**：步骤二结束时加启动自检，校验「所有 handler 的 msgId 在其声明的命名空间内可解释」；全量跑现有测试（scene-server 163 个、central-server 9 个、common 3 个）。
- [风险] `robot-client` 复用同一注册表，可能漏改 → **缓解**：tasks 中显式列出 robot-client 适配子任务。
- [风险] 修正 `CentralMessageForwarder` 的 8195 注释可能被误读为「改了行为」→ **缓解**：仅改注释与常量引用，数值与发送逻辑一律不动，并在 tasks 中显式声明。
- [风险] 步骤一的 fail-fast 会让原本"能启动"的环境启动失败（暴露历史隐患）→ **缓解**：这正是指望的行为；tasks 要求先跑一次全量启动收集冲突清单，再逐个处理。

## Migration Plan

1. **步骤一（检测）**：`MessageHandlerManager` 加重复检测 → 冲突即抛；全量启动收集冲突清单。
2. **步骤二（索引）**：加 `MessagePeer`、标注全部 handler、改两级索引、`ServerSession` 按服务器类型映射默认发送方、`ServerConnectionManager` 回调按 sourceType 选发送方。
3. **步骤三（清理）**：统一 `ReportGCMsg` 入口语义；补重叠值测试；核对 login-server / balance-server。
4. 全量 `mvn test` + 客户端实连（登录 → 大厅驻留 30 秒 → 人机对战进战斗）。

回滚：每步可独立 revert；步骤一只影响启动校验，不改变运行时行为；步骤二若出问题可退回单表索引（枚举属性保留但查表忽略）。

## Open Questions

- 是否存在「同一 msgId 在同一服务器既可能来自客户端、又可能来自服务器」的真实场景？若存在，则命名空间需要在分发时动态判定而非注册时静态声明。tasks 中要求扫描确认；若有结论，需回到本 design 补充方案。
- login-server / balance-server 的 GC 与 GS 枚举是否也存在重叠数值段？tasks 中要求全量核对并纳入重叠清单。
- `robot-client` 使用 `ServerType.ROBOT_CLIENT`，其消息既有发往服务器的也有从服务器收的，命名空间如何归类（它既是"客户端"又收服务器消息）？初步按 `CLIENT` 归类（它扮演客户端角色），需在步骤二确认。

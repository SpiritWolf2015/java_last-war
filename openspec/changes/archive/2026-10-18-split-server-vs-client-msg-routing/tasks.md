## 1. 步骤一：注册冲突检测（只加校验，不改索引行为）

- [x] 1.1 `MessageHandlerManager` 的两个 `registerHandler` 在 put 前调用 `checkNoConflict`：同一 `(peer, msgId)` 已被不同 handler 占用则抛 `IllegalStateException`，消息含新旧 handler 的 `getName()` 与 `getClass().getName()`。同一 handler 的重复注册视为幂等（`@GcForward` 转发器会被多次初始化）
- [x] 1.2 全量启动收集冲突清单（2026-10-18 20:0x 由你重启验证）：启动未出现 fail-fast 误报，当前已注册的 handler 无同 `(peer, msgId)` 冲突
- [x] 1.3 新增 `MessageHandlerConflictTest`（4 用例）：同 msgId 不同 handler 抛异常且不覆盖、异常含双方类名、重复注册幂等、同一 handler 多 msgId 正常

## 2. 步骤二：按发送方划分并改造索引

- [x] 2.1 `MessageHandler` 注解新增嵌套枚举 `MessagePeer`（`GC` / `GS` / `CS` / `SS` / `BS` / `LS`）与 `peer()` 属性，默认 `GS`
- [x] 2.2 `SimpleMessageHandler` 增加 `getMessagePeer()` 默认方法
- [x] 2.3 `MessageHandlerManager` 改为按 `(peer, msgId)` 两级索引；新增 `registerHandler(msgId, peer, handler)` / `getHandler(msgId, peer)` / `processMessage(..., peer)` / `listRegistrations(peer)`；旧签名保留并委托到 `GS`
- [x] 2.4 分发改造，两条路径分别确定发送方（见下方说明）
- [x] 2.5 `gate-server`：`AskPingSSHandler` / `CentralMessageForwarder` / `SceneMessageForwarder` / `SimpleLoginHandler` → `GC`；`OrderPostToGCHandler` → `CS`；`OrderPostToGCFromSSHandler` → `SS`
- [x] 2.6 `scene-server`：`GateServerHandler` / `GSUserOfflineHandler` / `ReportGCMsgHandler` → `GS`；`AskSelectHeroHandler` / `AskTrySelectHeroHandler` → `GC`；其余 27 个（`CSToSS` 配置下发）→ `CS`
- [x] 2.7 `central-server`：`ReportGCMsgHandler` → `GS`（8195 = `GSToCS.ReportGCMsg`）；`CreateBattleResponseHandler` / `FinishBattleHandler` → `SS`
- [x] 2.8 `login-server`（40961 `GCToLS`）→ `GC`；`balance-server`（32770 `GCToBS`）→ `GC`
- [x] 2.9 `robot-client` 21 个 handler：`BSAddrResponseHandler`(513) / `LoginResponseHandler`(512) → `LS`；`BSLoginCheckHandler`(204) / `GateAddrResponseHandler`(203) → `BS`；其余 17 个 → `GS`
- [x] 2.10 启动自检 `auditPeerOverlaps()`：按 msgId 聚合所有发送方，多于一个时以 `[PEER OVERLAP]` 打印；由 `MessageHandlerScanner` 在注册完成后调用
- [x] 2.11 全量编译 + `mvn test` 通过（common 34 + scene-server 163 + 其余模块，Reactor 全 SUCCESS）
- [x] 2.12 **注解值桥接**（实连暴露的致命遗漏，修复前整个分表形同虚设）：`@MessageHandler(peer = ...)` 只是元数据，不会改变 `SimpleMessageHandler.getMessagePeer()` 的返回值。`MessageHandlerManager` 新增 `resolvePeer(handler)`——注册时用 `AnnotationUtils.findAnnotation(handler.getClass(), MessageHandler.class).peer()`，取不到才回退 `getMessagePeer()`（用 `AnnotationUtils` 而非 `getClass().getAnnotation()` 以兼容 Spring 代理类）。修复前 63 个 handler 全部落到默认 `GS`，LoginServer 入站按 `GC` 查表找不到 `LoginMessageHandler`，客户端登录一直转圈并最终 `recv data over 200`
- [x] 2.13 新增 `MessagePeerAnnotationTest`（2 用例）锁住桥接：带 `peer=GC` 注解的 handler 应注册到 `GC` 而非默认 `GS`；无注解时回退到 `getMessagePeer()`

### 2.4 的实现说明

- **`ServerSession`（入站）**：连接不带对端类型标记，按本服务器类型静态映射默认发送方——Gate / Login / Balance → `GC`（端口只接客户端），Central / Scene → `GS`（端口只接 GateServer），RobotClient → `GS`
- **`ServerConnectionManager` 回调（服务器间）**：回调自带 `sourceType`，`GateNettyServer` 新增 `toPeer(sourceType)` 精确映射（`CENTRAL_SERVER`→`CS`、`SCENE_SERVER`→`SS`、`LOGIN_SERVER`→`LS`、`BALANCE_SERVER`→`BS`），不再使用固定默认值

## 3. 步骤三：清理语义误导与登记重叠值

- [x] 3.1 `CentralMessageForwarder` 的 8195 注释改为 `eMsgToCSFromGS_ReportGCMsg` 语义并加警示（数值未改）
- [x] 3.2 `SceneMessageForwarder` 核对后**无需改动**，加澄清注释：其列表是客户端消息原始 id（GC 语义正确），外层发送 id 是 `GSToSS.ReportGCMsg`(16387)，与 CentralMessageForwarder 的数值撞车不同
- [x] 3.3 新增 `MessagePeerOverlapTest`（4 用例）：四组重叠值在六个发送方下共存互不覆盖、同发送方内仍唯一、`CSToSS.NotifyUserInfo` 与 `GSToSS.ReportGCMsg` 同为 16387 互不干扰、审计不抛异常（原 `MessageNamespaceOverlapTest` 已删除）
- [x] 3.4 扫描结论：**不存在**「同一 msgId 在同一服务器既来自客户端又来自服务器」的已注册场景；两条分发路径天然分离
- [x] 3.5 login / balance 重叠已纳入登记：`GCToLS` vs `BSToLS`（40960/40961）、`GCToBS` vs `GSToBS`/`LSToBS`（32768/32769/32770）。另发现更关键的一组：`CSToSS` vs `GSToSS`（16385~16388）、`SSToCS` vs `GSToCS`（8193~8197）

## 4. 验证

- [x] 4.1 `mvn test` 全量通过
- [x] 4.2 `mvn -pl common "-Dtest=MessageHandlerConflictTest,MessagePeerOverlapTest" test` 通过（4 + 4 用例）
- [x] 4.3 重启 `all-in-one` 验证（2026-10-18 20:0x 由你完成）：无重复注册；登录链路恢复正常（此前因 2.12 的注解桥接缺失导致 `LoginMessageHandler` 注册到 `GS` 而入站按 `GC` 查表，已修复）
- [~] 4.4 客户端实连——**部分达成**：
  - ✅ 登录 → 大厅驻留不掉线（2026-10-18 20:04 后确认：Unity 客户端能正常登录到大厅）
  - ❌ 点人机对战仍无 UI 反应，受阻于 change `send-notify-match-team-info`（CentralServer 未下发 `NotifyMatchTeamBaseInfo`(222) / `NotifyMatchTeamPlayerInfo`(223)），属另一个 change 的范围

## 5. 收尾

- [x] 5.1 变更归档（`/opsx:archive`），把 `message-peer-routing` 合入 `openspec/specs/`

## 经验教训（务必记住）

- 注解是元数据，**不会自动改变接口方法的返回值**。凡是「用注解声明运行时行为」的设计，都必须显式补一条「注解 → 运行时」的桥接，并在注册/装配处读取。
- 本次 `mvn test` 全量通过却没发现该问题：单测用的是 FakeHandler（无注解、直接覆盖 `getMessagePeer()`），不覆盖 Spring 真实注册路径。**涉及注册表/分发链路的改动，必须以启动日志中 `(ID: N, ns: X)` 的实际归属为准做验证**，不能只看单测。

## 待办提醒

- 1.2 / 4.3 需实际启动，当前 Port 57313 被 PID 18024 占用
- capability 名已由 `server-message-routing-namespace` 改为 `message-peer-routing`（spec 目录同步改名，proposal 已更新）

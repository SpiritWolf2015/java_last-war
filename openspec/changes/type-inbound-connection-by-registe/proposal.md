## Why

服务器间消息大量"同值不同义"：8193 同时是 `GSToCS.AskPing`(GS→CS)、`SSToCS.AskPing`(SS→CS)、
`GCToCS.AskLogin`(客户端登录)；8194 同时是 `GSToCS.AskRegiste` 与 `SSToCS.AskRegiste`。
Java 的入站判定靠 `ServerSession.INBOUND_PEER_CANDIDATES`（CentralServer → `[GS, SS]`，
取首个命中、不回退），只能猜，无法表达"这条连接的对端是谁"。后果：SS→CS 心跳（C++ 第 3 条链路）
在 Java 里做不出来——8193 会永远命中排在前面的 `(GS,8193)`。

**C++ 的解法是按监听端口区分，不是靠消息内容**：

```xml
<!-- cpp_lastwar/conf/CSConfig/CSKernelCfg.xml -->
<SSPort>10001</SSPort>   <!-- SceneServer 连这个 -->
<GSPort>10002</GSPort>   <!-- GateServer 连这个 -->
```

即 CentralServer 开两个监听端口，各自建立 `ICSSSInfo` / `ICSGSInfo` 会话类型；
`AskRegiste`（`CSKernel.cpp:164` `OnMsgFromGS_AskRegiste`、`CSKernel.cpp:168` 一路）
只是在会话类型已知的前提下登记地址信息，**不是用来判别身份的**。

### 单端口 + 双 handler 的尝试已失败（有回归证据）

上一版本 change 想在单端口上补一个 `GsAskRegisteHandler`(peer=GS, 8194)，结果：
`findHandler(8194, [GS, SS])` 先命中 GS，把 SceneServer 的 `SSToCS.AskRegiste` 抢走，
scene 一直收不到 `CSToSS.AskRegisteRet`——11:01 那次启动 scene 注册始终失败
（对照 10:43 那次 `AskRegisteRet received` 正常）。该改动已回滚。

结论：`GSToCS.AskRegiste` 与 `SSToCS.AskRegiste` 字段布局完全相同
（gsid 与 ssid 都是 field 2），**在单端口上不可区分**，必须按 C++ 的做法分端口。

## What Changes

- `central-server`：新增第二个服务器间监听端口——保留现有端口作为 **SSPort**（SceneServer 连），
  新增 **GSPort** 供 GateServer 连；两个端口各自起一个 `VirtualThreadNettyServer` 实例。
- `common/.../handler/ServerSession`：支持"由监听端口固定发送方"——
  固定值 > 连接登记值 > 候选列表（登记位 `REGISTERED_PEER` 已具备，当前不会被写入）。
- `gate-server` / `scene-server`：按角色连不同端口（gate→GSPort、scene→SSPort），
  服务发现侧需能取到对应端口（新增服务名或端口元数据）。
- 不改心跳协议，不改 `INBOUND_PEER_CANDIDATES` 的取值（它仍是未固定、未登记时的兜底）。

## Capabilities

### New Capabilities

- `inbound-connection-peer-typing`：承载服务器间流量的监听端口 SHALL 固定其入站发送方；
  CentralServer SHALL 为 SceneServer 与 GateServer 各开一个端口，使 8193 / 8194 等同值消息
  按端口天然区分。

### Modified Capabilities

- `message-peer-routing`：候选列表定位为"端口未固定且连接未登记时的兜底"，
  取值不变（Gate/Login/Balance/RobotClient → GC；Central → GS,SS；Scene → GS,CS）。

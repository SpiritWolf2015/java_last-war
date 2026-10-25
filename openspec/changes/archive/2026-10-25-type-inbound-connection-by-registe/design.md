## Context

C++ CentralServer 的端口配置（`cpp_lastwar/conf/CSConfig/CSKernelCfg.xml`）：

```xml
<SSPort>10001</SSPort>
<GSPort>10002</GSPort>
```

两个端口对应两套会话类型：`ICSSSInfo` / `ICSGSInfo`，两套 handler 表
（`m_SSMsgHandlerMap` / `m_GSMsgHandlerMap`）。`CSKernel.cpp:164/165/168` 三行就是证据：
`eMsgToCSFromGS_AskRegiste`、`eMsgToCSFromGS_AskPing`、`eMsgToCSFromSS_AskPing`
分别挂在不同的表上。所以 8193 / 8194 在 C++ 里不需要"猜"，端口已经决定了语义。

Java 现状：CentralServer 只有一个监听端口（30003），Gate 与 Scene 都连它，
`ServerSession` 只能用 `INBOUND_PEER_CANDIDATES = [GS, SS]` 依次试，首个命中即返回。

### 已失败的方案（保留作为决策依据）

本 change 第一版尝试"单端口 + 补一个 GS 登记 handler"：新增 `GsAskRegisteHandler`
(CENTRAL / peer=GS / 8194) 并在 gate 连上 central 后发 `GSToCS.AskRegiste`。
结果 candidate 顺序让 GS 表先命中，SceneServer 的 `SSToCS.AskRegiste` 被
`GsAskRegisteHandler` 处理并回 `CSToGS.AskRegisteRet`，scene 侧永远等不到
`CSToSS.AskRegisteRet`——启动后 scene 注册一直失败（回归证据：11:01 那次启动无
`AskRegisteRet received`，10:43 那次有）。已回滚，仅保留 `ServerSession` 的
登记位与判定函数（当前无写入，行为与改动前一致）。

## Goals / Non-Goals

**Goals：**

- CentralServer 对 SceneServer 与 GateServer 各开一个监听端口（对齐 C++ SSPort / GSPort）。
- 端口固定的发送方优先于登记值与候选列表。
- 使 8193 / 8194 在 CentralServer 上按端口天然区分，从而解锁 SS→CS 心跳。

**Non-Goals：**

- 不改心跳协议、不改 `AskRegiste` 消息内容。
- 不删 `INBOUND_PEER_CANDIDATES`（降级为兜底）。
- 不在单端口上做"按内容猜身份"（已证明不可行）。
- 本 change 不实现 SS→CS 心跳本身（那是 `align-server-to-server-heartbeat-with-cpp` 第 4 节）。

## Decisions

**决策 1：按 C++ 的做法分端口，而不是在单端口上区分。**

理由：`GSToCS.AskRegiste` 与 `SSToCS.AskRegiste` 字段布局完全相同（gsid / ssid 同为 field 2），
8193 在 GS/SS 两个方向也一样；单端口上没有任何判别依据，只能靠候选顺序——而顺序必然偏向一方，
实测已造成 scene 注册失败。C++ 用两个端口从根上避免了这个问题。

**决策 2：端口固定的 peer 优先级最高（> 连接登记 > 候选列表）。**

理由：端口是静态、可靠、无需握手即可知的；登记需要一次 RTT 且依赖对端配合；
候选列表只能猜。优先级顺序按可靠性排列。

**决策 3：保留 `REGISTERED_PEER` 登记位与 `resolveInboundPeers` 判定函数。**

理由：分端口后，同一端口上仍可能存在多种发送方（例如将来 scene 端口也接 CS 下发），
登记位作为第二级判定仍有价值；且它已经落地并有单测，删掉是浪费。

**决策 4：两个端口都要能被对端发现（服务名或端口元数据）。**

理由：现在 Nacos 上一个服务只有一个 TCP 端口；gate 与 scene 需要各自找到自己该连的端口，
否则分端口无从落地。最小做法是新增一个服务名（如 `central-server-gs`），或在同一服务上
带端口元数据由连接方按角色选取。

## Risks / Trade-offs

- **风险**：多一个监听端口，部署与 Nacos 配置复杂度上升。
  **缓解**：对齐 C++ 的既有拓扑，独立部署本来就该如此；all-in-one 下两个端口都在同一进程内起。
- **风险**：现有对端（gate / scene）仍连旧端口，迁移期可能混连。
  **缓解**：旧端口作为 SSPort 继续服务 scene；只有 gate 需要切到新的 GSPort，改动面可控。
- **风险**：`VirtualThreadNettyServer` 目前按 serverType 起一个实例，需要支持同 serverType
  起两个实例（不同端口 + 不同固定 peer）。
  **缓解**：这是本 change 的主要实施点，需先确认该类的构造与注册路径支持多实例。

## 实施落点（对应上面四个决策）

1. **服务名可覆盖**：`VirtualThreadNettyServer` 新增 `protected String getServiceName()`，
   默认仍是 `serverType.name().toLowerCase().replace("_", "-")`；`registerToNacos()` 改用它。
   同一 serverType 起两个端口时子类必须重写，否则两个实例会注册到同一服务名下。
2. **端口固定 peer**：`VirtualThreadNettyServer` 新增 `protected MessagePeer getFixedInboundPeer()`
   （默认 null），构造 `VirtualThreadServerFramework(serverType, fixedInboundPeer)`；
   framework 在 `startSession()` 里把它传给 `ServerSession`。
3. **判定优先级**：`ServerSession.resolveInboundPeers(serverType, fixedByPort, registered)` ——
   端口固定 > 连接登记 > 候选列表。
4. **CentralServer 双端口**：
   - `CentralNettyServer`（6001 / all-in-one 6001）= C++ **SSPort**，`getFixedInboundPeer() = SS`，
     服务名沿用 `central-server`（SceneServer 连）
   - 新增 `CentralGsNettyServer`（`central.server.gs-port`，默认 60002 / all-in-one 6002）= C++ **GSPort**，
     `getFixedInboundPeer() = GS`，服务名 `central-server-gs`
   - `GateServerConnector.getDependencies()` 中 central 依赖的服务名改为 `central-server-gs`
     （ServerType 仍为 CENTRAL_SERVER，连接池键不变）

## Migration / Rollback

无数据迁移。回滚即恢复单端口（会回到"靠候选猜"的状态，SS→CS 心跳仍不可做）。

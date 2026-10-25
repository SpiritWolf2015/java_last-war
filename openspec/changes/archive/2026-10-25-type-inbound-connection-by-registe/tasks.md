## 1. 前置（已完成并保留）

- [x] 1.1 `ServerSession` 新增 `REGISTERED_PEER` 登记位与 `resolveInboundPeers` 判定函数，
      并补 `ServerSessionInboundPeerTest`
- [x] 1.2 单端口 + 双 handler 方案已验证不可行并回滚（见 design「已失败的方案」）

## 2. CentralServer 分端口

- [x] 2.1 新增配置 `central.server.gs-port`（默认 60002，all-in-one 6002）
- [x] 2.2 新增 `CentralGsNettyServer`（GSPort）与现有 `CentralNettyServer`（SSPort）并存，
      两个实例各自起一套 EventLoopGroup 与 framework
- [x] 2.3 服务名可覆盖：`VirtualThreadNettyServer.getServiceName()`，
      GS 端口注册为 `central-server-gs`；`GateServerConnector` 的 central 依赖改用该服务名
- [x] 2.4 `ServerSession` 支持"端口固定 peer"：固定值 > 登记值 > 候选列表

## 3. 对端切换

- [x] 3.1 gate 连 GSPort（`central-server-gs`），scene 连 SSPort（`central-server`）
- [x] 3.2 `AskRegiste` 仍按各自语义处理（SS 端口回 `CSToSS.AskRegisteRet`）

## 4. 单测

- [x] 4.1 端口固定 peer 优先级最高（盖过登记值与候选）
- [x] 4.2 未固定端口时登记值生效（GS / SS 各用各的）
- [x] 4.3 未固定也未登记 → 回退候选，取值不变（Central=[GS,SS]、Scene=[GS,CS]、Gate=[GC]）

## 5. 回归

- [x] 5.1 全量 `mvn test` BUILD SUCCESS（common 57、scene-server 924、gate-server 2、central-server 97）
- [x] 5.2 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.3 重启 all-in-one：CentralServer 在 6001（SSPort）与 6002（GSPort）各起一个实例；
      scene 于 11:35:03 正常收到 `AskRegisteRet`；两个端口各有会话（SS 端口 /50406、GS 端口 /50410）；
      心跳照常，`No handler found` 0、`CONFIG ERROR` 0
- [x] 5.4 端到端探针：BS 取 token → GS 登录，回包 msgId [2, 7, 221]，
      说明 gate→central 的 ReportGCMsg 走 GS 端口正常
- [x] 5.5 Unity 客户端全流程复测（用户确认）：登录 → 快速加 AI 玩家匹配完毕 → 选英雄 → 选符文 →
      加载进度条完毕 → 正常跳转进入战斗游戏场景

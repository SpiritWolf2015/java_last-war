## 1. 前置（已完成并保留）

- [x] 1.1 `ServerSession` 新增 `REGISTERED_PEER` 登记位与 `resolveInboundPeers(serverType, registered)`
      判定函数（登记优先、候选兜底），并补 `ServerSessionInboundPeerTest`（3 例）
- [x] 1.2 单端口 + 双 handler 方案已验证不可行并回滚（见 design「已失败的方案」），
      系统恢复到改动前行为：scene 注册正常、0 报错

## 2. CentralServer 分端口

- [ ] 2.1 新增配置：`central.server.ss-port`（SceneServer 连）与 `central.server.gs-port`（GateServer 连）
- [ ] 2.2 起两个 `VirtualThreadNettyServer` 实例（同 serverType、不同端口），各自固定入站 peer
- [ ] 2.3 Nacos 注册/发现暴露两个端口（新增服务名或端口元数据），让 gate 与 scene 各取各的
- [ ] 2.4 `ServerSession` 支持"端口固定 peer"：固定值 > 登记值 > 候选列表

## 3. 对端切换

- [ ] 3.1 gate 连 GSPort，scene 连 SSPort（按 2.3 的发现方式取端口）
- [ ] 3.2 确认 `AskRegiste` 仍按各自语义处理（GS 回 `CSToGS.AskRegisteRet`、
      SS 回 `CSToSS.AskRegisteRet`）

## 4. 单测

- [ ] 4.1 端口固定 peer 时，8193 / 8194 按固定值命中，不走候选
- [ ] 4.2 端口未固定 + 有登记 → 用登记值；都无 → 用候选（已有用例覆盖）
- [ ] 4.3 GS 端口上的 8194 与 SS 端口上的 8194 分别命中各自 handler

## 5. 回归

- [ ] 5.1 `mvn test` 全量通过
- [ ] 5.2 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.3 重启 all-in-one：两个端口都起来；scene `AskRegisteRet received` 正常；
      gate→CS 心跳(8193)、gate→SS 心跳(16385) 照常回 pong；`No handler found` / `CONFIG ERROR` 均为 0
- [ ] 5.4 本 change 完成后，SS→CS 心跳（`align-server-to-server-heartbeat-with-cpp` 第 4 节）方可实施

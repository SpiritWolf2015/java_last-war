## 1. 补齐 GS→CS 登记

- [ ] 1.1 `gate-server`：连上 CentralServer 后发 `GSToCS.AskRegiste`(8194)（与 `GSToSS.AskRegiste` 对称）
- [ ] 1.2 `central-server`：新增 GS 登记 handler，登记该连接身份并回 `CSToGS.AskRegisteRet`

## 2. ServerSession 按登记 peer 路由

- [ ] 2.1 新增 channel 属性保存登记到的 `MessagePeer`
- [ ] 2.2 入站路由：有登记 → 直接用登记的 peer 查表；无登记 → 回退 `INBOUND_PEER_CANDIDATES`
- [ ] 2.3 `INBOUND_PEER_CANDIDATES` 取值不变，仅作为兜底（注释同步说明）

## 3. 单测

- [ ] 3.1 登记 peer=GS 后，8193 SHALL 命中 `(GS,8193)` 的 handler
- [ ] 3.2 登记 peer=SS 后，8193 SHALL 命中 `(SS,8193)` 的 handler，不回退到 GS
- [ ] 3.3 未登记连接仍按候选列表查找（兜底行为不变）

## 4. 回归

- [ ] 4.1 `mvn -pl common,gate-server,central-server test` 通过
- [ ] 4.2 全量 `mvn test` BUILD SUCCESS
- [ ] 4.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 4.4 重启 all-in-one：日志可见 GS 登记成功；`No handler found` / `CONFIG ERROR` 均为 0；
      现有 GS→CS 与 GS→SS 心跳照常回 pong
- [ ] 4.5 解锁后续：本 change 完成后，SS→CS 心跳（C++ 第 3 条链路）方可实施

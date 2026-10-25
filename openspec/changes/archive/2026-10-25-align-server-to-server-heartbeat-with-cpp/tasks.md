## 1. 心跳发送侧按对端分流

- [x] 1.1 `ServerConnectionManager` 新增按 `ServerType` 的心跳报文表 `HEARTBEAT_REQUEST_MSG_IDS`：
      CENTRAL_SERVER=(8193 `GSToCS.Asking`)、SCENE_SERVER=(16385 `GSToSS.AskPing`)，回包同为 24577
- [x] 1.2 `sendHeartbeat()` 按对端类型选报文；`LOGIN_SERVER` / `BALANCE_SERVER` 不在表内 → 不发心跳
- [x] 1.3 `buildHeartbeatPayload(serverType)` 按对端构造 `GSToCS.Asking` 或 `GSToSS.AskPing`

## 2. 心跳回包按来源解析

- [x] 2.1 `handleHeartbeatResponse` 按 `sourceType` 选解析类型：CS → `CSToGS.AskPing`、SS → `SSToGS.AskPingRet`
- [x] 2.2 回包仍只用于更新 `connectionStatus` 与 `fsm` 健康判定，语义不变

## 3. 心跳 handler 按方向拆分注册

- [x] 3.1 GS→CS 8193：`GsToCsHeartbeatHandler`（peer=GS、CENTRAL_SERVER），回 `CSToGS.AskPing`(24577)
- [x] 3.2 SS→CS 8193：`SsToCsHeartbeatHandler`（peer=SS、CENTRAL_SERVER），回 `CSToSS.PingRet`(16385)
      （与 3.1 同值不同义，靠 peer 分表共存）
- [x] 3.3 GS→SS 16385：`GsToSsHeartbeatHandler`（peer=GS、SCENE_SERVER），回 `SSToGS.AskPingRet`(24577)
- [x] 3.4 旧的 `ServerHeartbeatRequestHandler`（一个 handler 挂 CENTRAL/LOGIN/BALANCE/SCENE）已删除
- [x] 3.5 `ServerHeartbeatHandlersTest`（6 例）：三个 handler 的 serverType/peer/msgId、
      CentralServer 下 (GS,8193) 与 (SS,8193) 共存不覆盖、心跳目标表不含 login/balance、
      8193/16385 数值重叠被显式记录

## 4. 补齐 SS→CS 链路（C++ 第 3 条）

- [ ] 4.1 `scene-server` 周期发 `SSToCS::AskPing`(8193) 到 CentralServer
      （对齐 `SSWorkThreadMgr.cpp:249-253 CheckCSConnect`）
      —— 前置已具备：CentralServer 已按 C++ 开 SSPort / GSPort 双端口并固定入站 peer
      （见已归档 `2026-10-25-type-inbound-connection-by-registe`），8193 不再误投，可随时实施
- [ ] 4.2 `scene-server` 登记 `CSToSS::PingRet`(16385) 回包处理，只记录往返耗时
      （对齐 `BattleLogicThreadActor.cpp:39-43`）
- [ ] 4.3 单测：Scene 收到 `CSToSS.PingRet` 不抛异常、不影响战斗主循环

## 5. 回归

- [x] 5.1 `mvn -pl common -Dtest=ServerHeartbeatHandlersTest test` 通过（6 例）
- [x] 5.2 全量 `mvn test` BUILD SUCCESS（common 50、scene-server 924、gate-server 2、central-server 97）
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.4 重启 all-in-one：`Sent heartbeat ping to central server (msgId=8193)` 与
      `to scene server (msgId=16385)` 各 6 次；login / balance 心跳 0 次；`No handler found` 从每 30s 2 条降为 0
- [x] 5.5 `Received heartbeat pong from central server` 与 `from scene server` 均正常出现
- [x] 5.6 Unity 客户端全流程验证（用户确认）：登录 → 快速加 AI 玩家匹配完毕 → 选英雄 → 选符文 →
      加载进度条完毕 → 正常跳转进入战斗游戏场景

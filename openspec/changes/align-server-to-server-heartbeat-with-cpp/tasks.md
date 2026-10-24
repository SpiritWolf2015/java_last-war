## 1. 心跳发送侧按对端分流

- [ ] 1.1 `ServerConnectionManager` 心跳报文常量由单值改为按 `ServerType` 的
      `Map<ServerType, MsgIdPair>`：CENTRAL_SERVER=(8193 `GSToCS.Asking` / 回 24577 `CSToGS.AskPing`)、
      SCENE_SERVER=(16385 `GSToSS.AskPing` / 回 24577 `SSToGS.AskPingRet`)
- [ ] 1.2 `sendHeartbeat()` 按对端类型选报文；`LOGIN_SERVER` / `BALANCE_SERVER` 直接跳过（不发心跳）
- [ ] 1.3 `buildHeartbeatPayload()` 按对端构造 `GSToCS.Asking` 或 `GSToSS.AskPing`

## 2. 心跳回包按来源解析

- [ ] 2.1 `handleServerMessage` 的 24577 分支按 `sourceType` 选解析类型：
      CS → `CSToGS.AskPing`、SS → `SSToGS.AskPingRet`
- [ ] 2.2 回包仍只用于更新 `connectionStatus` 与 `fsm` 健康判定，语义不变

## 3. 心跳 handler 按方向拆分注册

- [ ] 3.1 GS→CS 8193：peer=GS、serverType=CENTRAL_SERVER，回 `CSToGS.AskPing`(24577)
- [ ] 3.2 SS→CS 8193：peer=SS、serverType=CENTRAL_SERVER，回 `CSToSS.PingRet`(16385)
      （与 3.1 同值不同义，靠 peer 分表共存）
- [ ] 3.3 GS→SS 16385：peer=GS、serverType=SCENE_SERVER，回 `SSToGS.AskPingRet`(24577)
- [ ] 3.4 `ServerHeartbeatRequestHandler` 不再向 LOGIN_SERVER / BALANCE_SERVER 注册；
      拆分后移除或改造旧的单 handler
- [ ] 3.5 单测：CENTRAL_SERVER 下 (GS,8193) 与 (SS,8193) 可各自命中且不互相覆盖；
      SCENE_SERVER 下 (GS,16385) 可命中；LOGIN/BALANCE 无心跳 handler

## 4. 补齐 SS→CS 链路（C++ 第 3 条）

- [ ] 4.1 `scene-server` 周期发 `SSToCS::AskPing`(8193) 到 CentralServer
      （对齐 `SSWorkThreadMgr.cpp:249-253 CheckCSConnect`）
- [ ] 4.2 `scene-server` 登记 `CSToSS::PingRet`(16385) 回包处理，只记录往返耗时
      （对齐 `BattleLogicThreadActor.cpp:39-43`）
- [ ] 4.3 单测：Scene 收到 `CSToSS.PingRet` 不抛异常、不影响战斗主循环

## 5. 回归

- [ ] 5.1 `mvn -pl common,scene-server,central-server test` 通过
- [ ] 5.2 全量 `mvn test` BUILD SUCCESS
- [ ] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.4 重启 all-in-one：日志 SHALL NOT 再出现 `ID: 8193` 的 `No handler found`（login / balance）；
      `Sent heartbeat ping to central server` / `to scene server` 仍在，
      SHALL NOT 出现 `to login server` / `to balance server`
- [ ] 5.5 `Received heartbeat pong from central server` 与 `from scene server` 均正常出现

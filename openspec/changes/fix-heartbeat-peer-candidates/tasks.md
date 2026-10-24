## 1. 修正入站发送方候选

- [ ] 1.1 `ServerSession.INBOUND_PEER_CANDIDATES`：`LOGIN_SERVER` 候选改为 `List.of(GC, GS)`
- [ ] 1.2 `ServerSession.INBOUND_PEER_CANDIDATES`：`BALANCE_SERVER` 候选改为 `List.of(GC, GS)`
- [ ] 1.3 更新常量注释：说明 login / balance 监听端口同时承载客户端（GC）与服务器间（GS）流量
- [ ] 1.4 单测：`ServerSession` 在 LOGIN_SERVER / BALANCE_SERVER 下，GS 命名空间注册的 8193 SHALL 可被查到；
      GC 命名空间同值 msgId 存在时 SHALL 优先命中 GC

## 2. 回归

- [ ] 2.1 `mvn -pl common test` 通过
- [ ] 2.2 `mvn -pl login-server,balance-server,central-server,scene-server test` 通过
- [ ] 2.3 全量 `mvn install -DskipTests` BUILD SUCCESS
- [ ] 2.4 重启 all-in-one：日志 SHALL NOT 再出现 `ID: 8193` 的 `No handler found`；
      SHALL 出现 `Received heartbeat pong from login server` 与 `... balance server`

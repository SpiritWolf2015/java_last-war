## 1. 发送失败可观测（common）

- [x] 1.1 在 common/src/main/java/com/gzc/just/play/last/war/common/net/NetUtils.java 的
      sendMsg(...) 与 sendServerMessage(...) 中，对 writeAndFlush 返回的 ChannelFuture
      加失败监听器：失败时记一条 WARN（含 msgId、目标地址、channel 是否 active、失败原因），
      成功路径不打日志。
- [x] 1.2 在同一文件的两个发送方法 Javadoc 上写清各自适用的 pipeline：
      sendMsg 适用于只装了长度帧编解码的 acceptor 侧连接；sendServerMessage 适用于装了
      服务器间对象编码器的连接。

## 2. 修正三处误用（central-server）

- [x] 2.1 central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java:765：
      建战下发 CSToSS.CreateBattle(16500) 改用 NetUtils.sendMsg(targetChannel, msgId, msg)；
      保留走 ServerConnectionManager 的 legacy 分支不动。
- [x] 2.2 central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/FinishBattleHandler.java:69：
      CSToSS.FinishBattleResponse 改用 NetUtils.sendMsg(...)。
- [x] 2.3 central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/UserStatusService.java:373：
      给 Gate 的 24581 指令改用 NetUtils.sendMsg(...)。

## 3. 编译与定向测试

- [x] 3.1 先导出 JDK 21（export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 且把 bin 加入 PATH），
      再跑 mvn -pl common,central-server -am clean install -DskipTests 确认编译通过。
- [x] 3.2 跑定向测试：mvn -pl central-server test 与 mvn -pl common test（JDK 21 同上，必须先导出）。
- [x] 3.3 跑 mvn -pl scene-server test 确认本次改动未影响 scene 侧既有测试。
- [x] 3.4 新增 common/src/test/java/com/gzc/just/play/last/war/common/net/NetUtilsSendApiTest.java：用 EmbeddedChannel 固化三条约束（acceptor 侧 sendMsg 的帧 SHALL 被服务器间解码器解出、ServerMessage 对象 SHALL 无法被 acceptor pipeline 编码成字节帧、两种入口产出字节 SHALL 逐字节相同），跑 mvn -pl common test 通过（70 个测试）。

## 4. 联调实证（必须做，不能只看单元测试）

- [x] 4.1 确认无残留 java 进程、51001 等端口空闲后启动 all-in-one
      （java -jar all-in-one/target/all-in-one-1.0.0.jar --spring.profiles.active=dev-all-in-one）。
- [x] 4.2 Unity 客户端走完登录与匹配，在 logs/scene-server.log 与 logs/all-in-one-server.log 中
      grep 16500 与 Received server message 16500，确认 SceneServer 收到建战请求并建战斗
      （此前是全库只有启动期注册记录、无任何接收记录）。
- [x] 4.3 确认不再出现 EnterBattle ignored: cannot resolve guid by netinfo 与 AskRet errorCode=2，
      客户端能进入选英雄与符文 UI 并进入战斗场景。
- [x] 4.4 若 4.3 仍失败，把新暴露的卡点作为后续 change 登记，SHALL NOT 在本 change 内扩大范围。
      （4.3 已通过：Unity 登录、匹配、选英雄与符文、进入战斗场景均成功，本条不适用。）

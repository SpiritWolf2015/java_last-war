## 1. 新增 GateServer 侧 AskPingSS 本地应答

- [x] 1.1 在 `gate-server` 新建 `handler/AskPingSSHandler.java`，实现 `SimpleMessageHandler`，标注 `@MessageHandler(name = "GateAskPingSSHandler", serverTypes = GATE_SERVER)` 与 `@Component("gateAskPingSSHandler")`（bean 名必须显式指定：scene-server 已存在同名类 `AskPingSSHandler`，默认 bean 名均为 `askPingSSHandler`，会在 all-in-one 的 ComponentScan 下冲突）
- [x] 1.2 `getMessageId()` 返回 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE`(16385)
- [x] 1.3 `handle()` 解析入参 `GCToSS.AskPingSS`，兼容 `byte[]` 与对象两种形态（参照 `OrderPostToGCHandler.java:29-36` 写法）
- [x] 1.4 构造 `GSToGC.PingRet`：显式 `setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet)`、`setTime(askPingSS.getTime())`、`setFlag(1)`
- [x] 1.5 用 `NetUtils.sendForwardMsg(ctx, GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE, pingRet.toByteArray())` 发往当前 ctx；**不查 guid / nsid / 战斗会话**
- [x] 1.6 确认 `GateServerDeserializerConfig.java:74` 的 16385 反序列化器保持不变并被本 handler 消费（未改动该文件）
- [x] 1.7 `**在 `GateNettyServer.initializeHandlers()` 显式注册该 handler**（首轮实连验证发现的关键遗漏）：GateServer `**不走 `@MessageHandler` 注解扫描**`，而是手工 `applicationContext.getBean(...)` 逐个注册（`GateNettyServer.java:80-94`）。仅加注解不会进入 `MessageHandlerManager`，handler 永远不会被执行
- [x] 1.8 重新 `mvn -pl gate-server -am install -DskipTests` 后`**必须重打 all-in-one jar**`（`mvn -pl all-in-one clean package -DskipTests`）：运行时加载的是 fat jar 内 `BOOT-INF/lib/gate-server-1.0.0.jar`；jar 已存在时 `package` 不会更新它

## 2. 停止向 SceneServer 转发 ping

- [x] 2.1 从 `SceneMessageForwarder` 的 `@GcForward` msgIds 中删除 `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE`，并加注释说明 ping 改由 GS 本地应答
- [x] 2.2 将 `SceneMessageForwarder.getMessageId()` 的默认值从 16385 改为 `AskEnterBattle`(16386)，并注释说明不得再返回 16385

## 3. 清理 SceneServer 侧死代码残留

- [x] 3.1 `SceneServerDeserializerConfig` 中 msgId 16385 的 `AskPingSS` 注册项——经核对已处于 `/* ... */` 注释块内（第 13~38 行），运行时不存在该注册，spec 已满足，**无需改动**
- [x] 3.2 grep `scene-server` 中其余 `16385` / `AskPingSS` 引用——发现 `scene-server/src/main/java/.../sceneserver/handler/AskPingSSHandler.java`（`@Component` + `@MessageHandler(SCENE_SERVER)`，`getMessageId()` 返回 16385）是 SceneServer 侧 16385 的实际注册者。**已决定移交** change `remove-ss-direct-movedir-handler` 统一清理（该 change 的 tasks 2.1 / 3.3 已明确收录，spec 已加对应 scenario），本 change 不删除它

## 4. 验证

- [x] 4.1 新增 `gate-server` 单测 `AskPingSSHandlerTest`：断言未绑定战斗会话时仍写出 PingRet（同时覆盖 byte[] 入参形态）
- [x] 4.2 同一单测断言写出帧的前 4 字节（小端）等于 1，且 time/flag 取值正确
- [x] 4.3 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl gate-server -am test` 通过（common 24 + gate-server 2，BUILD SUCCESS）
- [x] 4.4 客户端实连验证（2026-10-18 17:33 已通过）：gate-server 日志每秒出现 `AskPingSSHandler - Replied PingRet to client`，客户端 `recv data over 200` 彻底消失，session 1001 从连接保持到主动退出，未再出现 1002/1003 重连

## 5. 收尾

- [ ] 5.1 变更归档（`/opsx:archive`），把 `gc-ping-heartbeat` 合入 `openspec/specs/`

## 移交记录

`scene-server/.../handler/AskPingSSHandler.java` 与本 change 的 spec「SceneServer SHALL NOT 保留任何 msgId 16385 的消息入口（反序列化注册或 handler）」冲突：它是 SceneServer 侧 16385 的实际注册者，注释写明「沿用 C++ `CSSUser::GCAskPing` 行为」（该函数在 C++ 中无调用点），且依赖 `NetUtils.resolveGcNetId(ctx)` 走「先查绑定再回包」路径。

因其清理与 change `remove-ss-direct-movedir-handler`（清 GC 直连残留）scope 重叠，**已决定移交**：该 change 的 tasks 2.1（扫描清单）与 3.3（删除）已明确收录本项，spec `scene-server-gate-forward-routing` 已加对应 scenario。本 change 不删除它。

本 change 的目标（客户端大厅不再断线）由 GateServer 本地回包达成，不依赖该项清理。

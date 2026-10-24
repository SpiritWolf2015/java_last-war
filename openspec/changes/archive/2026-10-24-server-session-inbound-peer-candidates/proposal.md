## Why

移除建战人数门槛后，流程推进到第二跳即中断：CreateBattle 到达 SceneServer，但被判为无 handler 丢弃。

15:46:17.531 Received message from client: messageId=16500 for server: SceneServer
15:46:17.531 ERROR submitMessage error,No handler found for message: Unknown (ID: 16500)

启动日志显示 CreateBattleHandler 明明注册成功：

Registered message handler: CreateBattleHandler ... (ID: 16500, ns: CS) in server: SceneServer

原因是 ServerSession 的入站发送方映射把 SceneServer 的入站固定为 GS（INBOUND_PEER：
SCENE_SERVER → GS），而 CreateBattleHandler 注册在 CS 命名空间（CSToSS 语义），查表永远落空。

这条静态映射的前提是「Scene 端口只接 GateServer」，实际不成立：CentralServer 也会连同一端口下发
CSToSS.CreateBattle(16500)、NotifyUserOnline/Offline、各类 Notify*CfgList；all-in-one 下二者甚至
复用同一条 TCP 连接（日志中 gate 的 AskRegiste 与 16500 出现在同一个 session 1001）。
结果是 peer=CS 的 handler 全部不可达，战斗流程在建战这一跳彻底断掉。

## What Changes

- ServerSession 的入站发送方由「单一默认 peer」改为「按服务器类型的有序候选列表」：
  Gate / Login / Balance / RobotClient → [GC]；Central → [GS, SS]；Scene → [GS, CS]。
- MessageHandlerManager 新增 findHandler(messageId, candidates)：按候选顺序返回首个命中的 handler，
  首选命中时不回退（避免同值不同义的消息被误投）。
- ServerSession 的 submit / process 统一走候选查找；未命中时的日志带上候选列表便于定位。

## Capabilities

### New Capabilities

<!-- 无 -->

### Modified Capabilities

- `message-peer-routing`: 入站连接的发送方判定从「单一默认 peer」改为「有序候选列表按序查找」

## Impact

- common：MessageHandlerManager（新增查找方法）、ServerSession（候选查找与日志）——影响所有模块的
  入站分发，但候选列表首选值与现状一致，现有行为不变，仅增加回退。
- scene-server：peer=CS 的 handler（CreateBattleHandler 等）首次可达，战斗链路得以继续。
- 不改动 proto、不改动 handler 注册方式、不改动服务器间连接模型。

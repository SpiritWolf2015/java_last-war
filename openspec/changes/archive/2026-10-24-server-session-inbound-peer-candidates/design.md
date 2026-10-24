## Context

ServerSession 同时服务「客户端连接」与「服务器间连接」，而 TCP 连接本身不带对端类型标记，于是代码用
INBOUND_PEER 按本服务器类型静态判定入站发送方：Gate/Login/Balance → GC，Central/Scene → GS，
RobotClient → GC。

对 SceneServer 这个判定是错的：它的监听端口（默认 51001）既接 GateServer（GSToSS，GS 语义），
也接 CentralServer（CSToSS，CS 语义）。all-in-one 下 ServerConnectionManager 复用连接，两类消息
甚至出现在同一条 session 上，无法用「按连接区分」的办法解决。

于是 peer=CS 的 handler（CreateBattleHandler 16500、NotifyUserOnline/Offline、各类
Notify*CfgList、FinishBattleResponse 等）全部不可达，表现为消息到达即 No handler found。

## Goals / Non-Goals

**Goals:**

- 让 SceneServer 的入站消息既能命中 GS 命名空间，也能命中 CS 命名空间。
- 保持首选 peer 不变，现有分发行为零改动（首选命中即返回，不回退）。
- 用测试锁住「首选优先 + 回退」的顺序语义。

**Non-Goals:**

- 不引入按连接标记对端（注册握手）的机制——all-in-one 复用连接使该方案不可靠，且改动面大。
- 不处理同一 msgId 在多个候选 peer 下都有 handler 的歧义（首选优先即可消解）。
- 不改 handler 的注册方式与注册表结构。

## Decisions

**决策 1：按有序候选列表回退查找，而不是给连接打 peer 标记。**

给连接打标记需要可靠的握手（GateServer 有 GSToSS.AskRegiste，CentralServer 侧没有对应注册请求），
且 all-in-one 下 gate 与 central 复用同一条连接，标记会被后到者覆盖。候选列表按顺序查找是最小改动：
16500 在 GS 表没有、在 CS 表有唯一 handler，按序回退即可命中，且不会误投（首选优先）。

**决策 2：候选顺序固定为 Scene → [GS, CS]、Central → [GS, SS]，其余保持单一 GC。**

首选值与现有 INBOUND_PEER 完全一致，保证行为不回退。把 CS/SS 放在第二位，是因为服务器间消息
（CSToSS / SSToCS）在这些端口上是少数派，先查 GS 可优先命中高频的 ReportGCMsg(16387) 等。

**决策 3：查找能力放在 MessageHandlerManager.findHandler(msgId, candidates)。**

ServerSession 只负责持有候选列表与日志，查找逻辑集中在一处便于单测（无需 mock ChannelHandlerContext
构造 ServerSession）。

## Risks / Trade-offs

- [风险] 某 msgId 在首选与回退 peer 下都有 handler 时可能被"抢" → **缓解**：首选命中即返回，
  回退只在首选完全未注册时发生；启动审计 auditPeerOverlaps() 会打印重叠清单供核对。
- [风险] 候选扩大后，CS 语义消息可能被 GS 表中的同值 handler 误处理 → **缓解**：GS 表已有
  SceneReportGCMsgHandler(16387) 等，CSToSS.NotifyUserInfo(16387) 若将来注册到 CS 会被 GS 抢先；
  这正是保留「首选优先」的原因，后续若出现冲突再按连接标记细化。
- [风险] common 改动影响所有模块 → **缓解**：候选列表首选值与现状一致，且 common / central /
  scene 全量测试需通过。

## Migration Plan

1. MessageHandlerManager 新增 findHandler(messageId, candidates)。
2. ServerSession 用候选列表替换 INBOUND_PEER 单一映射。
3. 新增单测覆盖「首选命中不回退」与「首选缺失时回退到 CS」。
4. mvn install -DskipTests，重启后重跑单人匹配，继续逐跳验证（CreateBattle → CreateBattleResponse
   → BattleBaseInfo → 16386 进入战斗）。

## Open Questions

- CentralServer 入站是否需要 SS 候选（SSToCS.ReportBattleFinished 等）？本次按对称性加上，若
  实际不存在对应 handler 也不会改变行为。
- 后续是否要为 SceneServer 引入真正的连接身份标记（例如按 Nacos 实例元数据或独立端口）以彻底消歧？

## Context

客户端（Unity）进入大厅后依次发起 8287（RequestMatchTeamList）→ 8280（AskCreateMatchTeam）→
8284（AskStartMatch）。Gate 对每条消息先按 (peer, msgId) 查 handler，再按 (module, msgId) 查反序列化器，
最后把消息包装成 GSToCS.ReportGCMsg(8195) 转发给 Central，由 ReportGCMsgHandler 按 othermsgid 二次分发。

当前状态：

- 8284 能查到 handler 与反序列化器，但客户端 body 为 0 字节（AskStartMatch 只有一个 optional msgnum，
  客户端未赋值），反序列化器返回 null，ServerSession 判定解析失败并丢弃 → 匹配流程静默中断。
- 8287 在 Gate 侧既无 handler 也无反序列化器，客户端请求在第一跳就被拒。
- 8195 在 gate-server 模块无反序列化器；all-in-one 下 checkMissingDeserializers() 先查全局表并命中
  central 的 GSToCS.ReportGCMsg（同为 8195），导致缺口漏报。
- ServerSession 的日志用不带 peer 的 getMessageName(messageId)（默认 GS 表），GC 消息恒显示 Unknown，
  把成功分发伪装成未识别。

约束：C++ 老服（cpp_lastwar）是语义基准；Unity 客户端不在本仓库、不可改。

## Goals / Non-Goals

**Goals:**

- 0 字节 protobuf body 按协议语义解析为默认实例，不再被当成解析失败丢弃。
- 8287 完整接入 GC→GS→CS 链路，行为对齐 C++ CCSBattleMgr::OnMsgFromGC_QuestMatchTeamList。
- 8195 在 gate-server 模块按 GC 语义完成登记，消除「有 handler 无解析器」的空洞。
- 会话日志能正确显示消息名，避免再次误导排查。

**Non-Goals:**

- 不修改 Unity 客户端或 proto 文件（不新增「队伍列表」下发消息）。
- 不改动 MessageHandlerManager 的 (peer, msgId) 分表结构。
- 不重构反序列化器体系（AbstractProtobufDeserializer 当前无继承者，本次不动）。
- 不强化 checkMissingDeserializers() 的自检逻辑（见 Open Questions）。

## Decisions

**决策 1：在 GenericProtobufDeserializer 内把 0 字节解析为默认实例，而不是要求客户端补字段。**

protobuf 线格式中 0 字节是合法编码，等价于「所有字段取默认值」；而客户端对全 optional 未赋值消息必然产生
空 body，AskStopMatch、AskRemoveMatchTeam 等同类消息都有同样风险。备选方案：
（A）改客户端填 msgnum——Unity 客户端不在本仓库且老客户端已发布，不可控；
（B）ServerSession 对 null 消息仍调用 handler(null)——破坏 handler 的入参契约，每个 handler 都要判空。
因此：bytes == null 仍返回 null（真实异常），bytes.length == 0 解析为默认实例，并跳过解密/解压分支。

**决策 2：8287 复用已移植的 MatchMgr.pushDataOnlinePlayer，不新增列表下发协议。**

C++ OnMsgFromGC_QuestMatchTeamList 的语义就是 PushDataOnlinePlayer（把玩家推回在线匹配池），成功后由
MatchTeam 下发 222/223（NotifyMatchTeamBaseInfo / NotifyMatchTeamPlayerInfo），并不存在独立的「队伍列表」
响应消息（proto 中也没有）。因此 Java 侧只补链路接线，成功路径不下发 AskRet，与 C++ 保持一致。

**决策 3：8287 前置校验失败时回 AskRet(8287, errorCode)，不静默忽略。**

C++ 在 PushDataOnlinePlayer 失败时回 PostMsgToGC_AskRetMsg(8287, eEC_UnKnownError)。Java 侧按 nsid 未建队
→ code=1、MatchMgr 不可用 → code=3、push 失败 → code=2 分级返回，便于客户端与日志区分。

**决策 4：gate 侧 8195 按 GC 语义登记 GCToCS.CompleteInfo。**

8195 同时是 GSToCS.ReportGCMsg（GS 语义）与 GCToCS.AskComleteUserInfo（GC 语义）。peer 分表已支持同值
不同义并存，反序列化器按 module 隔离（gate-server），不会与 central-server 的 ReportGCMsg 冲突。

**决策 5：ServerSession 日志改用 inboundPeer() 查询消息名，不调整注册表。**

问题只在日志显示层：单参 getMessageName(messageId) 默认查 GS 表。改为传 inboundPeer() 后 GC 消息能显示
MatchMessageForwarder / SimpleLoginHandler 等真实名称，注册表结构与分发语义零改动。

## Risks / Trade-offs

- [风险] 空 payload 现在能进入 handler，此前被丢弃的畸形包可能进入业务逻辑 →
  **缓解**：只有 0 字节这一确定合法的形态被放行，null 仍拒绝；AskStartMatch 等 handler 已具备前置校验
  （如 handleStartMatch 校验 teamId），不会因默认实例产生越权状态。
- [风险] 8287 未建队时返回错误码，可能被客户端当作异常弹窗 →
  **缓解**：与 C++ eEC_UnKnownError 行为一致，且 222/223 在建队时已下发队伍信息，客户端无需依赖 8287 成功。
- [风险] all-in-one 下跨模块反序列化器注册会掩盖模块级缺口（8195 案例）→
  **缓解**：本次按模块补齐；自检语义未变，后续可单独评估严格化（见 Open Questions）。
- [风险] 改动落在 common，影响所有模块 → **缓解**：仅两处（反序列化空值语义、日志显示），已有 common /
  central-server / scene-server 全量测试通过。

## Migration Plan

1. 全量构建：mvn install -DskipTests（common 产物需更新，其余模块依赖它）。
2. 重启 all-in-one（或独立部署的 gate / central）。
3. 验证：客户端点开始匹配后日志出现 Player nsid {} started matching；8287 未建队时回
   AskRet(8287, errorCode=1)；日志不再出现 Submitted message Unknown。
4. 回滚：单点 revert GenericProtobufDeserializer 的空值分支即可恢复旧行为；其余改动均为新增登记，
   可独立回退。

## Open Questions

- 客户端在登录后（未建队）立即发 8287 是否符合预期？是否需要改为建队后再发？
- checkMissingDeserializers() 是否应改为严格按 module 校验？当前「先查全局表」的兜底在 all-in-one 下会
  掩盖缺口，但改成严格可能让服务器间消息（跨模块复用）误报，需要单独评估。

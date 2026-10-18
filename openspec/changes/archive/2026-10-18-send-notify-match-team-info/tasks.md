> **已并入 change `port-cpp-match-mgr` 阶段 1，不再单独实施。**
> 理由：222/223 本来就是 `CCSMatchTeam::AddOneUser` 的一部分；若按现有 `MatchmakingService` 单独补，等移植 `CCSMatchTeam` 时会重复建模并返工。本 change 的 capability `match-team-info-notify` 的 requirement 已由 `cpp-match-mgr` 覆盖。

## 1. 抽取通用下发方法

- [ ] 1.1 在 `MatchmakingService` 新增 `private void sendToClient(ChannelHandlerContext gateCtx, int nsid, int msgId, byte[] payload)`：构造 `CSToGS.OrderPostToGC`（`usernetinfo.gcnid=nsid`、`othermsgid=msgId`）并以 24581 发往 GateServer 通道，沿用现有 try/catch 与错误日志
- [ ] 1.2 将现有 `sendAskRet`(`:164-190`) 改为构造 `GSToGC.AskRet` 后调用 `sendToClient`，保持通道与错误处理不变、行为不变

## 2. 引入 teamId

- [ ] 2.1 在 `MatchmakingService` 增加 `AtomicLong teamIdGenerator`（从 1 自增）
- [ ] 2.2 在 `PlayerQueueInfo` 增加 `teamId` 字段（当前无该字段则新增，含 getter/setter）
- [ ] 2.3 创建队伍时生成 teamId 写入 `playerInfo`，并把 `created match team` 日志补充 teamId

## 3. 下发 222 / 223

- [ ] 3.1 创建成功后构造 `GSToGC.NotifyMatchTeamBaseInfo`：`setMsgid(eMsgToGCFromGS_NotifyMatchTeamBaseInfo)`、`setTeamid`、`setMatchtype`、`setMapid` → `sendToClient(..., 222, ...)`
- [ ] 3.2 构造 `GSToGC.NotifyMatchTeamPlayerInfo`：`setMsgid(eMsgToGCFromGS_NotifyMatchTeamPlayerInfo)`、`setPostion(0)`、`setNickname`、`setHeadid`、`setUserlevel`、`setIsinsert(true)` → `sendToClient(..., 223, ...)`
- [ ] 3.3 nickname 复用现有 `resolvePlayerDisplayName(user, nsid)`；`headid` / `userlevel` 从 `User` 取值并做 null 兜底（沿用 `Math.max(1, user.getLevel() != null ? user.getLevel() : 1)` 风格）

## 4. 移除成功路径 AskRet

- [ ] 4.1 删除 `handleCreateMatchTeam` 成功路径的 `sendAskRet(gateCtx, nsid, 8280, 0)`(`:131`)
- [ ] 4.2 确认失败分支保留 AskRet：无绑定 userId → `errorcode=3`(`:100`)，用户不存在 → `errorcode=4`(`:107`)

## 5. 验证

- [ ] 5.1 新增 `central-server` 单测：创建成功后 SHALL 发出 222 与 223（校验 teamid/matchtype/mapid 与 postion/isinsert），且 SHALL NOT 发出 msgId=5
- [ ] 5.2 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn -pl central-server -am test` 通过
- [ ] 5.3 实连验证：点人机对战后客户端是否显示队伍/匹配界面；gate-server 日志出现 `Forwarded message 222` 与 `Forwarded message 223`
- [ ] 5.4 复测 8280 是否仍被重复发送（与修复前的 43 次对比），用以判断重复发送是否由 AskRet 触发
- [ ] 5.5 若 5.3 客户端仍无 UI，记录为客户端侧议题（注意：`unity_lastwar/Assets/Scripts` 搜不到 222/223/AskRet 的处理代码，运行中的 exe 编译于 2016-05-25，源码可能不同步）

## 6. 收尾

- [ ] 6.1 变更归档（`/opsx:archive`），把 `match-team-info-notify` 合入 `openspec/specs/`

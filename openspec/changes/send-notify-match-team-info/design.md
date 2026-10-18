## Context

当前 CentralServer 的匹配实现只有"登记"没有"通知"：`MatchmakingService.handleCreateMatchTeam` 把玩家塞进 `waitingPlayers`、往 `nsidToPlayerMap` 记一条映射，然后 `logger.info("... created match team ...")` + `sendAskRet(gateCtx, nsid, 8280, 0)` 就结束了。之后没有任何匹配器推进，也没有任何消息下发——`BattleMatchManager` 启动后只在日志里留下 `BattleMatchManager initialized`。

实测链路（2026-10-18 17:33）：
```
客户端 → 8280 → GateServer: Forwarded message 8280 to Central Server
CentralServer: User 1 (nsid 1001) created match team, matchType=2, mapId=1001
CentralServer → GateServer: OrderPostToGC(24581) othermsgid=5 (AskRet, errorcode=0)
GateServer → 客户端: Forwarded message 5 to client 1001
客户端: 无反应，且不再发 8284
```
8280 共 43 次、AskRet 共 43 次，集中在 4 秒内。

C++ 原件的对应实现分两层：
- `CSBattleMgr::OnMsgFromGC_AskCreateMatchTeam`(`CSBattleMgr.cpp:441-452`)：校验后调 `m_pMatchMgr->UserCreateTeam(...)`，**成功即 `return eNormal`，不发 AskRet**。
- `CCSMatchMgr::UserCreateTeam`(`CMatchMgr.cpp:26-33`)：new 一个 `CCSMatchTeam`，然后 `pTeam->AddOneUser(pPlayer)`。
- `CCSMatchTeam::AddOneUser`(`CMatchTeam.cpp:38-76`)：容量校验 → 下发 222（teamid/matchtype/mapid）给**新加入者** → 构造新加入者的 `msgMyInfo`（postion=`mVPlayer.size()`、nickname/headid/userlevel、isinsert=true）→ 遍历已有队员互相广播 → 给新加入者发自己的 `msgMyInfo` → push 到 `mVPlayer` → 首人 `bIfMaster=true` → 状态切 `eBattleType_Match` / `eBattleState_Wait`。

约束：
- 只改 CentralServer。客户端是已出包的 Unity 工程（exe 编译于 2016-05-25），行为视为既定事实。
- 不改动 proto（消息结构已定义：`GSToGC.proto:149-151`、`361-377`）。
- 不引入 Nacos / Redis 等新依赖。
- 不改动 GateServer（转发通道已可用）。

## Goals / Non-Goals

**Goals:**
- 创建队伍成功后下发 222 与 223，字段对齐 C++ `AddOneUser`。
- 成功路径不再下发 AskRet，使其与 C++ 一致（AskRet 仅表达失败）。
- 抽出可复用的下发方法，避免 222/223/AskRet 各写一遍 `OrderPostToGC` 组装。

**Non-Goals:**
- 不实现 `CCSMatchTeam` 的完整语义（容量校验、队长 `bIfMaster`、队员间互相广播、`RemoveOneUser` / `Dissolve`）。
- 不实现 8284(`AskStartMatch`) 之后的匹配推进、开局、`NotifyMatchTeamSwitch`(224)。
- 不核对 `matchType=2` 为何是 `EBMT_Normal` 而非 `EBMT_Ai`（另开议题）。
- 不修改客户端。
- 不改动 `waitingPlayers` 的既有结构与生命周期。

## Decisions

**决策 1：只覆盖单人创建场景，不移植完整 Team 概念。**
理由：Java 侧 `MatchmakingService` 现在只有 `waitingPlayers` / `nsidToPlayerMap` / `nsidToGateCtx`，没有 `CCSMatchTeam` 的对应物；完整移植需要同时解决容量模型、队长标记、队员互播与 8284 开局链路，工作量与风险远超本次止血。而当前真实场景就是单人点人机对战创建队伍，此时 C++ 的 `mVPlayer` 为空，`AddOneUser` 实际只发两条消息：**222 给本人 + 223 给本人**——正好是本次要补的全部内容。
备选方案「完整移植 CCSMatchTeam」被否决：它依赖尚未存在的开局链路，单独做完无法验证。

**决策 2：`teamId` 用独立的自增 `AtomicLong`，不复用 `userId`。**
理由：`NotifyMatchTeamBaseInfo.teamid` 是 `uint32`，而 `userId` 是 `Long`，直接复用有截断风险；且 teamId 与 userId 语义本就该解耦（一个用户可反复建/解散队伍）。取低 32 位下发。
备选「复用 userId」被否决：溢出风险 + 语义耦合。

**决策 3：抽 `sendToClient(gateCtx, nsid, msgId, payload)`，与 `sendAskRet` 共用 `CSToGS.OrderPostToGC`(24581) 通道。**
理由：现有 `sendAskRet`(`MatchmakingService.java:164-190`) 已经封装了「构造 OrderPostToGC → setOthermsgid → NetUtils.sendMsg(24581) → try/catch 记日志」的完整写法，直接抽出通用方法并让 `sendAskRet` 复用，不另造通道、不重复错误处理。

**决策 4：成功路径不发 AskRet。**
理由：C++ 原件成功时 `return eNormal` 不发；且实测 43 次 8280 与 43 次 AskRet 严格一一对应，这个 C++ 没有的回包是最可疑的异常触发源。移除后若客户端仍重复发 8280，即可判定为客户端侧 UI 事件问题，与服务端无关——这本身也是有价值的诊断结论。

**决策 5：223 的 `postion` 固定为 0。**
理由：C++ 是 `set_postion(mVPlayer.size())`，单人创建时 `mVPlayer` 为空 → 0。多人场景不在本 change 范围。

**决策 6：字段取值做 null 兜底（level / headId）。**
理由：`User` 对象的 `level` / `headId` 是可空包装类型，`PlayerQueueInfo` 里已有 `Math.max(1, user.getLevel() != null ? user.getLevel() : 1)` 的现有写法，沿用即可，避免下发 0 或 NPE。

## Risks / Trade-offs

- [风险] 客户端即使收到 222/223 仍不显示 UI → **缓解**：无法从现有 `Assets/Scripts` 源码确认（该目录搜不到 222/223/AskRet 的处理，`TeamMatchCtrl.Enter()` 也无调用者），而运行中的 exe 编译于 2016-05-25，与源码可能不同步。必须实跑验证；若仍不显示，问题定位到客户端，另开议题。
- [风险] 移除 AskRet 后客户端行为变化（若它依赖该回包做超时判断）→ **缓解**：C++ 从不发且客户端在 C++ 下正常，理论上不依赖；实跑复测 8280 发送次数即可验证。
- [风险] `teamId` 与后续 8284 / 开局链路的对接契约未定义 → **缓解**：本 change 只负责"下发正确"，开局链路另开 change 时再约定 teamId 的消费方式。
- [风险] 单人场景假设不成立（若客户端实际会多人组队）→ **缓解**：`AddOneUser` 的多人分支只是"额外互播"，不影响单人正确性；后续需要时再扩。

## Migration Plan

1. 抽 `sendToClient`，让 `sendAskRet` 复用它（行为不变）。
2. 加 `teamIdGenerator` 与 `PlayerQueueInfo.teamId`。
3. 创建成功后下发 222 / 223。
4. 删除成功路径的 `sendAskRet(8280, 0)`。
5. `mvn -pl central-server -am test` + 实跑验证（重点看 222/223 是否下发、8280 是否仍重复）。

回滚：单文件改动，revert 即可；移除的 `sendAskRet` 一行可恢复。

## Open Questions

- 客户端 43 次重复发 8280 的真实原因是什么（UI 事件重复触发，还是收到 AskRet 后重试）？移除 AskRet 后复测即可区分。
- 日志中 `matchType=2`，按 Unity `MapLoadConfig.cs:10-18` 是 `EBMT_Normal` 而非 `EBMT_Ai`(`=1`)。C++ 侧 `EBattleMatchType` 的枚举顺序需核对后才能判断客户端传参是否正确。
- 8284(`AskStartMatch`) 之后的匹配推进 / 创建战斗 / 通知进战斗链路在 Java 侧是否完整？本 change 不覆盖，需另行评估。
- `NotifyMatchTeamSwitch`(224) 在什么时机下发（C++ 中用于匹配开始/停止的开关）？

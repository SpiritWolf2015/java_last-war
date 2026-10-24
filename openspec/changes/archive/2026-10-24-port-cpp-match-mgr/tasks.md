## 阶段 1：移植 CCSMatchTeam（含并入 send-notify-match-team-info）

- [x] 1.1 **完整移植 `SMapLogicCfg` 与配置加载**（不做最小映射）：
  - 新增 `SMapLogicCfg`（`config/SMapLogicCfg.java`），字段对齐 `FBAll_Const.h:2166`：`MapId` / `MapName` / `MapPic` / `SeatCount` / `PlayerModel`
  - 新增 `MapLogicCfgManager`（`config/MapLogicCfgManager.java`），移植 `CCSCfgMgr::LoadMapLogicCfg()`（`CSCfgMgr.cpp:429`）：读 XML 取 `<info>` 的 `MapID` / `NameCn` / `ShowPic` / `PlayerNum` / `PlayerMode`，并保留 `SeatCount == sum(PlayerModel)` 断言（C++ 的 Assert 改为抛 `IllegalStateException`）
  - 移植 `CFunction::SplitInt`（`FBAll_Const.h:2857`）：扫描字符串跳过非数字、对每段连续数字取 `atoi`，`"3V3"` → `[3,3]`
  - 把 C++ `conf/CSBattleMgr/MapLoadCfg.xml` 纳入 `central-server/src/main/resources/CSBattleMgr/`（3 个地图：1001 / 1002 / 1000，均 `PlayerNum=6` / `PlayerMode=3V3`），以 JDK DOM 替代 boost `property_tree`
  - 单测 `MapLogicCfgManagerTest`（7 用例）：SplitInt 解析（含 `3V3` / `1V5` / 空串 / 负号）、XML 加载结果、`SeatCount == sum(PlayerModel)`

- [x] 1.2 移植 `CCSMatchTeam`：字段 `mTeamId`（静态自增）/ `mVPlayer` / `mMatchType` / `mMapId` / `mInMatch` / `mStopedPlayer` / `mStartTime`
- [x] 1.3 移植 `AddOneUser`：先做 `PlayerModel` 容量校验，再下发 222（teamid/matchtype/mapid）与 223（postion/nickname/headid/userlevel/isinsert=true），单人时 postion=0
- [x] 1.4 移植 `GetLeader()`（= `mVPlayer[0]`）、首人 `bIfMaster`、`IsCanMatch()`
- [x] 1.5 移植 `RemoveOneUser` / `Dissolve`（含解散时下发 `teamid=0` 的 222）/ `Switch(bool)`（下发 224）
- [x] 1.6 移植 `PushDataOnlinePlayer`（222 的下发点之一）
- [x] 1.7 定义 `EBattleMatchType` 枚举（`None=0 / VsAI=1 / Nomal=2 / Tianti=3`），与 C++ `CMatchTeam.h` 一致
- [x] 1.8 单测：容量边界、222/223 字段、解散时 `teamid=0`、成功路径不发 `AskRet`
- [x] 1.9 归档 change `send-notify-match-team-info`（其 222/223 范围已并入本阶段）

## 阶段 2：移植 ICSMatchList 与 CMatchList_VsAI

- [x] 2.1 移植 `ICSMatchList` 接口：`AddOneTeam` / `RemoveOneTeam` / `Update` / `mMapLogicCfg`
- [x] 2.2 移植 `CMatchList_VsAI`（97 行）
- [x] 2.3 单测 `MatchListVsAITest`（6 用例）：加入/移除时广播匹配计数、凑满 PlayerModel[0] 立即达成、AI 补位表内容、人数不足等待、超重队伍留下一轮
- [x] 2.4 定义 `BattleMatchedHandler`（对应 C++ `OnBattleMached`），真实实现（CreateBattle）在阶段 5

> 阶段 2 待确认：`GSToGC.BattleMatcherCount` 在 proto 中**没有**对应的 msgId 枚举常量（message 注释写的是 `eMsgToGCFromGS_NotifyBattleMatherCount`，但 `GSToGC.MsgID` 枚举里未定义）；C++ 也未 `set_msgid`，故 `msg.msgid()` 取默认值 0（`eMsgToGCFromGS_Begin`）。此处忠实保留发 0。文档 `36b-玩家生命周期时序图.md` 标注为 130，二者不一致，需确认是否补 proto 枚举并改发 130。

## 阶段 3：移植 CMatchList_Nomal

- [x] 3.1 移植 `CMatchList_Nomal`（212 行）
- [x] 3.2 移植 `aiRobots` AI 补位逻辑（对齐 `CMatchList_Nomal.cpp:148-159`）
- [x] 3.3 评估结论：**不移植**。C++ 中邀请推送 `NotifyOneMatchNeedOne`(230) 所在分支已被 `if (false && mCurRoomTime==eRoomTime_Random4 && ...)` 屏蔽（`CMatchList_Nomal.cpp:176`），没有触发路径；`AddInvitePlayer` 随之无调用方，一并跳过。已在 `MatchListNomal` 类注释中说明
- [x] 3.4 单测 `MatchListNomalTest`（7 用例）：创建房间、两队填满两阵营、满员达成无需补 AI、人数不足等待、时间阶梯走到 Finish 后达成、未满阵营由 AI 补足（含座位号计算）、队伍清空后房间失效并被移除

## 阶段 4：移植 CCSMatchMgr 并切换调用方

- [x] 4.1 移植 `CCSMatchMgr`：`mAllMatchList[eMatchType]` / `mAllTeamMap`
- [x] 4.2 移植 `UserCreateTeam` / `UserAddTeam` / `UserRemoveTeam` / `IsUserTeamInMatch` / `TeamStartMatch` / `TeamStopMatch` / `UserStopTeam` / `PushDataOnlinePlayer`
- [x] 4.3 移植 Update：由 MatchmakingService 既有的 VirtualExecutors 调度器每秒驱动 matchMgr.update()
- [x] 4.4 改造 `MatchmakingService` 转为调用移植版 `CCSMatchMgr`
- [x] 4.5 补齐 C++ `OnMsgFromGC_AskCreateMatchTeam` 的前置校验：玩家不在战斗中、mapId 有效（当前 Java 缺失，导致客户端可重复发 43 次 8280）
- [x] 4.6 下线旧结构：create / start / stop 三条路径已不再使用 waitingPlayers（PlayerQueueInfo 仅保留类定义，待阶段 5 后清理）。既有测试 MatchmakingServiceIdentityTest 已改为断言 MatchTeam / MatchPlayer 上的身份信息

## 阶段 5：接线到创建战斗

- [x] 5.1 实现 `OnBattleMached` 等价逻辑
- [x] 5.2 向 SceneServer 发送 `CSToSS::CreateBattle`(16500)（peer=CS）
- [x] 5.3 确认 SS 侧 `CreateBattleHandler` 能正确处理并向参战者下发 `BattleBaseInfo`(8)
- [x] 5.4 实连验证：客户端点人机对战应能进入战斗，日志链路 8280 → 222/223 → 8284 → CreateBattle → BattleBaseInfo(8) → AskEnterBattle(16386)

## 阶段 6：删除 Java 自研 BattleMatchManager

- [x] 6.1 删除 `central-server/src/main/java/.../centralserver/match/BattleMatchManager.java`
- [x] 6.2 删除 `match/model/` 下的 `MatchTeam.java` / `MatchType.java` / `MatchRequest.java` / `MatchResult.java`（与移植版 `match.team.MatchTeam` 同名但不同包，删除前已确认无其他文件引用 `centralserver.match.model`）
- [x] 6.3 清理 `BattleManager`：删除 import 与带 `@Autowired(required=false)` + `@Lazy` 注解的 `matchManager` 字段（该字段从未被使用）
- [x] 6.4 全量编译 + `mvn test` 通过，确认无残留引用

## 7. 收尾

- [x] 7.1 变更归档，把 `cpp-match-mgr` 合入 `openspec/specs/`（已执行 `openspec archive`，spec 已生成）

## 说明

- 阶段 1 已并入 change `send-notify-match-team-info` 的范围（其 222/223 正是 `CCSMatchTeam::AddOneUser` 的一部分），该 change 不单独实施。
- 各阶段独立提交，便于逐阶段 review 与回滚。

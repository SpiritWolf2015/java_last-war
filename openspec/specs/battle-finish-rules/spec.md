# battle-finish-rules Specification

## Purpose
战斗结束的触发条件（基地被摧毁 / 全员离线超过保护窗 / GM·客户端主动结束）与结束时的结算报文内容，
全部对齐 C++ `CSSBattle::Finish` 及其调用点，SHALL NOT 存在 C++ 没有的规则
（C++ 既没有「全灭即结束」，也没有任何「打满固定时长结束」）。
## Requirements
### Requirement: 战斗结束 SHALL 只由 C++ 的三类事件触发，SHALL NOT 有超时自动结算

战斗进入 `IN_PROGRESS` 后，SHALL NOT 因为"打满某个固定时长"而自动结束。
结束 SHALL 只由以下事件触发（对齐 `SceneServer/SSBattleMgr/`）：

1. 基地建筑被摧毁（`SSBattle_Func.cpp:313-329`）：判据为「是建筑 && NPC 子类型 = 11
   （`eNPCChild_BUILD_Base`）&& objGUID 在 `SS_MapBaseConfig.xml` 的 `<BaseID>` 中命中且 pathId>0」
   （`CheckObjIdIsBaseBuild`，`SSCfgMgrExt.cpp:633-652`）。静态 NPC 的 objGUID SHALL 等于配置的 objIdx
   （对齐 C++ `AddNPC`，`SSBattle.cpp:1428-1432`），否则该判定永远不命中
2. 全员离线且超过保护时间（`SSBattle.cpp:465-487`）
3. GM / 引导的显式结束（`SSBattleMgr_GCMsg.cpp:285-295` 等）

#### Scenario: 打满 30 秒不会自动结束
- **WHEN** 战斗已进行 30 秒（原 `IN_PROGRESS_AUTO_FINISH_MS`）且没有基地被摧毁、无人离线
- **THEN** SHALL NOT 触发战斗结束
- **AND** `BattleService` 中 SHALL NOT 存在 `IN_PROGRESS_AUTO_FINISH_MS` 这类超时结算常量

### Requirement: 基地被摧毁 SHALL 结束战斗，胜者为摧毁者所在阵营

SHALL 在死亡对象的 NPC 子类型为基地（C++ `eNPCChild_BUILD_Base`，
即 `npcCate == 3 && npcCateChild == 11`）时结束战斗，胜者 SHALL 为摧毁者所在阵营；
且能在地图的基地索引里反查到 pathId（C++ `CheckObjIdIsBaseBuild`，`SSCfgMgrExt.cpp:633-652`）
且 `pathId > 0` 时才触发。

子类型判据 SHALL 取自 NPC 配置（`npcCate` / `npcCateChild`），SHALL NOT 硬编码 objTypeId：
21002 的 `npcCate` 同为 3 但子类型是 12（商店），只判 `npcCate == 3` 会误判。

#### Scenario: 基地被推掉
- **WHEN** 阵营 2 的单位摧毁了阵营 1 的基地建筑
- **THEN** 战斗 SHALL 进入 `FINISHED`
- **AND** 胜者 SHALL 为阵营 2

#### Scenario: 非基地建筑被摧毁不结束
- **WHEN** 被摧毁的是炮塔 / 兵营等非基地建筑
- **THEN** 战斗 SHALL NOT 因此结束

### Requirement: 全员离线 SHALL 先经过保护时间再结束，且无胜者

全员离线时 SHALL 先经过保护时间再结束战斗，且无胜者；
对齐 `SSBattle.cpp:465-487`：全员离线时记录 `protectDeadline = now + finishProtectMs`；
期间有人回来则清零；超过 deadline 才结束，胜者为 0。

保护时长 SHALL 可配置（`lastwar.battle.finish-protect-ms`），默认 6000
（C++ `conf/SSKernel/SSKernelCfg.xml:17` 的线上生效值；`SSWorkThreadMgr.cpp:24` 的 60000
只是该配置文件加载失败时的兜底），非法值回退默认并 warn。

离线检查 SHALL 带 10s 节流（对齐 C++ `CheckPlayTimeout` 的 `MaxBattleTimeout=10_000`，
`SSBattle.cpp:442`）：心跳每 1s 一次，但全员离线判定每 10s 才做一次。

#### Scenario: 保护期内不结束
- **WHEN** 全员离线且尚未超过保护时长
- **THEN** SHALL NOT 结束

#### Scenario: 超过保护时长结束
- **WHEN** 全员离线且已超过保护时长
- **THEN** SHALL 结束，胜者 SHALL 为 0

### Requirement: 一方全部英雄死亡 SHALL NOT 结束战斗

C++ 没有"全灭即结束"（英雄死亡后走复活链路）。战斗 SHALL NOT 因为某一方英雄全部死亡而结束，
`BattleService` 中 SHALL NOT 存在 `determineWinnerTeamIfAny` 这类全灭判定。

#### Scenario: 一方全灭
- **WHEN** 阵营 1 的英雄全部 HP<=0，且没有基地被摧毁、无人离线超保护窗
- **THEN** SHALL NOT 触发战斗结束

### Requirement: 结算报文 SHALL 对齐 C++ 的 Finish 广播

`GSToGC.BattleFinish.bulidguid` SHALL 是**败方基地的 objGUID**
（C++ `SSBattle_MsgPoster.cpp:84-90`），SHALL NOT 是 battleId。

结束 SHALL 额外广播 `GSToGC.BroadcastBatteleRes`（MsgId 57 `BroadCurBattleResult`）战绩，
每个座位一条 resinfo，字段对齐 `PostMsgToGC_BattleResultHeroInfo`
（`SSBattle_MsgPoster.cpp:283-310`）：nickname / camp / level / objguid / kills /
deadTimes / assist / totalCp / lastHit / heroId。

#### Scenario: 结束时下发战绩
- **WHEN** 战斗结束
- **THEN** SHALL 广播 `BroadcastBatteleRes`，resinfo 条数等于参战座位数
- **AND** `BattleFinish.bulidguid` SHALL 为败方基地的 objGUID

### Requirement: GM / 客户端快速结束 SHALL 从网络入口可达
系统 SHALL 处理来自客户端的快速结束请求，并 SHALL 把它路由到战斗线程中已有的快速结束处理。

#### Scenario: Gate 入口转发快速结束
- **WHEN** 收到封装了快速结束请求的 Gate 转发消息
- **THEN** SHALL 解析出发起者身份并提交到其所属战斗
- **AND** 身份不可解析时 SHALL 忽略并记 warn

#### Scenario: 战斗线程分发到快速结束处理
- **WHEN** 战斗线程收到该消息
- **THEN** SHALL 调用快速结束处理（胜方 = 发起者英雄阵营）
- **AND** SHALL NOT 落入未处理分支

#### Scenario: 未识别的消息不影响其它路由
- **WHEN** 收到其它战斗消息
- **THEN** 路由 SHALL 保持既有行为不变


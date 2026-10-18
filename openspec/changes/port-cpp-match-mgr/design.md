## Context

当前 `central-server` 有两套并存且互不相干的匹配实现。

**在用的 `MatchmakingService`（半成品）**：收到 8280 后把玩家写入 `waitingPlayers` / `nsidToPlayerMap`，打一条 `created match team` 日志，然后 `sendAskRet(gateCtx, nsid, 8280, 0)`。四个 handler 之外没有任何匹配器、没有 `Update`、没有开局路径。客户端点「人机对战」后停在原地，实测 4 秒内重复发 43 次 8280。

**未接线的 `BattleMatchManager`（Java 自研）**：`requestMatch` / `tryMatch` / `matchSolo` / `matchTeam` / `matchCustom` / `createMatchResult`，功能完整但从没有任何调用方。

C++ 原件（`CentralServer/CSBattleMgr/BattleMatcher/`，合计 751 行）的结构：

`@cpp
class CCSMatchMgr {
    map<UINT32, ICSMatchList*> mAllMatchList[eMatchType_Total];  // 按 VsAI / Nomal / Tianti 分
    map<UINT32, CCSMatchTeam*> mAllTeamMap;
    // UserCreateTeam / UserAddTeam / UserRemoveTeam / IsUserTeamInMatch
    // TeamStartMatch / TeamStopMatch / TeamAddInvitePlayer
    void Update(int64_t tUTCMilsec, int64_t tTickSpan);           // 主循环驱动
};

class ICSMatchList {
    virtual bool AddOneTeam(CCSMatchTeam*) = 0;
    virtual bool RemoveOneTeam(CCSMatchTeam*) = 0;
    virtual void Update() = 0;
    SMapLogicCfg* mMapLogicCfg;
};

class CCSMatchTeam {
    // mTeamId 静态自增、mVPlayer、mMatchType、mMapId、mInMatch、mStopedPlayer、mStartTime
    // AddOneUser / RemoveOneUser / Dissolve / Switch(bool) / Stop / PushDataOnlinePlayer
    // GetLeader() = mVPlayer[0]；IsCanMatch() = !mInMatch && mStopedPlayer.empty()
};
`@

约束：
- 本项目最终目标是**移植 C++ 原始服务器逻辑**，「与原件语义一致」优先于「实现更快」。
- proto 数值不可改（客户端已出包）。
- 不改动客户端。
- 服务器间消息按已建立的 `MessagePeer` 约定分发（见 capability `message-peer-routing`）。

## Goals / Non-Goals

**Goals:**
- 把 C++ 的 `CCSMatchMgr` / `ICSMatchList` / `CMatchList_VsAI` / `CMatchList_Nomal` / `CCSMatchTeam` 按阶段移植到 Java。
- 使「点人机对战」能走完 8280 → 222/223 → 8284 → 匹配 → CreateBattle(16500) → SS → `AskEnterBattle`(16386) 的完整链路。
- 队伍生命周期的 222 / 223 / 224 下发与 C++ `AddOneUser` / `RemoveOneUser` / `Dissolve` / `Switch` 逐字段对齐。
- 删除 Java 自研的 `BattleMatchManager`，避免两套语义长期并存。

**Non-Goals:**
- 不移植 `CMatchList_Tianti`（仅 12 行且天梯需积分系统）。
- 不移植 `TeamAddInvitePlayer`（邀请组队，依赖好友/房间系统）。
- 不移植 `CSCfgMgr` 的其它几十种配置（NPC / Hero / Goods / Shop / Skill* 等）——它们与匹配无关；匹配唯一依赖的 `SMapLogicCfg` 及其 XML 加载已在阶段 1 **完整移植**（见决策 3）。
- 不改动 SS 侧战斗逻辑（阶段 5 只做接线，`CreateBattleHandler` 已存在）。
- 不涉及客户端修改。

## Decisions

**决策 1：按 C++ 移植（方案 B），不把 `MatchmakingService` 接到 `BattleMatchManager`（方案 A）。**

理由：`BattleMatchManager` 不是 C++ 的移植——它的分类维度是 `matchSolo` / `matchTeam` / `matchCustom`，而 C++ 是按 `EBattleMatchType`（`VsAI` / `Nomal` / `Tianti`）；它没有 `Update()` 驱动，也没有 `aiRobots` 补位。接它进主链路等于先固化自研语义，将来对齐原件时要推翻重做，与项目目标相悖。
备选方案 A 被否决：短期改动小，但长期是负资产。

**决策 2：分六个阶段推进，每阶段独立编译与测试。**

理由：751 行 C++ 一次性移植风险过高，且阶段 5 依赖 SS 侧联动。分阶段让阶段 1~4（纯移植）各自闭环验证，阶段 5 才进入跨服务联调。并入的 `send-notify-match-team-info` 正好落在阶段 1。

**决策 3：完整移植 `SMapLogicCfg` 与 `LoadMapLogicCfg()`，不做最小映射。**

C++ 的结构与加载方式已核查清楚（此前误判为「需要最小映射」，实际原件很完整）：

- 结构定义在 `CommonCPlus/Include/FBAll_Const.h:2166`（该头文件实为第一方的游戏配置结构，非第三方库）：

```cpp
struct SMapLogicCfg {
    UINT32 MapId;
    string MapName;
    UINT32 MapPic;
    UINT32 SeatCount;      // 最大玩家数
    vector<UINT32> PlayerModel;  // 玩家模式：3v3 2v4 1v5 5v5
};
```

- 加载函数 `CCSCfgMgr::LoadMapLogicCfg()`（`CSCfgMgr.cpp:429`）读 XML 文件 `./CSBattleMgr/MapLoadCfg.xml`（实际位于 `conf/CSBattleMgr/MapLoadCfg.xml`），取 `<MapLoadCfg>` 下各 `<info>` 的 `MapID` / `NameCn` / `ShowPic` / `PlayerNum` / `PlayerMode`，并断言 `SeatCount == sum(PlayerModel)`。
- `PlayerMode` 是形如 `"3V3"` 的字符串，由 `CFunction::SplitInt`（`FBAll_Const.h:2857`）解析为 `[3, 3]`——规则是扫描字符串、跳过非数字字符、对每段连续数字取 `atoi`。
- Java 侧**完全没有**该配置（全仓库无 `MapLoadCfg` / `MapLogicCfg` / `SeatCount` / `PlayerModel`），需连同配置文件一并移植。

理由：本项目的目标是完整移植 C++ 逻辑，任何「先建最小映射」的捷径都会留下与原件不一致的实现、后续仍需返工。`SMapLogicCfg` 的消费者只有匹配子系统（`CMatchTeam.h` / `IMatchList.h` / `CMatchList_Nomal.cpp` / `CMatchList_VsAI.cpp`），边界清晰、规模很小（结构 6 字段 + 加载约 40 行 + SplitInt 约 25 行 + 一个 XML 数据文件），因此**并入本 change 阶段 1 完整移植**，不单独开 proposal。

**决策 4：`Update` 用虚拟线程定时调度驱动。**

理由：C++ 的 `CCSMatchMgr::Update` 由主循环按 tick 调用；Java 侧没有等效主循环，但项目已有 `vt-scheduler-*` 虚拟线程调度先例（如 `scene-server` 的 heartbeat worker）。定时调度周期驱动 `Update` 语义等价。

**决策 5：阶段 6 删除 `BattleMatchManager` 及其 model，而不是保留。**

理由：它的分类维度与移植版不兼容，留着会让人误以为有两条可用路径；且它当前没有任何调用方，删除不产生功能影响。需同步清理 `BattleManager` 中的 `matchManager` 字段与 import。

**决策 6：并入 `send-notify-match-team-info`，不单独实施。**

理由：222/223 本来就是 `CCSMatchTeam::AddOneUser` 的一部分。若先按现有 `MatchmakingService` 单独补 222/223，等移植 `CCSMatchTeam` 时会重复建模并返工。该 change 归档，其范围并入本 change 阶段 1。

## Risks / Trade-offs

- 【风险】Java 侧无 `MapLoadCfg.xml`，需连同配置文件与 XML 解析一并移植 → **缓解**：直接移植 `conf/CSBattleMgr/MapLoadCfg.xml`（当前 3 个地图：1001 / 1002 / 1000，均为 `PlayerNum=6` / `PlayerMode=3V3`），用 Java XML 解析替代 boost `property_tree`；单测覆盖 `SplitInt` 解析（含 `3V3` → `[3,3]`）与 `SeatCount == sum(PlayerModel)` 断言。
- 【风险】`CSCfgMgr` 还有几十种其它配置（NPC / Hero / Goods / Shop / Skill* 等），本次不移植 → **缓解**：它们与匹配无关，本 change 只移植匹配真正依赖的 `SMapLogicCfg`；将来需要时另开 proposal。
- 【风险】阶段 5 跨服务联调链路长，任一环不通都无法进战斗 → **缓解**：阶段 1~4 先单测闭环，阶段 5 用日志逐级确认（8280 → 222/223 → 8284 → CreateBattle → BattleBaseInfo(8) → AskEnterBattle）。
- 【风险】删除 `BattleMatchManager` 时若有隐藏引用未清理会编译失败 → **缓解**：已知引用仅 `BattleManager:4,43`，删除后全量编译验证。
- 【风险】`MatchmakingService` 改造期间新旧两套并存导致行为不一致 → **缓解**：阶段 4 完成后一次性切换调用方，切换前 `waitingPlayers` 仍保留但标注废弃。
- 【权衡】移植版与 C++ 强绑定，将来改匹配规则需同步改两处 → 接受：这是移植项目的既有代价，可对照性比灵活性更重要。

## Migration Plan

1. 阶段 1：完整移植 `SMapLogicCfg` + `LoadMapLogicCfg()`（含 `MapLoadCfg.xml` 数据文件与 `SplitInt`），再移植 `CCSMatchTeam` 与 222/223/224 下发（含单测）。
2. 阶段 2：`ICSMatchList` + `CMatchList_VsAI`。
3. 阶段 3：`CMatchList_Nomal`（含 aiRobots）。
4. 阶段 4：`CCSMatchMgr` + Update 调度；`MatchmakingService` 切换为调用移植版。
5. 阶段 5：`OnBattleMached` → `CreateBattle`(16500) → SS；实连验证。
6. 阶段 6：删除 `BattleMatchManager` 与 `match/model/`，清理 `BattleManager` 引用；全量编译。

回滚：每阶段独立提交，可逐阶段 revert；阶段 6 为纯删减，回滚成本低。

## Open Questions

- `CSCfgMgr` 的其余几十种配置（NPC / Hero / Goods / Shop / Skill* 等）何时移植？本 change 只移植匹配依赖的 `SMapLogicCfg`，其余与匹配无关。
- `CMatchList_Nomal` 的 `aiRobots` 需要哪些机器人数据？Java 侧 `robot-client` 是否可作为数据源？
- `CMatchList_Tianti` 是否在本项目范围内（需积分/段位系统）？
- `NotifyOneMatchNeedOne`(230) 与客户端回 `NotifyOneMatchNeedOneRet`(8288) 是否在普通匹配流程中实现？（C++ 存在于 `CMatchList_Nomal.cpp:180`）
- `TeamAddInvitePlayer`（邀请组队）与房间系统（8260/8264）的关系，是否属于本项目范围？
- 文档 `36b-玩家生命周期时序图.md` 提到的 `NotifyBattleMatherCount`(130) 在 C++ 源码中不存在（grep 无命中），是否需实现？

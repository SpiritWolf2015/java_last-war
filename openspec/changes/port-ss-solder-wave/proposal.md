## Why

联调（2026-10-27 20:11，battleId=1793103034115，mapId=1001）：野怪刷出来了、建筑也有了，**但地图上一个小兵都没有**。
全日志 grep `soldier` = 0 条 —— 不是视野问题，是**兵线小兵这一路根本没移植**。

C++ `CSSBattle::OnAllNPCFunc`（`SSBattle.cpp:571-586`）有三路：

```cpp
if (GetSSFuncSwitch().solderSwitch)  OnBornNPCFunc(t);       // 兵线小兵  <- Java 缺这一路
if (GetSSFuncSwitch().altarSwitch)   DoAltarBornMonster(t);  // 祭坛兵
if (GetSSFuncSwitch().monsterSwitch) CheckWildMonsterBorn(t);// 野怪
```

Java `BattleSpawnSystem#tick`（:64-67）只有 WILD_BORN / GUIDE_BORN / ALTAR_BORN 三路，没有 SOLDIER_BORN。

顺带澄清一个易错点：**祭坛兵在 C++ 里同样必须玩家上报（16397）才有**，不是服务器自动刷 ——
`DoAltarBornMonster` 遍历的 `m_cpAltarSev` 只由 `StrawSolder`/`ReportStrawSolder` 写入（`SSAltarSev.cpp:190-213`）。
本局没有 16397 上报，所以祭坛兵为 0 是**正确行为**，不是缺陷。用户看到的"没有小兵"缺的是兵线小兵。

兵线出兵原件 `OnBornNPCFunc`（`SSBattle_Func.cpp:74-173`）：

- 闸门 `SSSolderSev::CheckBornSolder`（`SSSolderSev.cpp:12-19`），CD 初值来自 `eDelay_Solder`（`SSBattle_Func.cpp:229-231`）
- 取 `GetSSSolderSearPathPointCfg`（兵线点 + 阵营，源 `SS_SoldierWaypoints.xml`）与 `GetSSSolderBornInfoCfg`（源 `SS_MapBaseConfig.xml`）
- 兵种选择（:114-124）：`times % charSolderBornTimes == 0` → 工程车；超级兵状态 → `superSolderIdx[pos]`；否则 `solderIdxCfg[pos]`
- `AddNPC(...)` + `SetOccupyPath(path.vecPoint)`；推进 `pos++`，`pos >= totalSolderCfg` 时 CD 改 `solderTimeSpaceCfg`、`pos` 归零、`times++`，否则 CD 改 `everyTimeSpace`

配置字段映射（`SMapSolderInfoCfg`，`FBAll_Const.h:3270-3305`，读取 `SSCfgMgrExt.cpp:202-270`）：
`WayID→pathId`、`BaseID→baseBuildIdxCfg`、`BatmanTotal→totalSolderCfg`、`BatchBatmanInterval→solderTimeSpaceCfg`、
`SingleBatmanInterval→everyTimeSpace`、`SiegeVehicles→charSolderBornTimes`、`BatmanID→solderIdxCfg[]`、
`SiegeVehiclesID→chariotSolderIdx`、`SuperBatmanID→superSolderIdx[]`、`BatmanOrientation→bornDirCfg`、`SoliderBornPoint→bornPosCfg`。
首兵延迟 `BatmanDelay` 在 `SS_DelayConfig.xml`（map1001 = 15000ms）。

Java 现状：全仓 grep `BatmanID|SuperBatman|SiegeVehicles|SoliderBornPoint|BatmanTotal|SingleBatmanInterval|BatchBatmanInterval` **0 命中** —— 兵线配置从未接入。
`MapBaseConfigManager`（本次早些时候为基地判定新增）只解了 `WayID` + `BaseID`；`AltarBornNpcConfigManager` 已按 (mapId,wayId) 存了 `SS_SoldierWaypoints.xml` 但没有 getter、也没解 Camp。

## What Changes

- `MapBaseConfigManager`（已是 `@Component`，扩展不新建单例）：新增兵线出生配置记录与 `getSolderBornCfg(mapId, pathId)` / `listSolderBornCfg(mapId)`，在 `loadDefaults()` 里补解上表 11 个字段（现有 baseIdByPathByMap 不动）
- `AltarBornNpcConfigManager`：解析 `Camp`，新增 `getPathPoints(mapId, wayId)`、`getPathCamp(mapId, wayId)`、`getFirstSolderBornDelayMillis(mapId)`（读 `SS_DelayConfig.xml` 的 `BatmanDelay`）
- `BattleSpawnSystem`：新增 SOLDIER_BORN 一路（CD 闸门 → 遍历兵线 → 选兵种 → 创建 NPC → 沿路巡线 → 推进 pos/times/CD），`tick()` 增加该 stage；复用现有 `spawnAltarBornNpc` 骨架与 `session.notifyBornSoler(...)`
- `BattleSession`：按现有模式注入 `MapBaseConfigManager`，战斗初始化处调一次 `spawnSystem.initSolderBorn(mapId)`
- 超级兵状态复用现有 `superSolderStates` / `setAltarBrokenAboutSuperSolder`，补 `isSuperSolderUnlocked`（C++ 要求打爆该兵线全部祭坛才置位，`SSSolderSev.cpp:28-73`）
- 本轮**不引入 `solderSwitch` 门控**：现有三路也都不查开关，门控由 `port-ss-func-switch-gate` 统一处理

验证口径：开局 15s（BatmanDelay）后应看到每 1s 一只、每 4 只一轮、轮间 30s 的小兵，沿 map1001 的 WayID 1/2/3/4 推进；日志出现 born-solder / notifyBornSoler。

## Capabilities

### New Capabilities

- `battle-solder-wave`：按 `SS_MapBaseConfig` + `SS_SoldierWaypoints` 驱动的兵线小兵出生与巡线（对齐 C++ `OnBornNPCFunc` / `SSSolderSev`）

### Modified Capabilities

（无）

## Impact

- 改 `config/MapBaseConfigManager.java`、`config/AltarBornNpcConfigManager.java`、`battle/system/BattleSpawnSystem.java`、`battle/manager/BattleSession.java`
- 风险：新增一路出兵会让单位数显著上升（每轮 4 只 × 多条兵线 × 两阵营），需关注 tick 与广播压力；先按 C++ 节奏（1s/只、30s/轮）落地
- 回归：`mvn -pl scene-server test` + 全量 `mvn test`；再 Unity 实测小兵出现并沿兵线推进

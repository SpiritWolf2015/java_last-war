## Why

静态建筑与祭坛兵接入生产流程（`port-ss-static-building-spawn`）后，出兵会变成**无条件**：
`BattleSpawnSystem#tick`（:63-67）三路 stage 全部直接跑，没有任何开关。

C++ 原件是有门控的。`CSSBattle::OnAllNPCFunc`（`SSBattle.cpp:571-587`）三路各自独立判断：

```cpp
if (GetSSFuncSwitch().solderSwitch)  OnBornNPCFunc(t);        // :573-575
if (GetSSFuncSwitch().altarSwitch)   DoAltarBornMonster(t);   // :577-579
if (GetSSFuncSwitch().monsterSwitch) CheckWildMonsterBorn(t); // :581-583
```

外层还有一道总闸 `m_bIsCanRushNpc`（`SSBattle.cpp:537-551`）：进入 Playing 后，
当 `t - m_tBattleStateTime >= GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)` 才置位，
置位前 `OnAllNPCFunc` 整个不被调用；置位同时 `m_BattleRushNpcTime = t + GetUICInitSpanTime()`。

开关结构 `SSFuncSwitch`（`SSCfgMgr.h:36-57`）：`logSwitch / gmSwitch / solderSwitch / monsterSwitch /
altarSwitch / logRefreshTime`，构造 `clear()` **全 0**，即 SS 进程内默认**全关**，
必须等 CS 推 `CSToSS.SSGameFuncSwitch`（16426，`CSToSS.proto:65-74`）才打开
（SS 接收：`SSCfgMgr.cpp:1347-1361`，逐字段 >0 转 bool；CS 发送：`CSBattleMgr.cpp:561-573`，
值取自 `./CSConfig/CSGlobalCfg.cfg`，线上实测三路全 1）。

Java 现状与差距：

| 项 | C++ | Java |
|---|---|---|
| 三路开关 | gate 住三路出兵函数 | `NotifySSGameSwitchHandler` 只存 6 个 volatile int，**三路无 getter、零消费方** |
| 总闸 | `m_bIsCanRushNpc` + 首兵延迟 | `BattleSpawnSystem#tick` 无条件；`battleRushNpcUnlocked` 只服务于 `BattleDelayTime`/`BattleSpanTime` 下发 |
| 首兵延迟 | `eDelay_Solder` 配置 | `setBattleRushDelayMillis` 无调用方 → `battleRushDelayMillis` 恒 0 → 开局即 unlocked |
| 开关载体 | `CSSCfgMgr` 单例 | 字段活在 handler 实例上，无 manager、无默认全关语义 |
| CS 侧发送 | 六字段来自配置文件 | `CsCfgFanoutService#sendGameLogSwitch`（:229-234）**只 setMsgid，其余全空** |

**D5 是本次最容易踩的坑**：若只改 SS 侧门控而不动 CS 发送端，下发的三路开关恒为 0，
按 C++ 语义等于**线上出兵全关死**——正好与本 change 想解决的问题相反。两侧必须同批改。

## What Changes

- 新增 `SceneFunctionSwitchManager`（`@Component`，`scene-server/.../config/`）：字段对齐 `SSFuncSwitch`，
  **默认全 0（关）**，提供 `update(SSGameFuncSwitch)` 与 `isSolderEnabled()/isAltarEnabled()/isMonsterEnabled()`
  （及 log/gm/refreshTime），作为唯一来源（遵循「禁止手写进程级单例」：进程级配置走容器 bean）
- `NotifySSGameSwitchHandler` 薄转发：注入该 manager，`handle()` 只做写入 + 日志，字段下沉，不再自持状态
- `BattleSpawnSystem#tick` 三路分别 gate：`solderSwitch → GUIDE_BORN`、`altarSwitch → ALTAR_BORN`、
  `monsterSwitch → WILD_BORN`（映射依据 `BattleMapNpcManager.java:31-36`）；开关经 `BattleSession` 注入
- 同批补齐总闸：`BattleSession#processSpawnTick` 增加 `battleRushNpcUnlocked` 门控，
  并把 `battleRushDelayMillis` 接到已加载的 `CSBattleMgr/MapConfig/SS_DelayConfig.xml`（对应 `eDelay_Solder`）
- `central-server#CsCfgFanoutService#sendGameLogSwitch` 补齐六个字段（至少三路 = 1，
  对齐 `CSGlobalCfg.cfg` 的线上取值；Java 无该配置源，新增配置属性默认 1）
- **【待确认】** Java 是否存在独立于引导战的兵线小兵系统：`BattleMapNpcManager.java:31` / `:519-527` 把
  C++ `OnBornNPCFunc` 直接映射为 `processGuideBornSoldier`，疑似缺 `SSSolderSev` 兵线系统。
  这决定 `solderSwitch` 该 gate 哪一路；实施前先确认，避免 gate 错对象

## Capabilities

### New Capabilities

- `battle-spawn-func-switch`：战斗出生（兵线/祭坛兵/野怪）的三路功能开关与总闸，
  默认全关、由 CS 下发打开，对齐 C++ `SSFuncSwitch` + `m_bIsCanRushNpc`

### Modified Capabilities

（无）

## Impact

- 新增 `scene-server/.../config/SceneFunctionSwitchManager.java`；
  改 `handler/NotifySSGameSwitchHandler.java`、`battle/system/BattleSpawnSystem.java`、`battle/manager/BattleSession.java`；
  改 `central-server/.../config/cs/CsCfgFanoutService.java`
- **行为风险（最高）**：CS 侧未同步补齐字段时，门控一旦生效会把出兵全关。
  因此实施顺序必须是「CS 发送端 + SS manager + 三路 gate」同批，并在联调前用日志确认三路收到 1
- 回归：`mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
  + `BattleSessionRuntimeTest`、`BattleLifecycleCoordinatorTest`，再全量 `mvn test`
- 联调验收：默认（CS 下发三路 1）出兵正常；把某路置 0 后该路不出、其余两路不受影响

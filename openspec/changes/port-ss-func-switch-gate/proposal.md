## Why

静态建筑与祭坛兵接入生产流程后，SS 侧出生逻辑变成**无条件**：
`BattleSpawnSystem.tick`（`:127-131`）四路 stage 全部直接跑，没有开关；
`BattleSession.processSpawnTick`（`:2356`）也只是薄转发，没有总闸门控。
C++ 原件是有门控的。

C++ 原件根：`C:/lastWar/Server_2015021/cpp_lastwar/`（只读）。

- `SceneServer/SSBattleMgr/SSBattle.cpp:585-600` 的 `CSSBattle::OnAllNPCFunc`：
  三路独立 if、无 else、无短路 —— `solderSwitch → OnBornNPCFunc`、
  `altarSwitch → DoAltarBornMonster`、`monsterSwitch → CheckWildMonsterBorn`。
- `SceneServer/SSBattleMgr/SSBattle.cpp:548-562` 总闸 `m_bIsCanRushNpc`：
  进入 Playing 后 `t - m_tBattleStateTime >= GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)`
  才置位，置位前 `OnAllNPCFunc` 整个不被调用；置位同时
  `m_BattleRushNpcTime = t + GetUICInitSpanTime()`（`SSWorkThreadMgr.h:87`）。
- `SceneServer/SSBattleMgr/SSCfgMgr.h:38-57` 的 `SSFuncSwitch`：6 字段，
  构造 `clear()` 全 0（默认全关），必须等 CS 推 `CSToSS.SSGameFuncSwitch`
  （16426，`common/src/main/proto/CSToSS.proto:70-79`）才打开。
  SS 接收 `SceneServer/SSBattleMgr/SSCfgMgr.cpp:1678-1688`（逐字段 >0 转 bool）；
  CS 发送 `CentralServer/CSBattleMgr/CSBattleMgr.cpp:688-698`
  （值取自 `conf/CSConfig/CSGlobalCfg.cfg`：线上实测 `SS_log_switch=1`、
  `SS_log_refshtime=120000`、`SS_GM_switch=1`、三路 born switch 全 1）。
- `SceneServer/SSBattleMgr/SSBattle_Func.cpp:74` 的 `OnBornNPCFunc` =
  `m_SolderSev->CheckBornSolder(...)`，即**常规兵线小兵**，不是引导战出兵。

### 2026-11-26 重定性（开工前全库实测）

本 change 原产物是 2026-10-27 的旧快照，与当前代码有三处不符，SHALL 按实测订正：

1. `setBattleRushDelayMillis` **已有调用方**：
   `CommonWildMonsterConfigManager.java:63` 用 `WildMonsterDelayCfg.batmanDelayMillis()` 写入；
   `BattleSession.refreshBattleRushTimingState`（`:1419-1433`）已实现时间判据，
   并在 `:1460-1471` 下发 `BattleSpanTime`。原 tasks 3.1/3.2「零调用方 / 恒 0」不成立。
2. `BattleSpawnSystem.tick` 由三路变为**四路**：`port-ss-solder-wave` 新增
   `SOLDIER_BORN` stage（`SolderBornTickAction` / `initSolderBorn` / `SolderBornCfg` /
   `solderFirstBornDelayMillis`），Java 已有独立于引导战的常规兵线小兵系统。
   **【待确认 2.1 裁定】**：`solderSwitch → SOLDIER_BORN`；`GUIDE_BORN`
   （引导战按 step 出兵，对齐 C++ `AddGuideNpc`）保持无条件，不受三路开关 gate。
3. 原 What Changes 写「新增 `SceneFunctionSwitchManager`（`@Component`）」**违反去 Spring Boot
   目标态**（CODEBUDDY.md：SHALL NOT 新增 Spring 容器注解），改为编译期 DI 图装配
   （`ProcessSingletonSeed` → `ProcessSingletonModule` → `BattleSessionModule` →
   `BattleAssembler` → `BattleSpawnSystem`）。

真实剩余缺口：

| 项 | C++ | Java 现状（实测） |
|---|---|---|
| 三路开关 | gate 住三路出生函数 | `NotifySSGameSwitchHandler` 自持 6 个 int，三路无 getter、零消费方 |
| 总闸 | `m_bIsCanRushNpc` gate 住整个 `OnAllNPCFunc` | `processSpawnTick`（`:2356`）无门控 |
| 首兵延迟 | `eDelay_Solder` | `refreshBattleRushTimingState` 已实现；`BattleSpawnSystem` 另有 `solderFirstBornDelayMillis` 兵线 CD |
| 开关载体 | `CSSCfgMgr` 进程级单例 | 字段活在 handler 实例上，无 manager、无默认全关语义 |
| CS 发送 | 六字段来自 `CSGlobalCfg.cfg` | `CsCfgFanoutService#sendGameLogSwitch`（`:260-265`）**只 setMsgid，其余全空** |

**D5 是本次最容易踩的坑**：若只改 SS 侧门控而不动 CS 发送端，下发的三路开关恒为 0，
按 C++ 语义等于**线上出兵全关死**——正好与本 change 想解决的问题相反。两侧必须同批改。

## What Changes

- 新增 `SceneFunctionSwitchManager`（`implements InBattleDao`，`scene-server/.../config/`）：
  字段对齐 `SSFuncSwitch`，**默认全 0（关）**，提供 `update(SSGameFuncSwitch)` 与
  `isSolderEnabled()/isAltarEnabled()/isMonsterEnabled()`（及 log/gm/refreshTime），
  作为唯一来源；由 `SceneRuntimeBootstrap` 显式构造一次，经 `ProcessSingletonSeed` 进编译期
  DI 图，`ProcessSingletonModule` 以 `@Provides @Singleton` 提供，SHALL NOT 用 `@Component`
  / `getInstance()` / 容器反查。
- `NotifySSGameSwitchHandler` 薄转发：注入该 manager，`handle()` 只做 `update(msg)` + 日志，
  6 个字段下沉，不再自持状态。
- `BattleSpawnSystem#tick` 三路按开关分别 gate：`WILD_BORN ← monsterSwitch`、
  `ALTAR_BORN ← altarSwitch`、`SOLDIER_BORN ← solderSwitch`；`GUIDE_BORN` 保持无条件。
  开关经 `BattleSessionModule.provideBattleSession` → `BattleAssembler` 构造器注入
  （战斗级对象依赖进程级单例，方向单向）。
- 总闸落在 `BattleSpawnSystem#tick`：`spawnWindowUnlockAtMillis > 0 && nowMillis <
  spawnWindowUnlockAtMillis` 时四路 stage 一并不执行，对齐 C++
  `if (m_bIsCanRushNpc) OnAllNPCFunc(t)`；解锁时刻由既有 `initSolderBorn` 复用首兵延迟写入。
  实证订正：`BattleSession.battleRushNpcUnlocked` 仅在 startBattle / 重连快照刷新（直接判定会
  永久关死出兵），且 `BattleSession.java` 是 DI 构造点、改动会触发增量契约门禁，故本轮零改动；
  `refreshBattleRushTimingState` 与 `setBattleRushDelayMillis` 调用方不改。
- **【待确认 3.3 裁定】**：Java 全库无 `GetUICInitSpanTime()` 等价配置；C++ 该量是进程级
  UI 初始化补偿，`BattleSpanTime` 已下发 `battleRushNpcTimeMillis`（= 解锁时刻）作为客户端
  「战斗已进行时长」起点。登记为**有意偏差 +【待确认】**，SHALL NOT 硬造配置或常量。
- 同批补齐 CS 发送端：`CsCfgFanoutService#sendGameLogSwitch` 补齐六字段，值对齐
  `CSGlobalCfg.cfg` 线上取值（三路=1、log=1、gm=1、refreshTime=120000）。
- 补门控单测与 CS 契约测试，锁定「默认全关不出兵 / 单独关一路不影响其它 / 六字段齐备」。

## Capabilities

### New Capabilities

- `battle-spawn-func-switch`：SS 侧出生三路开关、进程级唯一载体、总闸门控与 CS 下发端的
  跨模块一致性契约。

### Modified Capabilities

（无。既有 `battle-spawn-solder-wave` / 静态建筑 spawn 相关 spec 只描述出生逻辑本身，
不约束开关门控。）

## Impact

- `scene-server`：`SceneFunctionSwitchManager`（新增）、`NotifySSGameSwitchHandler`、
  `BattleSpawnSystem`、`BattleAssembler`、`BattleSessionModule`、`ProcessSingletonSeed`、
  `ProcessSingletonModule`、`SceneRuntimeBootstrap`、`SceneHandlerConfiguration`。
- `central-server`：`CsCfgFanoutService#sendGameLogSwitch`。
- 新增门禁测试与 CS 契约测试；不改 proto、不改 C++/Unity 原件。
- 行为影响：SS 未收到 16426 时三路默认全关（对齐 C++ `SSFuncSwitch::clear()`）；
  CS 同批下发全 1 后线上行为不变。若只改 SS 不改 CS 会把出兵全关死，故两侧同批。
- 不涉及 Spring 容器注解；新增 `SceneFunctionSwitchManager implements InBattleDao`，
  由 `check_di_contract_coverage.py` 覆盖率门禁与 `SceneServerLayerContractTest` 双重校验。
- 回归：`mvn -pl scene-server test`、全量 `mvn clean test`、`check_all.py`、
  `openspec validate --changes`。

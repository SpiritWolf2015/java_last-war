# 09-出兵系统-SS功能开关与出生Tick门控

> 本文是 `details` 下的模块级深挖笔记，聚焦 **C++ `SSFuncSwitch` 六字段开关 + `m_bIsCanRushNpc` 总闸**如何移植到 Java 出生 tick 门控，以及「三路独立 gate / 总闸 / 兵线 CD」三层节奏为什么不能合并。
> C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`；C++ 行号 2026-11-26 经 ss 专用检索脚本实测（`SCANNED FILES` 非空，`OnAllNPCFunc|m_bIsCanRushNpc` 命中 9 处）。
> 对应 openspec change `port-ss-func-switch-gate`（**已实施、活动待归档**）；对照表 `08-Java迁移代码对照表.md` §33；主文档 `02-C++战斗状态机与Battle生命周期.md` §15。
> doc-syncer 回写前已做实证：`git status --short` 确认改动文件清单、全库 `grep -rn` 确认生产调用点（manager/handler/DI 链/tick gate/CS 六字段/测试构造点）全部存在；doc-syncer **未重跑 mvn**，验证数值按 change 收尾记录登记。

## 1. 背景与范围

### 本文要回答的问题

1. C++ 出生逻辑的「三路开关 + 总闸」两层门禁，入口、判据、边界分别怎么收口？
2. 六字段 `SSFuncSwitch` 从 CS 配置到 SS 消费的完整来源链是什么，默认值为什么是「全关」？
3. Java 侧为什么把总闸落在 `BattleSpawnSystem#tick` 而不是 `BattleSession.processSpawnTick`？
4. `solderSwitch` 到底 gate 哪一路（2.1 裁定）？`GetUICInitSpanTime()` 无 Java 等价量怎么处理（3.3 裁定）？
5. 为什么 CS 发送端必须与 SS 门控同批？

### 本文不覆盖

- 兵线波次算法 / `SSSolderSev`「绝对 UTC + 单一 CD 标量」模型（见 `09-出兵系统-小兵刷新触发与出生点.md`、`02-Battle主循环-兵线小兵出兵与SSSolderSev.md`）；
- 静态建筑 / 祭坛兵刷新链（见 `02-Battle主循环-静态建筑创建与祭坛兵刷新链.md`）；
- guide step 状态机（见 `02-Battle主循环-CSSBattle与CSSGuideBattle子类分派.md`）；
- CS→SS 22 条配置下发的 msgpack 化（见 `01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md`）；
- 战斗内对象 ID / 三域 GUID（见 `02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）。

## 2. 结论摘要

1. C++ `CSSBattle::OnAllNPCFunc` 是**三路独立 if、无 else、无短路**：`solderSwitch → OnBornNPCFunc`、`altarSwitch → DoAltarBornMonster`、`monsterSwitch → CheckWildMonsterBorn`；关闭一路 SHALL NOT 影响其余两路。Java `BattleSpawnSystem#tick` 用三段独立 `if(functionSwitch.isXxxEnabled())` 复刻。
2. 总闸 `m_bIsCanRushNpc` 是**时间判据（不是玩家数）**：进入 Playing 后需 `tUTCMilsec - m_tBattleStateTime >= GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)` 才置位，置位前 `OnAllNPCFunc` 整个不被调用；置位同时 `m_BattleRushNpcTime = tUTCMilsec + GetUICInitSpanTime()`。Java 对应 `if (spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis) return;`——未到解锁时刻**四路 stage 一并**不执行。
3. `SSFuncSwitch` 六字段构造 `clear()`（`memset(this,0,…)`）**默认全关**，必须等 CS 下发 `CSToSS.SSGameFuncSwitch`(16426) 才打开；SS 接收侧逐字段 `>0` 转 bool。**只改 SS 不改 CS 会把线上出兵全关死**（D5，本 change 最容易踩的坑）⇒ 两侧必须同批。
4. Java 开关载体 `SceneFunctionSwitchManager implements InBattleDao` 走**编译期 DI 图装配**（SHALL NOT `@Component` / `getInstance()` / 容器反查）；`NotifySSGameSwitchHandler` 薄转发 `update(msg)` + 日志；生产链只由 `update` 驱动，静态工厂 `allEnabled()` 仅供单测默认装配与历史测试保持「CS 已下发」前提。
5. **关键实证订正**：总闸最终落在非 DI 构造点的 `BattleSpawnSystem#tick`（复用其自身首兵延迟状态），**不在** `BattleSession.processSpawnTick`；`BattleSession.java` 本轮**零改动**。`battleRushNpcUnlocked` 仍只驱动 BattleDelayTime / BattleSpanTime 下行快照。
6. 两条裁定：**2.1** `solderSwitch → SOLDIER_BORN`，`GUIDE_BORN` 保持无条件（引导战独立路径）；**3.3** Java 全库无 `GetUICInitSpanTime()` 等价量，登记为**有意偏差 +【待确认】**，SHALL NOT 硬造配置或常量。
7. **三层节奏 SHALL NOT 合并**：① 总闸 `spawnWindowUnlockAtMillis`（对齐 `m_bIsCanRushNpc`）；② 兵线 CD `solderRushNpcArmed` + `solderNextBornCdMillis`（`processSolderBorn`，对齐 `CheckBornSolder` 第二层节奏）；③ 三路功能开关。是三个不同语义，合并会改变首兵时刻或门控粒度。

## 3. 关键类与职责

| 类 / 成员 | 位置（C++ 绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`；Java 相对 `java_last-war`） | 职责 |
| --- | --- | --- |
| `CSSBattle::OnAllNPCFunc` | `SceneServer/SSBattleMgr/SSBattle.cpp:588`（实测 588-604；change 口径 `:585-600`） | 三路出生分派，三个独立 `if(GetSSFuncSwitch().xxxSwitch)`，无 else / 无短路 |
| `CSSBattle::DoPlayHeartBeat` 尾部 | `SSBattle.cpp:553-568`（实测；change 口径 `:548-562`） | 总闸 `m_bIsCanRushNpc` 时间判据 + 置位 + `if(TRUE==m_bIsCanRushNpc) OnAllNPCFunc(t)` |
| `SSFuncSwitch` | `SceneServer/SSBattleMgr/SSCfgMgr.h:38-55` | 6 字段（log/gm/solder/monster/altar + logRefreshTime），构造 `clear()` 全 0 |
| `CSSCfgMgr::OnMsgFromCS_NotifyGameLogSwitch` | `SSCfgMgr.cpp:1676-1693`（实测；change 口径 `:1678-1688`） | 收 16426，逐字段 `>0` 转 bool 后 `SetSSFuncSwitch(func)` |
| `CCSBattleMgr::PostMsgToSS_NotifyGameLogSwitch` | `CentralServer/CSBattleMgr/CSBattleMgr.cpp:688-699`（实测；change 口径 `:688-698`） | CS 发送端，逐字段 `set_log_witch` / `set_gm_witch` / `set_solderwitch` / `set_monsterwitch` / `set_altarsolderwitch` / `set_logrefshtime` |
| `CSToSS.SSGameFuncSwitch` | `ThirdFunc/ProtoFile/CSToSS.proto:65-74`（实测；change 口径 `:70-79`） | 六字段消息，msgid 16426 默认 `eMsgToSSFromCS_NotifySSGameSwitch` |
| `CSGlobalCfg.cfg` | `conf/CSConfig/CSGlobalCfg.cfg:8-14` | 线上取值：`SS_log_switch=1`、`SS_log_refshtime=120000`、`SS_GM_switch=1`、三路 born switch 全 1 |
| `CSSBattle::OnBornNPCFunc` | `SSBattle_Func.cpp:74-76` | `= m_SolderSev->CheckBornSolder(...)`，即**常规兵线小兵**，不是引导战出兵 |
| `GetUICInitSpanTime()` | `SSWorkThreadMgr.h:87-89`（返回 `m_InitSpanTime`，字段 `:159`，初值 `SSWorkThreadMgr.cpp:27`） | 进程启动到战斗开始的 UI 初始化补偿，用于 `SyncBattleSpanTime` 下发 |
| `SceneFunctionSwitchManager` | `scene-server/.../config/SceneFunctionSwitchManager.java` | **Java 新增**，`implements InBattleDao`，进程级唯一开关载体；6 字段默认全关；`update(SSGameFuncSwitch)` 逐字段 `>0`；`isSolder/Altar/Monster/Log/GmEnabled()` + `getLogRefreshTime()`；静态 `allEnabled()` |
| `NotifySSGameSwitchHandler` | `scene-server/.../handler/NotifySSGameSwitchHandler.java` | **改为薄转发**：注入同一 manager，`handle()` 只做 `update(msg)` + 日志，不自持 6 个字段 |
| `BattleSpawnSystem` | `scene-server/.../battle/system/BattleSpawnSystem.java` | `tick(long)` 承载总闸 + 三路独立 gate + 无条件 `GUIDE_BORN`；`initSolderBorn` 写解锁时刻；`processSolderBorn` 承载兵线 CD |

## 4. 核心函数与调用链

### 4.1 C++ 来源链（配置 → 开关）

```
conf/CSConfig/CSGlobalCfg.cfg (线上: 三路=1 / log=1 / gm=1 / refresh=120000)
  └─ CCSBattleMgr::PostMsgToSS_NotifyGameLogSwitch   CSBattleMgr/CSBattleMgr.cpp:688
       set_log_witch / set_gm_witch / set_solderwitch / set_monsterwitch /
       set_altarsolderwitch / set_logrefshtime        :691-696
  └─ CSToSS.SSGameFuncSwitch (16426)                 CSToSS.proto:65-74
  └─ CSSCfgMgr::OnMsgFromCS_NotifyGameLogSwitch      SSCfgMgr.cpp:1676
       逐字段 >0 转 bool → SetSSFuncSwitch(func)     :1684-1690
  └─ CSSCfgMgr::GetSSFuncSwitch()（进程级单例 SSFuncSwitch，构造 clear() 全 0）
```

### 4.2 C++ 门控主链（每帧 Playing 分支）

```
CSSBattle::OnHeartBeat(tUTCMilsec, tTickSpan)         SSBattle.cpp:162
  └─ DoPlayHeartBeat(...) 尾部                        SSBattle.cpp:~492
       ├─ if (FALSE==m_bIsCanRushNpc &&
       │      t - m_tBattleStateTime >= eDelay_Solder)  :553-556
       │      m_bIsCanRushNpc = TRUE                    :557
       │      m_BattleRushNpcTime = t + GetUICInitSpanTime()  :558
       │      for each user: SyncBattleSpanTime(user)  :559-562
       └─ if (TRUE == m_bIsCanRushNpc)                 :565
              OnAllNPCFunc(tUTCMilsec)                 :567
                 ├─ if (solderSwitch)  OnBornNPCFunc(t)        :590-593  → CheckBornSolder
                 ├─ if (altarSwitch)   DoAltarBornMonster(t)   :594-597
                 └─ if (monsterSwitch) CheckWildMonsterBorn(t) :598-601
```

> **总闸 gate 住整个 `OnAllNPCFunc` 调用**（不是 gate 住其中某一路）。三路开关在 `OnAllNPCFunc` 内部，是第二层粒度。两层是「能不能进这个函数」与「进来后哪几路跑」的关系。

### 4.3 Java 门控主链

```
BattleSession.processSpawnTick(nowMillis)   :2356（薄转发，本轮零改动）
  └─ BattleSpawnSystem.tick(nowMillis)      :148
       ├─ 总闸: if (spawnWindowUnlockAtMillis>0 && nowMillis<spawnWindowUnlockAtMillis) return;  :149-151
       ├─ if (functionSwitch.isMonsterEnabled()) runTickStage("WILD_BORN", …)     :152-154
       ├─ runTickStage("GUIDE_BORN", …)  ← 无条件                                 :155
       ├─ if (functionSwitch.isAltarEnabled())  runTickStage("ALTAR_BORN", …)     :156-158
       └─ if (functionSwitch.isSolderEnabled()) runTickStage("SOLDIER_BORN", …)   :159-161

解锁时刻写入:
  initSolderBorn(mapId)                     :323
    solderNextBornCdMillis = now + solderFirstBornDelayMillis   :331
    spawnWindowUnlockAtMillis = solderNextBornCdMillis          :332
```

> 注意 Java tick 的四路顺序是 `WILD / GUIDE / ALTAR / SOLDER`，C++ `OnAllNPCFunc` 源码顺序是 `solder / altar / monster`。**顺序差异无语义影响**：三路是独立 `if`、无 else、无短路，各 stage 互不依赖。

### 4.4 Java 编译期 DI 装配链（SHALL NOT 用 `@Component`）

```
SceneRuntimeBootstrap :168  显式 new SceneFunctionSwitchManager()
  ├─ :218  handlerFactory.notifySsGameSwitchHandler(functionSwitch) → handlers List（同一实例）
  └─ :249  → ProcessGraphEntry → SceneGraphEntryConfiguration
              → ProcessSingletonSeed.functionSwitch 具名字段        ProcessSingletonSeed:82
              → ProcessSingletonModule @Provides @Singleton provideFunctionSwitch(seed)  :183-184
              → BattleSessionModule.provideBattleSession(..., functionSwitch)           :51/:60
              → BattleAssembler(..., functionSwitch)                                   :132
              → new BattleSpawnSystem(..., functionSwitch)                            :165-166
```

> 战斗级对象（`BattleSpawnSystem`）依赖进程级单例（manager），方向**单向**；SHALL NOT 反向让 manager 持有 battle 引用。`BattleAssembler.forStandalone`（`:118-123`）与 4 个历史 spawn 测试用 `SceneFunctionSwitchManager.allEnabled()` 做默认装配，**仅测试/standalone 路径**，生产链只由 `update` 驱动。

## 5. 算法语义 / 技术细节

- **默认全关是 C++ 语义，不是兜底**：`SSFuncSwitch::clear()` 把 6 字段 `memset` 全 0（bool 5 个 + `INT32 logRefreshTime`）。`update()` 逐字段 `>0` 转 bool、`msg==null` 时不改状态、`logRefreshTime = Math.max(0, msg.getLogrefshtime())`。SHALL NOT 在 Java 侧做「默认全开」兜底，否则 CS 未下发时行为与 C++ 相反。
- **总闸判据**：`spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis` 时四路 stage 一并不执行（`return`）。`spawnWindowUnlockAtMillis` 初值 0（不设闸），由既有 `initSolderBorn(mapId)` 复用首兵延迟写入 = `solderNextBornCdMillis`（`now + solderFirstBornDelayMillis`）。不新增配置键、不在 `BattleSession` 另叠一套计时。
- **三层节奏 SHALL NOT 合并**：`processSolderBorn`（`:354-365`）里 `solderRushNpcArmed` + `solderNextBornCdMillis`（兵线 CD，`nowMillis >= solderNextBornCdMillis` 才放一兵并 `now + interval` 重设，`:470`）是 C++ `CheckBornSolder` 的第二层节奏，与总闸 `spawnWindowUnlockAtMillis`（`m_bIsCanRushNpc`）是两层不同语义。合并会改变首兵时刻；删除会丢 `port-ss-solder-wave` 的常规兵线节奏。
- **`GUIDE_BORN` 无条件**：引导战按 step 出兵，对齐 C++ `CSSGuideBattle` 覆盖基类 / `AddGuideNpc` 独立路径，不纳入 `SSFuncSwitch` 三路门控。`BattleMapNpcManager.java:43` 的历史注释 `OnBornNPCFunc → processGuideBornSoldier` 是旧映射，按只增不改留档（见 §12 越界发现）。
- **CS 六字段常量**：`private static final int SS_FUNC_SWITCH_ON = 1`、`SS_LOG_REFRESH_TIME_MILLIS = 120000`（`CsCfgFanoutService.java:48/:51`），对齐 `conf/CSConfig/CSGlobalCfg.cfg` 线上取值；`sendGameLogSwitch`（`:273-281`）补齐 `setLogWitch/setGmWitch/setSolderwitch/setMonsterwitch/setAltarsolderwitch/setLogrefshtime`。**SHALL NOT 新增 `ServerConfig.xml` 键**（避免破坏 `ServerConfigXmlTest` 键数断言）、SHALL NOT 静默降级为 0。
- **proto 字段拼写**：`log_witch` / `gm_witch` / `solderwitch` / `monsterwitch` / `altarsolderwitch` / `logrefshtime`（注意 `witch` 非 `switch`）；Java 生成方法名 `getLogWitch()` / `setSolderwitch()` 等由 protobuf 决定，SHALL 按生成类实际签名调用。本 change **不改 proto 定义**、不改 msgpack 版本。

## 6. 为什么这样设计

- **「能不能一键关掉某类兵」优先于刷新精度**：C++ 把出生压成每帧一次 `OnAllNPCFunc` + 三个功能开关（还能由 GM 消息运行时改写），默认全关是**安全默认 + 灰度能力**；CS 显式下发全 1 才全量打开。Java 保留这个语义，因此 CS 发送端必须与 SS 门控同批——只改 SS 等于把线上出兵全关死，正好与 change 目标相反。
- **总闸与三路分层**：`m_bIsCanRushNpc` 是「开局一段时间后才允许任何出生」的时间窗，`SSFuncSwitch` 是「允许后哪几路出生」的粒度。合并成一个判定会丢掉「进战斗瞬间不出兵」的时序。
- **编译期 DI 而非 Spring 容器**：对齐去 Spring Boot 目标态（CODEBUDDY.md：SHALL NOT 新增 Spring 容器注解）；进程级单例走 `ProcessSingletonSeed` + `@Provides @Singleton`，由 `check_di_contract_coverage.py` 覆盖率门禁与 `SceneServerLayerContractTest` 双重校验「恰好一个契约 `InBattleDao`、依赖单向」。
- **复用 `initSolderBorn` 首兵延迟**：解锁时刻与既有 `solderFirstBornDelayMillis`（C++ `eDelay_Solder` 等价）同源，避免新增计时状态与配置；「不新增 `ServerConfig.xml` 键」保护既有键数断言。
- **`BattleSession` 保持边界**：`BattleSession` 只做线程边界 + 系统装配 + facade（红线）；门控算法落 `BattleSpawnSystem` 这类非构造点，既符合职责划分，也规避 DI 构造点的增量契约门禁（见 §7.2 实证订正）。

## 7. 优点 / 局限 / 坑点

### 7.1 优点 / 可复用点

- 开关来源唯一（进程级 manager），handler 不自持状态；三路独立 gate 与 C++ 无短路语义一致；默认全关与 C++ `clear()` 一致。
- 总闸落在 `BattleSpawnSystem` 复用自身首兵延迟，最小改动面；`BattleSession.java` 零改动规避形态门禁。
- 两侧同批 + CS 契约测试（六字段齐备）+ 门控单测（8 例）把「默认全关 / 单独关一路 / 六字段齐备 / 总闸未解锁」四类语义锁死。

### 7.2 坑点（务必显式决策）

1. **D5：只改 SS 不改 CS = 线上出兵全关死**。按 `SSFuncSwitch::clear()` 默认全关，CS 不下发等于三路恒 0。两侧必须同批，且 CS 契约测试锁定六字段。
2. **总闸落点实证订正（本轮最容易复用错的事实）**：原设计把总闸放在 `BattleSession.processSpawnTick` 并直接判 `battleRushNpcUnlocked`。**实证推翻**——该字段仅在 `startBattle()`（`BattleSession.java:763`）与重连快照 `sendReconnectBattleTimingSnapshots`（`:1414`）里刷新（`refreshBattleRushTimingState` `:1419` 只由重连路径 `:1414` 调用），**正常 tick 不刷新** ⇒ 直接判定会**永久关死出兵**；且 `BattleSession.java` 是 DI 构造点、已被 `scripts/ci/check_di_contract_coverage.py` 登记为存量 `no-layer-contract`，一经改动增量门禁即要求补齐层次契约（牵连 `BattleLayerContractTest` 形态校验），超出本 change 范围。⇒ **`BattleSession.java` 本轮零改动**，总闸落到非 DI 构造点的 `BattleSpawnSystem`，复用其自身首兵延迟状态；`battleRushNpcUnlocked` 仍只驱动 BattleDelayTime / BattleSpanTime 下行快照。
3. **三层节奏 SHALL NOT 合并**（见 §5）：总闸 `spawnWindowUnlockAtMillis` / 兵线 CD `solderRushNpcArmed`+`solderNextBornCdMillis` / 三路开关。
4. **`allEnabled()` 只测试**：静态工厂等价于「CS 已下发全 1」，仅供 `BattleAssembler.forStandalone` 与历史 spawn 测试（`SolderWaveSpawnTest` / `SolderBornHpAndMoveTest` / `BattleSpawnSystemDependencyTest` / `BattleSpawnSystemTickTest`）保持既有前提，生产链 SHALL NOT 调用。
5. **字段拼写 / 生成签名**：`witch` 拼写与 protobuf 生成方法名 SHALL 按实际签名，SHALL NOT 想当然。

## 8. Java 迁移提示

- 后续若新增第 5 路出生 stage，SHALL 显式决策它是否受 `SSFuncSwitch` 门控；引导战类独立路径应保持无条件。
- `update(SSGameFuncSwitch)` 是唯一写入口；SHALL NOT 在 handler 或 battle 对象里自持第二份开关状态。
- 门控判定集中在 `BattleSpawnSystem#tick`；`BattleSession.processSpawnTick` 保持薄转发（红线 A1）。
- 战斗级对象依赖进程级单例方向单向；新增进程级状态仓储走 `ProcessSingletonSeed` + `ProcessSingletonModule @Provides @Singleton`，SHALL NOT `@Component` / `getInstance()`。
- 3.3 的 UI 补偿量若日后联调发现客户端倒计时偏差，另开 change 评估，SHALL NOT 在本主题硬造配置或常量。

## 9. 源码定位

| 主题 | 文件:行（C++ 绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`） | 说明 |
| --- | --- | --- |
| 总闸 + `OnAllNPCFunc` 调用 | `SceneServer/SSBattleMgr/SSBattle.cpp:553-568`（实测；change 口径 `:548-562`） | 时间判据 / 置位 / `m_BattleRushNpcTime` / `if(m_bIsCanRushNpc) OnAllNPCFunc(t)` |
| 三路独立 if | `SSBattle.cpp:588-604`（实测；change 口径 `:585-600`）；声明 `SSBattle.h:432` | `OnAllNPCFunc` 函数体 |
| 总闸字段 | `SSBattle.h:199`；初值 `SSBattle.cpp:36` `m_bIsCanRushNpc(FALSE)` | bool 成员 |
| 六字段结构 | `SSCfgMgr.h:38-55` | `SSFuncSwitch` + `clear()` |
| SS 接收 | `SSCfgMgr.cpp:1676-1693`（change 口径 `:1678-1688`） | 逐字段 `>0` 转 bool → `SetSSFuncSwitch` |
| CS 发送 | `CentralServer/CSBattleMgr/CSBattleMgr.cpp:688-699`（change 口径 `:688-698`） | `PostMsgToSS_NotifyGameLogSwitch` 六字段 |
| proto | `ThirdFunc/ProtoFile/CSToSS.proto:65-74`（change 口径 `:70-79`） | `message SSGameFuncSwitch` |
| 线上取值 | `conf/CSConfig/CSGlobalCfg.cfg:8-14` | 三路=1 / log=1 / gm=1 / refresh=120000 |
| 常规兵线 | `SSBattle_Func.cpp:74-76` | `OnBornNPCFunc = CheckBornSolder` |
| UI 补偿量 | `SceneServer/SSBattleMgr/SSWorkThreadMgr.h:87-89`（字段 `:159`、初值 `SSWorkThreadMgr.cpp:27`） | `GetUICInitSpanTime()` |
| 首兵延迟 | `SSCfgMgrExt.cpp:563`（`eDelay_Solder` = `mSoldeDelay`，change design §1） | `GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)` |

| Java 落点（相对 `java_last-war`） | 行 | 说明 |
| --- | --- | --- |
| `scene-server/.../config/SceneFunctionSwitchManager.java` | `:17-91` | 新增载体；`allEnabled()` `:38`、`update()` `:50`、getter `:62-90` |
| `scene-server/.../handler/NotifySSGameSwitchHandler.java` | `:26-53` | 薄转发 `update(msg)` + 日志 |
| `scene-server/.../battle/system/BattleSpawnSystem.java` | `:148-162` / `:323-334` / `:354-365` | tick 总闸 + 三路 gate / initSolderBorn 解锁 / 兵线 CD |
| `scene-server/.../bootstrap/SceneRuntimeBootstrap.java` | `:168` / `:218` / `:249` | 显式 new + handler 注入 + DI 图入口 |
| `scene-server/.../battle/di/ProcessSingletonSeed.java` / `ProcessSingletonModule.java` / `BattleSessionModule.java` / `BattleAssembler.java` | `:82` / `:183-184` / `:51/:60` / `:132/:165-166` | 编译期 DI 装配链 |
| `central-server/.../config/cs/CsCfgFanoutService.java` | `:48/:51` / `:273-281` | 常量 + 六字段下发 |
| `scene-server/.../BattleSpawnSystem`（`BattleSession.java:2356`） | `:2356` | 薄转发，本轮零改动 |
| `scene-server/.../SceneFunctionSwitchGateTest.java` | 8 用例 | 门控单测 |
| `central-server/.../CsFuncSwitchFanoutTest.java` | 2 用例 | CS 契约测试 |

### 9.1 行号口径说明（只增不改）

change `proposal.md` / `design.md` / `tasks.md` 记录的 C++ 行号是本轮**最终订正口径**（本文表格以「change 口径」列保留）。doc-syncer 2026-11-26 用 ss 专用检索脚本 + `Read` 复核时，发现当前 `cpp_lastwar` 原件与 change 口径存在**系统性整段位移**（约 +3~+8 行）：`OnAllNPCFunc` 实测 `:588-604`（口径 `:585-600`）、总闸实测 `:553-568`（口径 `:548-562`）、`SSCfgMgr.cpp` 接收函数实测 `:1676-1693`（口径 `:1678-1688`）、`CSToSS.proto` message 实测 `:65-74`（口径 `:70-79`）。这是**同一逻辑的行号漂移、非语义变更**：上表同时给出两者，语义结论以 change 口径为准，回看源码时以本文「实测」列为准。见 §12 越界发现。

## 10. 本轮验证证据（据 change 收尾记录，doc-syncer 未重跑）

- **定向回归**：spawn 相关 **20 用例** + 形态测试 **40 用例** + 新增 **10 用例**（`SceneFunctionSwitchGateTest` 8 + `CsFuncSwitchFanoutTest` 2）全绿。
- **真红**：3 个破坏点——① 去掉 monster gate、② 清空 CS `setSolderwitch`、③ 去掉总闸——均 `RED_EXIT=1`、恢复 `GREEN_EXIT=0`，恢复后字节校验通过。
- **实证复核（doc-syncer 本轮自做）**：`git status --short` + 全库 `grep -rn`，确认 `SceneFunctionSwitchManager` / `NotifySSGameSwitchHandler` / DI 链 11 文件 / `tick` 三路 gate 与总闸 / `CsCfgFanoutService` 六字段与常量 / 8+2 测试 / 4 个历史 spawn 测试构造点 / `BattleSession.java` 零改动，均存在且生产调用点齐全。
- **测试计数核对**：`SceneFunctionSwitchGateTest` 8 个 `@Test`、`CsFuncSwitchFanoutTest` 2 个 `@Test`（实测）。

## 11. 【待确认】（规则 5，不写成确定结论）

1. **3.3 有意偏差**：Java 全库检索无 `GetUICInitSpanTime()` / `InitSpanTime` 等价配置或运行时量（C++ `SSWorkThreadMgr.h:87` 返回 `m_InitSpanTime`、初值 `SSWorkThreadMgr.cpp:27`，是进程启动到战斗开始的 UI 初始化补偿，用于 `SyncBattleSpanTime` 下发）。`BattleSession:1460-1471` 已下发 `BattleSpanTime.setSpanTime(battleRushNpcTimeMillis)`，取值是解锁时刻 `nowMillis`，语义等价于客户端「战斗已进行时长」起点。裁定为**不新增配置键、不硬编码常量**，登记为有意偏差 +【待确认】：若 Unity 真机联调发现客户端倒计时偏差，另开 change 重评。SHALL NOT 写成「已完全对齐 C++ UI 补偿量」。
2. **5.5 真机联调**：本轮**未跑 Unity 真机三路开关复测**，以定向测试 + 全量回归 + 运行日志替代，真机复验留待人工。SHALL NOT 写成「联调已通过 / 三路开关真机已验证」。
3. **行号漂移**（§9.1）：change 口径与当前原件存在整段位移，属文档行号滞后、非代码缺陷；是否回改 change 产物由主 agent 决定，本轮只登记不动。（此项为登记项，不是待验证的行为结论。）

## 12. 越界发现（仅报告，doc-syncer 不改）

1. **change 产物 C++ 行号口径漂移**：`proposal.md` / `design.md` / `tasks.md` 的 `SSBattle.cpp:585-600`、`:548-562`、`SSCfgMgr.cpp:1678-1688`、`CSToSS.proto:70-79` 与 2026-11-26 实测的 `:588-604`、`:553-568`、`:1676-1693`、`:65-74` 不一致（design.md §9 自身也列入「产物行号漂移」风险）。属主 agent 收尾范围，本轮按「以 change 口径为准」只登记。
2. **既有文档滞后 + 一处口径错误**：`details/09-出兵系统-小兵刷新触发与出生点.md` §8.2 仍写「三个功能开关 Java 侧未见，需新增」「新增 `MapSolderInfoConfigManager`（Spring `@Component`）」、§8.3 第 6 条写「三个开关默认行为要与 C++ 一致（默认开）」——其中**「默认开」与 C++ `SSFuncSwitch::clear()` 全 0（默认全关）矛盾**，且与去 Spring Boot 目标态不一致。本 change 已落地「默认全关 + 编译期 DI」。该文不在本轮回写清单内，按只增不改未动，建议后续另开 change 勘误。
3. **历史映射注释**：`BattleMapNpcManager.java:43` 的 `OnBornNPCFunc → processGuideBornSoldier` 是引导战旧映射（design.md §4 已定性「只增不改留档」）；Java 源码注释，doc-syncer 不改。
4. **02 主文档 §10.4 / 08 对照表 §157-160** 的「`SSGameFuncSwitch` 三路门控与外门 `m_bIsCanRushNpc` 未落地」表述已被本 change 销项；按只增不改，只在 `02` §15 与 `08` §33 追加销项说明，不回改原文。

## 13. 交叉引用与生效口径

- 细节沉淀：本文；索引：`details/00-索引与写作约定.md`「09 - 出兵系统」。
- 对齐状态：`08-Java迁移代码对照表.md` §33；主文档：`02-C++战斗状态机与Battle生命周期.md` §15（并销项 §10.4）。
- 互补：`09-出兵系统-小兵刷新触发与出生点.md` 讲波次/触发时序、`02-Battle主循环-兵线小兵出兵与SSSolderSev.md` 讲 `solderSwitch → OnBornNPCFunc` 落点、`01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md` 讲配置下发线格式；本文只讲**开关载体 + 门控 + 总闸落点**，不覆盖它们的主题。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由**主 agent 单点执行**，本轮 doc-syncer 不做归档、不 commit、不改 Java 代码。

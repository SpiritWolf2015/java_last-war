---
status: current
owner: lastwar-docs
token: ss
updated: 2026-11-28
---
## 1. 这份对照表的使用方式

你在 review Java 迁移代码时，通常会遇到两类疑问：

- **"这段 Java 逻辑是从 C++ 哪个文件/类/函数来的？"**
- **"Java 目前实现到什么程度？和 C++ 差了哪些关键语义/算法？"**

本表按模块给出：

- **C++ 来源定位**：尽量具体到类/核心函数
- **Java 迁移承载点**：类与方法
- **对齐程度**：
  - **已对齐**：语义/状态/算法主干一致（允许存在少量工程化差异）
  - **部分对齐**：迁移了流程骨架或局部算法
  - **未覆盖**：C++ 有但 Java 侧尚无对应

> 更新记录：本表已按当前仓库代码修订至 **2026-04-29**。




---

## 2. 战斗容器与线程/消息模型

### 2.1 战斗生命周期（高层）

- **C++**：`CSSBattleMgr`（战场管理） + `CSSBattle`（单场战斗）
  - 入口：`SSBattleMgr_GCMsg.cpp` 的 `OnMsgFromGC_*` → `CSSBattle::Ask*`
  - 运行：`SSWorkThreadMgr` / `BattleLogicThreadActor` 驱动 `Battle.HeartBeat`（见 `01/02` 文档）

- **Java**：`battle/manager/EnhancedBattleSessionManager` + `battle/manager/BattleSession` + `battle/manager/BattleActorRuntime` + `battle/service/BattleService`
  - 运行：每 battle 一个虚拟线程 `BattleActorRuntime.processBattleLogicLoop()`（50ms 固定步长）；`BattleSession` 通过 `processActorTick/processBattleMessage` callback 接入 world tick 与协议处理，外层 `BattleHeartbeatManager` 每 1s 驱动 battle 阶段推进。
  - **已补齐（2026-03-18）**：tick 内"出生/刷新阶段"已从 `BattleSession` 的三段内联 try/catch 收口到 `BattleSpawnSystem.tick(nowMillis)`，由系统内部统一编排 `processCommonWildMonsterBorn -> processGuideBornSoldier -> processAltarBornSoldier` 并做阶段级异常隔离。
  - **已补齐（2026-03-18）**：tick 内"被动阶段"已从 `BattleSession` 内联编排收口到 `BattlePassiveTickSystem.tick(nowMillis, deltaMillis)`，由系统内部统一编排 `PassiveSkillManager.tick -> ActionStateSyncSystem.syncIfNeeded`，确保 `Relive EndAction` 等状态切换在同帧补发动作态同步。
  - **已补齐（2026-03-18；微节拍补强至 2026-04-14）**：tick 内"单位主流水线阶段"已从 `BattleSession` 大段内联 unit loop 收口到 `BattleUnitTickSystem.tick(nowMillis, deltaMillis)`，由系统内部统一编排 `unit heartbeat -> want-use-skill -> auto-attack -> stand-fallback -> move-by-path -> skill -> action/movement sync -> lifecycle auto-remove`，并保留 unit 级异常隔离与 loop 后统一移除的时序语义；`BattleUnitTickSystemTickTest` 已补齐对应顺序断言。

  - **已补齐（2026-03-19）**：tick 内剩余的 battle 级总编排阶段已从 `BattleSession` 内联 try/catch 收口到 `BattleEffectTickSystem.tick(nowMillis, deltaMillis)`、`BattleSightTickSystem.tick(nowMillis)`、`BattleRobotAiTickSystem.tick(nowMillis)`，分别承接 effect、AOI/视野增量与 robot AI 行为树心跳的 phase 编排与异常隔离。
  - **已补齐（2026-03-19）**：非 tick 的玩家成员运行态也已从 `BattleSession` 影子表收口到 `BattlePlayerMembershipService`；`BattleSession` 的 `addPlayer/removePlayer/getPlayers/getPlayerCount/setPlayerIsAi/isPlayerAi` 现仅保留 battle 线程边界与 facade，玩家离场时的 runtime / sight / robotAI 联动清理统一由该服务承接，`BattlePlayerRuntimeService.removePlayer(...)` 同步回收 `HeroRuntime`。
  - **已补齐（2026-03-19）**：battle actor 壳层与 `BattleInbox` 的 message-command 边界已从 `BattleSession` 收口到 `BattleActorRuntime`；`start/stop/isRunning/getProcessingThread/getQueueSize/submitMessage/submitCommand` 现均以 `BattleSession` facade 对外，但其 inbox 持有、`command -> message -> tick` drain 顺序、停机清箱与虚拟线程 join 语义已统一由 runtime 承接。
  - **已补齐（2026-04-02，battle 内即时执行收口）**：`BattleSession.submitMessage(...)` / `submitCommand(...)` 现已在"当前线程就是 battle 线程"时直接处理，不再二次入队到下一帧；对应回归 `BattleActorRuntimeTest` 已补齐并通过。这一步不是改写 `BattleActorRuntime` 的基础模型，而是收口 battle 内部再次自投递导致的额外节拍损耗。

  - **已补齐（2026-03-20）**：guide/受击规则运行态已从 `BattleSession` 继续收口到 `BattleHurtRuleService`：`objCanBeHurtChecker`、`GuideBattleEventRule` 的 lazy-init 与 `checkObjCanBeHurt(...)` 异常兜底改由该服务承接；`BattleGuideEventService`、`BattleUnitEventBridgeService`、`EnhancedBattleSessionManager` 统一改走 `BattleSession` facade，不再直接修改 `GuideBattleEventRule`。
  - **已补齐（2026-03-20）**：battle 生命周期总编排壳层已从 `BattleSession` 继续收口到 `BattleLifecycleCoordinator`：`battleState`、`startBattle/pauseBattle/resumeBattle` 状态机、`processActorTick(...)` 的 IN_PROGRESS gate、总 tick phase 顺序与 stop cleanup 统一由 coordinator 承接；`BattleSession` 仅保留 actor runtime facade、消息处理 callback、phase facade 与上下文持有。
  - **已补齐（2026-04-03，battle phase / passive 粒度长尾收口）**：`BattleLifecycleCoordinator` 已把 battle 主顺序收口为 `robot -> unit -> effect -> passive -> spawn -> sight`，对齐 C++ `move -> unit -> effect -> passive -> sight` 的 battle 级 `effect -> passive` 顺序；同时 `BattleUnitTickSystem` 现会在 unit heartbeat 内即时派发 `PassiveSkillTriggerType.HEART_BEAT`，`PassiveSkillManager.tick(...)` 只保留 keeped long-time passive 推进，`GameUnit.takeFinalDamageWithPassive(...)` 也已对齐为 `DIE / TARGET_DIE` 先于 `HURTED / NORMAL_ATTACK_HURT / SKILL_HURT`。
  - **已补齐（2026-04-03，robot 节流与 battle time 长尾收口）**：机器人节点里额外附加的 `350/450/500/800/850ms` 硬节流已从 `MoveByPath`、`MoveToLockedTarget`、`AcquireTarget`、`HasEnemyHero`、`StopMove`、`PrepareSkill`、`AutoAttack`、`UseSkill`、`BuyItem`、`Absorb`、`FuryExpersion`、`PutAltarMonster` 等高频节点中移除；`BattleCombatAppService` 与 `SkillManager` 的关键时间口径也已改为优先复用 `BattleSession.currentBattleTimeMillis`，避免 battle time 与 wall-clock 再次混用。
  - **已补齐（2026-03-20）**：`EnhancedBattleSessionManager` 的 create/end/registry 壳层继续收口：新增 `BattleSessionRuntimeFactory` 承接 battle runtime 创建与刷新，新增 `BattleSessionRegistry` 承接 battle/user 索引注册与查找，manager 对外 API 保持兼容但内部 orchestration 负担下降。
  - **已补齐（2026-06-23，CSSBattle/CSSGuideBattle 子类分派边界）**：Java 侧新增 `GuideBattleSession extends BattleSession`，并由 `BattleSessionRuntimeFactory` 按 `BattleInfo.BattleType.GUIDE1` 创建 guide-specialized runtime；`FREE/ROOM/MATCH/GUIDE2` 仍走普通 `BattleSession`，对齐 C++ `OnMsgFromCS_CreateBattle` 仅 `eBattleType_Guide1 -> CSSGuideBattle` 的创建语义。`BattleSession.handleGuideStepComp(...)` 同步补齐 `supportsGuideBattleSpecialization() + BattleType.GUIDE1` 双重门禁，对齐 C++ `dynamic_cast<CSSGuideBattle*> + GetBattleType()==eBattleType_Guide1`，并保留 `BattleState` 共用契约。细节沉淀见 `details/02.1.2-Battle主循环-CSSBattle与CSSGuideBattle子类分派.md`。
  - **已补齐（2026-06-24，心跳架构对齐 C++ OnHeartBeat）**：Java 侧已完成 `processHeartbeat` → `onHeartBeat` 重命名，并删除 `NPC.processAI()` 抽象方法冗余。`GameUnit.onHeartBeat()` 现对齐 `CSSGameUnit::OnHeartBeat()`（恢复/移动/死亡检查，不含 AI）；`NPC.onHeartBeat()` 重写并调用 `aiController.heartBeat()`，对齐 `CSSNPC::OnHeartBeat()` → `m_pAI->HeartBeat()`；`Hero.onHeartBeat()` 重写但不调用 AI（玩家控制）。细节沉淀见 `details/08.1.1-心跳架构对齐-C++OnHeartBeat到Java-onHeartBeat迁移记录.md`。
  - **分层补充（2026-04-03，文档验收）**：当前已进一步确认"线程/消息模型"在 Java 侧至少拆成四层承载：`CreateBattleHandler/ReportGCMsgHandler/NotifyUserOnline|Offline|NetInfoChange/GSUserOfflineHandler` 负责外层收包，`BattleSessionRegistry` 负责 `battle/user` 稳定归属，`UserNetRegistry` 负责 `guid <-> (gsid,gcnid)` 快表，`GateServerManager` 负责 `gsid -> channel` 连接路由；而真正的 battle 线程门禁则由 `BattleSession + BattleActorRuntime + BattleInbox` 承接，并以 `command -> message -> tick` 的固定顺序串行执行。细节沉淀见 `details/01.2.1-消息与线程模型-外层路由表、门禁生命周期与出站回推.md`。
  - **分层补充（2026-04-07，`CS <-> SS` 协议边界补完）**：在线程/路由层之外，Java 侧还应把 `CS -> SS -> CS` 的跨服务协议单独看成一层明确的应用边界：`CreateBattleHandler` 对应的是"接收 `CS` 下发的运行输入快照并建立 battle runtime"，不应退化成 `scene-server` 内部再去查用户与配置；而 `FinishBattle` 对应的结果回收则更适合收口到独立的 `BattleResultAppService/BattleSettlementAppService`，由其消费 `BattleUserData[]` 做账户、成长、战绩与后处理。当前更合理的保留协议是 `CreateBattle/CreateBattleResponse/FinishBattle/SyncAllBattleInfo`，`NotifyUserOnline/Offline` 则可逐步统一成净化后的在线态接口；`AskAllCfgList + Notify*CfgList`、`GameLogSwitch`、`AskAddGold/AskChangeFirstWinTime` 这类消息则应继续从 battle 协议面退出，分别收口到 `SceneConfigSyncService`、运维配置面与结算应用服务。细节沉淀见 `servers/common/details/01-消息与线程模型-CS到SS到CS协议主链、支线与迁移收敛.md`。
  - **已补齐（2026-04-08，`FinishBattle` 结果快照 + Central 正式结算/任务/成就闭环）**：`scene-server` 已在 `BattleService.finishBattle(...)` 里按真实来源组装 `SSToCS.FinishBattle`，其中 `diamondused/goldused` 直接读取 `Hero.diamondUsed/goldSpent`，`destorybuilding/lasthitnum` 由 `BattleUnitEventBridgeService` 回写到 `BattleUserInfo`；`central-server` 则由 `FinishBattleHandler -> BattleManager.completeBattleFromSceneResult(...) -> BattleSettlementService -> UserStatusService/AsyncPersistenceManager` 正式消费并持久化 `BattleUserData[]`，累计胜负、局数、击杀、死亡、助攻、拆塔、补刀与资源消耗，并继续分发到 `QuestManager` 与 `BattleAchievementFacade`。本轮进一步收口后，`QuestManager` 已完全切到 `StatusRepository + StatusCache + User`，任务达标会自动完成并把金币/钻石/经验奖励直接写回 `User`；`BattleAchievementFacade` 也已接入 `PlayerAchievementRepository`，把默认战斗成就进度同步落到 `player_achievements`；`BattleRewardProperties` 则正式接入 `application.yml`，把奖励公式从硬编码提升为配置入口。相关定向回归 `BattleServiceFinishBattleReportTest`、`BattleUnitEventBridgeServiceTest`、`BattleSettlementServiceTest`、`BattleAchievementFacadeTest`、`BattleAchievementFacadePersistenceTest`、`QuestManagerTest` 与 `BattleManagerSceneFinishBattleTest` 已串行通过。
  - **已补齐（2026-04-09，scene 玩家 JPA 遗留层正式退出）**：在 `FinishBattle -> CentralServer` 结果主链已稳定承接的前提下，`scene-server` 已删除 `Player / PlayerAttribute` 及其 `PlayerService / PlayerAttributeService / PlayerRepository / PlayerAttributeRepository`，`SceneServerApplication` 不再声明 `@EntityScan`，`PerformanceConfig` 去掉了 `@EnableJpaRepositories / @EnableJpaAuditing`，`DatabaseConfig` 不再创建本地 JPA `EntityManager`，`SQLiteDataSourceConfig` 也移除了对 `sceneserver.entity` 的扫描；同时 `RedisConfig` 与旧 `CacheService` 中面向 `players / player-attributes / lastwar:player*` 的本地缓存残留、以及 `PlayerServiceIntegrationTest / PlayerRepositoryIntegrationTest` 两组集成测试已下线。定向回归 `BattleServiceFinishBattleReportTest`、`BattleUnitEventBridgeServiceTest`、`BattlePlayerMembershipServiceTest`、`BattlePlayerRuntimeServiceTest`、`BattleSessionRuntimeFactoryTest` 已通过，说明 scene battle 主链已不再依赖本地玩家 JPA 层；`central-server` 侧 `JdbcStatusRepository` 的 `total_*` SQLite 落盘基线继续保留。
  - **考古补充（2026-10-30，battleId 来源与 CS↔SS 建战 ID 对账；纯文档，无代码改动）**：C++ 的 `battleId`
    由 `CCSBattleMgr::GenerateBattleID()` = `++m_un64MaxBattleID` **单点分配**
    （`CSBattleMgr.h:41`，初值 0 见 `CSBattleMgr.cpp:21`），匹配 / 房间 / 引导三个入口共用
    （`CSBattleMgr_AskHandler.cpp:33`、`:280`、`CSUserMgr_GCGuideMsg.cpp:87`）；
    `CSSBattleMgr::OnMsgFromCS_CreateBattle` 只消费 CS 下发的 `battleid()`，从不本地产号
    （`SSBattleMgr_CSMsg.cpp:38-40/46-52`）；续号与孤儿清理走 `SSToCS::SyncAllBattleInfo`
    （`SSBattleMgr_MsgPoster.cpp:17-36` → `CSBattleMgr_SSMsg.cpp:35-45`）。
    Java 现状（**未对齐，属移植缺口**）：产号分散在 `central-server` 的两个 `AtomicLong`
    （`BattleManager.java:52/92`、`MatchmakingService.java:69/542`），
    `EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator` 只做 `updateAndGet(max)`（`:69`）
    不产号；`SyncAllBattleInfo` 对账通道全库零命中；由此催生两处 C++ 没有的兜底建战
    （`BattleService.java:168-175`、`EnhancedBattleSessionManager.java:517-520`）。
    细节沉淀见 `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md`。

  - **已补齐（2026-11-01，建战状态推进 `Wait → Async → Play`；change `align-cpp-battle-state-progression`）**：
    建战状态推进 Wait→Async→Play | C++ `CSBattle.cpp:121-130`（`Assert state==Wait` `:126`、`ChangeState(Async)` `:127`、`ChangeBattleID` `:128`）＋`CSBattle.cpp:227-232`（`Assert state==Async` `:230`、`ChangeState(Play)` `:231`）＋`CSBattleMgr_SSMsg.cpp:66-71`（失败 `Abort()`→`erase`→`delete`，玩家 `Clear(1)` 见 `CSBattle.cpp:217`） | Java `BattleManager.markPlayersAsync:361` / `markPlayersInBattle:378` / `rollbackPlayersToWait:395`（调用点 `MatchmakingService.java:726/739/753/769`、`CreateBattleResponseHandler.java:50/52`） | ✅ 已对齐
    细节沉淀见 `servers/central/details/02-Battle主循环-CS侧建战状态机Wait-Async-Play.md`。两处刻意差异（发送失败回滚是 C++ 无对应物的补齐；`Assert` 降级为 warn/debug）与一处**非刻意差异**（Java 回滚到 `Match/Wait` vs C++ `Clear(1)` 打回 `Free/Free`）登记在该文。
  - **已补齐（2026-11-01，Async 态超时兜底；change `add-async-state-timeout-guard`）**：
    Async 态超时兜底 | C++ **无对应物**（`m_ifAsync` 从未置 true——`CSBattle.cpp:225` 只置 false；`IfAsync()` 仅用于统计 `CSBattleMgr_RCMsg.cpp:26`；CS 侧无超时扫描，CSBattleMgr 域内 `AddTimer` 仅 `CSBattleMgr.cpp:30` / `CSKernel.cpp:170` / `CSUserMgr.cpp:142` 三处）
    | Java `BattleManager.rollbackExpiredAsyncBattles():435-454` + `Battle.asyncSinceMillis`（`Battle.java:54`）+ 5 秒周期任务（`ASYNC_GUARD_INTERVAL_MILLIS`，`BattleManager.java:80`；阈值 `lastwar.battle.async-timeout-millis` 默认 30s，`:76-77`）
    | ✅ 刻意补齐（非复刻）。
    细节沉淀见 `servers/central/details/02-Battle主循环-CS侧建战状态机Wait-Async-Play.md`《Async 超时兜底（C++ 无此能力，刻意补齐）》；
    该节【待确认】第 1 条记录「周期任务在当前工作区尚未注册（`tasks.md` 2.3 已勾选但代码无对应语句）」，属待主 agent 处置的越界发现。

  - **已补齐（2026-04-09，scene 本地 DB/缓存依赖与配置壳层继续退出）**：本轮进一步把 `scene-server/pom.xml` 中对 `MySQL / JPA / Redis / Hikari / H2 / commons-pool2 / Jedis` 的显式依赖删除，并在 `common` 依赖上新增 `spring-boot-starter-data-jpa / jakarta.persistence-api / spring-boot-starter-data-redis / sqlite-jdbc / hibernate-community-dialects / caffeine` 的排除，避免这些 DB/缓存能力继续通过传递依赖进入场景服；同时 `application.yml` 与 `application-dev-all-in-one.yml` 已去掉本地 `datasource/jpa/redis/cache` 段，`DatabaseConfig / DatabasePoolConfig / RedisConfig / BaseRepository / BattleRepository` 五个只剩持久化含义的壳文件也已删除，`SceneServerApplication` 额外排除了 `RedisGateTokenService` 扫描，确保 scene 进程启动边界不再默认吸纳 Redis Bean。此后 Java `scene-server` 的工程基线已进一步收口为"只承载 battle runtime 与 `Scene <-> Central` 协议，不再自带本地 DB/缓存装配"。

  - **已补齐（2026-10-27，战斗结束规则 / `Finish` 结算链对齐 C++）**：
    - **C++ 来源**：`CSSBattle::CheckBattleFinish`（`SSBattle_Func.cpp:314-330`，唯一调用点 `SSNPC.cpp:391`）、
      `CSSBattle::CheckPlayTimeout`（`SSBattle.cpp:442-491`）、`CSSBattle::Finish`（`SSBattle.cpp:635-646`）、
      `PostMsgToGC_BattleResult`（`SSBattle_MsgPoster.cpp:81-95`）、
      `PostMsgToGC_BattleResultHeroInfo`（`SSBattle_MsgPoster.cpp:283-312`）、
      `OnMsgFromGC_AskQuickBattleEnd`（`SSBattleMgr_GCMsg.cpp:285-295`）。
      **全库 `Finish(...)` 仅 7 个调用点**（`SSBattle.cpp:485`、`SSBattle_Func.cpp:327`、
      `SSBattleMgr_GCMsg.cpp:295`、`SSBattleMgr_CSGMMsg.cpp:108/114`、`SSGuideBattle.cpp:424/504`），
      归并为推基地 / 全员离线 / GM·客户端三类；**C++ 既无"全灭即结束"也无任何固定时长超时**。
    - **Java 落点**：新增 `battle/finish/BattleFinishRulesService`（只判定：`checkBaseDestroyed` /
      `isAllUsersOffline` / `checkAllOfflineTimeout` / `clear`）与出口接口 `battle/finish/BattleFinishSink`；
      `BattleSession` 只保留 `setBattleFinishSink/requestBattleFinish` 单行 facade；执行仍在 `BattleService`
      （`handleInProgressPhase` / `finishBattleById` / `finishBattle`）。
      `BattleService` 中已**删除** `IN_PROGRESS_AUTO_FINISH_MS`（30s 超时结算）与 `determineWinnerTeamIfAny`（全灭），
      并按移植原则不再保留任何兜底。
    - **对齐程度**：已对齐（推基地胜者 = 摧毁者阵营；全员离线胜者 = 0；保护窗 + 10s 节流 + "首次心跳不判定"三个边界均已复刻）。
    - **注意（对齐状态之外的坑）**：`VirtualThreadBattleMessageHandler.handleQuickBattleEnd` 已实现，但
      `scene-server/src` 内没有 `AskQuickBattleEnd(16412)` 的任何路由分支（processor / Gate 都没有），
      **该 GM 入口当前不可达**，需确认是漏挂还是另开 change。详见下文"遗留项"。
  - **已补齐（2026-10-27，基地与 pathId 映射 / `SS_MapBaseConfig`）**：
    - **C++ 来源**：`CSSCfgMgr::CheckObjIdIsBaseBuild`（`SSCfgMgrExt.cpp:633-652`），在
      `m_MapSolderBaseInfoCfg[mapId]` 里按 `baseBuildIdxCfg == objGUID` 线性反查 `pathId`（来自 `<WayID>`）；
      配置 `conf/CSBattleMgr/MapConfig/SS_MapBaseConfig.xml`。
    - **Java 落点**：新增 `config/MapBaseConfigManager#findBasePathId(mapId, objIdx)`（`mapId -> TreeMap<pathId, baseId>`，
      按 pathId 升序取首个命中，与 C++ `std::map` 有序语义一致）；基地判据新增 `NPC#isBaseBuilding()`
      （`npcCate == 3 && npcCateChild == 11`，对齐 `IfNPC_Building() && eNPCChild_BUILD_Base`）。
      子类型判据取自 `conf/CSBattleMgr/NPCCfg.xml` 原件（21006/21007 = `Base_A/Base_B` child=11；
      21002 = `shop_2` child=12；21008 = `Altar_A` child=10），**不以 `map/SS_MapObjConfig.xml` 文件头注释为准**
      （该注释早期把 21002 误标为基地，已修正）。
    - **对齐程度**：已对齐（含 `pathId > 0` 这一层；pathId 为 0 表示该基地未挂在任何兵线上，不触发结束）。
  - **已补齐（2026-10-27，静态建筑 objGUID / 双轨 GUID）**：
    - **C++ 来源**：`CSSBattle::AddNPC`（`SSBattle.cpp:1428-1432`）——`un32ObjIdx >= 1` 时**直接把 objIdx 当 objGUID**，
      只有 `< 1` 才 `GenerateObjGUID()`；基地在 `AddNPC` 末尾进 `m_BuildingBaseSet`（`SSBattle.cpp:1460-1463`）。
    - **Java 落点**：`BattleRuntimeContext#nextStaticNpcObjGuid(objIdx)` 生成内部 GUID `(battleId << 32) | objIdx`，
      `#staticObjIdxOf(guid)` 还原 objIdx，`#clientVisibleObjGuid(unit)` 在对外下发时把建筑剥回裸 objIdx。
      **不能照搬裸 objIdx**：`UnitRegistry.UNIT_TO_SESSION` 是进程级全局反查表（约 45 处调用），
      多场同图战斗的基地 objIdx 相同会互相覆盖。
      已覆盖出口：`SightNotifyService`（GOAppear / 消失）、`ActionStateSyncSystem`、`BattleUnitEventBridgeService`
      （HP/MP Change）、`BattleService.resolveLoserBaseObjGuid`；内部路由参数（如
      `sendMsgToAllWatcher(objGuid, ...)` 第一个参数）仍用内部 GUID。
    - **对齐程度**：已对齐（语义双轨，工程化差异已知且有意为之）。
    - **副作用（顺带修好）**：`doNpcBuildDead()` 原本拿自增 GUID 当 altarId 查 `AltarBornNpcCfg`（键是配置 AltarID），
      永远查不中；改回 objIdx 后推祭坛→超级兵链条恢复（与 C++ `SSBattle_Func.cpp:60-61` 的 UINT64→INT32 截断同构）。
  - **已补齐（2026-10-27，结算报文：`BattleFinish.bulidguid` 与 `BroadcastBatteleRes`）**：
    - **C++ 来源**：`PostMsgToGC_BattleResult`（`SSBattle_MsgPoster.cpp:81-95`）遍历 `m_BuildingBaseSet`，
      按 **`camp % 2 != winCamp % 2`（阵营奇偶）** 取败方基地 objGUID 填 `bulidguid`；
      `PostMsgToGC_BattleResultHeroInfo`（`:283-312`）逐人下发 `BroadcastBatteleRes`（MsgId 57 `BroadCurBattleResult`），
      resinfo 全员相同、`ifwin` 按各人阵营循环覆盖后单播。
    - **Java 落点**：`BattleMapNpcManager#findLoserBaseObjGuid(winnerCamp)`（对齐 `m_BuildingBaseSet`，基地创建时登记）；
      `BattleService.finishBattle` 的 `bulidguid` 由原先填 `battleId` 改为败方基地的**对外 objGUID**
      （客户端按它查实体播基地爆炸，`PlayState.cs:203-227`）；新增 `broadcastBattleResult` 复刻两段式 resinfo/ifwin。
    - **对齐程度**：已对齐。
    - **遗留项（未覆盖，需单开 change）**：① ~~`isAltarBuildingForIcon()` 恒 false~~ —— 2026-10-27 复核不成立
      （`applyTo` 会按 npcCate 把 objectType 置为 BUILDING，判定有效），剩余偏差只是比 C++ 多一层 objectType 防御；② `GSToGC.BroadcastBuildingDestory` 只有 proto
      与生成代码，无任何 Java 生产调用方（新增时 `buildingguid` 走 `clientVisibleObjGuid`，`killer_guid` 不转）；
      ③ CS/SS 各有一份 struct 偏移表（`CsCfgCodecs` ↔ `UnitConfigManager.parseHeroCfg/parseNpcCfg`），无编译期或测试约束；
      ④ `allowGuideBuildingBeHurt(long)` 整条链零生产调用方（C++ 无对应原件）。
    - 细节沉淀见 `details/02.1.3-Battle主循环-战斗结束规则与Finish结算链.md`。
  - **已补齐（2026-10-27，静态建筑创建 / 祭坛兵上报链 / 野怪刷新驱动）**：
    - **C++ 来源**：`CSSBattle::CheckLoadingTimeOut -> LoadMapConfigNpc()`（`SSBattle.cpp:324`，
      实现 `SSBattle_Scene.cpp:21-33`：遍历 `GetMapObjCfg()` 按 `un32MapID` 过滤后
      `AddNPC(eObjTypeID, un32ObjIdx, cBornPos, cBorDir, n32CampID, 0)`）；
      祭坛兵 `ReportStrawSolder/StrawSolder`（`SSBattle_AskHandler.cpp:194/207`）内
      `GetGameObjectByGUIDIdx(crsAltarIdex)`；
      野怪 `CheckWildMonsterBorn/DoWildMonsterBorn`（`SSBattle_Scene.cpp:245+`）。
    - **Java 落点**：`BattleService#bootstrapBattleWorldIfNeeded`（`:895`，在 `BattleFinishSink` 注册之后、
      英雄创建循环之前）调用 `session.getMapNpcManager().loadMapConfigNpc()`；
      `BattleMapNpcManager#loadMapConfigNpc`（`:183-237`）按
      `session.nextStaticNpcObjGuid(cfg.objIdx())` 建 NPC、`resetPos`、`registerUnit`、基地进
      `baseBuildingCampByGuid`；`BattleSpawnSystem#reportAltarStrawSolder`（`:143`）改按
      `unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))` 查祭坛；
      野怪仍走 `BattleSpawnSystem#processCommonWildMonsterBorn`（本轮未改动）。
    - **对齐程度**：静态建筑创建 → **已对齐**（顺序：建筑先于英雄入场；幂等靠 `isInProgressInitialized`）；
      祭坛兵上报链 → **已对齐**（仅「查单位表」一步跨到带 battleId 高位域，其余 71 处 `altarId` 用法保持裸 objIdx 不动）；
      野怪刷新 → **已对齐**（2026-10-27 日志实证：battleId=1793074690286/mapId=1001 刷出 10 只，units 6→16）。
    - **修复前实证**：`Loaded MapObjConfig: 38 configs`、`Load NPCCfg: total=52`（配置齐），
      但 `loadMapConfigNpc` / `[BASE] registered` / `static-npc` 全为 0（驱动缺）。
    - **遗留 / 越界发现（不在本轮范围）**：① `SSGameFuncSwitch(16426)` 的
      `solderSwitch/monsterSwitch/altarSolderSwitch` 只存字段、无消费方，C++ `OnAllNPCFunc` 三路门控
      与外门 `m_bIsCanRushNpc` 未落地；② C++ `AddNPC` 末尾 `LoadPassitiveSkill()` 未见 Java 对应；
      ③ 建筑落点未复刻 C++「建筑直接用配置点、不找空位」分支。
    - 细节沉淀见 `details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md`。
  - **已补齐（2026-10-27，兵线小兵出兵 `OnBornNPCFunc` + `SSSolderSev`）**：
    - **C++ 来源**：`CSSBattle::OnAllNPCFunc`（`SSBattle.cpp:571-585`）三路中的
      `solderSwitch → OnBornNPCFunc`（`SSBattle_Func.cpp:77-172`）；闸门
      `SSSolderSev::CheckBornSolder`（`SSSolderSev.cpp:12-19`）与 `SetNPCNextBornCDMisec`（`:21-24`）；
      CD 初值 `InitBattleParamCfg`（`SSBattle_Func.cpp:229-231`，即
      `GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId)` = `SS_DelayConfig.xml` 的 `BatmanDelay`，map1001=15000ms）；
      外门 `m_bIsCanRushNpc`（`SSBattle.cpp:536-551`）；配置 `SMapSolderInfoCfg`
      （`FBAll_Const.h:3270-3305`，解析 `SSCfgMgrExt.cpp:203-270`）；guide 覆盖
      `CSSGuideBattle::OnBornNPCFunc`（`SSGuideBattle.cpp:364`）。
    - **Java 落点**：`MapBaseConfigManager.SolderBornCfg`（13 字段 record）+ 三个查询入口
      （`getSolderBornCfg` / `listSolderBornCfg` / `registerSolderBornCfg`）；
      `AltarBornNpcConfigManager#getFirstSolderBornDelayMillis|getPathPoints|getPathCamp`（`:88/:94/:107`）；
      `BattleSpawnSystem#initSolderBorn`（`:245`）/ `#processSolderBorn`（`:275`）/
      `#spawnSolderNpc`（`:388`）/ `#isSuperSolderUnlocked` + `#compTwoVectors`（`:431/:447`），
      tick 新增 `SOLDIER_BORN` 段；`BattleSession#initSolderBorn`（`:2082`，纯 facade）与
      `BattleSessionRuntimeFactory:196` 注入 `MapBaseConfigManager` 并调用。
    - **对齐程度**：兵线小兵出兵主链**已对齐**（含「`AddNPC` 失败不推进波次、不回写 CD」）；
      battle 级单 CD 被逐 path 覆盖的行为**1:1 复刻**（不是修复）。
    - **本轮四个实现决策**：① 不广播 `BornSoler`（C++ 只由 `DoAltarBornMonster`
      `SSBattle_Scene.cpp:388` 与 guide `SSGuideBattle.cpp:466` 发送，Unity
      `CGLCtrl_GameLogic_MsgHandler.cs:4110-4132` 会播祭坛特效，兵线每秒广播会刷屏）；
      ② 保留 `m_bIsCanRushNpc` 等价闸门（首兵 = 进入 Playing + `eDelay_Solder`，不是建战时刻）；
      ③ guide 用 `supportsGuideBattleSpecialization()` 短路；④ 配置扩在既有 `MapBaseConfigManager`
      （未新建 Manager）。
    - **遗留 / 已知偏差（登记，不在本轮修）**：① 既有 `setAltarBrokenAboutSuperSolder`
      一次性塞入整条 `altarIdx`，多祭坛兵线打爆一个就解锁超级兵（C++ 要全爆；map1001 每条线只配 1 个祭坛，不受影响）；
      ② CD 回写用 tick 传入的 `nowMillis` 而非自取系统时间（有意的工程化差异）；
      ③ `solderSwitch/altarSwitch/monsterSwitch` 仍无消费方；④ `eTips_NPCBorn` 首兵提示未移植；
      ⑤ `superSolderPathId` 有字段无消费方；⑥ change 的 4.3 Unity 联调未完成（change 未归档）。
    - 细节沉淀见 `details/02.5.1-Battle主循环-兵线小兵出兵与SSSolderSev.md`。




#### 协议去留建议（评审速览）

| 协议保留 | 服务收敛 | 可废弃兼容壳 |
| - | - | - |
| `CreateBattle`：继续作为 `CS -> SS` 建战输入快照主协议 | `AskAllCfgList + Notify*CfgList`：收口到 `SceneConfigSyncService` 或版本化配置快照服务 | `NotifyUserReconnect` / `NotifyUserReconnectGame`：保留兼容解析即可，不再作为 Java 主设计中心 |
| `CreateBattleResponse`：保留建战成功/失败确认，便于快速收口与重试 | `GameLogSwitch` / `AskPing`：收口到运维配置面、健康检查或统一控制面 | `FinishBattleResponse`：若结果回收已走可靠事件/outbox + 幂等消费，可退化为兼容壳 |
| `FinishBattle`：继续作为 `SS -> CS` 战斗结果快照主协议，当前已由 `BattleSettlementService` 消费并继续向奖励/任务/成就兼容层分发 | `AskAddGold` / `AskChangeFirstWinTime`：已收口进 `BattleSettlementService` 奖励结算主链，后续再继续拆到成长/活动服务 | `ReportUserOffline`：若在线态已统一走 `UserPresenceService` / 在线事件流，可逐步退出 battle 协议面 |
| `SyncAllBattleInfo`：继续作为恢复阶段的 battle 差集对账协议 | `NotifyUserOnline / NotifyUserOffline`：逐步统一为净化后的 `NotifyUserNetStateChange` 应用接口 |  |

- **对齐程度**：部分对齐（线程模型不同，但"同一 battle 串行执行 + 固定步长 tick 驱动"一致）

### 2.2 消息路由

- **C++**：`CSSBattleMgr` 的 handler 表（`m_asGCMsgHandler[...] = &CSSBattleMgr::OnMsgFromGC_...`）
  - 典型：`OnMsgFromGC_AskUseSkill` → `battle->AskUseSkill(user, skillId)`

- **Java**：
  - `battle/processor/VirtualThreadBattleMessageProcessor`（battle 线程内 `msgId switch`）
  - `battle/handler/VirtualThreadBattleMessageHandler`（业务处理，提交 command/message 入队）
  - **已补齐（2026-03-23）**：补上 `ReportAltarStrawSolder(16397)` 在 processor 层的 `msgId -> handler` 路由（`eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE -> handleReportAltarStrawSolder(...)`），修复"switch 默认分支吞消息"的入口缺口。
  - **已补齐（2026-03-23）**：补齐 `AskBuyGoods(16389)` / `AskUseGoods(16390)` / `AskAbsorbMonster(16398)` 的 processor 层路由入口，并接入 `VirtualThreadBattleMessageHandler` 对应承载方法（其中 `AskUseGoods` 复用技能释放链路，`AskAbsorbMonster` 打通吸附槽位最小闭环）。
  - **已补齐（2026-03-23，Gate入口闭环）**：`ReportGCMsgHandler` 已补上 `AskLockTarget(16396)` / `AskBuyGoods(16389)` / `AskUseGoods(16390)` / `ReportAltarStrawSolder(16397)` / `AskAbsorbMonster(16398)` 的 Gate 转发入口，真实链路已收口为 `ReportGCMsgHandler -> EnhancedBattleSessionManager -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler`；新增 `ReportGCMsgHandlerRoutingTest` 锁定 5 条消息回归。
  - **已补齐（2026-03-23，Gate入口再扩面）**：`ReportGCMsgHandler` 已继续补上 `AskMoveDir(16387)` / `AskSelectRunePage(16507)` 的 Gate 转发入口，并把 `ReportLoadBattleComplete(16520)` 一并纳入 `ReportGCMsgHandlerRoutingTest`；当前 Gate 路由回归矩阵已覆盖 8 条核心消息。

  - **已补齐（2026-03-23）**：`VirtualThreadBattleMessageProcessorRoutingTest` 路由基线扩面到 9 条：`AskMoveDir/AskMovePos/AskLockTarget/AskUseSkill/AskAttack/ReportAltarStrawSolder/AskBuyGoods/AskUseGoods/AskAbsorbMonster`，并与 `VirtualThreadBattleMessageProcessorGuideStepTest` 共同覆盖核心 `msgId` 映射。
  - **已补齐（2026-03-23，phase桥接）**：`VirtualThreadBattleMessageProcessorRoutingTest` 已新增 `AskSelectRunePage(16507)` / `ReportLoadBattleComplete(16520)`，核心路由基线扩到 11 条；同时新增 `VirtualThreadBattleMessageHandlerPhaseBridgeTest`，锁定 `handleSelectRunePage(...) -> BattleService.selectRunePage(...)` 与 `handleLoadBattleComplete(...) -> BattleService.markPlayerLoadComplete(...)` 的 battle-command 桥接。
  - **已补齐（2026-03-23，loading observer 语义）**：`BattleService` 已对齐"OB/旁观者不参与加载完成判定"的 C++ 意图：`handleLoadingPhase(...)` 与 `markPlayerLoadComplete(...)` 的 `allLoaded` 现均排除 observer；回归由 `BattleServiceSelectRunePhaseTest` 锁定。
  - **已补齐（2026-03-27，Buy/Use/Sell/Move/Absorb 资源语义三次收口）**：`VirtualThreadBattleMessageHandler` 在同模块继续补齐物品处理链：`AskBuyGoods` 已从"最小物品槽位写入"升级为"`NotifyGoodsCfgList(16396)` 驱动的 `GoodsBuyPlan` 执行链 + `TryDownCompose/TryUpCompose` 等价计划 + `bUniqueID/un32UniqueTypeID` 唯一限制 + `n32OverlapTimes` 叠堆插入 + `bUsedAfterBuyed/bUsedDestory` 自动使用 + `NotifyGoodsInfo/NotifyCurCP/NotifyHeroInfo` 同步"；`AskUseGoods` 已复用统一的物品扣减与 `NotifyGoodsInfo` 通知口径；本轮再补 `AskSellGoods` 的半价返还与 `AskMoveGoods` 的槽位交换，并给 `Hero` 增加最小物品运行态，使 `NotifyGoodsInfo` 能正确透传 `msgid/ifComposed/state`。回归由 `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 与 `BattleNotifyServiceTest` 覆盖。
  - **已补齐（2026-03-30，物品 runtime `typeId/skillId` 语义拆分）**：`Hero` 物品槽运行态已从"槽位单值混用"升级为 `goodsTypeId + skillId` 双字段；`AskUseGoods` 改为读取槽位 `skillId` 进入释放链，`AskSellGoods/TryDownCompose/TryUpCompose/唯一限制` 改为读取 `goodsTypeId` 查配置；`BattleNotifyService.buildGoodsInfoMessage(...)` 现已对齐 C++ 语义：`tyepid` 展示物品类型，`statetime` 读取物品技能冷却；机器人 `PrepareSkill(80034)` / `UseSkill(90003)` 也继续按物品 `skillId` 组候选与反查 `goodspos`。回归新增/补强 `RobotBuyItemAbsorbPrepareSkillTest`，并扩展 `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`、`BattleNotifyServiceTest` 覆盖"typeId != skillId"场景。
  - **已补齐（2026-03-30，物品属性效果 / goods passive 挂载卸载）**：`UnitConfigManager.GoodsBuyConfig` 已新增 `effects/passiveSkillIds`，并在 `loadGoodsCfgList` 中解析 `SGoodsCfg.sGoodsEffect[]` / `lun32PassiveSkillID[]`；`VirtualThreadBattleMessageHandler.insertBoughtGoods(...)` 现会在买入时同步物品属性效果并挂载 goods passive，`decreaseGoodsInSlot(...)` 会在卖出/合成/自动使用销毁时回退属性，并按"全背包 passiveId 去重、最后一件离槽才卸载"清理物品被动；`Hero` 新增最小 `goodsPassiveUniqueIds` 运行态用于承接物品被动 uniqueId。回归新增覆盖物品效果生效回退与 goods passive 去重卸载。
  - **已补齐（2026-04-01，goods rate 的 `value + percent` 联合生效）**：`BattleGoodsRuleService.resolveGoodsRateDelta(...)` 已从"固定值与百分比二选一"改为同时累加 `SGoodsCfg.sGoodsEffect.n32ChangeNum + n32Percent`，对齐 C++ `ChangeFPData` 对 rate 类属性的精细 FP 重算口径；`VirtualThreadBattleMessageHandlerGoodsAbsorbTest.buyGoodsShouldApplyRateValueAndPercentTogether` 已锁定买入物品后暴击/吸血/穿透/减伤等 rate 属性的联合生效回归。






  - **已补齐（2026-03-24，AskEnterBattle / 重连闭环）**：补齐 `AskEnterBattle` 与 battle phase 的最小一致性：`BattleService.joinBattle(...)` 现允许在 `SELECTING_HERO` 阶段补位加入，修复 `handleAskEnterBattle` 自动推进 phase 后的自拒绝冲突；同时 `BattleService.handlePlayerDisconnection(...)` 改为"保留 battle 成员 + 标记 `offline/reconnected/offlineTime`"而非直接移除，新增 `VirtualThreadBattleMessageHandlerEnterBattleTest` 与 `BattleServiceSelectRunePhaseTest` 锁定进入战场/断线重连回归。
  - **已补齐（2026-03-27，重连附加协议闭环）**：`VirtualThreadBattleMessageHandler.handleAskEnterBattle(...)` 已在 `isReconnect` 分支构造 `NotifyReconnectInfo`，并由 `VirtualThreadBattleMessageProcessor` 在 `HeroList/BattleStateChange` 之前下发；结合共享 proto 默认值、`GSToGC.pb.h` 生成代码与客户端 `CGLCtrl_GameLogic_MsgHandler` 的实际分发 case，当前运行时口径已确认统一走 `eMsgToGCFromCS_NotifyReconnectInfo(115)`。`VirtualThreadBattleMessageHandlerEnterBattleTest` 已锁定 `battleState/seat/nickname/ifselected` 等字段。
  - **已补齐（2026-03-27，LoadBattleComplete / 重连世界恢复）**：`VirtualThreadBattleMessageHandler.handleLoadBattleComplete(...)` 不再只桥接 `BattleService.markPlayerLoadComplete(uid)`；当玩家带 `reconnected` 标记且 battle 已处于 `IN_PROGRESS` 时，会进一步调用 `BattleSession.sendReconnectWorldSnapshots(uid)`。`BattleSession` 现已在 world-restore facade 中补齐 `BattleDelayTime(235)` / `BattleSpanTime(129)`、重建 watcher AOI 并强制重放 self `GOAppear`、复用现有 sight tick / `sendAppear(...)` 链补发当前可见对象的 `GOAppear -> HeroInfo -> State` 等世界快照、广播 `BroadcastBattleHeroInfo(55)`、死亡态补单播 `NotifyHeroRebornTimes(53)`，最后再补 `NotifyGoodsInfo / NotifySkillInfo / FuryValue / FuryState / AbsorbRes` 私有快照。回归已扩展到 `VirtualThreadBattleMessageHandlerPhaseBridgeTest`、`VirtualThreadBattleMessageHandlerEnterBattleTest` 与 `BattleSessionReconnectWorldSnapshotsTest`。
  - **分层补充（2026-04-03，文档验收）**：当前已进一步确认这条主链不能只写成"重连恢复已补齐"，而要区分三层边界：第一层是 `NotifyUserOnline|Offline|NetInfoChange/GSUserOffline + UserNetRegistry` 负责 `guid <-> (gsid,gcnid)` 快表与 offline 标记；第二层是 `BattleEntryAppService + BattleReconnectAssembler + VirtualThreadBattleMessageProcessor` 负责 `NotifyReconnectInfo/HeroList/BattleStateChange` 的进场 phase 快照；第三层才是 `BattlePhaseAppService/VirtualThreadBattleMessageHandler.handleLoadBattleComplete(...) + BattleSession.sendReconnectWorldSnapshots(...)` 的 world replay。细节沉淀见 `details/01.1.1-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md`。
  - **当前剩余差异**：重连主链协议已完成首轮收口，但仍保留两处工程化差异需要记住：Java 当前尚未看到与 C++ `OnUserOnline -> BattleBaseInfo(ifReconnect=true)` 对等的显式 reconnect invite 层；同时 `BattleEntryAppService.enterBattle(...)` 已在 `isReconnect` 分支提前调用 `sendReconnectHeroPrivateSnapshots(...)`，其私有快照时机较 C++ `UserReconnectToBattleSS(...)` 末尾更早。后续重点可转回复杂效果细节、AI 覆盖面与跨端联调清脏配置。



  - **已补齐（2026-03-24，AskBuyRebornHero 资源语义闭环）**：`AskBuyRebornHero(16401)` 已完成路由 + 业务双闭环：`ReportGCMsgHandler`/`VirtualThreadBattleMessageProcessor` 打通入口；`VirtualThreadBattleMessageHandler.handleBuyRebornHero(...)` 已补齐"死亡校验 -> `GetBuyRebornCost` 阶梯成本 -> 复活次数与可用钻石校验 -> 成功后 `diamondUsed`/`heroRebornTimes`/`buyRebornTimes` 扣减 -> `NotifyHeroReborn/RebornSuccess` + `NotifyHeroRebornTimes(53)` 同步"；`BattleUnitEventBridgeService.onDead(...)` 补齐死亡即时 `RebornTimes(53)`。回归由 `VirtualThreadBattleMessageHandlerRebornTest`、`BattleNotifyServiceTest`、`BattleUnitEventBridgeServiceTest`、`HeroTest` 覆盖。







- **对齐程度**：部分对齐（Java 的 handler 粒度与 Ask API 覆盖面仍弱于 C++；但核心高频与机器人关键输入路由回归基线已收口）



---

## 3. 单位（对象）模型

### 3.1 游戏对象与单位

- **C++**：
  - `CSSGameObject`（基础对象，GUID/阵营/位置）
  - `CSSGameUnit`（单位：FP、HP/MP、buf、被动、移动/视野接口）

- **Java**：
  - `gameobject/base/GameObject`
  - `gameobject/unit/GameUnit`

- **对齐程度**：部分对齐
  - Java 拥有"对象 + 单位"的分层，但 FP/EffectCate 的枚举维度与数值算法体系更简化。

- **✅ 2026-10-27 新增：objGuid 三域口径与英雄段冲突修复**（change `port-ss-static-building-spawn` 任务 1.5，commit `bbb4cc3e`）
  - C++ 侧只有两个取值来源：静态 NPC 的 `objGUID == objIdx`（`SSBattle.cpp:1428-1432`），动态单位/英雄走 `GenerateObjGUID() = ++m_n64ObjectID`（`SSBattle.h:455`），其初值来自 `MiniBattleObjNum=60`（`SSBattle.cpp:45` / `SSWorkThreadMgr.cpp:77` / `SSKernelCfg.xml:16`）——**C++ 靠起始偏移 60 避开 objIdx 小整数段**。
  - Java 侧因为 `UnitRegistry.UNIT_TO_SESSION` 是进程级全局反查表，必须带 `battleId` 高位，三域口径定稿为：

  | 域 | 取值 | 承载点 |
  | --- | --- | --- |
  | 静态建筑 | `(battleId << 32) \| objIdx`，低 32 位恒 < 2^31 | `BattleRuntimeContext#nextStaticNpcObjGuid` |
  | 英雄 / 动态单位 / 召唤物 | `(battleId << 32) \| (0x80000000 \| seq)`，**必须带 0x80000000** | `BattleRuntimeContext#nextSummonObjGuid` |
  | 对外下发 | 建筑还原裸 objIdx，其余原样 | `BattleRuntimeContext#clientVisibleObjGuid` |

  - **回归现象**：静态建筑改段后英雄仍用 `(battleId<<32)|(idx+1)`，低 32 位 1..6 与建筑 objIdx 重叠 → 日志实证 6 条 `duplicate objGuid ... previous unit replaced`，两个基地被英雄顶掉，`units=14`（预期 20）。
  - **修复落点**：`BattleService.java:929` 主路径改 `session.nextSummonObjGuid()`；`BattleService.java:1089` 兜底 `calcHeroObjGuid` 同样加 `0x80000000`。修复后 `units=20`、无 duplicate。
  - **为何不照抄 C++ 的起始偏移 60**：一旦某张图 objIdx 超过 60，C++ 原方案自身就会撞；高位标记不依赖该假设。
  - 细节沉淀：`details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md` 第 5.1 / 5.1.1 节。

- **✅ 2026-10-28 新增：NPC 基础属性装载 + 出场 HP/MP 补发**（commit `14d28611`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | NPC MaxHP/MaxMP/MoveSpeed | 唯一来源 `CSSNPC::LoadNPCCfg -> m_sFpMgr.AddBaseGroup(sBaseFP, TRUE)`（`SSNPC.cpp:110` / `SSGUParameterMgr.cpp:41`，MoveSpeed=:46、MaxHP=:51、MaxMP=:52） | `UnitConfigManager.UnitConfig#getBaseMoveSpeed/getBaseMaxHp/getBaseMaxMp`（`FP_INDEX_MOVE_SPEED=4/MAX_HP=7/MAX_MP=8`）+ NPC 配置应用（`UnitConfigManager.java:427` 附近） | ✅ 已对齐（原为 spawn 点硬编码 1000/0/4） |
  | 出生满血 | `FullHP()/FullMP()` = `ChangeCurHP(MaxHP-CurHP)`（`SSGameUnit.cpp:176/:182`），走恢复通道 | 先 `setMaxHealth` 再 `setCurrentHealth`；`setSpeed`+`setMoveSpeed` 同时覆盖（否则被 `Math.min(speed, this.speed)` 压住） | ✅ 已对齐 |
  | 进场 HP/MP 下发 | `OnAppearInSight` 中 GOAppear 之后调 `SendHPMPMsg`（`SSGameUnit.cpp:1022`；NPC `SSNPC.cpp:413`、英雄 `SSHero.cpp:1809-1811`） | `SightNotifyService#sendHpMpInfoToWatchers`（GOAppear 之后，批量 `NotifyHPInfo`/`NotifyMPInfo`，GUID 走 `clientVisibleObjGuid`） | ✅ 已对齐（原先 NPC 一条都没发） |
  | 客户端硬约束 | `OnNetMsg_NotifyGameObjectAppear` 不读 `AppearInfo.hp`；`HpMax` 只在 `OnNetMsg_NotifyHpInfo` 赋值；血条 = `Hp/HpMax`（`XueTiaoUI.cs:78`） | 同上：HP/MP 消息是血条唯一数据源 | ⚠️ 已记录（`GOAppear.hp` 是陷阱字段） |
  | 回归 | — | `battle/system/SolderBornHpAndMoveTest` | ✅ 已加 |
  | 刻意差异 | C++ 对不发 appear 的建筑仍发 HP/MP（`SendHPMPMsg` 在 `IfNotNeedSynSight()` 之外） | Java 只对已发 appear 的 validUnits 下发 | 不复刻（C++ 冗余下发） |

  - 【待确认】`NotifyAFPData`（MsgId 85）客户端还有第二条 `HpMax/AtkDis/AtkSpeed` 赋值路径
    （`CGLCtrl_GameLogic_MsgHandler.cs:3831-3839`），Java 目前只在 proto 有定义、无下发点。
  - 细节沉淀：`details/03.2.1-单位与伤害结算-NPC基础属性装载与出场HPMP补发.md`。

---

## 4. 移动与寻路

### 4.1 移动系统入口

- **C++**：`CSSMoveMgr`
  - `AskStartMoveDir`
  - `AskStartMoveToTar`（A* + 动态阻挡离散化）
  - `AskStartMoveForced(ifImpact)`
  - `OnHeartBeat` 驱动（100ms 预测步进 + 碰撞/转向/重寻路）

- **Java（当前实现落点）**：
  - 寻路基础设施：`move/astar/*`（`AStarPathFinder`、`GridNavMap`、动态阻挡 provider）
  - 入口接入：`battle/handler/VirtualThreadBattleMessageHandler` + `battle/move/BattleMovementAppService` + `battle/util/BattleCommandExecutor`（handler 只保留薄适配；`MoveDir/MoveTar/StopMove` 的 battle-command 编排、持续移动意图、门禁与 heroRuntime 写入已下沉到 app service，共用 command 壳层由 `BattleCommandExecutor` 统一承接）


  - 路径执行与移动推进：`gameobject/unit/GameUnit`（`processHeartbeat/updateMove`）

- **对齐程度**：已对齐（主体语义）
  - **已补齐（2026-03-31）**：`handlePlayerMove(...)` / `handleMoveToPosition(...)` / `handleStopMove(...)` 现已统一收口为 handler 薄委托；`MoveDir/MoveTar/StopMove` 的 battle-command 编排、持续移动意图、heroRuntime 写入与状态回显协调统一下沉到 `BattleMovementAppService`。
  - **已补齐（2026-03-31）**：新增 `BattleCommandExecutor`，并接入 `movement/goods/recovery/action/combat`，统一 battle/session 查询与 `submitCommand(...)` 模板壳。

  - A* 核心语义已对齐：8 邻接代价、对角启发式、`ifToTarget`/`nearTargetManhattanDist=2`、二叉堆 open 表、路径压缩。

  - 动态阻挡（寻路阶段）已对齐：站立单位作为"阻挡圆"参与寻路，并保留"远距离不计入动态阻挡"。
  - **碰撞参数配置覆盖（2026-02-10）**：`BattleSession.registerUnit` 会通过 `UnitConfigManager` 把 `Radius/ImpactType/ImpactGroup` 写入 `GameUnit`（不覆盖则走默认推导/常量 fallback）。
  - **碰撞参数数据源接入（2026-02-10）**：新增 CS->SS `NotifyHeroCfgList/NotifyNPCCfgList` 处理器，把 `SHeroCfg/SNPCCfg` 的 collideRadius/eNPCCate 解析写入 `UnitConfigManager`。

  - **稳定性语义已补齐（2026-01-25）**：

    - 100ms 预测步进预检（静态+动态）
    - DIR 遇阻 TryTurnDir 候选转向
    - Tar 遇阻重寻路（节流）
    - 静态/动态轨迹采样回退（防穿模）
    - ForceMove 的 `ifImpact` 开关
  - **新增验收结论（2026-04-03）**：移动稳定性链已进一步拆成四层：`BattleMovementAppService` 负责 `MoveDir/MoveTar` 输入门禁与 `stopMove(false)+状态回显`，`NavigationService` 负责 MoveTar 起手 A*、动态阻挡与 `150ms` 失败节流，`GameUnit` 负责 `100ms` 预检、DIR `TryTurnDir` 与 TARGET `repathToMoveTarget/REPATH_THROTTLE_MS`，`MoveRejectStateSyncService` 负责 `Using/FreeState` 的 100ms 节流回显；对应 C++ 则应分清 `CSSMoveMgr/ISSMoveObject` 的低层门禁，与 `CSSAI::MoveToTar/CSSAI_Hero` 的 `300/500ms` 外层重试边界。细节沉淀见 `details/04.2.3-移动系统-起步100ms预检、贴边转向与Tar重寻路节流.md`。

> 验收入口建议：以 `GameUnitMovementStabilityTest`（单测）+ battle 实际 MoveTar/MoveDir 流程回归。
- **✅ 2026-10-28 新增：TARGET 模式「越过目标点即抵达」**（commit `14d28611`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 抵达判定 | `CSSMoveMgr::CheckTargetMoveStatus`（`SSMoveMgr.cpp:502-534`）：`oldDir=target-beforeMovePos` 与 `nowDir=target-curPos` 逐分量符号翻转即判越过（`:524-526`）；只服务 `SSMoveObjectMoveType_Tar`、排除 `ForceMove` | `GameUnit#updateMove`：记录 `targetRemainDistance`，`moveDistance = min(moveDistance, targetRemainDistance)`（最后一步截断到目标点） | ✅ 已对齐（等价写法） |
  | 调用时机 | `TryMove` 成功之后（`SSMoveMgr.cpp:418-424`），在 `do{...}while(moveTargetNum>0)` 循环内 | tick 内推进位移前截断 | ✅ 已对齐 |
  | 越过之后 | `AddMoveStep()` → `SetNextMovePoint()` 成功则 `OnStartMove(dir)`，失败则 `Stand + OnMoveBlock()` | 落在目标点后由既有「距离阈值内视为到达」逻辑推进 waypoint | ✅ 已对齐 |
  | 故障现象 | — | 步长 > 剩余距离 → 越过 → 反向整步退回 → 两点间无限震荡 → 小兵原地踏步 | ✅ 已修复 |
  | 回归 | — | `battle/system/SolderBornHpAndMoveTest` | ✅ 已加 |

  - 为什么 Java 用截断而非照抄符号翻转：Java 没有 `GetBeforeMovePos()`（本 tick 起手位置）的严格对应物，
    截断后单位精确落在目标点上、距离判定变成纯函数式，更好断言。
  - 细节沉淀：`details/04.2.1-移动系统-TARGET模式越过目标点即抵达.md`。

### 4.2 强制位移（技能效果）

- **C++**：`CSSSkillEffect_Move`
  - `Begin`（选择位移目标/方向/类型）
  - `StartMove`（进入 Controlled + 调 MoveMgr 强制位移 + 发送消息）
  - `ResetPos`（防穿模修正）

- **Java（当前实现落点）**：
  - `GameUnit.tryStartForceMove/stopMove/teleportTo`：提供 FORCE 位移 + ResetPos 收口 + Controlled/MoveHolder 边界。
  - `BattleSession.notifySkillModelStartForceMove/Stop/Teleport`：按 watcher 可见性广播 ForceMove 三类下行协议。
  - `BattleSession/BattleSpaceService.getLastFreePosByPath/getFirstFreePosByPath`：显式承载 battle 级"沿路径找可落点"语义。
  - `skill/SkillEffectFactory` 的 MOVE 分支：
    - `speed<=0`：瞬移（Absolute/Opposite 优先 `getFirstFreePosByPath(target,current)`，fallback 才走 `resetPos`，随后 `teleportTo` 并发 `Teleport` 协议）
    - `speed>0`：ForceMove（先 `tryStartForceMove`，成功后发 `Start` 协议；正常结束才发 `Stop` 协议）


- **对齐程度**：部分对齐（主体语义已对齐）
  - Controlled/MoveHolder 与 Start/Stop/Teleport 的协议广播、起步遇阻不发 Stop、以及 ForceMove 结束落点 ResetPos 的核心边界均已补齐。
  - **新增验收结论（2026-04-02）**：battle 级 `GetLastFreePosByPath/GetFirstFreePosByPath` 语义已在 Java 显式补齐；`MOVE speed<=0` 的 Absolute/Opposite 分支现已优先沿原路径回退到首个可落点，而不是只在目标点周围找位。细节沉淀见 `details/04.1.2-移动系统-沿路径找可落点（GetFirstFreePosByPath 与 GetLastFreePosByPath）.md`。
  - **仍待继续验收（2026-04-02）**：C++ FORCE 停止后会统一走 `ResetPos(..., TRUE)` 做更强的结束态安放，而 Java `GameUnit.stopMove(boolean finished)` 在 `forceMoveImpact=false` 的结束路径里动态修正仍偏弱；因此当前更准确的口径应是"主干已对齐，`ifImpact/ResetPos` 长尾继续验收"。细节沉淀见 `details/04.2.2-移动系统-ForceMove边界与ResetPos.md`。
  - 回归用例：`ForceMoveNotifyFallbackTest`、`ForceMoveStopOnBlockedTest`、`TeleportResetPosTest`、`TriBlockResetPosPrecisionTest`、`GameUnitMovementStabilityTest`、`MoveEffectInstantPathLandingTest`。






---

## 5. 技能状态机

### 5.1 状态枚举与主循环

- **C++**：`CSSSkill`
  - `Start()` / `HeartBeat()` / `End()`
  - 关键校验：`CheckStatus/Consume/Target/CampType/Distance`
  - `DoCoolDown`：普攻特殊 CD + 技能 CD 冷却缩减

- **Java**：`skill/Skill`
  - `startCast`（设置目标、进入状态）
  - `heartBeat`（按状态转移并更新活跃效果）
  - `forceEnd`（结束）

- **对齐程度**：部分对齐
  - Java 迁移了状态机骨架与"技能由 battle tick 驱动"的主干。
  - **已补齐（2026-02-11）**：`DoCoolDown` 的普攻特殊 CD（攻速缩放 + 连点稳定窗口）与技能冷却缩减（permille）。
  - **已补齐（2026-02-28）**：移动输入前置收口 `StopAllSkill + IfMasterMoveAble` 最小语义（`Skill.tryCancelForMove/canMoveWhileRunning` + `SkillManager.tryPrepareForMove`），并把 `Leading` 的 `bIsCanMove/bIsCanBreak`（Java：`EffectConfig.effectCanMove/effectCanBreak`）接入该判定链。
  - **已补齐（2026-03-02）**：对齐 C++ `AskMoveDir/AskMoveTar` 失败收敛意图（`BeginAction_Free(TRUE)`），Java 在移动拒绝路径增加显式状态回显（技能态/`FreeState`）+ 100ms 节流（`syncRejectedMoveStateIfNeeded`），压低客户端表现抖动。 
  - **已补齐（2026-03-03）**：对齐 C++ `HeartBeat` 的"读条/前摇阶段目标失效与超距取消"语义：`Skill.heartBeat` 在 `PREPARING/RELEASING` 增加 `target dead/reliving` 与 `castRange + 1000` 容差距离复检并走取消矩阵。
  - **已补齐（2026-03-03）**：补齐高频 `ESkillTargetCate` 长尾校验（`SELF/TEAM_MEMBER/ALL_FRIEND_UNIT/ALL_OBJECT`）：`SkillConfig.SkillTargetCate + isTargetAllowed` 统一判定，并在 `Skill.startCast` 接入"SELF 无显式目标自动锁自己"。
  - **已补齐（2026-03-03）**：补齐低频 `NONE + ESkillReleaseWay` 行为矩阵：`AUTO` 允许空目标、`NEED_TARGET/NEED_TARGET_NO_TURN` 强制有目标、`NO_TARGET` 强制无目标（忽略传入 target）。
  - **已补齐（2026-03-03）**：补齐 `CheckTargetTypeCamp` 的类型过滤主干：`AffectHero/AffectMonster/AffectBuilding` 接入 `SkillConfig.isTargetAllowed`，并按 `Hero / Monster(NPC/Soldier) / Building` 分类拦截。
  - **已补齐（2026-03-03）**：补齐"特殊技能脚本化分支"最小闭环：对齐 C++ `IsGasSkill + CheckUseGasSkill`，怒气槽位技能仅在 `Hero.furyRunState=true` 时允许起手。
  - **已补齐（2026-03-03）**：补齐脚本化特例 `c_transHomeSkillID(100001)`：对齐 C++ `PrepareSkill`，回城技能不进入通用候选链（由 `TransHome` 专用节点处理）。
  - **已补齐（2026-03-03）**：补齐"战场事件侧脚本化分支"最小落点：新增 `GuideBattleEventRule`（对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt`），支持按事件阶段动态控制"建筑可受击集合"与"英雄无敌集合"，并接入 `BattleSession.checkObjCanBeHurt`。
  - **已补齐（2026-03-04）**：Guide 步骤消息端到端接入：`AskSSGuideStepComp(16540)` 已打通 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler`，并驱动 `GuideBattleEventRule` 状态切换（`ebornhero` 开启英雄无敌，`nextstep/ecomptask` 关闭英雄无敌）。
  - **已补齐（2026-03-04）**：`stepId -> 建筑可受击对象` 配置化映射接入：新增 `GuideHurtBuildConfigManager`（加载 `SS_BuildBeHurt.xml`），在 `ecomptask` 分支按 `mapId + stepId` 放开对应 `npcTypeId` 建筑受击（`GuideBattleEventRule.allowBuildingTypeBeHurt`）。
  - **已补齐（2026-03-05）**：`objType/atkType` 细粒度约束接入：`ecomptask` 将 `SS_BuildBeHurt.xml` 的 `objType/atkType` 一并注入 `GuideBattleEventRule`，受击判定新增 `npcTypeId + objType + atkType` 组合校验（`atkType` 区分 Soldier/User/All，`objType` 结合 `NPCCfg.eNPCCateChild` 做 Altar/Base/Arrow 判定）。
  - **已补齐（2026-03-05）**：长尾规则 `DelHeroNoHurtStateAtDead`：英雄死亡时自动清理引导无敌态（现由 `BattleUnitEventBridgeService.onDead -> GuideBattleEventRule.onHeroDead` 承接，原先内联在 `BattleSession.UnitBroadcastListener`），避免"死亡后复活仍残留无敌"。
  - **已补齐（2026-03-05）**：`ebornsolder` 可配置链路主干：新增 `GuideBornNpcConfigManager` 解析 `SS_bornnpc.xml`；`VirtualThreadBattleMessageHandler` 在 `ebornsolder` 按 `mapId + stepId` 启用出兵，在 `nextstep/ecomptask` 触发 `closeborn` 关停；`BattleSession` 新增 `processGuideBornSoldier` 周期出兵（`bornSpaceTime/bornAheadTime`、循环 `ID` 序列）。
  - **已补齐（2026-03-06）**：`ebornsolder` 路径占位/野怪归属点最小闭环：`NPC` 新增 `setOccupyPath/getOccupyPath/applyOccupyPathMoveIfNeeded`（出生后按配置 `way` 启动路径推进）；`BattleSession.spawnGuideNpc` 在野怪分支设置 `WMBornPos/BelongPoint` 并把出生点设为 AI 巡逻中心。
  - **已补齐（2026-03-06）**：野怪出生管理器"统计+调度"闭环：`BattleSession` 的 `guideWildMonsterBornInfos` 在 Guide 野怪出生时登记 `AddCurtWildMonsterBornInfo`，并在 `processGuideBornSoldier` 按点位存活集合与 `nextBornTime` 执行自动刷新门控（存活时不刷新，死亡清空后按 CD 刷新）。
  - **已补齐（2026-03-06）**：与通用野怪系统运行时统一收口：`BattleSession` 新增通用野怪刷新点注册与等级延迟门控（对齐 `CheckWildMonsterBorn/DoWildMonsterBorn`），并与 Guide 复用同一 `WildMonsterBornInfo` 统计/死亡回写/刷新判定链路。
  - **已补齐（2026-03-09）**：通用野怪配置数据源与延迟参数初始化正式接入：新增 `CommonWildMonsterConfigManager` 解析 `map/SS_CreepsConfig.xml` 与 `map/SS_DelayConfig.xml`，并在 `EnhancedBattleSessionManager.createBattleWithId` 建战阶段注入 `registerCommonWildMonsterSpawnPoint + setCommonWildMonsterLevelDelay`（对齐 C++ `GetWildMonsterCfg` / `eDelay_PrimaryMonster,eDelay_HightMonster`）。
  - **已补齐（2026-03-19）**：`BattleUserInfo` 统计回写已从 `VirtualThreadBattleMessageHandler.handlePlayerAttack(...)` 继续收口到 `BattleUnitEventBridgeService`：通过 `BattleSession.setPlayerBattleStatsProvider(...)` 绑定当前 battle 的 user 视图后，`onDamageTaken/onHealthRestored/onDead/onRevived/onKillAchieved` 统一同步 `currentHealth/isAlive/kills/deaths`。
  - **已补齐（2026-03-27，assist 统计链对齐）**：`GameUnit` 已补 `getRecentAttackerObjGuidsForAssist(...) / clearRecentDamageTakenRecords()` 复用最近受击 ring buffer；`BattleUnitEventBridgeService.onKillAchieved(...)` 会按 C++ `CalculateAssit` 主干，在 10 秒窗口内收集最近伤害来源、排除 killer、把召唤物回溯到主人英雄，并调用 `BattleSession.addHeroAssist(...)`；后者统一回写 `BattleUserInfo/Hero` assist 计数并单播 `HeroAssist(131)`。`BattleSession.broadcastBattleHeroInfoSnapshot()` 也已优先从 `BattleUserInfo.assists` 取榜单值，回归由 `BattleUnitEventBridgeServiceTest` 与 `BattleSessionReconnectWorldSnapshotsTest` 覆盖。
  - **已补齐（2026-03-19）**：`attacker.addKill(target)` 的触发入口已继续从攻击 handler 下沉到 `GameUnit.takeFinalDamage(...) / takeFinalDamageWithPassive(...)` 的致死分支；攻击 handler 仅保留伤害执行与日志，自损致死不会回写自杀 kill。
  - **已补齐（2026-03-25）**：继续收口移动拒绝长尾分支：`VirtualThreadBattleMessageHandler` 已在 `MoveDir/MoveTar` 的 `underControl/stunned/rooted` 拒绝路径统一补齐 `syncRejectedMoveStateIfNeeded(...)`，与 `USING且不可停` 分支保持一致；`VirtualThreadBattleMessageHandlerMoveGateTest` 新增受控拒绝回显用例并通过。
  - **已补齐（2026-03-25）**：移动拒绝回显节流细化：`syncRejectedMoveStateIfNeeded(...)` 的节流键已从"仅玩家"改为"玩家+状态类别（Preparing/Releasing/Using/Free）"，避免 100ms 窗口内 `Using -> Free` 状态翻转被误吞；`VirtualThreadBattleMessageHandlerMoveGateTest` 新增窗口内状态翻转回归并通过。
  - **已补齐（2026-03-26）**：继续收口 `LEADING/LINK` 的被动态/特殊态中断边界：`LeadingEffect` 新增 `Reliving/UnderControl` 失败中断判定；`LinkEffect` 在 `linkCanBeBreak=true` 时新增 `Reliving/UnderControl` 断开判定；回归新增 `LeadingEffectTest#relivingShouldInterruptLeadingWithoutEndNext` 与 `LinkEffectTest#underControlShouldBreakLinkWhenCanBeBreak` 并通过。
  - **分层补充（2026-04-09，LEADING/LINK P2 长尾验收）**：本轮进一步确认 C++ `CSSSkillEffect_Leading/CSSSkillEffect_Link` 的 effect 自身 `Update()` 确实主要只看 `Dizziness/Silence`，并不会在局部 effect 中直接检查 `Reliving/Controlled`；但 `CSSSkill::CheckStatus()`、`CSSAI::IfPassitiveState()`、`CSSAI_Hero::AskUseSkill/WantUseSkillHeartBeat()`、以及 `target eOAS_Reliving` 合法性门禁又共同承担了更高一层的动作态/运行态约束。因此 Java 当前把 `Reliving/UnderControl` 下沉到 `LeadingEffect/LinkEffect` 自身，更准确的口径应是"effect 级安全冗余/工程增强"，而不是"逐字 effect 对齐 C++"；同时仓内现状也显示 `isSilenced()` 才是活跃沉默链，`isSilent()` 更像遗留兼容位。细节沉淀见 `details/05.2.2-技能效果系统-LeadingLink中断门禁、动作态与安全冗余.md`。
  - **已收口（2026-04-10，legacy silent 物理删除）**：继续完成 `isSilent()/setSilent(...)` 全仓来源核对，确认仓内没有 `setSilent(...)` 的有效业务调用，也没有 `silent=true` 的真实运行时写入来源；因此 `Skill.canCast/isBlockedByRuntimeStatus`、`LeadingEffect.onUpdate`、`LinkEffect.onUpdate` 仅保留 `isSilenced()` 作为活跃沉默链。随后已实际删除 `GameUnit` 中的 `silent` 字段、`isSilent()/setSilent(...)` 方法，以及 4 处 `silent=false` 清理写口；并把回归改造成 `SkillMasterRemapTest#silencedShouldBlockNonNormalSkillStartCast`、`LeadingEffectTest#silencedShouldInterruptLeading`、`LinkEffectTest#silencedShouldBreakLink`，联同 `EffectDependentStopNoCascadeTest` 完成定向验证，4 个目标类共 17 个测试全部通过。




  - **已补齐（2026-04-13，标准双 Skill：主动技能资源扣费时序继续收口）**：在前序 effect 级冷却落点与技能状态机收口基础上，Java 本轮继续把主动技能 `MP/HP/CP` 扣费统一收口到 `Skill.completeReleasing(...) -> consumeResourcesForCurrentCast()`，对齐 C++ `CheckConsume() -> MakeSkillEffect() -> CostConsume()` 的主时序；`GameUnit.consumeHealth(...)` 现承接 `SkillConsume` 型 HP 扣费且不再误走受击/被动链，`Skill.canCast(...)` 与 `RobotSkillHasCostCondition` 也同步改成 `currentHealth < healthCost` 才失败，允许 `HP == cost` 的 C++ 边界。与此同时，`NotifyNewSkillCfgList -> SkillConfigManager.loadNewSkillCfgList(...)` 已补齐 `consumeCp / releaseWay / skillTargetCate / asSkillModelList` 主配置解析链，`GameUnit.setAttackSpeed/addAttackSpeed/multiplyAttackSpeed` 也已接通 `SkillManager.onOwnerAttackSpeedChanged(...)`，闭环 `CSSSkill::OnValueChanged(...)` 对应的普攻 release/CD 动态回写。新增回归 `SkillManagerTest#testStartCastSkillConsumesCpWhenReleaseCompletes`、`SkillManagerTest#testNormalAttackReleaseRewritesWhenAttackSpeedChanges`、`GameUnitTest#testSetAttackSpeedShouldRewriteNormalAttackTimingThroughSkillManager`、`SkillConfigManagerComplexEffectCfgParseTest#parseNewSkillCfgShouldMapConsumeCpTargetCateAndRootEffects` 已锁定本轮差异收口。细节沉淀见 `details/05.1.2-技能系统-施法状态同步、取消矩阵与冷却落点.md`。





---


## 6. 效果系统（EffectMgr + SkillEffect）

### 6.1 效果调度与工厂

- **C++**：`CSSEffectMgr`
  - `AddEffect`：支持 DelayBegin、Begin 失败处理、Update 生命周期
  - `CreateSkillEffect`：按 `ESkillEffectType` + cfg 构造效果实例，支持触发概率
  - `AddEffectsFromCfg`：支持"模块链"与依赖效果

- **Java**：
  - 调度器：`battle/effect/BattleEffectManager`（waiting/active，两队列驱动 begin/update/end）
  - 工厂：`skill/SkillEffectFactory`

- **对齐程度**：部分对齐
  - Java 已具备 waiting/active 两队列与统一生命周期驱动（主干对齐）。
  - **已补齐**：C++ `AddEffectsFromCfg` 的"cfg 链式展开 + 依赖效果 `StopDependedEffect`"核心语义（含顺序挂接与非级联停止边界）。
  - **已补齐（2026-04-01，父英雄重映射验收）**：`BattleEffectChainService.resolveMasterAsHero(...)` 已统一承接 `AddEffectsFromCfg/AddEffectsFromNextCfgs` 的父英雄重映射；`Skill.createSkillEffects/triggerIntervalEffects` 直连主链也已在召唤物/士兵施法时复用 `BattleSession.resolveMasterAsHeroForEffects(...)`，确保主效果、间隔效果与 `USE_SKILL/ATTACK` 被动触发统一归属父英雄。回归由 `BattleEffectChainServiceTest` 与 `SkillMasterRemapTest` 覆盖。
  - 剩余差异主要是个别复杂链路细节的全量一致性验收。


### 6.2 效果类型覆盖

- **C++**：`SSSkillEffect_*` 系列（Caculate/Buf/Range/Fly/Leading/Summon/Move/Purification/Link/Switch...）

- **Java**：`effect/*` + `SkillEffectFactory`（以"最小闭环语义"实现）
  - 已覆盖：`DAMAGE/HEAL/BUFF/DEBUFF/PURIFY/SUMMON/TELEPORT/SHIELD`（其中 `PURIFY` 已按 PurificationCfg 对齐：byType/byID/byEffect）
  - 已覆盖：`RANGE/FLY/LEADING/LINK/SWITCH`

- **对齐程度**：部分对齐
  - 类型"有了"，但复杂类型（投射物/范围/连线/引导）的细节语义仍需持续验收；当前已进一步收口两类高频误差源：一是 `RangeEffect.releaseTimeDelay` 已对齐到 **Begin 同拍与整个 delay 窗口** 都不提前触发扫描，二是 `SkillConfigManager` 已为 `Emit/Range/Leading/Link` 增补独立二进制 parser 回归，避免配置偏移漂移伪装成运行时效果差异。
  - **已补齐（2026-04-07，Leading/Link/AI 收尾回归）**：`SkillManagerTest` 已补 `Leading` 在"运行中目标死亡 / Hero locked target 变化"两条 `checkTargetState` 中断链上的组合回归，锁定 `Skill` 退出 `USING` 后 `RobotUsingSkillCondition(80038)` 立即失败；`LinkEffectTest` 已补 `linkCanBeBreak=false` 的被控负例，`LinkSightCouplingTest` 已补 `unregisterUnit()` 时 watcher 必收 `StopLink` 的清理回归，`SightSystem.onUnitRemoved(...)` 也已同步修正为在链路模型移除时即时按 watcher 补发 `StopLink`。



### 6.3 伤害效果与数值体系

- **C++**：
  - `CSSSkillEffect_Caculate`（公式系统）→ `CSSGameUnit::ApplyHurt`（护甲/穿透/减伤 + 被动触发）

- **Java**：
  - `effect/DamageEffect` + `damage/DamageCalculator`

- **对齐程度**：部分对齐（P0 主链已对齐）
  - **已对齐（主链）**：`effect/DamageEffect` + `DamageCalculator.calculateEffectDamage(...)` 已按 C++ `CSSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 对齐（Add/Mult + 正数 `value++`、暴击口径与建筑不暴击、护甲/穿透/减伤曲线、关键截断点、被动触发参数、普攻暴击 `HPMPChangeReason.BloastHurt`、battle RNG 注入与可复现）。
  - **已补齐（2026-03-09）**：删除历史内部旁路 `calculateDamageInternal(...)` 及其旧辅助公式，保留 `calculateDamage(...)` 仅作兼容代理到 `calculateEffectDamage(...)`，并升级为 `@Deprecated(forRemoval=true)` + 一次性告警，持续推进调用方迁移，避免与 C++ 主链口径分叉。


### 6.4 Buff/Debuff

- **C++**：`CSSSkillEffect_Buf`
  - 互斥 `RejectId` / 覆盖 `ReplaceId` / 堆叠 `ReplaceType`（Forbit/Reset/SingleCaculate）
  - 周期触发（`asSkillIntervalModelList`）
  - start / interval / end 三段子效果链
  - 作为 target 的 `ChildSightObject` 向 watcher 发送 `BuffEffect`
  - `eEffectCAte_PassitiveSkill` 时把 Buff 再托管成 `PassiveSkill`

- **Java**：`buff/BuffManager` + `buff/BuffInstance` + `sight/object/BuffSightObject` + `battle/system/SightSystem`
  - 已支持 `RejectId/ReplaceId/ReplaceType`、`refresh/SetExpired`、intervalNext/endNext、被动类 buff 挂载/卸载被动技能
  - **已补齐（2026-05-07，Buff child 对象化）**：`BuffManager.addBuff/removeBuff/refresh` 已不再把 `BuffEffect` 仅作为"目标 AOI 的直接通知副作用"处理，而是通过 `SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject` 把每个可见 Buff 注册为显式 `BuffSightObject`；新 watcher 进入父单位视野、父单位离开视野、以及 parent 手动 appear/disappear 路径，都改为走 child sight object 的 `onAppearInSight/onDisappearInSight`。回归：`SightBuffSyncTest`。


- **对齐程度**：部分对齐（主链与关键运行态已对齐）
  - 已按 C++ 收口 `RejectId/ReplaceId/ReplaceType(Forbit/Reset/SingleCaculate)`，并对齐 `ResetTime` 与 `SetExpired` 语义（`ReplaceId` 命中时仅置过期一个旧实例）。
  - 已对齐 interval 首跳口径：C++ `m_tBeginDotMilsec = now - interval`，Java `lastTickTime = startTime - interval`。
  - 已明确拆开"Buff 快照补发"和"Passive ChildSight 快照补发"两条链，避免把 `BuffEffect` 与 `NotifyPassitiveSkillLoad/UnLoad` 混成一套实现。
  - **已补齐（2026-04-03）**：`BuffInstance.update(...)` 已补上与 C++ 对等的两条运行时清理边界——`非英雄施法者死亡则移除`、`目标死亡且 bIfClearAtDie=true 则移除`；同时 `SkillConfigManager.parseSkillModelBufCfg(...)` 已把 C++ 二进制配置里的 `bIfClearAtDie` 映射到 Java `EffectConfig.clearAtDie`。回归覆盖：`BuffRuleTest`、`SkillConfigManagerBuffCfgParseTest`。细节沉淀见 `details/05.3.1-Buff系统-互斥覆盖、周期触发与被动挂载边界.md`。

---

## 7. 被动技能与触发链

- **C++**：`SSPassiveSkillMgr` + `CSSPassiveSkill` + `SSPassitiveEffect_*`
  - 被动挂载/触发（多触发源：Move/Hurted/SkillHit/HeartBeat...）
  - 三类典型被动效果对象：`BloodSeek/Rebound/Relive`

- **Java**：`passive/PassiveSkillManager` + `passive/PassiveSkillInstance` + `passive/effect/*`
  - 支持 Add/Remove、按触发类型派发、延迟删除、以及 keeped long-time effects 的 tick 驱动
  - `GameUnit` 已在 `OnStartMove` 触发 `PassiveSkillTriggerType.MOVE`

- **对齐程度**：部分对齐（持续收口）
  - 管理器与长时被动效果驱动已具备；并已补齐"被动类 Buff 挂载/卸载被动技能"闭环（`BuffInstance` 按 `eEffectCAte_PassitiveSkill` 在 Begin/End 调 `PassiveSkillManager Add/Remove`）。
  - 已补齐伤害/命中链路中 `ATTACK/ATTACKED/SKILL_ATTACK` 触发边界去重：`ATTACK` 仅在施法前触发、`ATTACKED` 仅在普攻结算前触发、`SKILL_ATTACK` 仅在非普攻命中触发。
  - 已收口被动触发细粒度口径：`bIfAffectBuilding/Hero/Monster` 目标过滤、`n32Cooldown/n32TriggerRate/n32TriggerInterval` 流水线、以及"仅 Hero 校验/扣除 CP/HP/MP（`HP==cost` 可触发）"。
  - 已补齐 `ConsumeCP` 运行时扣除与表现同步：触发后扣除个人 CP、下发 `NotifyCurCP`，并在 `bIfHasReleaseEffect || bIfSendColdDown` 时下发 `NotifyPassitiveSkillRelease(timeLeft)`。
  - **已补齐（2026-04-01，被动 ChildSight 视野同步）**：`PassiveSkillConfig` 新增 `hasStartEffect` 字段（对齐 `bIfHasStartEffect`），`PassiveSkillInstance.onAdd/onRemove` 在 `hasStartEffect=true` 时建立被动可见性语义。回归由 `PassiveSkillChildSightTest` 覆盖。
  - **已补齐（2026-04-01，被动 ChildSight 视野快照补发）**：最初通过 Battle 层兼容补发对齐 C++ `AddWatcherAndCheck / CheckObjectInSight` 的 childSet 遍历 `OnAppearInSight / OnDisappearInSight` 语义，保证新 watcher 进入视野时也能看到已存在的 `hasStartEffect=true` 被动。回归由 `PassiveSkillSightSnapshotTest`（6 条用例）覆盖。
  - **已补齐（2026-05-07，被动 ChildSight 对象化收口）**：`PassiveSkillInstance.onAdd/onRemove` 已通过 `SightSystem.registerPassiveSightObject/unregisterPassiveSightObject` 把实例注册进 `SightObjectRegistry + bindChild(...)`；`SightSystem.sendAppear/sendDisappear(...)` 已收口为"registry object 优先 + `GameUnit` 批量发送"，`SightNotifyService.sendUnitsAppear/sendUnitsDisappear` 再通过 `notifyBoundChildAppearForWatcher/notifyBoundChildDisappearForWatcher` 触发显式 child object 事件；`BattleNotifyService/BattleSession` 中旧 `notifyPassitiveSkillLoad/UnLoad`、`sendPassiveSkillSnapshotToWatcher/UnloadToWatcher` 兼容入口现已物理删除。回归由 `PassiveSkillChildSightTest`、`PassiveSkillSightSnapshotTest` 覆盖。



---

## 8. AI

- **C++**：`CSSAI_HeroRobot`（配置驱动行为树） + `SSBTree*`（大量 Condition/Action 节点）

- **Java**：
  - `battle/system/RobotAiSystem`（已接入 battle tick，仅对 AI 玩家驱动）
  - `ai/robot/RobotAiConfigManager`：支持 `NotifyRobotAICfgList/NotifyRobotAIPathCfgList` 配置驱动构建行为树
  - `ai/BehaviorTree` + `ai/robot/*`：配置树节点实现 + 硬编码兜底树
  - `battle/combat/BattleCombatAppService` + `battle/world/HeroSkillChaseRuntime` + `battle/world/HeroAutoAttackRuntime` + `battle/combat/HeroAutoAttackSupport` + `battle/system/BattleUnitTickSystem`：共同承接 Hero `AskUseSkill -> want-use-skill chase -> 进距自动起手` 与 `AskAttack -> auto-attack pursue/use-skill heartbeat` 的 Java 对齐主链

  - `ai/AIController`（通用 NPC AI 最小闭环已落地：在 `GameUnit.processHeartbeat` 驱动，并基于 `UnitRegistry` 扫描同 battle 单位）

  - **已补齐（2026-03-12）**：`AIController` 正式按 `Soldier/Wild/Building` 分型挂载：`BattleSession.registerUnit` 改为 `AIController.createForUnit(...)`；`UnitConfigManager` 将 `NPCCfg.eNPCCate` 映射为 `GameObjectType`；`NPC.resolveAiKind/isSoldier` 对齐 C++ `IfSolider`；`Soldier` 改为沿 `occupyPath` 巡逻并在追击超距后回最近路径线段，`Wild` 改为仅在 `CurEnemyGUID` 唤醒并在超距后回出生点清仇恨，`Building` 改为站桩配置（不巡逻/不追击）。
  - **已补齐（2026-03-12，边界）**：`Wild` 仅接受 `Hero` 作为唤醒目标（非 Hero 来源会清空 `CurEnemyGUID`）；`Building` 新增代码级禁止移动保护，避免配置漂移导致建筑追击/巡逻。
  - **已补齐（2026-03-12，Building 召唤例外）**：对齐 C++ `ifChooseWildMonster` 语义：普通建筑忽略 `Wild`，召唤建筑（`masterGuid>0`）允许锁定 `Wild`；同时在 `AIController.selectTarget` 增加策略过滤，避免威胁表旁路目标被误选。
  - **已补齐（2026-04-13，NPC AI 长尾第二轮）**：`AIController.updateThreatTable` 已改为"可见目标保留 threat 基线、离场旧目标才衰减并清表"，避免旧 threat 长驻导致的错误锁敌；`AIController.tryUseSkill` 已改为稳定优先级选择，允许 `self/no-target` 特殊技能先于普通对敌技能尝试释放，不再依赖 `SkillManager` 的 `HashMap` 枚举顺序；`AIController.processStateMachine` 已接入真实 `CASTING/STUNNED` 运行态切换，并在恢复后按目标/锚点返回 `COMBAT/RETURN/IDLE`。回归覆盖：`AIControllerNpcStrategyTest`、`AIControllerChaseBoundaryTest`。

- **✅ 2026-10-28 新增：兵线推进游标阈值 + 普攻 skillId 解析**（commits `14d28611` / `a624023d`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 兵线推进游标阈值 | `c_n32PathPointWatchDist = 250`（`stdafx.h:250`），唯一使用点 `SSAI_Soldier.cpp:75`（Walk 态 250 / 非 Walk 态 1000） | `AIController.SOLDIER_PATH_POINT_WATCH_DIST = 250.0f`（原写死 `isNear(..., 2.0f)`） | ✅ 已对齐 |
  | 普攻是哪个技能 | 不是常量：按配置表 `aun32SkillList[]` 里 `bIfNomalAttack==TRUE` 的那条选出（`SSNPC.cpp:94`、`SSHero.cpp:856`） | `HeroAutoAttackSupport#resolveNormalAttackSkillId`（英雄 `getHeroSkillList`、NPC `npcSkillList`）+ `SkillConfig.normalAttack` 字段 | ✅ 已对齐（原写死 `skillId=1001`，配置表里不存在） |
  | 普攻不能用 skillType 判定 | C++ `ESkillType` 的 1 是 `ESkillType_Plus`，与普攻撞车 | 新增 `SkillConfig.normalAttack`（对齐 `bIfNomalAttack`） | ✅ 已对齐 |
  | 普攻射程 | 用单位 FP 的 `eEffectCAte_AttackDist`，非普攻才用 `fReleaseDist`（`SSGameUnit.cpp:1216-1220`） | 本轮未改动：**射程判距离与自动找目标是两件事，已分离**，删索敌时未触碰任何距离判定 | ⏸ 本轮不涉及 |
  | 回归 | — | `SolderBornHpAndMoveTest`（兵线推进）、`HeroAutoAttackSupportTest`（普攻 ID + 1001 反例）、`VirtualThreadBattleMessageProcessorRoutingTest`（16406 路由） | ✅ 已加 |

  - 【待确认】① 技能起手但无效果尚未实证（已加 `[SKILL_EFFECT]` 日志）；
    ② 自造节点 `RobotAcquireTargetAction`（C++ 无对应 action）**已裁决保留**，扫描半径由 60.0 对齐为
    **`ACQUIRE_SCAN_RANGE = 2000.0`**（20 米，commit `88037038`，依据 `RobotAICfg.xml` 80025 的
    `parameters[0]=20` × 100）；保留原因：**无联调证据前不改变机器人行为**。遗留差异是**排序语义**
    （Java `findNearestEnemyByHate` 仇恨优先、同仇恨按距离；C++ `SSBTreeCon_HasTarget` 纯最近优先）；
    ③ 小兵进入攻击距离后是否会普攻没有测试证据（现有用例敌方远在 6000+ 外）。
  - ✅ **机器人兜底行为树的索敌半径已修正（commit `1c3db908`）**：`DEFAULT_SCAN_RADIUS_FACTOR` 由
    **1（1 米）改为 20（20 米）**（`RobotHeroBehaviorTreeFactory.java:20`，用于 `:97/:124/:135/:161/:169`）。
    C++ 真值：`conf/CSBattleMgr/RobotAICfg.xml` 中 `n32FunctionID=80025`（`CSSBTreeCon_HasTarget`）的
    **8 处 `n32Value` 全部为 `20,<类型>`**（如 `:6022` = `20,2`），`FindAroundGU` 内 `*100` → 2000 世界单位。
    ⇒ 配置树（主路径，经 `RobotAiConfigManager:349` → `RobotHasTargetCondition`）本来就是 20 米且与 C++ 一致；
    **只有配置树不可用时才走兜底树**，所以原缺陷应表述为「兜底路径半径差 20 倍」，不是「机器人索敌失效」。
    **已裁决（2026-10-28）**：**保留兜底树**，采用「改 20」方案（`1c3db908`）；不去树，理由是配置树不可用时仍需一条可用路径，且无联调证据前不改变机器人行为。
  - ⚠️ **两个 60.0：数值相同、量纲也相同（都是世界单位 = 0.6 米），但性质不同**：
    - `RobotHasTargetCondition`：`double r = radiusFactor > 0 ? radiusFactor * 100.0 : 60.0;`
      （`RobotHasTargetCondition.java:44` 附近）——**休眠兜底**，仅 `radiusFactor <= 0` 时走，
      正常路径是「米 × 100」；目前无调用点传 0 或负值。
    - `RobotAcquireTargetAction.ACQUIRE_SCAN_RANGE`（`RobotAcquireTargetAction.java:25`）——**活跃分支**，
      单位是世界单位（`findNearestEnemyByHate` 内 `maxR2 = maxRange * maxRange` 直接与 `dx*dx + dz*dz`
      比较，`TargetSelectionService.java:81/97-98`，没有 ×100）。**2026-10-28 已由 60.0（0.6 米）对齐为
      `2000.0`（20 米）**，commit `88037038`，与 C++ 配置口径（80025 `parameters[0]=20` 米 = 2000 世界单位）一致。
    ⇒ 两个 60.0 的区分（历史）：数值相同、量纲也相同（都是世界单位 0.6 米），但性质不同——本条是活跃分支（已对齐 2000），
    `RobotHasTargetCondition` 的 `radiusFactor <= 0` 回落仍是休眠兜底（无调用点触发）。
    补充：`ACQUIRE_SCAN_RANGE` **全库只有一处引用**——`RobotAcquireTargetAction.java:57` 传给
    `findNearestEnemyByHate`；其入参量纲是裸世界单位（`TargetSelectionService.java:74/:81/:97-98`），
    故 `2000 = 20 米`，**数值上**与 `RobotHasTargetCondition` 配置路径的 `p0(20) * 100` 等价。
    ⚠️ 但**取值方式不同**：`RobotHasTargetCondition` 读下发的 `parameters[0]`（配置变则跟着变），
    `ACQUIRE_SCAN_RANGE` 是 `private static final` 硬编码常量、**不读配置**——改值 ≠ 接上配置。
  - ✅ **已定稿（2026-10-28，commit `80c65b7b` / `51805a4c`）：普攻与技能侧的自动索敌兜底已删除**，
    `TargetSelectionService.DEFAULT_MAX_ACQUIRE_RANGE` 常量随之移除。C++ 依据：`CheckAttackTarget`
    （`SSAI_Hero.cpp:487-498`）要求 `GetLockedTargetGUID() >= 1`、`DoStandNormalAttack`（`:649`/`:651`）同理、
    `SSSkill.cpp:80` 取锁定目标 `NULL` 即失败；失败可观测日志 `[BATTLE_TARGET] no attack target`。
    AUTO 释放档例外：`SSSkill.cpp:80-84` 对 `ESReleaseWay_AUTO` 豁免 NULL 目标失败、
    `SetSkillDir:178-193` 无目标时保持施法者朝向（按朝向空放，既不索敌也不失败）。
    **只放宽 AUTO 档**：`NEED_TARGET` / `NEED_TARGET_NO_TURN` 无锁定目标**仍判失败**，不受本次改动影响
    （守卫用例 commit `5f1f0884`）；`NO_TARGET` 本就不走目标解析。
    完整对照见 `details/05.1.3-技能系统-目标解析与释放方式(AUTO与锁定目标).md`。
    **AUTO 无目标释放不等于不命中**：`FlyEffect`（`FlyEffect.java:702/889/924`）与 `RangeEffect`
    （`RangeEffect.java:247`）都自扫 `session.getAllUnits()`，命中与传入 `targets` 无关；空放的实质影响是
    ① `RangeEffect` 的 `TARGET_CENTER` 中心点退化为施法者位置（`RangeEffect.java:92-104`），
    ② `Damage / Heal / Buff / Debuff` 被 `target == null` 短路。
    （早前「AUTO 空放 RangeEffect 不命中」的说法按代码复核不成立，已更正。）
  - 注：**「普攻射程判距离」与「自动找目标」是两件事**，本次只删索敌，未触碰距离判定
    （射程用单位 FP 的 `eEffectCAte_AttackDist`，`SSGameUnit.cpp:1216-1220`）。
  - 细节沉淀：`details/06.2.2-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md` 第 12 节、
    `details/06.3.2-AI-SkillOutDist候选过滤与自动普攻执行器.md` 第 11 节。

- **明细补充表（2026-10-28，与上一条同一批 commits `80c65b7b` / `51805a4c`）：逐项 C++ 依据与 Java 落点**

  > 上一条「已定稿」给出结论口径，本表给出可复查的源码行号与枚举取值，两者互补、不重复结论。

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 普攻目标来源 | `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）：`LockedTargetGUID < 1` 或目标不存在/非敌 → `eEC_NotEnemy`，**没有半径内自动索敌**；站立普攻 `DoStandNormalAttack()`（`SSAI_Hero.cpp:649-708`）同样以 `LockedTargetGUID > 0` 为唯一入口 | `TargetSelectionService#resolveAttackTargetObjGuid`（删除 `DEFAULT_MAX_ACQUIRE_RANGE=60.0` 与自动索敌分支），失败按 reason 打 `[BATTLE_TARGET]`：no-locked-target / locked-target-missing / locked-target-dead / locked-target-not-enemy | ✅ 已对齐 |
  | 技能目标要求分档 | `CSSSkill::CheckAndSetTarget()`（`SSSkill.cpp:68-95`）：`NO_TARGET` 强制 `pcTarGU=NULL`；`NEED_TARGET*` 无目标 → `eEC_UseSkillFailForNULLTarget`；`AUTO` 被 `!= AUTO` 一句豁免，带 NULL 继续（`SSSkill.cpp:81`） | `Skill.java:209-236`（`NO_TARGET` 清空 / `NEED_TARGET*` 失败）；`BattleCombatAppService#canStartWithoutTarget`（`BattleCombatAppService.java:307-320`）改为只看 `releaseWay == AUTO` | ✅ 已对齐（原判定多带 `&& !cfg.isCanTargetEnemy()`，导致 AUTO+canTargetEnemy 技能放不出来） |
  | AUTO 无目标的朝向 | `CSSSkill::SetSkillDir()`（`SSSkill.cpp:178-193`）先取施法者 `GetCurDir()`，仅在有目标且非建筑时才改为指向目标；唯一调用点 `SSSkill.cpp:530`（Free → Preparing） | 空放回落 `SkillRequestResolution.direct(null, 0L)`；`RangeEffect` 的 `shapeDir` 回落 `caster.getDirection()`（`RangeEffect.java:70-76`） | ✅ 已对齐 |
  | 释放方式枚举 | `ESkillReleaseWay`（`FBAll_Const.h:2376-2381`）：NO_TARGET=0 / NEED_TARGET_NO_TURN=1 / NEED_TARGET=2 / AUTO=3 | `SkillConfig.ReleaseWay`（`SkillConfig.java:60-65`），`LEGACY(-1)` 为过渡态 | ✅ 已对齐 |
  | 机器人索敌 | `SSBTreeCon_HasTarget::Travel()`（`SSBTreeCon_HasTarget.cpp:9-31`）：`FindAroundGU(pos, parameters[0]*100)` → 按 `parameters[1]` 过滤类型 → 取最近 → `SetLockedTargetGUID` | `TargetSelectionService#findNearestEnemyByHate`（独立入口，普攻链路不再复用）+ `RobotHasTargetCondition` | ✅ 已对齐（机器人行为不变） |
  | 回归 | — | `TargetSelectionServiceTest`（无锁定 / 锁定失效返回 0）、`BattleCombatAppServiceTargetingTest`（AUTO 无锁定按朝向空放、AUTO 有锁定仍优先用锁定敌人） | ✅ 已加 |

  - 【待确认】① 与上一条【待确认】② 同一议题（`RobotAcquireTargetAction` **已裁决保留，不摘除**），此处补行号依据：
    节点挂在 `RobotHeroBehaviorTreeFactory.java:191-196`（挂在 :60），扫描半径常量 `ACQUIRE_SCAN_RANGE`
    （`RobotAcquireTargetAction.java:25`）：**已由 60.0（世界单位 0.6 米）对齐为 2000.0（20 米）**，commit `88037038`；
    但**改值不等于接上配置**——它仍是硬编码常量、不读行为树 `parameters[0]`
    （若配置把 80025 的 `n32Value` 改成 15 米，主链路会跟着变而这里不会）。同能力 C++ `SSBTreeCon_HasTarget(80025)`
    的 Java 实现 `RobotHasTargetCondition` 已存在且作为 guard 优先级更高（`RobotHeroBehaviorTreeFactory.java:124/135/161/169`）。
    **半径口径（2026-10-28 现状）**：主链路（有配置树，`:39` 的 `tryBuildBehaviorTreeForHero`）半径来自下发配置
    `parameters[0] = 20` ⇒ 20 米，正常；兜底树常量 `DEFAULT_SCAN_RADIUS_FACTOR`（`:20`）原为 `1`（⇒ 1 米），
    已由 commit `1c3db908` 修正为 `20`。⇒ 两条路径现在都是 20 米，不是“索敌整体失效”；遗留风险是 `AcquireTarget` 仍为硬编码、不随配置变化。
    ② AUTO 空放的实际效果面尚缺运行日志实证（静态读码结论）：`FlyEffect`（`FlyEffect.java:702/889/924`）与
    `RangeEffect`（`RangeEffect.java:247`）**都自扫 `session.getAllUnits()`**，命中与传入 `targets` 无关；
    空放的实质影响有两处——`RangeEffect` 的 `TARGET_CENTER` 中心点退化为施法者位置（`RangeEffect.java:92-104`）、
    `Damage/Heal/Buff/Debuff` 被 `target == null` 短路。
    （2026-10-28 更正：初稿误写为"RangeEffect 只遍历传入 targets、空放不命中"，经代码复核后修正。）
    ③ `NEED_TARGET_NO_TURN` 的 "NO_TURN" 服务端差异未找到落点：C++ `SetSkillDir` 把它与 `NEED_TARGET` 放在同一 case（`SSSkill.cpp:183-184`）。
  - 细节沉淀：`details/05.1.3-技能系统-目标解析与释放方式(AUTO与锁定目标).md`、
    `details/06.3.1-AI-执行器与机器人行为树.md`（2026-10-28 补充节）。






- **进度补充（配置树 + 关键 modelId 子集已补齐）**：
  - 已支持配置驱动树构建，并补齐常用 `modelId`：`80001/80003/80004/80005/80006/80007/80008/80009/80010/80011/80012/80013/80014/80015/80016/80017/80018/80019/80020/80021/80022/80023/80024/80025/80026/80027/80028/80029/80030/80031/80032/80033/80034/80035/80036/80037/80038/80039/80040/80041/80042/80043/80044` 与 `90001/90002/90003/90004/90005/90006/90007/90008/90009`。
  - **已补齐（2026-04-02，组合节点 `Travel` 语义）**：`ai/BehaviorNode` 新增"遍历选动作"协议，`ActionNode` 在遍历阶段只产出自身、`ConditionNode` 只做 guard 判定；`SelectorNode/SequenceNode` 已按 C++ `SSBTreeSelector/SSBTreeSequence::Travel(...)` 改成"guard + fallback action + 最终只执行一个 action"的私有模型，其中 `Sequence` 还显式收口为"必须同时具备非 Action 前置和最终 action"。`RobotHeroBehaviorTreeFactory` 也已改成合法分支结构，避免同一 selector 下多个 direct action 被最后 fallback 覆盖。回归由 `RobotBehaviorTreeCompositeSemanticTest`、`RobotConfigDrivenBehaviorTreeTest`、`RobotSkillSelectionTest`、`RobotBuyItemAbsorbPrepareSkillTest` 覆盖。
  - **已补齐（2026-04-02，Hero 锁定目标 + 持续追击施法主链）**：Java 已新增 `HeroSkillChaseRuntime`，并由 `BattlePlayerRuntimeService` 统一托管 Hero want-use-skill 运行态；`BattleCombatAppService` 现已对齐 C++ `CSSAI_Hero::AskUseSkill(...)` 的"超距不立即失败，而是记忆施法意图并开始追击"语义；`BattleUnitTickSystem` 新增 `processHeroWantUseSkill(...)`，按 500ms 节奏刷新追击，进入施法距离后自动 `startCastSkill(...)`。同时 `BattleMovementAppService` / `lockTarget(...)` 已补齐对 chase state 的主动打断收口，回归由 `HeroWantUseSkillChaseTest` 与 `BattlePlayerRuntimeServiceTest` 覆盖。
  - **已补齐（2026-04-02，battle 内二次入队延迟收口）**：`BattleSession.submitMessage(...)` / `submitCommand(...)` 在 battle 线程内改为直接处理，避免机器人 action 与 message handler 内部的再次自投递多损失一拍；对应 `BattleActorRuntimeTest` 已新增并通过"inline command / inline message"两条断言。
  - **已补齐（2026-04-13，`HasTarget(80025)` 重选最近目标语义）**：`RobotHasTargetCondition.tick(...)` 已对齐 C++ `SSBTreeCon_HasTarget::Travel(...)`，从"旧锁定合法则直接成功"收口为"每次扫描范围内合法候选、按距离取最近并覆写 `LockedTarget`"；`RobotHighFreqNodesSemanticTest` 已新增"旧锁定仍合法但不是最近时也应切最近"的定向回归。
  - **已补齐（2026-04-13，`TransHome(80010/90004)` 常量技能 + `MoveByPath(90005)` 持续推进）**：`RobotTransHomeCondition/Action` 已固定走 `RobotAiConstants.TRANS_HOME_SKILL_ID(100001)`，不再读取 `RobotAICfg.xml` 的 `p0/n32Value`；同时 Java 已新增 `HeroMoveByPathRuntime + BattlePlayerRuntimeService + BattleSession.set/get/clearMoveByPath(...) + BattleUnitTickSystem.processHeroMoveByPath(...)` 的持续路径推进链，手动移动与主动攻击也会清理路径运行态。对应回归覆盖 `RobotHighFreqNodesSemanticTest`、`RobotConfigDrivenBehaviorTreeTest`、`BattlePlayerRuntimeServiceTest`，本轮 43 条定向测试通过。
  - **已补齐（2026-04-14，Hero fallback 战斗决策树第一轮扩面）**：`RobotHeroBehaviorTreeFactory` 已显式补入 `TransHome` 撤退、`MoveByPath(mode=2)` 撤退、直接施法、重选目标施法、技能超距追击、普攻续打、普攻重选/追击、`AcquireTarget` 兜底与 `Idle` 收尾分支，不再停留在仅能"选目标→追击→放技能/普攻"的薄 fallback。新增回归 `RobotSkillSelectionTest#fallbackTreeShouldTransHomeBeforeOtherCombatBranchesWhenLowHpAndNoEnemy`、`#fallbackTreeShouldRetreatByPathBeforeCastingWhenLowHpAndEnemyStillNearby`、`#fallbackTreeShouldChaseLockedTargetWhenPreparedSkillIsOutOfRange`、`#fallbackTreeShouldContinueAutoAttackBeforeChasingLockedTarget`，并联合 `RobotHighFreqNodesSemanticTest`、`RobotConfigDrivenBehaviorTreeTest` 实跑 45 条定向测试，`Failures=0/Errors=0`。
  - **已补齐（2026-04-14，`AskStartAutoAttack/AttackHeartBeat/DoStandNormalAttack` Hero 普攻执行器主干）**：`HeroAutoAttackRuntime` 已从"是否处于自动普攻流程"的薄标记扩成 `PURSUE/USE_SKILL` 两态运行态，并新增追击目标点缓存与 500ms move refresh 时间戳；`HeroAutoAttackSupport.processAutoAttack(...)` 统一承接 battle 入口与 tick 心跳的自动普攻推进，超距时驱动 `moveToPosition(...)` 追击，进距后停移并回落到 `SkillManager.startCastSkill(1001, ...)`；`BattleUnitTickSystem` 也已新增 `processHeroAutoAttack(...)`，使自动普攻在 `WantUseSkill` 之后、路径移动之前每拍推进。同时 Java 还新增 `HeroStandAttackRuntime` 与 `processHeroStandNormalAttack(...)`，把 `DoStandNormalAttack / m_ifStandAttack` 挂到 `auto-attack` 之后、`move-by-path` 之前，只对非 AI Hero 生效，对齐 `CSSAI_HeroRobot::DoStandNormalAttack(...)` 空覆写；主动施法、普通攻击起手、手动移动、单位注销与 cooldown 尾窗清理链也已同步补齐。定向回归 `BattleCombatAppServiceTargetingTest`、`BattleMovementAppServiceTest`、`BattlePlayerRuntimeServiceTest`、`BattleUnitTickSystemTickTest` 共 20 条全部通过。



  - **已补齐（2026-03-12，技能候选过滤）**：对齐 C++ `SkillNotCD(80015)` / `SkillHasCost(80016)` 的两段式过滤：`RobotSkillNotCdCondition` 现仅按冷却过滤，新增 `RobotSkillHasCostCondition` 按 `mana/health` 过滤；`RobotHeroBehaviorTreeFactory` 默认技能链同步插入 `SkillHasCost`，避免配置树与硬编码树语义分叉。



  - **已补齐（2026-03-16，BuyItem/Absorb 守门条件）**：新增 `RobotHasItemToBuyCondition(80003)` 与 `RobotHasEmptyAbsorbSlotCondition(80032)`；前者按 `HeroCfg.buyItemList[nextBuyItemIndex] > 0` 判定是否仍有可买物品，后者按"3 级第一槽、7 级第二槽"规则判断吸附槽是否还有空位，并同步收紧 `RobotBuyItemAction` 的购买序列读取为不回绕。
  - **已补齐（2026-03-24，NoEnemy 系列 + 吸附占用）**：新增 `RobotNoEnemyHeroCondition(80019)`、`RobotNoEnemyCondition(80026)`、`RobotHasAbsorbMonsterCondition(80027)`，并补齐配置映射回归 `RobotConfigDrivenModelIdMappingTest` 与语义回归 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-26，吸附执行态 + 真实吸附成本）**：新增 `RobotAbsorbingCondition(80033)`、`RobotHasCpForAbsorbCondition(80044)`，并将 `80044` 从"最小 CP 门槛"升级为读取 `SNPCCfg.n32ConsumeCP` 的真实吸附成本模型（祭坛归属怪翻倍）；语义回归扩展到 `RobotHighFreqNodesSemanticTest`，消息处理回归扩展到 `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`。

  - **已补齐（2026-03-24，目标/资源侧长尾条件）**：新增 `RobotHasSelfAltarCondition(80028)`、`RobotRandomCondition(80029)`、`RobotLevelBiggerCondition(80030)`、`RobotCpBiggerCondition(80031)`，并在 `RobotConfigDrivenModelIdMappingTest` 与 `RobotHighFreqNodesSemanticTest` 同步补齐映射与语义回归。
  - **已补齐（2026-03-24，战斗判定侧长尾条件）**：新增 `RobotEnemyTargetHpLowerThanHitCondition(80036)`、`RobotNotBeHurtCondition(80040)`、`RobotSkillTypeCheckCondition(80041)`、`RobotCheckAttackTargetCondition(80043)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-25，怒气/回城/野怪类型侧长尾条件）**：新增 `RobotFullFuryCondition(80035)`、`RobotHeroInSpringCondition(80039)`、`RobotMonsterTypeCondition(80042)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。**补充收口（2026-03-26）**：`80035` 的 Fury 满值判定已统一走 `Hero.hasFullFuryValue()`，不再在 AI 节点内重复展开 `mana` 近似逻辑；`NotifyFuryValue(51)` / `NotifyFuryState(52)` 的 Java 下行构包已收口到 `BattleNotifyService`，其中 `FuryState` 继续走 AOI watcher 广播，而 `FuryValue` 与重连单播则通过 `sendToHeroOwnerAndObservers(...)` / `sendFuryValueSnapshotToWatcher(...)` 区分 public/private 两类路由。




  - **已补齐（2026-03-25，开局/兵力/血量/技能类型侧条件）**：新增 `RobotGameInStartTimeCondition(80001)`、`RobotHeroNumLowerCondition(80011)`、`RobotSelfHPLowerCondition(80012)`、`RobotHaveSkillByTypeCondition(80014)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-25，购买/定身/保护友军侧条件）**：新增 `RobotHasCpToBuyItemCondition(80004)`、`RobotRestrainCondition(80008)`、`RobotFriendHeroHurtedCondition(80020)`、`RobotEnemyHeroAttackFriendHeroCondition(80021)`。
  - **已补齐（2026-03-27，购买成本链与合成长尾）**：`RobotHasCpToBuyItemCondition(80004)` 已改为通过 `UnitConfigManager.buildGoodsBuyPlan(...)` 计算补差价后的真实购买成本，继续保持 C++ `HasCpToBuyItem` 使用个人 CP 做门槛判断；`VirtualThreadBattleMessageHandler.handleBuyGoods(...)` 则已进一步对齐 `AskBuyGoods` 的 `TryDownCompose/TryUpCompose`、`bUniqueID/un32UniqueTypeID`、`n32OverlapTimes` 与 `NotifyGoodsInfo` 同步主干，`80004 -> 90002 -> AskBuyGoods` 的购买语义现已完成二次收口。


  - **已补齐（2026-03-25，爆气/祭坛投放动作）**：新增 `RobotFuryExpersionAction(90007)`、`RobotPutAltarMonsterAction(90008)`，并打通 `AskGasExplosion(16400)` 的 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler` 路由闭环。**补充收口（2026-04-03）**：成功爆气后现已补发 `FuryState -> FuryValue -> NotifySkillInfo -> NotifyHeroInfo`；怒气运行态超时结束时，`BattleUnitTickSystem` 会按 C++ `CheckFuryRunEnd` 语义补发 `FuryState + NotifySkillInfo`，用于技能槽 remap 回普通槽位并清零私有 CD；重连路径 `handleAskEnterBattle` 继续通过 `sendReconnectHeroPrivateSnapshots(userId)` 给玩家自己单播 `NotifyGoodsInfo(89)`、`NotifySkillInfo(39)`、`FuryValue(51)`、`FuryState(52)`、`AbsorbRes(67)` 五段私有快照。回归锁定在 `BattleNotifyServiceTest`、`BattleUnitTickSystemTickTest`、`VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 与 `VirtualThreadBattleMessageHandlerEnterBattleTest`。




















  - 目标选择：锁定目标优先；无锁定目标时按 C++ `GetHateLevel` 类型优先级选敌，同优先级取最近。

- **对齐程度**：部分对齐（配置树、Hero want-use-skill 主链、battle 内二次入队延迟，以及 robot 同拍输入窗口/100ms cadence 已完成第二轮收口；剩余差距主要在 `effect/passive` 相序、更细的节点级 cooldown 边界以及若干长尾数值/资源语义）



---

## 9. 视野（Sight/AOI）

- **C++**：`CSSightMgr` + `CSSight` + `ISSightObject/ISSightLight`
  - 增量同步（Appear/Disappear）
  - ChildSightObject（buff/挂件跟随）
  - 500ms 全量 + Sensitive 高频优化
  - OB 全图视野
  - `enum ESightType { ESightType_Normal, ESightType_OB }`（视野判定机制）
  - 多个 `CSSight` 实例（视野分组，如阵营、专用）

- **✅ 已实现（2026-05-11，移除 SightKey，完全对齐 C++ 对象引用设计）**：Java 侧已完全对齐 C++ `CSSight` 的对象引用设计：
  1. **已删除 `SightGroup.java` 枚举**：C++ `ESightType` 只描述视野判定机制（DEFAULT/OB），分组通过多个 `CSSight` 实例实现，不需要 `SightGroup` 枚举。
  2. **已删除 `SightKey.java` 类**：C++ `CSSight` 没有键值概念，而是通过对象指针（`CSSight*`）引用。Java 侧已移除 `SightKey`，改为直接持有 `CssSight` 引用。
  3. **`CssSight` 独立类**：对齐 C++ `CSSight` 的独立类设计，无 `key` 字段，构造方法为 `CssSight()`（无参）。
  4. **`CssSightMgr` 管理多个 `CssSight` 实例**：
     - `sightList` 字段：`List<CssSight>`（对齐 C++ `m_SightVec`）
     - `watcherToSightMap` 字段：`Map<Long, CssSight>`（用于快速查找 watcher 所属的 CssSight）
     - 方法签名：所有接受/返回 `SightKey` 的地方已改为 `CssSight` 引用
  5. **调用者持有 `CssSight` 引用**：`SightSystem` 持有 `defaultSight`、`campSight`、`specialSight`、`obSight` 字段（均为 `CssSight` 类型），通过 `mgr.createSight()` 创建并持有引用。

  **对齐效果**：
  - ✅ Java 侧现在完全对齐 C++ 的 `CSSight*` 对象引用设计
  - ✅ 消除了不必要的 `SightKey` 中间层
  - ✅ 简化了 API 签名（直接传递 `CssSight` 引用）
  - ✅ 更贴近 C++ 的设计语义

  回归：`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`、`CssSightSourceAdapterTest`。
  参考：Change 文档 `openspec/changes/remove-sightkey-align-cpp/`、设计说明 `details/10-视野系统-移除SightKey对齐C++设计说明.md`。

- **Java**：`battle/system/SightSystem` + `sight/cssight/CssSightMgr` + `sight/cssight/CssSight`（独立类，对齐 C++ `CSSight` 独立类设计）
  - 可见集合增量 diff（Appear/Disappear）
  - ChildSightObject（bind/unbind + 立即补发）
  - 500ms 全量 + 非全量仅敏感对象
  - 支持统一隐身入口 + 最小反隐 hook：通过 `GameUnit.isInvisibleForSight()` 过滤不可见对象（当前含 `BuffType.STEALTH` 与额外运行时隐身计数），并支持 watcher 侧 `canRevealInvisibleForSight()` 让隐身目标继续走正常距离/Light 判定
  - Hero 进入视野时补发 `NotifyHeroInfo` 快照（`BattleSession.sendHeroInfoSnapshotToWatcher` + `SightSystem.sendAppear`），对齐 C++ `CSSHero::OnAppearInSight` 的 level/exp/fury/absorb 附加同步；回归：`SightNewWatcherSnapshotTest`
  - **battle 广播路由收口（2026-04-03，文档验收）**：Java 已明确拆成两条承载线：`SightSystem.sendAppear/sendDisappear` 负责可见性切换时的 `GOAppear/Disappear + Range/Link + Buff/Passive/HeroInfo/State` 快照补发，`BattleNotifyService.sendToVisibleOrBroadcast(anchorGuid, ...)` 负责运行时 AOI 定向广播；整体对应 C++ 的"`ISSightObject::OnAppearInSight/OnDisappearInSight` + `CSSBattle::SendMsgToAllWatcher/SendMsgToSelfAndOB/SendMsgToOB/BroadMsgToGC`"分层。细节沉淀见 `details/07.3.2-视野与广播系统-广播分层与消息路由.md`。

  - 虚拟 SightObject（trap/私人特效/关卡物件）：按 owner-sight/强制可见策略纳入 AOI（`registerOrUpdateTrapModel/registerOrUpdatePrivateEffectModel/registerOrUpdateLevelObjectModel/registerOrUpdateSpecialLevelObjectModel`），并纳入 tick 对象快照保证"新 watcher"可见索引补齐；回归：`SightCategoryPolicyTest` + `SightVirtualObjectNewWatcherTest` + `SightSpecialKeyScopedVisibilityTest`


  - SPECIAL 可广播效果对象（Range）路由：`notifySkillModelRangeInSpecialSight/notifySkillModelRangeEndInSpecialSight` + `registerOrUpdateSpecialRangeModel/unregisterSpecialRangeModel`，并补齐 `notifySkillModelLeadingByAnchor`（按锚点对象路由 Leading 广播），支持专用 sightKey 容器可见；回归：`SightSpecialRangeRoutingTest`
  - **已补齐（2026-04-16，owner/light 生命周期与 SPECIAL 断线边界）**：`SightSystem.onUnitRemoved(...)` 现已统一接入 `cleanupOwnedSightModelsOnUnitRemoved(...)`，会在单位退场时同步回收 caster/owner 派生的 `Range + TRAP + PRIVATE_EFFECT`，并通过 `unregisterRangeModelInternal/removeSightLightFromCamp/unregisterVirtualModel` 清理 `sightExtraLights` 与旧可见索引；`SightSystem.getWatchersForPosition(...)` 也已合并 `hero light + sightExtraLights`，让普通 Range 能在创建当拍把 `RangeEffect` seed 给远端同 camp watcher；`getWatchersBySpecialSightKey(...)` 则已过滤 `disconnectedWatchers`，避免 `SPECIAL Range / scoped level object` 把断线 watcher 重新种回 AOI。回归：`SightRangeLightLifecycleTest`、`SightDisconnectWatcherCleanupTest`、`BattleWorldLifecycleServiceTest`。
  - **新增验收结论（2026-04-24，多 Sight 容器 3 槽约束）**：`CssSightMgr` 已新增 `objectToSightRefs` 作为 Java 版 `sightArray[3]` 的运行时账本，并通过 `tryAcquireSightSlot/releaseSightSlot` 将 `MAX_SIGHTS_PER_OBJECT = 3` 统一接入 tick diff、new watcher seed、removeWatcher、external visibility add/remove；`SightSystem` 也已新增 `resolveWatcherSightKey(...) + addVisibleObjectForWatcher/removeVisibleObjectForWatcher`，把 `Range/Link/child/virtual object/summon/owner-only visible` 的即时 seed/cleanup 路径全部收口到同一套约束。专项回归：`CssSightMgrExtraLightTest.objectShouldRejectFourthSightContainer()`、`SightRangeLightLifecycleTest.rangeSeedShouldRespectMaxSightContainers()`；并已通过 `sight-targeted-tests.log`（11/0/0）、`scene-server-full-test.log`（716/0/0）与 `full-build-after-sight-limit.log`（`Reactor Summary ... SUCCESS` + `BUILD SUCCESS`）验证。
  - **已补齐（2026-05-15，Range Light 生命周期回归收口）**：`SightSystem.registerOrUpdateRangeModelInternal(...)` 现已确保普通 Range 首次创建/换 camp 时都把 `RangeSightObject` 正式挂入对应 `campToSight` 的 `lightSet`，并同步补齐 `CssSight.camp` 元数据；`getSightForWatcher(...)` 的即时 seed fallback 也已调整为 `OB -> SPECIAL -> CAMP -> DEFAULT`，避免 SPECIAL watcher 被误判进 camp 容器、导致普通 Range seed 误占第 4 个 sight 槽。与此同时，`unregisterRangeModelInternal(...)` 已改为先从 camp sight 移除 light、再注销 registry，并在 Range add/remove 后强制下一拍做 full diff，从而让 extra light 对非 Sensitive 敌人的揭示/回收都能按帧生效。定向回归：`SightRangeLightLifecycleTest`、`BattleWorldLifecycleServiceTest`、`SightSpecialRangeRoutingTest`、`SightDisconnectWatcherCleanupTest`。
  - **已补齐（2026-04-29，接口化骨架第一阶段）**：围绕"保留 `CssSightMgr` 算法骨架、恢复 `ISSightLight/ISSightObject` 契约"这一目标，Java 侧已先落第一阶段兼容骨架：新增 `sight/api/ISSightLight`、`ISSightObject`、`SightContext`，新增 `sight/registry/SightObjectRegistry`、`SightLightRegistry`、`DefaultSightRegistryCenter`，新增 `sight/bridge/CssSightSourceAdapter`，并在 `SightSystem` 内通过 `sightRegistryCenter + sightContext + sourceAdapter` 把新接口层接到 `cssSightMgr.tick(...)` 前面。当前策略是"已注册接口对象优先、未迁移对象继续回落 legacy source/sink"，因此对象建模入口已开始收口。定向回归：`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`。
  - **已补齐（2026-04-29，接口化重构第二阶段首轮接线）**：`RangeSightObject`、`LinkSightObject`、`VirtualSightObject` 已进入 `sight/object`，并已在 `SightSystem` 的 `registerOrUpdateRangeModelInternal/registerOrUpdateLinkModel/registerOrUpdateVirtualModel` 中完成对象实例注册；其中 `RangeSightObject` 还会同步接入 `registerLight/unregisterLight`，`unregisterRangeModelInternal/unregisterLinkModel/unregisterVirtualModel` 以及 `onUnitRemoved(...)` 内的 Link 回收路径也已补齐 registry 清理。这样 `CssSightSourceAdapter` 在 `CssSightMgr.tick(...)` 的 diff 回调中，已能让 `Range/Link/Virtual` 优先走新对象实现的 `position/visibility/appear/disappear` 语义，而不是再落回旧 `SightSystem` 分支。当前仍保留 `RangeSightModel/LinkSightModel/VirtualSightModel` 作为运行时数据容器，因此更准确的口径是"第二阶段首轮接线已完成，但旧分支尚未清退"。定向回归：`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`。
  - **已补齐（2026-04-29，接口化重构第三阶段最小接线）**：`GameUnitSightAdapter` 已进入 `sight/object`，并通过 `BattleWorldLifecycleService.registerUnit(...) -> SightSystem.onUnitRegistered(...)` 自动注册到 `SightObjectRegistry + SightLightRegistry`；`SightSystem.onUnitRemoved(...)` 也会同步回收单位对应的 object/light registry。当前 `GameUnitSightAdapter` 已承接单位的坐标、可见性、隐身/反隐、CAMP 容器归属、owner always-visible、sensitive 与 light 半径语义，因此 `GameUnit` 已开始进入统一接口契约。定向回归：`SightGameUnitAdapterTest`。
  - **已补齐（2026-04-29 ~ 2026-05-07，接口化重构第四到第六阶段首轮收口）**：已新增 `sight/notify/SightNotifyService`，并将 `RangeSightObject`、`LinkSightObject`、`GameUnitSightAdapter`、`BuffSightObject`、`PassiveSightObject` 的 `onAppearInSight/onDisappearInSight` 统一委托给该服务；`SightSystem.sendAppear/sendDisappear(...)` 也已继续收口为"registry object 优先 + unit 批量发送"的统一分发，不再保留 `Range/Link` 类型大分派，也不再依赖 unit missing 时的通用 `DisappearInfo` fallback。与此同时，`BattleWorldLifecycleService.unregisterUnit(...) -> SightSystem.onUnitRemoved(...)` 已调整为先走对象化 Disappear，再回收 parent/child 的 object/light registry，保证单位退场路径与普通 AOI diff 共享同一套 `ISSightObject` 发送链。至 2026-05-07，`BattleNotifyService/BattleSession` 中的 `notifyBuffEffect`、`notifyPassitiveSkillLoad/UnLoad`、`sendPassiveSkillSnapshotToWatcher/UnloadToWatcher` 兼容入口也已物理删除。定向回归：`SightBuffSyncTest`、`PassiveSkillChildSightTest`、`PassiveSkillSightSnapshotTest`、`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`、`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`、`SightGameUnitAdapterTest`。
  - **✅ 已实现（2026-05-09，`ISSightLight.IsInSight` default 方法）**：`ISSightLight` 接口已新增 `default boolean isInSight(double x, double y, SightContext ctx)` 方法，对应 C++ `ISSightLight::IsInSight(float x, float y)`。该方法在 `CSSight::IsInSight(ISSightObject* pSObject)` 中被调用（遍历 `m_sightLishtMap` 中的所有光源，调用 `pLight->IsInSight(pObject->GetSightPosX(), pObject->GetSightPosY())`）。Java 侧 `ISSightLight.isInSight()` 已实现圆形判定逻辑，坐标转换：C++ Y → Java Z。测试覆盖：`CssSightMgrDoSightDiffIntegrationTest`（4个集成测试）、`CssSightMgrExtraLightTest`（2个光源管理测试）。

  - Link 对象按 target child-sight 可见性路由：`registerOrUpdateLinkModel/unregisterLinkModel` + `notifySkillModelStartLink/notifySkillModelStopLink`，支持目标进入/离开视野时自动 Start/StopLink；回归：`LinkSightCouplingTest`









- **对齐程度**：基本对齐（OB/CAMP/SPECIAL 最小闭环已具备；owner-sight 已补齐"Range/场域对施法者恒可见"+"Range 挂载 CAMP sight 时同阵营强制可见（owner==sight）"+"普通 Range 作为 extra light 的即时 seed"+"单位移除时 owner/caster 派生 `Range + TRAP + PRIVATE_EFFECT` 统一清理"+"SPECIAL sightKey 分组可见"+"SPECIAL Range 专用路由并可按锚点对象路由 Leading 广播"+"SPECIAL/断线 watcher 不会被即时 seed 回 AOI，需等 `rebuildWatcherVisibilityForReconnect(...)` 恢复"+"Link 按 target child-sight 可见性自动 Start/Stop 广播"+"多 Sight 容器最多 3 槽并在 tick/即时 seed/cleanup 主链统一 enforce"+"Hero/召唤物/祭坛 icon 三类附加快照"+"断线 watcher 当帧退订、重连 world replay 恢复"的最小语义；并已补齐 `ReportAltarStrawSolder(16397)` / `BornSoler` 的祭坛正式业务链（入口路由、吸附槽消费、祭坛运行态、定时出兵、BornSoler 广播、死亡回写，回归：`VirtualThreadBattleMessageHandlerAltarTest`、`AltarBornSoldierSpawnTest`）；当前剩余的主要视野长尾缺口已不再是 `MAX_SIGHTS_PER_OBJECT` enforce，而是更多 sight 类型扩面与更细运行态边界继续验收）










  - **❌ 不移植（2026-05-09 核实为死代码）**：C++ `CSSightTool`（`GetSightCellValue`/`GetSightPos` 无任何调用点）和 `CSSightLight`（从未被实例化）均为死代码，Java 侧不移植。对应 Java 文件已删除。`ISSightLight` 接口本身活跃使用（被 `CSSGameUnit`、`CSSSkillEffect_Range` 实现），Java 侧 `ISSightLight` 接口已对齐。

- **✅ 2026-10-27 新增：光源半径对齐 3000 + 同阵营 owner 旁路**（change `fix-sight-range-align-cpp`，commit `180ff752`）

  | 项 | C++ 事实 | 修复前 Java | 修复后 Java 落点 |
  | --- | --- | --- | --- |
  | 单位光源半径 | `CSSGameUnit::GetLightDistance()` 恒返回硬编码 **3000**（`SSGameUnit.h:154`，virtual 但全库无 override） | `DEFAULT_SIGHT_RANGE=35`、`MAX=200` 钳制 | `GameUnitSightAdapter:23-24` 与 `SightSystem:63-64` 均改为 3000；`GameObject:60` 默认值 1000 改为 3000 |
  | 同阵营可见性 | `EnterBattle` 的 `AddSightLight(pcGO, pcGO, campID)`（`SSBattle_Scene.cpp:66-68`）→ `CSSight::AddSightLight` 的 `SetOwner(this)`（`SSight.cpp:42-46`）→ `AddSightObject`（`SSightMgr.cpp:79-81`）与 `CheckObjectInSight`（`:236-241`）对 `owner==sight` **直接判可见 / 直接 return，跳过距离圆** | `GameUnitSightAdapter#isInSightContainer` 是返回 false 的 TODO stub | `GameUnitSightAdapter:95-104` 实现为「阵营 sight 且 `unit.getCamp()==sight.getCamp()` 则 true」 |
  | 误读常量澄清 | `c_SightCellSize=200`（`SSightTool.h:20`）是已废弃的格子化视野、**无调用点**；`n32Visibility` 是死字段（`SSCfgMgr.cpp:891` 解析后无人读） | 200 曾被当成视野上限 | 文档化为死代码，禁止照抄 |

  - **验证基线**：3000 以内敌方可见；3000 以外敌方不可见（4694 处的野怪看不见是**正确行为**）；同阵营建筑/单位不受距离限制。
  - C++ 侧 3000 的量级校验：地图 `1001.map` 文件头 = 1001 / 300 / 200，配 `c_n32CellSize=100`（`FBAll_Const.h:92`）→ 世界约 30000×20000，3000 约等于 30 格。
  - 细节沉淀与【待确认】：`details/07.1.4-视野系统-光源半径与同阵营owner旁路.md`（含 `visibilityRange` 配置覆盖分支属自造语义、Java 用阵营相等模拟 owner 指针、边界值严格小于、OB 旁路未验证）。

---

## 10. 吸附属性加成（ChangeFPInAbsorb）

### 10.1 C++ 语义

- **C++**：`CSSHero::ChangeFPInAbsorb(const SNPCCfg& pNPCCfg, bool bAdd)`
  - 遍历 `pNPCCfg.n32AbsorbAttriChange[eEffectCate_None..eEffectCate_Restrain]`（固定值加减）
  - 遍历 `pNPCCfg.n32ConsumePer[eEffectCate_None..eEffectCate_Restrain]`（百分比千分比加减）
  - 调用 `ChangeFPData((EEffectCate)i, n32ChangeNum, n32Persent, bAdd)` 做属性修改
  - 吸附时 `bAdd=TRUE`（加属性），解吸时 `bAdd=FALSE`（减属性）
  - 调用方：吸附成功时 `SSAI_Hero.cpp:403` 调 `ChangeFPInAbsorb(*cfg, TRUE)`；解除吸附时 `SSHero.cpp:1067` 调 `ChangeFPInAbsorb(*cfg, FALSE)`

- **Java**：
  - `UnitConfigManager.parseNpcCfg()`：解析 `SNPCCfg.n32ConsumePer[23]`（offset=252）与 `n32AbsorbAttriChange[23]`（offset=344），存入 `UnitConfig.absorbFpEntries`
  - `BattleSpecialActionAppService.applyAbsorbFpChanges(hero, entries, add)`：静态方法，按 `effectCate` 映射到 Hero 属性做加减
  - `BattleSpecialActionAppService.absorbMonster()`：吸附成功后调 `applyAbsorbFpChanges(hero, entries, true)`；覆盖旧槽前先调 `applyAbsorbFpChanges(hero, oldEntries, false)` 回退旧属性
  - `BattleSpawnSystem.removeHeroAbsorbByMonsterType()`：祭坛出兵覆盖吸附槽时，清槽前先回退属性

- **对齐程度**：已对齐（2026-03-31）
  - C++ `n32ChangeNum`（固定值）→ Java 直接属性加减（如 `setPhysicalAttack(getPhysicalAttack() + delta)`）
  - C++ `n32Persent`（百分比千分比）→ Java 百分比属性加减（如 `setLifeSteal(getLifeStealPermilleInt() + percentDelta)`）
  - 覆盖范围：effectCate 5(PhyAttack)~41(SpellVamp) 的所有主干属性类型
  - **回归测试**：`AbsorbFpChangeTest`（5 条：固定值加减、百分比加减、空列表守卫、null 守卫、覆盖槽回退）

当你看到某段 Java 逻辑时，可以用下面的关键词反查 C++ 源码：

- **移动稳定性**：`predictStepBlocked/tryTurnDir/repath` → C++ `TestNextStepMove/TryTurnDir/ReFindPath`
- **技能状态机**：`SkillState` / `PREPARING/RELEASING` → C++ `CSSSkill::HeartBeat`
- **效果调度**：`BattleEffectManager` → C++ `CSSEffectMgr::OnHeartBeat`
- **Buff 叠层/驱散**：`BuffManager` / `dispel` → C++ `CSSSkillEffect_Buf` / `CSSSkillEffect_Purification`
- **位移/回城/传送**：`TELEPORT/ForceMove` → C++ `CSSSkillEffect_Move` + `CSSMoveMgr`
- **AOI/Appear/Disappear**：`SightSystem` → C++ `CSSightMgr::CheckObjectInSight`

如果你愿意，我也可以在你指定的某个 Java 文件上做"逐方法"对照（每个方法标注对应 C++ 函数和调用链）。

---

## 11. P0 FLY/RANGE 对齐清单（模块-函数-测试三级矩阵）

> 更新时间：2026-03-03（本轮继续补齐复杂效果组合的被动/表现边界并回归，含 FLY 命中队列时序）。

### 11.1 RANGE（`CSSSkillEffect_Range` ↔ `RangeEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义（本轮） | 回归测试 |
|---|---|---|---|
| RANGE 生命周期 | `RangeEffect.onBegin` | Begin 立即触发一次 interval；首次后 `nextIntervalAt=startTime+interval` | `RangeEffectTest.intervalScanTriggersTargetsInRange` |
| RANGE 生命周期 | `RangeEffect.onUpdate` | `duration` 用严格 `>`；`duration<=0` 在 begin 后下一帧结束 | `RangeEffectTest.rangeHasEffectFalseSkipsDownlinkButKeepsLogic` |
| RANGE releaseTimeDelay | `RangeEffect.onBegin/onUpdate` + `EffectConfig.releaseTimeDelay` | 对齐 C++ `n32ReleaseTimeDelay`：Begin 同拍与整个延迟窗口内都不提前触发命中扫描（C++ `Begin()` 末尾直接调 `Update(now,0)`，而 `Update` 先检查 delay） | `RangeEffectTest.releaseTimeDelayShouldSuppressEarlyScans` |

| RANGE 次数+存活 | `RangeEffect.onUpdate` | 对齐 C++ 三段式：次数用完后仍等 lifeTime 到期才结束（作为视野对象存活） | `RangeEffectTest.rangeTimesExhaustedStillAliveDuringLifeTime` |
| RANGE 次数语义 | `RangeEffect.tryTriggerInterval` | `rangeTimes<=0` 不触发 interval 链；按"触发次数"计数 | `RangeEffectTest.rangeTimesZeroShouldNotTrigger`、`RangeEffectTest.rangeTimesLimitsIntervalTriggers` |
| RANGE next 链路 | `RangeEffect.tryTriggerInterval` | `intervalNextEffects`（结构化）优先于 `intervalNextEffectIds` | `RangeEffectTest.intervalStructuredNextShouldBePreferred` |
| RANGE 表现下行 | `RangeEffect.onBegin/onEnd` | `bIfHasEffect=false` 不下行 `RangeEffect/RangeEffectEnd`，逻辑仍生效 | `RangeEffectTest.rangeHasEffectFalseSkipsDownlinkButKeepsLogic` |
| RANGE 命中被动边界 | `RangeEffect.tryTriggerInterval` + `SkillEffect.triggerHitPassive` | 即使 `intervalNextEffects/Ids` 为空，命中目标仍触发 `OnSkillHitTarget` 语义（`SKILL_ATTACK`）；仅"效果链展开"可为空 | `RangeEffectTest.noIntervalNextShouldStillTriggerHitPassive` |
| RANGE 扇形中心重合 | `RangeEffect.tryTriggerInterval` SECTOR 分支 | 对齐 C++ `checkPos.Equal(m_CurPos)` 特判：目标与 AOE 中心重合时直接命中 | `RangeEffectTest.sectorCenterOverlapShouldHit` |
| RANGE effect 级目标过滤 | `EffectConfig.isTargetAllowed` + `RangeEffect.tryTriggerInterval` | 对齐 C++ `CheckHitTargetCamp + CheckHitTargetType`：场域扫描同时按 camp 与 Hero/Monster/Building 三维过滤，不再只看 `targetType` | `RangeEffectTest.rangeShouldSkipBuildingTargetsWhenAffectBuildingFalse` |



### 11.2 FLY（`CSSSkillEffect_Fly` ↔ `FlyEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义（本轮/P0） | 回归测试 |
|---|---|---|---|
| FLY 发射与分支 | `FlyEffect.onBegin` | 覆盖 `FOLLOW/DIRECT/BOOMERANG/BOUNCE/BOUNCE_NO_REPEAT/AREA/AUTO_FIND`；多投射物角度散射 | `FlyEffectTest.triggersHitNextEffectsWhenArrived_follow` |
| FLY 表现层取点 | `UnitConfigManager.parseHeroCfg/parseNpcCfg/applyTo` + `GameUnit.getEmitPosition/getOnHitPosition` + `FlyEffect.onBegin/updateFollow/updateBounce/updateBoomerang` | 对齐 C++ `GetEmitPos/GetOnHitPos`：Hero/NPC 的 `cEmitPos/cOnHitPos` 已接入运行态，投射物起飞点、追踪命中点、回旋返手点与 emit 协议 targetPos 均改走 `emitPos/onHitPos`（含基类 fallback） | `FlyEffectTest.directShouldStartFromCasterEmitPosition`、`FlyEffectTest.followShouldTrackTargetOnHitPosition` |
| FLY Warmup | `FlyEffect.onUpdate` | 发射后 50ms 内不推进（对齐 C++ 保护窗） | `FlyEffectTest.directShouldHitTargetWithSmallTicks` |

| FLY 命中结算时序 | `FlyEffect.processPendingHits/queueHit` | 对齐 C++ `m_lEmitHitTargetArr`：本帧碰撞仅入队，下一帧统一触发命中被动与 `hitNext` 链 | `FlyEffectTest.triggersHitNextEffectsWhenArrived_follow`、`FlyEffectTest.bounceNoRepeatChainsToNextTarget` |
| DIRECT 碰撞 | `FlyEffect.updateDirect` + `collectHitTargetsAtPoint` | 先碰撞后移动；穿透可多目标，非穿透首目标即结束 | `FlyEffectTest.directPenetrateHitsMultipleTargets`、`FlyEffectTest.directNonPenetrateStopsAtFirstHit` |

| BOUNCE 链路 | `FlyEffect.updateBounce/onBounceHit/findNextBounceTarget` | 命中后按范围选下一跳；`BOUNCE_NO_REPEAT` 去重 | `FlyEffectTest.bounceNoRepeatChainsToNextTarget` |
| BOOMERANG 回旋 | `FlyEffect.updateBoomerang` | lifeTime 到期转向并下行 turn；返回施法者后结束 | `FlyEffectTest.boomerangTurnsBackAndEndsWhenReturned` |
| AREA interval | `FlyEffect.updateArea` | `nextAreaEffectTime` 固定步长推进；周期 AoE 可重复命中 | `FlyEffectTest.areaHitsTargetsByInterval` |
| FLY isDestroyed 守卫 | `FlyEffect` 全 18 处 `isDead()` 检查 | 对齐 C++ `GetExpire()`：在所有目标/施法者存活判断处补充 `isDestroyed()` 前置检查，防止"已标记 destroyed 但 dead 尚未设置"时间窗口内继续命中/追踪 | `FlyEffectTest.followEndsWhenTargetDestroyed`、`FlyEffectTest.directSkipsDestroyedTargetInCollision` |

### 11.3 与视野/广播耦合回归（RANGE 相关）

| 模块 | Java函数（迁移承载点） | 对齐语义 | 回归测试 |
|---|---|---|---|
| RANGE CAMP 可见性 | `BattleSession.notifySkillModelRange/RangeEnd` + `SightSystem.registerOrUpdateRangeModel` | 场域挂载 CAMP sight 后同阵营可见 | `SightRangeLightLifecycleTest` |
| RANGE SPECIAL 路由 | `BattleSession.notifySkillModelRangeInSpecialSight/RangeEndInSpecialSight` + `SightSystem.registerOrUpdateSpecialRangeModel` | SPECIAL sightKey 分组可见与下行路由一致 | `SightSpecialRangeRoutingTest` |

### 11.4 LEADING（`CSSSkillEffect_Leading` ↔ `LeadingEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义 | 回归测试 |
|---|---|---|---|
| LEADING isUsingSkill 生命周期 | `LeadingEffect.isUsingSkillEffect` | 对齐 C++ `m_isUsingSkill`：构造 TRUE → Begin TRUE → End FALSE（动态状态量，不再硬编码 `return true`） | `LeadingEffectTest.isUsingSkillEffectLifecycle`、`LeadingEffectTest.isUsingSkillEffectFalseAfterInterrupt` |
| **P0 LEADING 中断路径 stopDependentEffects 修复** | `LeadingEffect.onUpdate` + `LeadingEffect.onEnd` | **修复前**：中断条件调 `forceStop()` → `end()` 跳过 `stopDependentEffects()` → 依赖效果泄漏。**修复后**：中断条件直接 `return true`（走正常 `end()` 路径），`end()` 无条件执行 `stopDependentEffects()`；失败时 `onEnd()` 设 `suppressEndNextEffects=true` 对齐 C++ 仅 `eLeading_Success` 时 `AddEffectsFromCfg` | `LeadingEffectTest.interruptShouldStopDependentEffects` |
| **P1 LEADING 目标惰性重选删除** | `LeadingEffect.onUpdate` | 删除 `checkTargetState` 块内 `leadingTarget==null` 时的 `selectTarget()` 重选逻辑，对齐 C++ `target==NULL` 直接 `return eEC_EffectEnd` | `LeadingEffectTest.nullTargetShouldInterruptDirectly_noReselection` |

## 12. 配置二进制布局（CS → SS 结构体内联下发）

> 2026-10-27 新增。C++ 的配置下发不是 protobuf 字段序列化，而是**结构体裸内存 memcpy**；
> Java 侧必须手写偏移，没有任何编译期校验。本节登记已核实过的结构体与落点。

### 12.1 `SSNewSkillCfg`（技能主配置）—— sizeof = 1224

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 线上格式 | CS `FillStrOfCfg`：`resize(sizeof(cfg))` + `memcpy`（`CSBattleMgr.cpp:87-91`）；SS `OnMsgFromCS_NotifyNewSkillCfgList`：`memcpy` 回读（`SSCfgMgr.cpp:1116`） | `CsSkillCfgCodecs#encodeNewSkill/decodeNewSkill`（central-server） + `SkillConfigManager#parseNewSkillCfg`（scene-server） | ✅ 已对齐 |
| sizeof | **1224** = 固定头 72 + `asSkillModelList[16]` × 72（`FBAll_Const.h:2392-2416` / `:2273-2280` / `:127-128`） | `NEW_SKILL_CFG_SIZE=1224`（原为 **1240**，已修正）；`C_NEW_SKILL_CFG_BYTES=1224` | ✅ 已修正 |
| 关键偏移 | `bIsConsumeSkill`=9、`eReleaseWay`=12、`n32UpgradeLevel`=16、`n32UseMP`=20、`n32CoolDown`=36、`n32ReleaseMilsec`=40、`n32SkillLastTime`=44、`fReleaseDist`=48、`eUseWay`=52、`n32TriggerRate`=56、四个 BOOLEAN=60..63、`bIfImpact`=64、`eSkillTargetCate`=68、`asSkillModelList`=72 | 同上三处同步修正（`SkillConfigManager:377-399` 八处偏移） | ✅ 已修正 |
| 对齐规则 | `BOOLEAN` 为 1 字节、4 字节对齐（Win32 `unsigned char`）；enum 底层 `int` 4 字节；10-11 与 65-67 为 padding | 编码侧不写 padding，`ByteBuffer` 初值 0 | ✅ 已对齐 |

- **故障现象（修复前）**：所有技能（含回城 `1100001`）点不动且服务端零日志；`fReleaseDist` 读错位得到 `1.07e-42` 量级 → `castRange` 校验永远超距；回城 `eSkillTargetCate` 读成 `eSTC_None`。
- **【待确认】**：① C++ 结构体无 `bIsInstant`，Java 瞬发判据暂借 `bIfImpact`(64)，未验证 C++ 施法主链是否真按它走瞬发；② `bIsConsumeSkill`(9) / `eUseWay`(52) / `n32TriggerRate`(56) / `bIfCheckTarState`(63) SS 侧仅读不存；③ 未做端到端字节比对（建议补 fixture 测试）；④ `CsSkillCfgCodecs` 里另外 11 个 `*_CFG_SIZE` 常量（`ACCOUNT_CFG_SIZE` … `PASSIVE_SKILL_CFG_SIZE`）**均未逐结构体复算**，存在同类偏移错误风险。
  → **2026-10-28 更新：已处理**，见 12.2 与 `details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` §11。
- 细节沉淀：`details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`（含完整偏移表）。

### 12.2 `SSkillModelBufCfg` / `SSkillModelAccountCfg` 偏移（2026-10-28 修正，commit `a624023d`）

前置复算：基类 `SSkillEffectlBaseCfg` = **1188**（`FBAll_Const.h:2298-2311`，36 字节头 + `asSkillModelList[16] × 72`）；
`SEffectInfo` = **280**（旧注释 284 已订正）；`c_n32MaxNextSkillEffectCfgNum = 16`（`FBAll_Const.h:127`）⇒ 每段 next 列表 1152 字节。

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| `SSkillModelBufCfg` sizeof | **4968**（`FBAll_Const.h:2425-2459`） | `BUF_CFG_SIZE` 4976 → **4968** | ✅ 已修正 |
| `n32FlyEffectID` | **BOOLEAN @1229**（1 字节，紧随 `bIfClearAtDie` @1228；1230-1231 为 padding） | 旧写 INT32 @1232 | ✅ 已修正 |
| `asSkillStartModelList` / `asSkillIntervalModelList` / `asSkillEndModelList` | **1232 / 2384 / 3536** | 旧写 1520 / 2672 / 3824 | ✅ 已修正 |
| `sEffectInfo` | **4688**（280 字节） | 旧写 1236 | ✅ 已修正 |
| `SSkillModelAccountCfg` sizeof | **1468** = 1188 + 280（`FBAll_Const.h:2365-2367`） | `ACCOUNT_CFG_SIZE` 1472 → **1468** | ✅ 已修正 |
| 其余 10 个结构 | NewSkill/Account/Emit/Range/Leading/Summon/Move/Switch/Purification/Link | CS 写 == SS 读 == C++ 偏移 | ✅ 复核无错位 |
| 回归 | — | `CsSkillCfgCodecsTest#bufLayoutMatchesCppStruct`（断言四段偏移 + sizeof=4968） | ✅ 已加 |

- **根因值得单独记住**：SS 侧 `SkillConfigManager.parseSkillModelBufCfg` 用的是 C++ 正确偏移，
  **只有 CS 侧 `CsSkillCfgCodecs.encodeBuf/decodeBuf` 写错**，两侧一错一对，单侧自测永远发现不了。
  跨进程二进制协议必须**两侧同时断言**。
- 细节沉淀：`details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` §11。

### 12.3 payload 编码由 struct 裸内存改为 msgpack（2026-10-29，change `switch-cs-ss-config-to-msgpack`）

> 2026-10-29 追加。本节登记「22 条 CS→SS 配置下发」payload 编码形态的整体切换，
> 12.1 / 12.2 的 offset 记录自此**只作为移植期核对 C++ 数值的只读参考**，不再参与编解码。
> 完整 offset 表另见 `docs/cppToJava/battle/01-CS到SS配置下发-struct偏移对照表.md`。

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 线上格式（C++） | `FillStrOfCfg`：`resize(sizeof(cfg))` + `memcpy`（`CSBattleMgr.cpp:88-93`，memcpy @:92）；proto 只搬 `repeated string cfg` | 已不再复刻；改为 `ConfigPayloadCodec`（common） | ✅ 已切换 |
| payload 结构 | 无版本标记，整块裸内存 | **1 字节格式版本（`FORMAT_VERSION_MSGPACK_MAP=0x01`）+ msgpack map 字节串** | ✅ 已落地 |
| 布局定义份数 | 1 份（C++ 头文件） | 旧：CS 一份 + SS 五个 Manager 各一份；**新：POJO 一份（`common/.../config/cs/` 25 个 `S*Cfg`）** | ✅ 已收敛 |
| proto / 消息 ID / 顺序 | `CSToSS.proto:17-45`、`:244+` | **全部未改**（`git diff d3f9a790 HEAD -- common/src/main/proto/` 为空） | ✅ 保持 |
| 下发条数 | — | 21 条 `Notify*CfgList` + 1 条 `NotifySSGameSwitch` = 22 条；`CsCfgFanoutService#fanoutAll` 顺序不变 | ✅ 保持 |
| 体积（SHeroCfg 同构数据） | struct 定长 **392 B** | msgpack map **235 B**（array 模式可到 103 B，未采用） | ✅ 实测 |
| 依赖约束 | — | `org.msgpack:jackson-dataformat-msgpack` / `msgpack-core` 锁 **0.9.8**（root pom dependencyManagement）；0.9.9 按 jackson 2.18 编译 + 本工程 2.15.3 ⇒ `NoSuchMethodError: MessagePackParser._updateToken` | ⚠️ jackson 升级须重测 |
| CS 侧编码 | — | `CsCfgFanoutService` 全部 encode 走 `codec.encode(...)`（19 处调用点）；已删除 `CsCfgCodecs`(473 行) / `CsSkillCfgCodecs`(736 行)，commit `3baca2ea` | ✅ 已切换 |
| SS 侧解码 | — | `UnitConfigManager`(Hero/NPC/Goods)、`SkillConfigManager`(NewSkill + 10 张 SkillModel)、`PassiveSkillConfigManager`(被动 + 3 种被动效果)、`ShopConfigManager`、`ai/robot/RobotAiConfigManager` 全部改为读 POJO 字段 | ✅ 已切换 |
| 容错 | — | 版本不匹配 / 空 payload / 反序列化失败 → `ConfigPayloadFormatException`；单条损坏记 error 并跳过，不中断整表加载 | ✅ `ConfigPayloadDecodeFailureTest` |
| 回归测试 | — | `ConfigPayloadCodecTest`（往返 + 版本前缀 + float32）、`SkillModelAndPassiveCfgParseTest`、`SkillModelAccountCfgLoadTest`、`UnitCollisionConfigFromCsCfgTest`、`ConfigPayloadDecodeFailureTest` | ✅ 已加 |

- **为什么不再保留 struct 布局**：C++ 老服已下线，wire 两端现在都是 Java，
  没有理由继续为兼容 `memcpy(&cfg, sizeof(cfg))` 保留裸内存布局；
  而「布局定义被复制 5 份」正是 2026-10-27（技能点不动且零日志）与
  2026-10-28（`SSkillModelBufCfg` 偏移错误）两次事故的共同根因。
- **为什么选 map 而不是 array**：array 模式把字段顺序变成 wire 契约，
  等于把 offset 的老问题换个形式留下来；map 模式下新增字段可由
  `FAIL_ON_UNKNOWN_PROPERTIES=false` 直接忽略。
- **三处行为变化（2026-10-29 已按 C++ 原件逐项检索核实，判定标准：C++ 使用则 Java 使用）**：
  1. SSkillEffectlBaseCfg.bIsCanMove / bIsCanBreak（base offset 19/20）——按 C++ 补齐，正确。
     C++ 使用点 SceneServer/SSBattleMgr/SSSkillEffect_Leading.h:19-20（IsCanStopUsing / IfCanMove）；
     Java 消费端 LeadingEffect#canStopUsing、SkillEffect#ifCanMove 已存在。
     旧 struct 链路因 CS 侧 putBase 未写这两个字节恒 false，属偏离 C++，msgpack 链路修正。
     落点 SkillConfigManager.java:1021-1025。
  2. SPassiveSkillCfg.ifHasStartEffect（offset 3828）——按 C++ 补齐，正确。
     C++ 使用点 SceneServer/SSBattleMgr/SSPassiveSkill.cpp:301（OnAdd → AddChildSightObject）
     与 :313（OnRemove → RemoveChildSightObject）。落点 PassiveSkillConfigManager.java:216。
  3. SPassiveSkillCfg.rangeType（offset 28，eRangeType）——C++ 有使用点、Java 未实现，需另开 change。
     C++ 使用点 SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp:111-112（按目标 eAttackWay 过滤被动触发）；
     msgpack 已真实携带，SS 侧仍未读取。
- 细节沉淀：`details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md` 第 5.1 / 5.1.1 节。

- **✅ 2026-10-28 新增：NPC 基础属性装载 + 出场 HP/MP 补发**（commit `14d28611`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | NPC MaxHP/MaxMP/MoveSpeed | 唯一来源 `CSSNPC::LoadNPCCfg -> m_sFpMgr.AddBaseGroup(sBaseFP, TRUE)`（`SSNPC.cpp:110` / `SSGUParameterMgr.cpp:41`，MoveSpeed=:46、MaxHP=:51、MaxMP=:52） | `UnitConfigManager.UnitConfig#getBaseMoveSpeed/getBaseMaxHp/getBaseMaxMp`（`FP_INDEX_MOVE_SPEED=4/MAX_HP=7/MAX_MP=8`）+ NPC 配置应用（`UnitConfigManager.java:427` 附近） | ✅ 已对齐（原为 spawn 点硬编码 1000/0/4） |
  | 出生满血 | `FullHP()/FullMP()` = `ChangeCurHP(MaxHP-CurHP)`（`SSGameUnit.cpp:176/:182`），走恢复通道 | 先 `setMaxHealth` 再 `setCurrentHealth`；`setSpeed`+`setMoveSpeed` 同时覆盖（否则被 `Math.min(speed, this.speed)` 压住） | ✅ 已对齐 |
  | 进场 HP/MP 下发 | `OnAppearInSight` 中 GOAppear 之后调 `SendHPMPMsg`（`SSGameUnit.cpp:1022`；NPC `SSNPC.cpp:413`、英雄 `SSHero.cpp:1809-1811`） | `SightNotifyService#sendHpMpInfoToWatchers`（GOAppear 之后，批量 `NotifyHPInfo`/`NotifyMPInfo`，GUID 走 `clientVisibleObjGuid`） | ✅ 已对齐（原先 NPC 一条都没发） |
  | 客户端硬约束 | `OnNetMsg_NotifyGameObjectAppear` 不读 `AppearInfo.hp`；`HpMax` 只在 `OnNetMsg_NotifyHpInfo` 赋值；血条 = `Hp/HpMax`（`XueTiaoUI.cs:78`） | 同上：HP/MP 消息是血条唯一数据源 | ⚠️ 已记录（`GOAppear.hp` 是陷阱字段） |
  | 回归 | — | `battle/system/SolderBornHpAndMoveTest` | ✅ 已加 |
  | 刻意差异 | C++ 对不发 appear 的建筑仍发 HP/MP（`SendHPMPMsg` 在 `IfNotNeedSynSight()` 之外） | Java 只对已发 appear 的 validUnits 下发 | 不复刻（C++ 冗余下发） |

  - 【待确认】`NotifyAFPData`（MsgId 85）客户端还有第二条 `HpMax/AtkDis/AtkSpeed` 赋值路径
    （`CGLCtrl_GameLogic_MsgHandler.cs:3831-3839`），Java 目前只在 proto 有定义、无下发点。
  - 细节沉淀：`details/03.2.1-单位与伤害结算-NPC基础属性装载与出场HPMP补发.md`。

---

## 4. 移动与寻路

### 4.1 移动系统入口

- **C++**：`CSSMoveMgr`
  - `AskStartMoveDir`
  - `AskStartMoveToTar`（A* + 动态阻挡离散化）
  - `AskStartMoveForced(ifImpact)`
  - `OnHeartBeat` 驱动（100ms 预测步进 + 碰撞/转向/重寻路）

- **Java（当前实现落点）**：
  - 寻路基础设施：`move/astar/*`（`AStarPathFinder`、`GridNavMap`、动态阻挡 provider）
  - 入口接入：`battle/handler/VirtualThreadBattleMessageHandler` + `battle/move/BattleMovementAppService` + `battle/util/BattleCommandExecutor`（handler 只保留薄适配；`MoveDir/MoveTar/StopMove` 的 battle-command 编排、持续移动意图、门禁与 heroRuntime 写入已下沉到 app service，共用 command 壳层由 `BattleCommandExecutor` 统一承接）


  - 路径执行与移动推进：`gameobject/unit/GameUnit`（`processHeartbeat/updateMove`）

- **对齐程度**：已对齐（主体语义）
  - **已补齐（2026-03-31）**：`handlePlayerMove(...)` / `handleMoveToPosition(...)` / `handleStopMove(...)` 现已统一收口为 handler 薄委托；`MoveDir/MoveTar/StopMove` 的 battle-command 编排、持续移动意图、heroRuntime 写入与状态回显协调统一下沉到 `BattleMovementAppService`。
  - **已补齐（2026-03-31）**：新增 `BattleCommandExecutor`，并接入 `movement/goods/recovery/action/combat`，统一 battle/session 查询与 `submitCommand(...)` 模板壳。

  - A* 核心语义已对齐：8 邻接代价、对角启发式、`ifToTarget`/`nearTargetManhattanDist=2`、二叉堆 open 表、路径压缩。

  - 动态阻挡（寻路阶段）已对齐：站立单位作为"阻挡圆"参与寻路，并保留"远距离不计入动态阻挡"。
  - **碰撞参数配置覆盖（2026-02-10）**：`BattleSession.registerUnit` 会通过 `UnitConfigManager` 把 `Radius/ImpactType/ImpactGroup` 写入 `GameUnit`（不覆盖则走默认推导/常量 fallback）。
  - **碰撞参数数据源接入（2026-02-10）**：新增 CS->SS `NotifyHeroCfgList/NotifyNPCCfgList` 处理器，把 `SHeroCfg/SNPCCfg` 的 collideRadius/eNPCCate 解析写入 `UnitConfigManager`。

  - **稳定性语义已补齐（2026-01-25）**：

    - 100ms 预测步进预检（静态+动态）
    - DIR 遇阻 TryTurnDir 候选转向
    - Tar 遇阻重寻路（节流）
    - 静态/动态轨迹采样回退（防穿模）
    - ForceMove 的 `ifImpact` 开关
  - **新增验收结论（2026-04-03）**：移动稳定性链已进一步拆成四层：`BattleMovementAppService` 负责 `MoveDir/MoveTar` 输入门禁与 `stopMove(false)+状态回显`，`NavigationService` 负责 MoveTar 起手 A*、动态阻挡与 `150ms` 失败节流，`GameUnit` 负责 `100ms` 预检、DIR `TryTurnDir` 与 TARGET `repathToMoveTarget/REPATH_THROTTLE_MS`，`MoveRejectStateSyncService` 负责 `Using/FreeState` 的 100ms 节流回显；对应 C++ 则应分清 `CSSMoveMgr/ISSMoveObject` 的低层门禁，与 `CSSAI::MoveToTar/CSSAI_Hero` 的 `300/500ms` 外层重试边界。细节沉淀见 `details/04.2.3-移动系统-起步100ms预检、贴边转向与Tar重寻路节流.md`。

> 验收入口建议：以 `GameUnitMovementStabilityTest`（单测）+ battle 实际 MoveTar/MoveDir 流程回归。
- **✅ 2026-10-28 新增：TARGET 模式「越过目标点即抵达」**（commit `14d28611`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 抵达判定 | `CSSMoveMgr::CheckTargetMoveStatus`（`SSMoveMgr.cpp:502-534`）：`oldDir=target-beforeMovePos` 与 `nowDir=target-curPos` 逐分量符号翻转即判越过（`:524-526`）；只服务 `SSMoveObjectMoveType_Tar`、排除 `ForceMove` | `GameUnit#updateMove`：记录 `targetRemainDistance`，`moveDistance = min(moveDistance, targetRemainDistance)`（最后一步截断到目标点） | ✅ 已对齐（等价写法） |
  | 调用时机 | `TryMove` 成功之后（`SSMoveMgr.cpp:418-424`），在 `do{...}while(moveTargetNum>0)` 循环内 | tick 内推进位移前截断 | ✅ 已对齐 |
  | 越过之后 | `AddMoveStep()` → `SetNextMovePoint()` 成功则 `OnStartMove(dir)`，失败则 `Stand + OnMoveBlock()` | 落在目标点后由既有「距离阈值内视为到达」逻辑推进 waypoint | ✅ 已对齐 |
  | 故障现象 | — | 步长 > 剩余距离 → 越过 → 反向整步退回 → 两点间无限震荡 → 小兵原地踏步 | ✅ 已修复 |
  | 回归 | — | `battle/system/SolderBornHpAndMoveTest` | ✅ 已加 |

  - 为什么 Java 用截断而非照抄符号翻转：Java 没有 `GetBeforeMovePos()`（本 tick 起手位置）的严格对应物，
    截断后单位精确落在目标点上、距离判定变成纯函数式，更好断言。
  - 细节沉淀：`details/04.2.1-移动系统-TARGET模式越过目标点即抵达.md`。

### 4.2 强制位移（技能效果）

- **C++**：`CSSSkillEffect_Move`
  - `Begin`（选择位移目标/方向/类型）
  - `StartMove`（进入 Controlled + 调 MoveMgr 强制位移 + 发送消息）
  - `ResetPos`（防穿模修正）

- **Java（当前实现落点）**：
  - `GameUnit.tryStartForceMove/stopMove/teleportTo`：提供 FORCE 位移 + ResetPos 收口 + Controlled/MoveHolder 边界。
  - `BattleSession.notifySkillModelStartForceMove/Stop/Teleport`：按 watcher 可见性广播 ForceMove 三类下行协议。
  - `BattleSession/BattleSpaceService.getLastFreePosByPath/getFirstFreePosByPath`：显式承载 battle 级"沿路径找可落点"语义。
  - `skill/SkillEffectFactory` 的 MOVE 分支：
    - `speed<=0`：瞬移（Absolute/Opposite 优先 `getFirstFreePosByPath(target,current)`，fallback 才走 `resetPos`，随后 `teleportTo` 并发 `Teleport` 协议）
    - `speed>0`：ForceMove（先 `tryStartForceMove`，成功后发 `Start` 协议；正常结束才发 `Stop` 协议）


- **对齐程度**：部分对齐（主体语义已对齐）
  - Controlled/MoveHolder 与 Start/Stop/Teleport 的协议广播、起步遇阻不发 Stop、以及 ForceMove 结束落点 ResetPos 的核心边界均已补齐。
  - **新增验收结论（2026-04-02）**：battle 级 `GetLastFreePosByPath/GetFirstFreePosByPath` 语义已在 Java 显式补齐；`MOVE speed<=0` 的 Absolute/Opposite 分支现已优先沿原路径回退到首个可落点，而不是只在目标点周围找位。细节沉淀见 `details/04.1.2-移动系统-沿路径找可落点（GetFirstFreePosByPath 与 GetLastFreePosByPath）.md`。
  - **仍待继续验收（2026-04-02）**：C++ FORCE 停止后会统一走 `ResetPos(..., TRUE)` 做更强的结束态安放，而 Java `GameUnit.stopMove(boolean finished)` 在 `forceMoveImpact=false` 的结束路径里动态修正仍偏弱；因此当前更准确的口径应是"主干已对齐，`ifImpact/ResetPos` 长尾继续验收"。细节沉淀见 `details/04.2.2-移动系统-ForceMove边界与ResetPos.md`。
  - 回归用例：`ForceMoveNotifyFallbackTest`、`ForceMoveStopOnBlockedTest`、`TeleportResetPosTest`、`TriBlockResetPosPrecisionTest`、`GameUnitMovementStabilityTest`、`MoveEffectInstantPathLandingTest`。






---

## 5. 技能状态机

### 5.1 状态枚举与主循环

- **C++**：`CSSSkill`
  - `Start()` / `HeartBeat()` / `End()`
  - 关键校验：`CheckStatus/Consume/Target/CampType/Distance`
  - `DoCoolDown`：普攻特殊 CD + 技能 CD 冷却缩减

- **Java**：`skill/Skill`
  - `startCast`（设置目标、进入状态）
  - `heartBeat`（按状态转移并更新活跃效果）
  - `forceEnd`（结束）

- **对齐程度**：部分对齐
  - Java 迁移了状态机骨架与"技能由 battle tick 驱动"的主干。
  - **已补齐（2026-02-11）**：`DoCoolDown` 的普攻特殊 CD（攻速缩放 + 连点稳定窗口）与技能冷却缩减（permille）。
  - **已补齐（2026-02-28）**：移动输入前置收口 `StopAllSkill + IfMasterMoveAble` 最小语义（`Skill.tryCancelForMove/canMoveWhileRunning` + `SkillManager.tryPrepareForMove`），并把 `Leading` 的 `bIsCanMove/bIsCanBreak`（Java：`EffectConfig.effectCanMove/effectCanBreak`）接入该判定链。
  - **已补齐（2026-03-02）**：对齐 C++ `AskMoveDir/AskMoveTar` 失败收敛意图（`BeginAction_Free(TRUE)`），Java 在移动拒绝路径增加显式状态回显（技能态/`FreeState`）+ 100ms 节流（`syncRejectedMoveStateIfNeeded`），压低客户端表现抖动。 
  - **已补齐（2026-03-03）**：对齐 C++ `HeartBeat` 的"读条/前摇阶段目标失效与超距取消"语义：`Skill.heartBeat` 在 `PREPARING/RELEASING` 增加 `target dead/reliving` 与 `castRange + 1000` 容差距离复检并走取消矩阵。
  - **已补齐（2026-03-03）**：补齐高频 `ESkillTargetCate` 长尾校验（`SELF/TEAM_MEMBER/ALL_FRIEND_UNIT/ALL_OBJECT`）：`SkillConfig.SkillTargetCate + isTargetAllowed` 统一判定，并在 `Skill.startCast` 接入"SELF 无显式目标自动锁自己"。
  - **已补齐（2026-03-03）**：补齐低频 `NONE + ESkillReleaseWay` 行为矩阵：`AUTO` 允许空目标、`NEED_TARGET/NEED_TARGET_NO_TURN` 强制有目标、`NO_TARGET` 强制无目标（忽略传入 target）。
  - **已补齐（2026-03-03）**：补齐 `CheckTargetTypeCamp` 的类型过滤主干：`AffectHero/AffectMonster/AffectBuilding` 接入 `SkillConfig.isTargetAllowed`，并按 `Hero / Monster(NPC/Soldier) / Building` 分类拦截。
  - **已补齐（2026-03-03）**：补齐"特殊技能脚本化分支"最小闭环：对齐 C++ `IsGasSkill + CheckUseGasSkill`，怒气槽位技能仅在 `Hero.furyRunState=true` 时允许起手。
  - **已补齐（2026-03-03）**：补齐脚本化特例 `c_transHomeSkillID(100001)`：对齐 C++ `PrepareSkill`，回城技能不进入通用候选链（由 `TransHome` 专用节点处理）。
  - **已补齐（2026-03-03）**：补齐"战场事件侧脚本化分支"最小落点：新增 `GuideBattleEventRule`（对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt`），支持按事件阶段动态控制"建筑可受击集合"与"英雄无敌集合"，并接入 `BattleSession.checkObjCanBeHurt`。
  - **已补齐（2026-03-04）**：Guide 步骤消息端到端接入：`AskSSGuideStepComp(16540)` 已打通 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler`，并驱动 `GuideBattleEventRule` 状态切换（`ebornhero` 开启英雄无敌，`nextstep/ecomptask` 关闭英雄无敌）。
  - **已补齐（2026-03-04）**：`stepId -> 建筑可受击对象` 配置化映射接入：新增 `GuideHurtBuildConfigManager`（加载 `SS_BuildBeHurt.xml`），在 `ecomptask` 分支按 `mapId + stepId` 放开对应 `npcTypeId` 建筑受击（`GuideBattleEventRule.allowBuildingTypeBeHurt`）。
  - **已补齐（2026-03-05）**：`objType/atkType` 细粒度约束接入：`ecomptask` 将 `SS_BuildBeHurt.xml` 的 `objType/atkType` 一并注入 `GuideBattleEventRule`，受击判定新增 `npcTypeId + objType + atkType` 组合校验（`atkType` 区分 Soldier/User/All，`objType` 结合 `NPCCfg.eNPCCateChild` 做 Altar/Base/Arrow 判定）。
  - **已补齐（2026-03-05）**：长尾规则 `DelHeroNoHurtStateAtDead`：英雄死亡时自动清理引导无敌态（现由 `BattleUnitEventBridgeService.onDead -> GuideBattleEventRule.onHeroDead` 承接，原先内联在 `BattleSession.UnitBroadcastListener`），避免"死亡后复活仍残留无敌"。
  - **已补齐（2026-03-05）**：`ebornsolder` 可配置链路主干：新增 `GuideBornNpcConfigManager` 解析 `SS_bornnpc.xml`；`VirtualThreadBattleMessageHandler` 在 `ebornsolder` 按 `mapId + stepId` 启用出兵，在 `nextstep/ecomptask` 触发 `closeborn` 关停；`BattleSession` 新增 `processGuideBornSoldier` 周期出兵（`bornSpaceTime/bornAheadTime`、循环 `ID` 序列）。
  - **已补齐（2026-03-06）**：`ebornsolder` 路径占位/野怪归属点最小闭环：`NPC` 新增 `setOccupyPath/getOccupyPath/applyOccupyPathMoveIfNeeded`（出生后按配置 `way` 启动路径推进）；`BattleSession.spawnGuideNpc` 在野怪分支设置 `WMBornPos/BelongPoint` 并把出生点设为 AI 巡逻中心。
  - **已补齐（2026-03-06）**：野怪出生管理器"统计+调度"闭环：`BattleSession` 的 `guideWildMonsterBornInfos` 在 Guide 野怪出生时登记 `AddCurtWildMonsterBornInfo`，并在 `processGuideBornSoldier` 按点位存活集合与 `nextBornTime` 执行自动刷新门控（存活时不刷新，死亡清空后按 CD 刷新）。
  - **已补齐（2026-03-06）**：与通用野怪系统运行时统一收口：`BattleSession` 新增通用野怪刷新点注册与等级延迟门控（对齐 `CheckWildMonsterBorn/DoWildMonsterBorn`），并与 Guide 复用同一 `WildMonsterBornInfo` 统计/死亡回写/刷新判定链路。
  - **已补齐（2026-03-09）**：通用野怪配置数据源与延迟参数初始化正式接入：新增 `CommonWildMonsterConfigManager` 解析 `map/SS_CreepsConfig.xml` 与 `map/SS_DelayConfig.xml`，并在 `EnhancedBattleSessionManager.createBattleWithId` 建战阶段注入 `registerCommonWildMonsterSpawnPoint + setCommonWildMonsterLevelDelay`（对齐 C++ `GetWildMonsterCfg` / `eDelay_PrimaryMonster,eDelay_HightMonster`）。
  - **已补齐（2026-03-19）**：`BattleUserInfo` 统计回写已从 `VirtualThreadBattleMessageHandler.handlePlayerAttack(...)` 继续收口到 `BattleUnitEventBridgeService`：通过 `BattleSession.setPlayerBattleStatsProvider(...)` 绑定当前 battle 的 user 视图后，`onDamageTaken/onHealthRestored/onDead/onRevived/onKillAchieved` 统一同步 `currentHealth/isAlive/kills/deaths`。
  - **已补齐（2026-03-27，assist 统计链对齐）**：`GameUnit` 已补 `getRecentAttackerObjGuidsForAssist(...) / clearRecentDamageTakenRecords()` 复用最近受击 ring buffer；`BattleUnitEventBridgeService.onKillAchieved(...)` 会按 C++ `CalculateAssit` 主干，在 10 秒窗口内收集最近伤害来源、排除 killer、把召唤物回溯到主人英雄，并调用 `BattleSession.addHeroAssist(...)`；后者统一回写 `BattleUserInfo/Hero` assist 计数并单播 `HeroAssist(131)`。`BattleSession.broadcastBattleHeroInfoSnapshot()` 也已优先从 `BattleUserInfo.assists` 取榜单值，回归由 `BattleUnitEventBridgeServiceTest` 与 `BattleSessionReconnectWorldSnapshotsTest` 覆盖。
  - **已补齐（2026-03-19）**：`attacker.addKill(target)` 的触发入口已继续从攻击 handler 下沉到 `GameUnit.takeFinalDamage(...) / takeFinalDamageWithPassive(...)` 的致死分支；攻击 handler 仅保留伤害执行与日志，自损致死不会回写自杀 kill。
  - **已补齐（2026-03-25）**：继续收口移动拒绝长尾分支：`VirtualThreadBattleMessageHandler` 已在 `MoveDir/MoveTar` 的 `underControl/stunned/rooted` 拒绝路径统一补齐 `syncRejectedMoveStateIfNeeded(...)`，与 `USING且不可停` 分支保持一致；`VirtualThreadBattleMessageHandlerMoveGateTest` 新增受控拒绝回显用例并通过。
  - **已补齐（2026-03-25）**：移动拒绝回显节流细化：`syncRejectedMoveStateIfNeeded(...)` 的节流键已从"仅玩家"改为"玩家+状态类别（Preparing/Releasing/Using/Free）"，避免 100ms 窗口内 `Using -> Free` 状态翻转被误吞；`VirtualThreadBattleMessageHandlerMoveGateTest` 新增窗口内状态翻转回归并通过。
  - **已补齐（2026-03-26）**：继续收口 `LEADING/LINK` 的被动态/特殊态中断边界：`LeadingEffect` 新增 `Reliving/UnderControl` 失败中断判定；`LinkEffect` 在 `linkCanBeBreak=true` 时新增 `Reliving/UnderControl` 断开判定；回归新增 `LeadingEffectTest#relivingShouldInterruptLeadingWithoutEndNext` 与 `LinkEffectTest#underControlShouldBreakLinkWhenCanBeBreak` 并通过。
  - **分层补充（2026-04-09，LEADING/LINK P2 长尾验收）**：本轮进一步确认 C++ `CSSSkillEffect_Leading/CSSSkillEffect_Link` 的 effect 自身 `Update()` 确实主要只看 `Dizziness/Silence`，并不会在局部 effect 中直接检查 `Reliving/Controlled`；但 `CSSSkill::CheckStatus()`、`CSSAI::IfPassitiveState()`、`CSSAI_Hero::AskUseSkill/WantUseSkillHeartBeat()`、以及 `target eOAS_Reliving` 合法性门禁又共同承担了更高一层的动作态/运行态约束。因此 Java 当前把 `Reliving/UnderControl` 下沉到 `LeadingEffect/LinkEffect` 自身，更准确的口径应是"effect 级安全冗余/工程增强"，而不是"逐字 effect 对齐 C++"；同时仓内现状也显示 `isSilenced()` 才是活跃沉默链，`isSilent()` 更像遗留兼容位。细节沉淀见 `details/05.2.2-技能效果系统-LeadingLink中断门禁、动作态与安全冗余.md`。
  - **已收口（2026-04-10，legacy silent 物理删除）**：继续完成 `isSilent()/setSilent(...)` 全仓来源核对，确认仓内没有 `setSilent(...)` 的有效业务调用，也没有 `silent=true` 的真实运行时写入来源；因此 `Skill.canCast/isBlockedByRuntimeStatus`、`LeadingEffect.onUpdate`、`LinkEffect.onUpdate` 仅保留 `isSilenced()` 作为活跃沉默链。随后已实际删除 `GameUnit` 中的 `silent` 字段、`isSilent()/setSilent(...)` 方法，以及 4 处 `silent=false` 清理写口；并把回归改造成 `SkillMasterRemapTest#silencedShouldBlockNonNormalSkillStartCast`、`LeadingEffectTest#silencedShouldInterruptLeading`、`LinkEffectTest#silencedShouldBreakLink`，联同 `EffectDependentStopNoCascadeTest` 完成定向验证，4 个目标类共 17 个测试全部通过。




  - **已补齐（2026-04-13，标准双 Skill：主动技能资源扣费时序继续收口）**：在前序 effect 级冷却落点与技能状态机收口基础上，Java 本轮继续把主动技能 `MP/HP/CP` 扣费统一收口到 `Skill.completeReleasing(...) -> consumeResourcesForCurrentCast()`，对齐 C++ `CheckConsume() -> MakeSkillEffect() -> CostConsume()` 的主时序；`GameUnit.consumeHealth(...)` 现承接 `SkillConsume` 型 HP 扣费且不再误走受击/被动链，`Skill.canCast(...)` 与 `RobotSkillHasCostCondition` 也同步改成 `currentHealth < healthCost` 才失败，允许 `HP == cost` 的 C++ 边界。与此同时，`NotifyNewSkillCfgList -> SkillConfigManager.loadNewSkillCfgList(...)` 已补齐 `consumeCp / releaseWay / skillTargetCate / asSkillModelList` 主配置解析链，`GameUnit.setAttackSpeed/addAttackSpeed/multiplyAttackSpeed` 也已接通 `SkillManager.onOwnerAttackSpeedChanged(...)`，闭环 `CSSSkill::OnValueChanged(...)` 对应的普攻 release/CD 动态回写。新增回归 `SkillManagerTest#testStartCastSkillConsumesCpWhenReleaseCompletes`、`SkillManagerTest#testNormalAttackReleaseRewritesWhenAttackSpeedChanges`、`GameUnitTest#testSetAttackSpeedShouldRewriteNormalAttackTimingThroughSkillManager`、`SkillConfigManagerComplexEffectCfgParseTest#parseNewSkillCfgShouldMapConsumeCpTargetCateAndRootEffects` 已锁定本轮差异收口。细节沉淀见 `details/05.1.2-技能系统-施法状态同步、取消矩阵与冷却落点.md`。





---


## 6. 效果系统（EffectMgr + SkillEffect）

### 6.1 效果调度与工厂

- **C++**：`CSSEffectMgr`
  - `AddEffect`：支持 DelayBegin、Begin 失败处理、Update 生命周期
  - `CreateSkillEffect`：按 `ESkillEffectType` + cfg 构造效果实例，支持触发概率
  - `AddEffectsFromCfg`：支持"模块链"与依赖效果

- **Java**：
  - 调度器：`battle/effect/BattleEffectManager`（waiting/active，两队列驱动 begin/update/end）
  - 工厂：`skill/SkillEffectFactory`

- **对齐程度**：部分对齐
  - Java 已具备 waiting/active 两队列与统一生命周期驱动（主干对齐）。
  - **已补齐**：C++ `AddEffectsFromCfg` 的"cfg 链式展开 + 依赖效果 `StopDependedEffect`"核心语义（含顺序挂接与非级联停止边界）。
  - **已补齐（2026-04-01，父英雄重映射验收）**：`BattleEffectChainService.resolveMasterAsHero(...)` 已统一承接 `AddEffectsFromCfg/AddEffectsFromNextCfgs` 的父英雄重映射；`Skill.createSkillEffects/triggerIntervalEffects` 直连主链也已在召唤物/士兵施法时复用 `BattleSession.resolveMasterAsHeroForEffects(...)`，确保主效果、间隔效果与 `USE_SKILL/ATTACK` 被动触发统一归属父英雄。回归由 `BattleEffectChainServiceTest` 与 `SkillMasterRemapTest` 覆盖。
  - 剩余差异主要是个别复杂链路细节的全量一致性验收。


### 6.2 效果类型覆盖

- **C++**：`SSSkillEffect_*` 系列（Caculate/Buf/Range/Fly/Leading/Summon/Move/Purification/Link/Switch...）

- **Java**：`effect/*` + `SkillEffectFactory`（以"最小闭环语义"实现）
  - 已覆盖：`DAMAGE/HEAL/BUFF/DEBUFF/PURIFY/SUMMON/TELEPORT/SHIELD`（其中 `PURIFY` 已按 PurificationCfg 对齐：byType/byID/byEffect）
  - 已覆盖：`RANGE/FLY/LEADING/LINK/SWITCH`

- **对齐程度**：部分对齐
  - 类型"有了"，但复杂类型（投射物/范围/连线/引导）的细节语义仍需持续验收；当前已进一步收口两类高频误差源：一是 `RangeEffect.releaseTimeDelay` 已对齐到 **Begin 同拍与整个 delay 窗口** 都不提前触发扫描，二是 `SkillConfigManager` 已为 `Emit/Range/Leading/Link` 增补独立二进制 parser 回归，避免配置偏移漂移伪装成运行时效果差异。
  - **已补齐（2026-04-07，Leading/Link/AI 收尾回归）**：`SkillManagerTest` 已补 `Leading` 在"运行中目标死亡 / Hero locked target 变化"两条 `checkTargetState` 中断链上的组合回归，锁定 `Skill` 退出 `USING` 后 `RobotUsingSkillCondition(80038)` 立即失败；`LinkEffectTest` 已补 `linkCanBeBreak=false` 的被控负例，`LinkSightCouplingTest` 已补 `unregisterUnit()` 时 watcher 必收 `StopLink` 的清理回归，`SightSystem.onUnitRemoved(...)` 也已同步修正为在链路模型移除时即时按 watcher 补发 `StopLink`。



### 6.3 伤害效果与数值体系

- **C++**：
  - `CSSSkillEffect_Caculate`（公式系统）→ `CSSGameUnit::ApplyHurt`（护甲/穿透/减伤 + 被动触发）

- **Java**：
  - `effect/DamageEffect` + `damage/DamageCalculator`

- **对齐程度**：部分对齐（P0 主链已对齐）
  - **已对齐（主链）**：`effect/DamageEffect` + `DamageCalculator.calculateEffectDamage(...)` 已按 C++ `CSSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 对齐（Add/Mult + 正数 `value++`、暴击口径与建筑不暴击、护甲/穿透/减伤曲线、关键截断点、被动触发参数、普攻暴击 `HPMPChangeReason.BloastHurt`、battle RNG 注入与可复现）。
  - **已补齐（2026-03-09）**：删除历史内部旁路 `calculateDamageInternal(...)` 及其旧辅助公式，保留 `calculateDamage(...)` 仅作兼容代理到 `calculateEffectDamage(...)`，并升级为 `@Deprecated(forRemoval=true)` + 一次性告警，持续推进调用方迁移，避免与 C++ 主链口径分叉。


### 6.4 Buff/Debuff

- **C++**：`CSSSkillEffect_Buf`
  - 互斥 `RejectId` / 覆盖 `ReplaceId` / 堆叠 `ReplaceType`（Forbit/Reset/SingleCaculate）
  - 周期触发（`asSkillIntervalModelList`）
  - start / interval / end 三段子效果链
  - 作为 target 的 `ChildSightObject` 向 watcher 发送 `BuffEffect`
  - `eEffectCAte_PassitiveSkill` 时把 Buff 再托管成 `PassiveSkill`

- **Java**：`buff/BuffManager` + `buff/BuffInstance` + `sight/object/BuffSightObject` + `battle/system/SightSystem`
  - 已支持 `RejectId/ReplaceId/ReplaceType`、`refresh/SetExpired`、intervalNext/endNext、被动类 buff 挂载/卸载被动技能
  - **已补齐（2026-05-07，Buff child 对象化）**：`BuffManager.addBuff/removeBuff/refresh` 已不再把 `BuffEffect` 仅作为"目标 AOI 的直接通知副作用"处理，而是通过 `SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject` 把每个可见 Buff 注册为显式 `BuffSightObject`；新 watcher 进入父单位视野、父单位离开视野、以及 parent 手动 appear/disappear 路径，都改为走 child sight object 的 `onAppearInSight/onDisappearInSight`。回归：`SightBuffSyncTest`。


- **对齐程度**：部分对齐（主链与关键运行态已对齐）
  - 已按 C++ 收口 `RejectId/ReplaceId/ReplaceType(Forbit/Reset/SingleCaculate)`，并对齐 `ResetTime` 与 `SetExpired` 语义（`ReplaceId` 命中时仅置过期一个旧实例）。
  - 已对齐 interval 首跳口径：C++ `m_tBeginDotMilsec = now - interval`，Java `lastTickTime = startTime - interval`。
  - 已明确拆开"Buff 快照补发"和"Passive ChildSight 快照补发"两条链，避免把 `BuffEffect` 与 `NotifyPassitiveSkillLoad/UnLoad` 混成一套实现。
  - **已补齐（2026-04-03）**：`BuffInstance.update(...)` 已补上与 C++ 对等的两条运行时清理边界——`非英雄施法者死亡则移除`、`目标死亡且 bIfClearAtDie=true 则移除`；同时 `SkillConfigManager.parseSkillModelBufCfg(...)` 已把 C++ 二进制配置里的 `bIfClearAtDie` 映射到 Java `EffectConfig.clearAtDie`。回归覆盖：`BuffRuleTest`、`SkillConfigManagerBuffCfgParseTest`。细节沉淀见 `details/05.3.1-Buff系统-互斥覆盖、周期触发与被动挂载边界.md`。

---

## 7. 被动技能与触发链

- **C++**：`SSPassiveSkillMgr` + `CSSPassiveSkill` + `SSPassitiveEffect_*`
  - 被动挂载/触发（多触发源：Move/Hurted/SkillHit/HeartBeat...）
  - 三类典型被动效果对象：`BloodSeek/Rebound/Relive`

- **Java**：`passive/PassiveSkillManager` + `passive/PassiveSkillInstance` + `passive/effect/*`
  - 支持 Add/Remove、按触发类型派发、延迟删除、以及 keeped long-time effects 的 tick 驱动
  - `GameUnit` 已在 `OnStartMove` 触发 `PassiveSkillTriggerType.MOVE`

- **对齐程度**：部分对齐（持续收口）
  - 管理器与长时被动效果驱动已具备；并已补齐"被动类 Buff 挂载/卸载被动技能"闭环（`BuffInstance` 按 `eEffectCAte_PassitiveSkill` 在 Begin/End 调 `PassiveSkillManager Add/Remove`）。
  - 已补齐伤害/命中链路中 `ATTACK/ATTACKED/SKILL_ATTACK` 触发边界去重：`ATTACK` 仅在施法前触发、`ATTACKED` 仅在普攻结算前触发、`SKILL_ATTACK` 仅在非普攻命中触发。
  - 已收口被动触发细粒度口径：`bIfAffectBuilding/Hero/Monster` 目标过滤、`n32Cooldown/n32TriggerRate/n32TriggerInterval` 流水线、以及"仅 Hero 校验/扣除 CP/HP/MP（`HP==cost` 可触发）"。
  - 已补齐 `ConsumeCP` 运行时扣除与表现同步：触发后扣除个人 CP、下发 `NotifyCurCP`，并在 `bIfHasReleaseEffect || bIfSendColdDown` 时下发 `NotifyPassitiveSkillRelease(timeLeft)`。
  - **已补齐（2026-04-01，被动 ChildSight 视野同步）**：`PassiveSkillConfig` 新增 `hasStartEffect` 字段（对齐 `bIfHasStartEffect`），`PassiveSkillInstance.onAdd/onRemove` 在 `hasStartEffect=true` 时建立被动可见性语义。回归由 `PassiveSkillChildSightTest` 覆盖。
  - **已补齐（2026-04-01，被动 ChildSight 视野快照补发）**：最初通过 Battle 层兼容补发对齐 C++ `AddWatcherAndCheck / CheckObjectInSight` 的 childSet 遍历 `OnAppearInSight / OnDisappearInSight` 语义，保证新 watcher 进入视野时也能看到已存在的 `hasStartEffect=true` 被动。回归由 `PassiveSkillSightSnapshotTest`（6 条用例）覆盖。
  - **已补齐（2026-05-07，被动 ChildSight 对象化收口）**：`PassiveSkillInstance.onAdd/onRemove` 已通过 `SightSystem.registerPassiveSightObject/unregisterPassiveSightObject` 把实例注册进 `SightObjectRegistry + bindChild(...)`；`SightSystem.sendAppear/sendDisappear(...)` 已收口为"registry object 优先 + `GameUnit` 批量发送"，`SightNotifyService.sendUnitsAppear/sendUnitsDisappear` 再通过 `notifyBoundChildAppearForWatcher/notifyBoundChildDisappearForWatcher` 触发显式 child object 事件；`BattleNotifyService/BattleSession` 中旧 `notifyPassitiveSkillLoad/UnLoad`、`sendPassiveSkillSnapshotToWatcher/UnloadToWatcher` 兼容入口现已物理删除。回归由 `PassiveSkillChildSightTest`、`PassiveSkillSightSnapshotTest` 覆盖。



---

## 8. AI

- **C++**：`CSSAI_HeroRobot`（配置驱动行为树） + `SSBTree*`（大量 Condition/Action 节点）

- **Java**：
  - `battle/system/RobotAiSystem`（已接入 battle tick，仅对 AI 玩家驱动）
  - `ai/robot/RobotAiConfigManager`：支持 `NotifyRobotAICfgList/NotifyRobotAIPathCfgList` 配置驱动构建行为树
  - `ai/BehaviorTree` + `ai/robot/*`：配置树节点实现 + 硬编码兜底树
  - `battle/combat/BattleCombatAppService` + `battle/world/HeroSkillChaseRuntime` + `battle/world/HeroAutoAttackRuntime` + `battle/combat/HeroAutoAttackSupport` + `battle/system/BattleUnitTickSystem`：共同承接 Hero `AskUseSkill -> want-use-skill chase -> 进距自动起手` 与 `AskAttack -> auto-attack pursue/use-skill heartbeat` 的 Java 对齐主链

  - `ai/AIController`（通用 NPC AI 最小闭环已落地：在 `GameUnit.processHeartbeat` 驱动，并基于 `UnitRegistry` 扫描同 battle 单位）

  - **已补齐（2026-03-12）**：`AIController` 正式按 `Soldier/Wild/Building` 分型挂载：`BattleSession.registerUnit` 改为 `AIController.createForUnit(...)`；`UnitConfigManager` 将 `NPCCfg.eNPCCate` 映射为 `GameObjectType`；`NPC.resolveAiKind/isSoldier` 对齐 C++ `IfSolider`；`Soldier` 改为沿 `occupyPath` 巡逻并在追击超距后回最近路径线段，`Wild` 改为仅在 `CurEnemyGUID` 唤醒并在超距后回出生点清仇恨，`Building` 改为站桩配置（不巡逻/不追击）。
  - **已补齐（2026-03-12，边界）**：`Wild` 仅接受 `Hero` 作为唤醒目标（非 Hero 来源会清空 `CurEnemyGUID`）；`Building` 新增代码级禁止移动保护，避免配置漂移导致建筑追击/巡逻。
  - **已补齐（2026-03-12，Building 召唤例外）**：对齐 C++ `ifChooseWildMonster` 语义：普通建筑忽略 `Wild`，召唤建筑（`masterGuid>0`）允许锁定 `Wild`；同时在 `AIController.selectTarget` 增加策略过滤，避免威胁表旁路目标被误选。
  - **已补齐（2026-04-13，NPC AI 长尾第二轮）**：`AIController.updateThreatTable` 已改为"可见目标保留 threat 基线、离场旧目标才衰减并清表"，避免旧 threat 长驻导致的错误锁敌；`AIController.tryUseSkill` 已改为稳定优先级选择，允许 `self/no-target` 特殊技能先于普通对敌技能尝试释放，不再依赖 `SkillManager` 的 `HashMap` 枚举顺序；`AIController.processStateMachine` 已接入真实 `CASTING/STUNNED` 运行态切换，并在恢复后按目标/锚点返回 `COMBAT/RETURN/IDLE`。回归覆盖：`AIControllerNpcStrategyTest`、`AIControllerChaseBoundaryTest`。

- **✅ 2026-10-28 新增：兵线推进游标阈值 + 普攻 skillId 解析**（commits `14d28611` / `a624023d`）

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 兵线推进游标阈值 | `c_n32PathPointWatchDist = 250`（`stdafx.h:250`），唯一使用点 `SSAI_Soldier.cpp:75`（Walk 态 250 / 非 Walk 态 1000） | `AIController.SOLDIER_PATH_POINT_WATCH_DIST = 250.0f`（原写死 `isNear(..., 2.0f)`） | ✅ 已对齐 |
  | 普攻是哪个技能 | 不是常量：按配置表 `aun32SkillList[]` 里 `bIfNomalAttack==TRUE` 的那条选出（`SSNPC.cpp:94`、`SSHero.cpp:856`） | `HeroAutoAttackSupport#resolveNormalAttackSkillId`（英雄 `getHeroSkillList`、NPC `npcSkillList`）+ `SkillConfig.normalAttack` 字段 | ✅ 已对齐（原写死 `skillId=1001`，配置表里不存在） |
  | 普攻不能用 skillType 判定 | C++ `ESkillType` 的 1 是 `ESkillType_Plus`，与普攻撞车 | 新增 `SkillConfig.normalAttack`（对齐 `bIfNomalAttack`） | ✅ 已对齐 |
  | 普攻射程 | 用单位 FP 的 `eEffectCAte_AttackDist`，非普攻才用 `fReleaseDist`（`SSGameUnit.cpp:1216-1220`） | 本轮未改动：**射程判距离与自动找目标是两件事，已分离**，删索敌时未触碰任何距离判定 | ⏸ 本轮不涉及 |
  | 回归 | — | `SolderBornHpAndMoveTest`（兵线推进）、`HeroAutoAttackSupportTest`（普攻 ID + 1001 反例）、`VirtualThreadBattleMessageProcessorRoutingTest`（16406 路由） | ✅ 已加 |

  - 【待确认】① 技能起手但无效果尚未实证（已加 `[SKILL_EFFECT]` 日志）；
    ② 自造节点 `RobotAcquireTargetAction`（C++ 无对应 action）**已裁决保留**，扫描半径由 60.0 对齐为
    **`ACQUIRE_SCAN_RANGE = 2000.0`**（20 米，commit `88037038`，依据 `RobotAICfg.xml` 80025 的
    `parameters[0]=20` × 100）；保留原因：**无联调证据前不改变机器人行为**。遗留差异是**排序语义**
    （Java `findNearestEnemyByHate` 仇恨优先、同仇恨按距离；C++ `SSBTreeCon_HasTarget` 纯最近优先）；
    ③ 小兵进入攻击距离后是否会普攻没有测试证据（现有用例敌方远在 6000+ 外）。
  - ✅ **机器人兜底行为树的索敌半径已修正（commit `1c3db908`）**：`DEFAULT_SCAN_RADIUS_FACTOR` 由
    **1（1 米）改为 20（20 米）**（`RobotHeroBehaviorTreeFactory.java:20`，用于 `:97/:124/:135/:161/:169`）。
    C++ 真值：`conf/CSBattleMgr/RobotAICfg.xml` 中 `n32FunctionID=80025`（`CSSBTreeCon_HasTarget`）的
    **8 处 `n32Value` 全部为 `20,<类型>`**（如 `:6022` = `20,2`），`FindAroundGU` 内 `*100` → 2000 世界单位。
    ⇒ 配置树（主路径，经 `RobotAiConfigManager:349` → `RobotHasTargetCondition`）本来就是 20 米且与 C++ 一致；
    **只有配置树不可用时才走兜底树**，所以原缺陷应表述为「兜底路径半径差 20 倍」，不是「机器人索敌失效」。
    **已裁决（2026-10-28）**：**保留兜底树**，采用「改 20」方案（`1c3db908`）；不去树，理由是配置树不可用时仍需一条可用路径，且无联调证据前不改变机器人行为。
  - ⚠️ **两个 60.0：数值相同、量纲也相同（都是世界单位 = 0.6 米），但性质不同**：
    - `RobotHasTargetCondition`：`double r = radiusFactor > 0 ? radiusFactor * 100.0 : 60.0;`
      （`RobotHasTargetCondition.java:44` 附近）——**休眠兜底**，仅 `radiusFactor <= 0` 时走，
      正常路径是「米 × 100」；目前无调用点传 0 或负值。
    - `RobotAcquireTargetAction.ACQUIRE_SCAN_RANGE`（`RobotAcquireTargetAction.java:25`）——**活跃分支**，
      单位是世界单位（`findNearestEnemyByHate` 内 `maxR2 = maxRange * maxRange` 直接与 `dx*dx + dz*dz`
      比较，`TargetSelectionService.java:81/97-98`，没有 ×100）。**2026-10-28 已由 60.0（0.6 米）对齐为
      `2000.0`（20 米）**，commit `88037038`，与 C++ 配置口径（80025 `parameters[0]=20` 米 = 2000 世界单位）一致。
    ⇒ 两个 60.0 的区分（历史）：数值相同、量纲也相同（都是世界单位 0.6 米），但性质不同——本条是活跃分支（已对齐 2000），
    `RobotHasTargetCondition` 的 `radiusFactor <= 0` 回落仍是休眠兜底（无调用点触发）。
    补充：`ACQUIRE_SCAN_RANGE` **全库只有一处引用**——`RobotAcquireTargetAction.java:57` 传给
    `findNearestEnemyByHate`；其入参量纲是裸世界单位（`TargetSelectionService.java:74/:81/:97-98`），
    故 `2000 = 20 米`，**数值上**与 `RobotHasTargetCondition` 配置路径的 `p0(20) * 100` 等价。
    ⚠️ 但**取值方式不同**：`RobotHasTargetCondition` 读下发的 `parameters[0]`（配置变则跟着变），
    `ACQUIRE_SCAN_RANGE` 是 `private static final` 硬编码常量、**不读配置**——改值 ≠ 接上配置。
  - ✅ **已定稿（2026-10-28，commit `80c65b7b` / `51805a4c`）：普攻与技能侧的自动索敌兜底已删除**，
    `TargetSelectionService.DEFAULT_MAX_ACQUIRE_RANGE` 常量随之移除。C++ 依据：`CheckAttackTarget`
    （`SSAI_Hero.cpp:487-498`）要求 `GetLockedTargetGUID() >= 1`、`DoStandNormalAttack`（`:649`/`:651`）同理、
    `SSSkill.cpp:80` 取锁定目标 `NULL` 即失败；失败可观测日志 `[BATTLE_TARGET] no attack target`。
    AUTO 释放档例外：`SSSkill.cpp:80-84` 对 `ESReleaseWay_AUTO` 豁免 NULL 目标失败、
    `SetSkillDir:178-193` 无目标时保持施法者朝向（按朝向空放，既不索敌也不失败）。
    **只放宽 AUTO 档**：`NEED_TARGET` / `NEED_TARGET_NO_TURN` 无锁定目标**仍判失败**，不受本次改动影响
    （守卫用例 commit `5f1f0884`）；`NO_TARGET` 本就不走目标解析。
    完整对照见 `details/05.1.3-技能系统-目标解析与释放方式(AUTO与锁定目标).md`。
    **AUTO 无目标释放不等于不命中**：`FlyEffect`（`FlyEffect.java:702/889/924`）与 `RangeEffect`
    （`RangeEffect.java:247`）都自扫 `session.getAllUnits()`，命中与传入 `targets` 无关；空放的实质影响是
    ① `RangeEffect` 的 `TARGET_CENTER` 中心点退化为施法者位置（`RangeEffect.java:92-104`），
    ② `Damage / Heal / Buff / Debuff` 被 `target == null` 短路。
    （早前「AUTO 空放 RangeEffect 不命中」的说法按代码复核不成立，已更正。）
  - 注：**「普攻射程判距离」与「自动找目标」是两件事**，本次只删索敌，未触碰距离判定
    （射程用单位 FP 的 `eEffectCAte_AttackDist`，`SSGameUnit.cpp:1216-1220`）。
  - 细节沉淀：`details/06.2.2-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md` 第 12 节、
    `details/06.3.2-AI-SkillOutDist候选过滤与自动普攻执行器.md` 第 11 节。

- **明细补充表（2026-10-28，与上一条同一批 commits `80c65b7b` / `51805a4c`）：逐项 C++ 依据与 Java 落点**

  > 上一条「已定稿」给出结论口径，本表给出可复查的源码行号与枚举取值，两者互补、不重复结论。

  | 项 | C++ 事实 | Java 落点 | 状态 |
  | --- | --- | --- | --- |
  | 普攻目标来源 | `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）：`LockedTargetGUID < 1` 或目标不存在/非敌 → `eEC_NotEnemy`，**没有半径内自动索敌**；站立普攻 `DoStandNormalAttack()`（`SSAI_Hero.cpp:649-708`）同样以 `LockedTargetGUID > 0` 为唯一入口 | `TargetSelectionService#resolveAttackTargetObjGuid`（删除 `DEFAULT_MAX_ACQUIRE_RANGE=60.0` 与自动索敌分支），失败按 reason 打 `[BATTLE_TARGET]`：no-locked-target / locked-target-missing / locked-target-dead / locked-target-not-enemy | ✅ 已对齐 |
  | 技能目标要求分档 | `CSSSkill::CheckAndSetTarget()`（`SSSkill.cpp:68-95`）：`NO_TARGET` 强制 `pcTarGU=NULL`；`NEED_TARGET*` 无目标 → `eEC_UseSkillFailForNULLTarget`；`AUTO` 被 `!= AUTO` 一句豁免，带 NULL 继续（`SSSkill.cpp:81`） | `Skill.java:209-236`（`NO_TARGET` 清空 / `NEED_TARGET*` 失败）；`BattleCombatAppService#canStartWithoutTarget`（`BattleCombatAppService.java:307-320`）改为只看 `releaseWay == AUTO` | ✅ 已对齐（原判定多带 `&& !cfg.isCanTargetEnemy()`，导致 AUTO+canTargetEnemy 技能放不出来） |
  | AUTO 无目标的朝向 | `CSSSkill::SetSkillDir()`（`SSSkill.cpp:178-193`）先取施法者 `GetCurDir()`，仅在有目标且非建筑时才改为指向目标；唯一调用点 `SSSkill.cpp:530`（Free → Preparing） | 空放回落 `SkillRequestResolution.direct(null, 0L)`；`RangeEffect` 的 `shapeDir` 回落 `caster.getDirection()`（`RangeEffect.java:70-76`） | ✅ 已对齐 |
  | 释放方式枚举 | `ESkillReleaseWay`（`FBAll_Const.h:2376-2381`）：NO_TARGET=0 / NEED_TARGET_NO_TURN=1 / NEED_TARGET=2 / AUTO=3 | `SkillConfig.ReleaseWay`（`SkillConfig.java:60-65`），`LEGACY(-1)` 为过渡态 | ✅ 已对齐 |
  | 机器人索敌 | `SSBTreeCon_HasTarget::Travel()`（`SSBTreeCon_HasTarget.cpp:9-31`）：`FindAroundGU(pos, parameters[0]*100)` → 按 `parameters[1]` 过滤类型 → 取最近 → `SetLockedTargetGUID` | `TargetSelectionService#findNearestEnemyByHate`（独立入口，普攻链路不再复用）+ `RobotHasTargetCondition` | ✅ 已对齐（机器人行为不变） |
  | 回归 | — | `TargetSelectionServiceTest`（无锁定 / 锁定失效返回 0）、`BattleCombatAppServiceTargetingTest`（AUTO 无锁定按朝向空放、AUTO 有锁定仍优先用锁定敌人） | ✅ 已加 |

  - 【待确认】① 与上一条【待确认】② 同一议题（`RobotAcquireTargetAction` **已裁决保留，不摘除**），此处补行号依据：
    节点挂在 `RobotHeroBehaviorTreeFactory.java:191-196`（挂在 :60），扫描半径常量 `ACQUIRE_SCAN_RANGE`
    （`RobotAcquireTargetAction.java:25`）：**已由 60.0（世界单位 0.6 米）对齐为 2000.0（20 米）**，commit `88037038`；
    但**改值不等于接上配置**——它仍是硬编码常量、不读行为树 `parameters[0]`
    （若配置把 80025 的 `n32Value` 改成 15 米，主链路会跟着变而这里不会）。同能力 C++ `SSBTreeCon_HasTarget(80025)`
    的 Java 实现 `RobotHasTargetCondition` 已存在且作为 guard 优先级更高（`RobotHeroBehaviorTreeFactory.java:124/135/161/169`）。
    **半径口径（2026-10-28 现状）**：主链路（有配置树，`:39` 的 `tryBuildBehaviorTreeForHero`）半径来自下发配置
    `parameters[0] = 20` ⇒ 20 米，正常；兜底树常量 `DEFAULT_SCAN_RADIUS_FACTOR`（`:20`）原为 `1`（⇒ 1 米），
    已由 commit `1c3db908` 修正为 `20`。⇒ 两条路径现在都是 20 米，不是“索敌整体失效”；遗留风险是 `AcquireTarget` 仍为硬编码、不随配置变化。
    ② AUTO 空放的实际效果面尚缺运行日志实证（静态读码结论）：`FlyEffect`（`FlyEffect.java:702/889/924`）与
    `RangeEffect`（`RangeEffect.java:247`）**都自扫 `session.getAllUnits()`**，命中与传入 `targets` 无关；
    空放的实质影响有两处——`RangeEffect` 的 `TARGET_CENTER` 中心点退化为施法者位置（`RangeEffect.java:92-104`）、
    `Damage/Heal/Buff/Debuff` 被 `target == null` 短路。
    （2026-10-28 更正：初稿误写为"RangeEffect 只遍历传入 targets、空放不命中"，经代码复核后修正。）
    ③ `NEED_TARGET_NO_TURN` 的 "NO_TURN" 服务端差异未找到落点：C++ `SetSkillDir` 把它与 `NEED_TARGET` 放在同一 case（`SSSkill.cpp:183-184`）。
  - 细节沉淀：`details/05.1.3-技能系统-目标解析与释放方式(AUTO与锁定目标).md`、
    `details/06.3.1-AI-执行器与机器人行为树.md`（2026-10-28 补充节）。






- **进度补充（配置树 + 关键 modelId 子集已补齐）**：
  - 已支持配置驱动树构建，并补齐常用 `modelId`：`80001/80003/80004/80005/80006/80007/80008/80009/80010/80011/80012/80013/80014/80015/80016/80017/80018/80019/80020/80021/80022/80023/80024/80025/80026/80027/80028/80029/80030/80031/80032/80033/80034/80035/80036/80037/80038/80039/80040/80041/80042/80043/80044` 与 `90001/90002/90003/90004/90005/90006/90007/90008/90009`。
  - **已补齐（2026-04-02，组合节点 `Travel` 语义）**：`ai/BehaviorNode` 新增"遍历选动作"协议，`ActionNode` 在遍历阶段只产出自身、`ConditionNode` 只做 guard 判定；`SelectorNode/SequenceNode` 已按 C++ `SSBTreeSelector/SSBTreeSequence::Travel(...)` 改成"guard + fallback action + 最终只执行一个 action"的私有模型，其中 `Sequence` 还显式收口为"必须同时具备非 Action 前置和最终 action"。`RobotHeroBehaviorTreeFactory` 也已改成合法分支结构，避免同一 selector 下多个 direct action 被最后 fallback 覆盖。回归由 `RobotBehaviorTreeCompositeSemanticTest`、`RobotConfigDrivenBehaviorTreeTest`、`RobotSkillSelectionTest`、`RobotBuyItemAbsorbPrepareSkillTest` 覆盖。
  - **已补齐（2026-04-02，Hero 锁定目标 + 持续追击施法主链）**：Java 已新增 `HeroSkillChaseRuntime`，并由 `BattlePlayerRuntimeService` 统一托管 Hero want-use-skill 运行态；`BattleCombatAppService` 现已对齐 C++ `CSSAI_Hero::AskUseSkill(...)` 的"超距不立即失败，而是记忆施法意图并开始追击"语义；`BattleUnitTickSystem` 新增 `processHeroWantUseSkill(...)`，按 500ms 节奏刷新追击，进入施法距离后自动 `startCastSkill(...)`。同时 `BattleMovementAppService` / `lockTarget(...)` 已补齐对 chase state 的主动打断收口，回归由 `HeroWantUseSkillChaseTest` 与 `BattlePlayerRuntimeServiceTest` 覆盖。
  - **已补齐（2026-04-02，battle 内二次入队延迟收口）**：`BattleSession.submitMessage(...)` / `submitCommand(...)` 在 battle 线程内改为直接处理，避免机器人 action 与 message handler 内部的再次自投递多损失一拍；对应 `BattleActorRuntimeTest` 已新增并通过"inline command / inline message"两条断言。
  - **已补齐（2026-04-13，`HasTarget(80025)` 重选最近目标语义）**：`RobotHasTargetCondition.tick(...)` 已对齐 C++ `SSBTreeCon_HasTarget::Travel(...)`，从"旧锁定合法则直接成功"收口为"每次扫描范围内合法候选、按距离取最近并覆写 `LockedTarget`"；`RobotHighFreqNodesSemanticTest` 已新增"旧锁定仍合法但不是最近时也应切最近"的定向回归。
  - **已补齐（2026-04-13，`TransHome(80010/90004)` 常量技能 + `MoveByPath(90005)` 持续推进）**：`RobotTransHomeCondition/Action` 已固定走 `RobotAiConstants.TRANS_HOME_SKILL_ID(100001)`，不再读取 `RobotAICfg.xml` 的 `p0/n32Value`；同时 Java 已新增 `HeroMoveByPathRuntime + BattlePlayerRuntimeService + BattleSession.set/get/clearMoveByPath(...) + BattleUnitTickSystem.processHeroMoveByPath(...)` 的持续路径推进链，手动移动与主动攻击也会清理路径运行态。对应回归覆盖 `RobotHighFreqNodesSemanticTest`、`RobotConfigDrivenBehaviorTreeTest`、`BattlePlayerRuntimeServiceTest`，本轮 43 条定向测试通过。
  - **已补齐（2026-04-14，Hero fallback 战斗决策树第一轮扩面）**：`RobotHeroBehaviorTreeFactory` 已显式补入 `TransHome` 撤退、`MoveByPath(mode=2)` 撤退、直接施法、重选目标施法、技能超距追击、普攻续打、普攻重选/追击、`AcquireTarget` 兜底与 `Idle` 收尾分支，不再停留在仅能"选目标→追击→放技能/普攻"的薄 fallback。新增回归 `RobotSkillSelectionTest#fallbackTreeShouldTransHomeBeforeOtherCombatBranchesWhenLowHpAndNoEnemy`、`#fallbackTreeShouldRetreatByPathBeforeCastingWhenLowHpAndEnemyStillNearby`、`#fallbackTreeShouldChaseLockedTargetWhenPreparedSkillIsOutOfRange`、`#fallbackTreeShouldContinueAutoAttackBeforeChasingLockedTarget`，并联合 `RobotHighFreqNodesSemanticTest`、`RobotConfigDrivenBehaviorTreeTest` 实跑 45 条定向测试，`Failures=0/Errors=0`。
  - **已补齐（2026-04-14，`AskStartAutoAttack/AttackHeartBeat/DoStandNormalAttack` Hero 普攻执行器主干）**：`HeroAutoAttackRuntime` 已从"是否处于自动普攻流程"的薄标记扩成 `PURSUE/USE_SKILL` 两态运行态，并新增追击目标点缓存与 500ms move refresh 时间戳；`HeroAutoAttackSupport.processAutoAttack(...)` 统一承接 battle 入口与 tick 心跳的自动普攻推进，超距时驱动 `moveToPosition(...)` 追击，进距后停移并回落到 `SkillManager.startCastSkill(1001, ...)`；`BattleUnitTickSystem` 也已新增 `processHeroAutoAttack(...)`，使自动普攻在 `WantUseSkill` 之后、路径移动之前每拍推进。同时 Java 还新增 `HeroStandAttackRuntime` 与 `processHeroStandNormalAttack(...)`，把 `DoStandNormalAttack / m_ifStandAttack` 挂到 `auto-attack` 之后、`move-by-path` 之前，只对非 AI Hero 生效，对齐 `CSSAI_HeroRobot::DoStandNormalAttack(...)` 空覆写；主动施法、普通攻击起手、手动移动、单位注销与 cooldown 尾窗清理链也已同步补齐。定向回归 `BattleCombatAppServiceTargetingTest`、`BattleMovementAppServiceTest`、`BattlePlayerRuntimeServiceTest`、`BattleUnitTickSystemTickTest` 共 20 条全部通过。



  - **已补齐（2026-03-12，技能候选过滤）**：对齐 C++ `SkillNotCD(80015)` / `SkillHasCost(80016)` 的两段式过滤：`RobotSkillNotCdCondition` 现仅按冷却过滤，新增 `RobotSkillHasCostCondition` 按 `mana/health` 过滤；`RobotHeroBehaviorTreeFactory` 默认技能链同步插入 `SkillHasCost`，避免配置树与硬编码树语义分叉。



  - **已补齐（2026-03-16，BuyItem/Absorb 守门条件）**：新增 `RobotHasItemToBuyCondition(80003)` 与 `RobotHasEmptyAbsorbSlotCondition(80032)`；前者按 `HeroCfg.buyItemList[nextBuyItemIndex] > 0` 判定是否仍有可买物品，后者按"3 级第一槽、7 级第二槽"规则判断吸附槽是否还有空位，并同步收紧 `RobotBuyItemAction` 的购买序列读取为不回绕。
  - **已补齐（2026-03-24，NoEnemy 系列 + 吸附占用）**：新增 `RobotNoEnemyHeroCondition(80019)`、`RobotNoEnemyCondition(80026)`、`RobotHasAbsorbMonsterCondition(80027)`，并补齐配置映射回归 `RobotConfigDrivenModelIdMappingTest` 与语义回归 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-26，吸附执行态 + 真实吸附成本）**：新增 `RobotAbsorbingCondition(80033)`、`RobotHasCpForAbsorbCondition(80044)`，并将 `80044` 从"最小 CP 门槛"升级为读取 `SNPCCfg.n32ConsumeCP` 的真实吸附成本模型（祭坛归属怪翻倍）；语义回归扩展到 `RobotHighFreqNodesSemanticTest`，消息处理回归扩展到 `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`。

  - **已补齐（2026-03-24，目标/资源侧长尾条件）**：新增 `RobotHasSelfAltarCondition(80028)`、`RobotRandomCondition(80029)`、`RobotLevelBiggerCondition(80030)`、`RobotCpBiggerCondition(80031)`，并在 `RobotConfigDrivenModelIdMappingTest` 与 `RobotHighFreqNodesSemanticTest` 同步补齐映射与语义回归。
  - **已补齐（2026-03-24，战斗判定侧长尾条件）**：新增 `RobotEnemyTargetHpLowerThanHitCondition(80036)`、`RobotNotBeHurtCondition(80040)`、`RobotSkillTypeCheckCondition(80041)`、`RobotCheckAttackTargetCondition(80043)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-25，怒气/回城/野怪类型侧长尾条件）**：新增 `RobotFullFuryCondition(80035)`、`RobotHeroInSpringCondition(80039)`、`RobotMonsterTypeCondition(80042)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。**补充收口（2026-03-26）**：`80035` 的 Fury 满值判定已统一走 `Hero.hasFullFuryValue()`，不再在 AI 节点内重复展开 `mana` 近似逻辑；`NotifyFuryValue(51)` / `NotifyFuryState(52)` 的 Java 下行构包已收口到 `BattleNotifyService`，其中 `FuryState` 继续走 AOI watcher 广播，而 `FuryValue` 与重连单播则通过 `sendToHeroOwnerAndObservers(...)` / `sendFuryValueSnapshotToWatcher(...)` 区分 public/private 两类路由。




  - **已补齐（2026-03-25，开局/兵力/血量/技能类型侧条件）**：新增 `RobotGameInStartTimeCondition(80001)`、`RobotHeroNumLowerCondition(80011)`、`RobotSelfHPLowerCondition(80012)`、`RobotHaveSkillByTypeCondition(80014)`，并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。
  - **已补齐（2026-03-25，购买/定身/保护友军侧条件）**：新增 `RobotHasCpToBuyItemCondition(80004)`、`RobotRestrainCondition(80008)`、`RobotFriendHeroHurtedCondition(80020)`、`RobotEnemyHeroAttackFriendHeroCondition(80021)`。
  - **已补齐（2026-03-27，购买成本链与合成长尾）**：`RobotHasCpToBuyItemCondition(80004)` 已改为通过 `UnitConfigManager.buildGoodsBuyPlan(...)` 计算补差价后的真实购买成本，继续保持 C++ `HasCpToBuyItem` 使用个人 CP 做门槛判断；`VirtualThreadBattleMessageHandler.handleBuyGoods(...)` 则已进一步对齐 `AskBuyGoods` 的 `TryDownCompose/TryUpCompose`、`bUniqueID/un32UniqueTypeID`、`n32OverlapTimes` 与 `NotifyGoodsInfo` 同步主干，`80004 -> 90002 -> AskBuyGoods` 的购买语义现已完成二次收口。


  - **已补齐（2026-03-25，爆气/祭坛投放动作）**：新增 `RobotFuryExpersionAction(90007)`、`RobotPutAltarMonsterAction(90008)`，并打通 `AskGasExplosion(16400)` 的 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler` 路由闭环。**补充收口（2026-04-03）**：成功爆气后现已补发 `FuryState -> FuryValue -> NotifySkillInfo -> NotifyHeroInfo`；怒气运行态超时结束时，`BattleUnitTickSystem` 会按 C++ `CheckFuryRunEnd` 语义补发 `FuryState + NotifySkillInfo`，用于技能槽 remap 回普通槽位并清零私有 CD；重连路径 `handleAskEnterBattle` 继续通过 `sendReconnectHeroPrivateSnapshots(userId)` 给玩家自己单播 `NotifyGoodsInfo(89)`、`NotifySkillInfo(39)`、`FuryValue(51)`、`FuryState(52)`、`AbsorbRes(67)` 五段私有快照。回归锁定在 `BattleNotifyServiceTest`、`BattleUnitTickSystemTickTest`、`VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 与 `VirtualThreadBattleMessageHandlerEnterBattleTest`。




















  - 目标选择：锁定目标优先；无锁定目标时按 C++ `GetHateLevel` 类型优先级选敌，同优先级取最近。

- **对齐程度**：部分对齐（配置树、Hero want-use-skill 主链、battle 内二次入队延迟，以及 robot 同拍输入窗口/100ms cadence 已完成第二轮收口；剩余差距主要在 `effect/passive` 相序、更细的节点级 cooldown 边界以及若干长尾数值/资源语义）



---

## 9. 视野（Sight/AOI）

- **C++**：`CSSightMgr` + `CSSight` + `ISSightObject/ISSightLight`
  - 增量同步（Appear/Disappear）
  - ChildSightObject（buff/挂件跟随）
  - 500ms 全量 + Sensitive 高频优化
  - OB 全图视野
  - `enum ESightType { ESightType_Normal, ESightType_OB }`（视野判定机制）
  - 多个 `CSSight` 实例（视野分组，如阵营、专用）

- **✅ 已实现（2026-05-11，移除 SightKey，完全对齐 C++ 对象引用设计）**：Java 侧已完全对齐 C++ `CSSight` 的对象引用设计：
  1. **已删除 `SightGroup.java` 枚举**：C++ `ESightType` 只描述视野判定机制（DEFAULT/OB），分组通过多个 `CSSight` 实例实现，不需要 `SightGroup` 枚举。
  2. **已删除 `SightKey.java` 类**：C++ `CSSight` 没有键值概念，而是通过对象指针（`CSSight*`）引用。Java 侧已移除 `SightKey`，改为直接持有 `CssSight` 引用。
  3. **`CssSight` 独立类**：对齐 C++ `CSSight` 的独立类设计，无 `key` 字段，构造方法为 `CssSight()`（无参）。
  4. **`CssSightMgr` 管理多个 `CssSight` 实例**：
     - `sightList` 字段：`List<CssSight>`（对齐 C++ `m_SightVec`）
     - `watcherToSightMap` 字段：`Map<Long, CssSight>`（用于快速查找 watcher 所属的 CssSight）
     - 方法签名：所有接受/返回 `SightKey` 的地方已改为 `CssSight` 引用
  5. **调用者持有 `CssSight` 引用**：`SightSystem` 持有 `defaultSight`、`campSight`、`specialSight`、`obSight` 字段（均为 `CssSight` 类型），通过 `mgr.createSight()` 创建并持有引用。

  **对齐效果**：
  - ✅ Java 侧现在完全对齐 C++ 的 `CSSight*` 对象引用设计
  - ✅ 消除了不必要的 `SightKey` 中间层
  - ✅ 简化了 API 签名（直接传递 `CssSight` 引用）
  - ✅ 更贴近 C++ 的设计语义

  回归：`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`、`CssSightSourceAdapterTest`。
  参考：Change 文档 `openspec/changes/remove-sightkey-align-cpp/`、设计说明 `details/10-视野系统-移除SightKey对齐C++设计说明.md`。

- **Java**：`battle/system/SightSystem` + `sight/cssight/CssSightMgr` + `sight/cssight/CssSight`（独立类，对齐 C++ `CSSight` 独立类设计）
  - 可见集合增量 diff（Appear/Disappear）
  - ChildSightObject（bind/unbind + 立即补发）
  - 500ms 全量 + 非全量仅敏感对象
  - 支持统一隐身入口 + 最小反隐 hook：通过 `GameUnit.isInvisibleForSight()` 过滤不可见对象（当前含 `BuffType.STEALTH` 与额外运行时隐身计数），并支持 watcher 侧 `canRevealInvisibleForSight()` 让隐身目标继续走正常距离/Light 判定
  - Hero 进入视野时补发 `NotifyHeroInfo` 快照（`BattleSession.sendHeroInfoSnapshotToWatcher` + `SightSystem.sendAppear`），对齐 C++ `CSSHero::OnAppearInSight` 的 level/exp/fury/absorb 附加同步；回归：`SightNewWatcherSnapshotTest`
  - **battle 广播路由收口（2026-04-03，文档验收）**：Java 已明确拆成两条承载线：`SightSystem.sendAppear/sendDisappear` 负责可见性切换时的 `GOAppear/Disappear + Range/Link + Buff/Passive/HeroInfo/State` 快照补发，`BattleNotifyService.sendToVisibleOrBroadcast(anchorGuid, ...)` 负责运行时 AOI 定向广播；整体对应 C++ 的"`ISSightObject::OnAppearInSight/OnDisappearInSight` + `CSSBattle::SendMsgToAllWatcher/SendMsgToSelfAndOB/SendMsgToOB/BroadMsgToGC`"分层。细节沉淀见 `details/07.3.2-视野与广播系统-广播分层与消息路由.md`。

  - 虚拟 SightObject（trap/私人特效/关卡物件）：按 owner-sight/强制可见策略纳入 AOI（`registerOrUpdateTrapModel/registerOrUpdatePrivateEffectModel/registerOrUpdateLevelObjectModel/registerOrUpdateSpecialLevelObjectModel`），并纳入 tick 对象快照保证"新 watcher"可见索引补齐；回归：`SightCategoryPolicyTest` + `SightVirtualObjectNewWatcherTest` + `SightSpecialKeyScopedVisibilityTest`


  - SPECIAL 可广播效果对象（Range）路由：`notifySkillModelRangeInSpecialSight/notifySkillModelRangeEndInSpecialSight` + `registerOrUpdateSpecialRangeModel/unregisterSpecialRangeModel`，并补齐 `notifySkillModelLeadingByAnchor`（按锚点对象路由 Leading 广播），支持专用 sightKey 容器可见；回归：`SightSpecialRangeRoutingTest`
  - **已补齐（2026-04-16，owner/light 生命周期与 SPECIAL 断线边界）**：`SightSystem.onUnitRemoved(...)` 现已统一接入 `cleanupOwnedSightModelsOnUnitRemoved(...)`，会在单位退场时同步回收 caster/owner 派生的 `Range + TRAP + PRIVATE_EFFECT`，并通过 `unregisterRangeModelInternal/removeSightLightFromCamp/unregisterVirtualModel` 清理 `sightExtraLights` 与旧可见索引；`SightSystem.getWatchersForPosition(...)` 也已合并 `hero light + sightExtraLights`，让普通 Range 能在创建当拍把 `RangeEffect` seed 给远端同 camp watcher；`getWatchersBySpecialSightKey(...)` 则已过滤 `disconnectedWatchers`，避免 `SPECIAL Range / scoped level object` 把断线 watcher 重新种回 AOI。回归：`SightRangeLightLifecycleTest`、`SightDisconnectWatcherCleanupTest`、`BattleWorldLifecycleServiceTest`。
  - **新增验收结论（2026-04-24，多 Sight 容器 3 槽约束）**：`CssSightMgr` 已新增 `objectToSightRefs` 作为 Java 版 `sightArray[3]` 的运行时账本，并通过 `tryAcquireSightSlot/releaseSightSlot` 将 `MAX_SIGHTS_PER_OBJECT = 3` 统一接入 tick diff、new watcher seed、removeWatcher、external visibility add/remove；`SightSystem` 也已新增 `resolveWatcherSightKey(...) + addVisibleObjectForWatcher/removeVisibleObjectForWatcher`，把 `Range/Link/child/virtual object/summon/owner-only visible` 的即时 seed/cleanup 路径全部收口到同一套约束。专项回归：`CssSightMgrExtraLightTest.objectShouldRejectFourthSightContainer()`、`SightRangeLightLifecycleTest.rangeSeedShouldRespectMaxSightContainers()`；并已通过 `sight-targeted-tests.log`（11/0/0）、`scene-server-full-test.log`（716/0/0）与 `full-build-after-sight-limit.log`（`Reactor Summary ... SUCCESS` + `BUILD SUCCESS`）验证。
  - **已补齐（2026-05-15，Range Light 生命周期回归收口）**：`SightSystem.registerOrUpdateRangeModelInternal(...)` 现已确保普通 Range 首次创建/换 camp 时都把 `RangeSightObject` 正式挂入对应 `campToSight` 的 `lightSet`，并同步补齐 `CssSight.camp` 元数据；`getSightForWatcher(...)` 的即时 seed fallback 也已调整为 `OB -> SPECIAL -> CAMP -> DEFAULT`，避免 SPECIAL watcher 被误判进 camp 容器、导致普通 Range seed 误占第 4 个 sight 槽。与此同时，`unregisterRangeModelInternal(...)` 已改为先从 camp sight 移除 light、再注销 registry，并在 Range add/remove 后强制下一拍做 full diff，从而让 extra light 对非 Sensitive 敌人的揭示/回收都能按帧生效。定向回归：`SightRangeLightLifecycleTest`、`BattleWorldLifecycleServiceTest`、`SightSpecialRangeRoutingTest`、`SightDisconnectWatcherCleanupTest`。
  - **已补齐（2026-04-29，接口化骨架第一阶段）**：围绕"保留 `CssSightMgr` 算法骨架、恢复 `ISSightLight/ISSightObject` 契约"这一目标，Java 侧已先落第一阶段兼容骨架：新增 `sight/api/ISSightLight`、`ISSightObject`、`SightContext`，新增 `sight/registry/SightObjectRegistry`、`SightLightRegistry`、`DefaultSightRegistryCenter`，新增 `sight/bridge/CssSightSourceAdapter`，并在 `SightSystem` 内通过 `sightRegistryCenter + sightContext + sourceAdapter` 把新接口层接到 `cssSightMgr.tick(...)` 前面。当前策略是"已注册接口对象优先、未迁移对象继续回落 legacy source/sink"，因此对象建模入口已开始收口。定向回归：`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`。
  - **已补齐（2026-04-29，接口化重构第二阶段首轮接线）**：`RangeSightObject`、`LinkSightObject`、`VirtualSightObject` 已进入 `sight/object`，并已在 `SightSystem` 的 `registerOrUpdateRangeModelInternal/registerOrUpdateLinkModel/registerOrUpdateVirtualModel` 中完成对象实例注册；其中 `RangeSightObject` 还会同步接入 `registerLight/unregisterLight`，`unregisterRangeModelInternal/unregisterLinkModel/unregisterVirtualModel` 以及 `onUnitRemoved(...)` 内的 Link 回收路径也已补齐 registry 清理。这样 `CssSightSourceAdapter` 在 `CssSightMgr.tick(...)` 的 diff 回调中，已能让 `Range/Link/Virtual` 优先走新对象实现的 `position/visibility/appear/disappear` 语义，而不是再落回旧 `SightSystem` 分支。当前仍保留 `RangeSightModel/LinkSightModel/VirtualSightModel` 作为运行时数据容器，因此更准确的口径是"第二阶段首轮接线已完成，但旧分支尚未清退"。定向回归：`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`。
  - **已补齐（2026-04-29，接口化重构第三阶段最小接线）**：`GameUnitSightAdapter` 已进入 `sight/object`，并通过 `BattleWorldLifecycleService.registerUnit(...) -> SightSystem.onUnitRegistered(...)` 自动注册到 `SightObjectRegistry + SightLightRegistry`；`SightSystem.onUnitRemoved(...)` 也会同步回收单位对应的 object/light registry。当前 `GameUnitSightAdapter` 已承接单位的坐标、可见性、隐身/反隐、CAMP 容器归属、owner always-visible、sensitive 与 light 半径语义，因此 `GameUnit` 已开始进入统一接口契约。定向回归：`SightGameUnitAdapterTest`。
  - **已补齐（2026-04-29 ~ 2026-05-07，接口化重构第四到第六阶段首轮收口）**：已新增 `sight/notify/SightNotifyService`，并将 `RangeSightObject`、`LinkSightObject`、`GameUnitSightAdapter`、`BuffSightObject`、`PassiveSightObject` 的 `onAppearInSight/onDisappearInSight` 统一委托给该服务；`SightSystem.sendAppear/sendDisappear(...)` 也已继续收口为"registry object 优先 + unit 批量发送"的统一分发，不再保留 `Range/Link` 类型大分派，也不再依赖 unit missing 时的通用 `DisappearInfo` fallback。与此同时，`BattleWorldLifecycleService.unregisterUnit(...) -> SightSystem.onUnitRemoved(...)` 已调整为先走对象化 Disappear，再回收 parent/child 的 object/light registry，保证单位退场路径与普通 AOI diff 共享同一套 `ISSightObject` 发送链。至 2026-05-07，`BattleNotifyService/BattleSession` 中的 `notifyBuffEffect`、`notifyPassitiveSkillLoad/UnLoad`、`sendPassiveSkillSnapshotToWatcher/UnloadToWatcher` 兼容入口也已物理删除。定向回归：`SightBuffSyncTest`、`PassiveSkillChildSightTest`、`PassiveSkillSightSnapshotTest`、`DefaultSightRegistryCenterTest`、`CssSightSourceAdapterTest`、`SightRangeEffectVisibilityTest`、`LinkSightCouplingTest`、`SightVirtualObjectNewWatcherTest`、`SightGameUnitAdapterTest`。
  - **✅ 已实现（2026-05-09，`ISSightLight.IsInSight` default 方法）**：`ISSightLight` 接口已新增 `default boolean isInSight(double x, double y, SightContext ctx)` 方法，对应 C++ `ISSightLight::IsInSight(float x, float y)`。该方法在 `CSSight::IsInSight(ISSightObject* pSObject)` 中被调用（遍历 `m_sightLishtMap` 中的所有光源，调用 `pLight->IsInSight(pObject->GetSightPosX(), pObject->GetSightPosY())`）。Java 侧 `ISSightLight.isInSight()` 已实现圆形判定逻辑，坐标转换：C++ Y → Java Z。测试覆盖：`CssSightMgrDoSightDiffIntegrationTest`（4个集成测试）、`CssSightMgrExtraLightTest`（2个光源管理测试）。

  - Link 对象按 target child-sight 可见性路由：`registerOrUpdateLinkModel/unregisterLinkModel` + `notifySkillModelStartLink/notifySkillModelStopLink`，支持目标进入/离开视野时自动 Start/StopLink；回归：`LinkSightCouplingTest`









- **对齐程度**：基本对齐（OB/CAMP/SPECIAL 最小闭环已具备；owner-sight 已补齐"Range/场域对施法者恒可见"+"Range 挂载 CAMP sight 时同阵营强制可见（owner==sight）"+"普通 Range 作为 extra light 的即时 seed"+"单位移除时 owner/caster 派生 `Range + TRAP + PRIVATE_EFFECT` 统一清理"+"SPECIAL sightKey 分组可见"+"SPECIAL Range 专用路由并可按锚点对象路由 Leading 广播"+"SPECIAL/断线 watcher 不会被即时 seed 回 AOI，需等 `rebuildWatcherVisibilityForReconnect(...)` 恢复"+"Link 按 target child-sight 可见性自动 Start/Stop 广播"+"多 Sight 容器最多 3 槽并在 tick/即时 seed/cleanup 主链统一 enforce"+"Hero/召唤物/祭坛 icon 三类附加快照"+"断线 watcher 当帧退订、重连 world replay 恢复"的最小语义；并已补齐 `ReportAltarStrawSolder(16397)` / `BornSoler` 的祭坛正式业务链（入口路由、吸附槽消费、祭坛运行态、定时出兵、BornSoler 广播、死亡回写，回归：`VirtualThreadBattleMessageHandlerAltarTest`、`AltarBornSoldierSpawnTest`）；当前剩余的主要视野长尾缺口已不再是 `MAX_SIGHTS_PER_OBJECT` enforce，而是更多 sight 类型扩面与更细运行态边界继续验收）










  - **❌ 不移植（2026-05-09 核实为死代码）**：C++ `CSSightTool`（`GetSightCellValue`/`GetSightPos` 无任何调用点）和 `CSSightLight`（从未被实例化）均为死代码，Java 侧不移植。对应 Java 文件已删除。`ISSightLight` 接口本身活跃使用（被 `CSSGameUnit`、`CSSSkillEffect_Range` 实现），Java 侧 `ISSightLight` 接口已对齐。

- **✅ 2026-10-27 新增：光源半径对齐 3000 + 同阵营 owner 旁路**（change `fix-sight-range-align-cpp`，commit `180ff752`）

  | 项 | C++ 事实 | 修复前 Java | 修复后 Java 落点 |
  | --- | --- | --- | --- |
  | 单位光源半径 | `CSSGameUnit::GetLightDistance()` 恒返回硬编码 **3000**（`SSGameUnit.h:154`，virtual 但全库无 override） | `DEFAULT_SIGHT_RANGE=35`、`MAX=200` 钳制 | `GameUnitSightAdapter:23-24` 与 `SightSystem:63-64` 均改为 3000；`GameObject:60` 默认值 1000 改为 3000 |
  | 同阵营可见性 | `EnterBattle` 的 `AddSightLight(pcGO, pcGO, campID)`（`SSBattle_Scene.cpp:66-68`）→ `CSSight::AddSightLight` 的 `SetOwner(this)`（`SSight.cpp:42-46`）→ `AddSightObject`（`SSightMgr.cpp:79-81`）与 `CheckObjectInSight`（`:236-241`）对 `owner==sight` **直接判可见 / 直接 return，跳过距离圆** | `GameUnitSightAdapter#isInSightContainer` 是返回 false 的 TODO stub | `GameUnitSightAdapter:95-104` 实现为「阵营 sight 且 `unit.getCamp()==sight.getCamp()` 则 true」 |
  | 误读常量澄清 | `c_SightCellSize=200`（`SSightTool.h:20`）是已废弃的格子化视野、**无调用点**；`n32Visibility` 是死字段（`SSCfgMgr.cpp:891` 解析后无人读） | 200 曾被当成视野上限 | 文档化为死代码，禁止照抄 |

  - **验证基线**：3000 以内敌方可见；3000 以外敌方不可见（4694 处的野怪看不见是**正确行为**）；同阵营建筑/单位不受距离限制。
  - C++ 侧 3000 的量级校验：地图 `1001.map` 文件头 = 1001 / 300 / 200，配 `c_n32CellSize=100`（`FBAll_Const.h:92`）→ 世界约 30000×20000，3000 约等于 30 格。
  - 细节沉淀与【待确认】：`details/07.1.4-视野系统-光源半径与同阵营owner旁路.md`（含 `visibilityRange` 配置覆盖分支属自造语义、Java 用阵营相等模拟 owner 指针、边界值严格小于、OB 旁路未验证）。

---

## 10. 吸附属性加成（ChangeFPInAbsorb）

### 10.1 C++ 语义

- **C++**：`CSSHero::ChangeFPInAbsorb(const SNPCCfg& pNPCCfg, bool bAdd)`
  - 遍历 `pNPCCfg.n32AbsorbAttriChange[eEffectCate_None..eEffectCate_Restrain]`（固定值加减）
  - 遍历 `pNPCCfg.n32ConsumePer[eEffectCate_None..eEffectCate_Restrain]`（百分比千分比加减）
  - 调用 `ChangeFPData((EEffectCate)i, n32ChangeNum, n32Persent, bAdd)` 做属性修改
  - 吸附时 `bAdd=TRUE`（加属性），解吸时 `bAdd=FALSE`（减属性）
  - 调用方：吸附成功时 `SSAI_Hero.cpp:403` 调 `ChangeFPInAbsorb(*cfg, TRUE)`；解除吸附时 `SSHero.cpp:1067` 调 `ChangeFPInAbsorb(*cfg, FALSE)`

- **Java**：
  - `UnitConfigManager.parseNpcCfg()`：解析 `SNPCCfg.n32ConsumePer[23]`（offset=252）与 `n32AbsorbAttriChange[23]`（offset=344），存入 `UnitConfig.absorbFpEntries`
  - `BattleSpecialActionAppService.applyAbsorbFpChanges(hero, entries, add)`：静态方法，按 `effectCate` 映射到 Hero 属性做加减
  - `BattleSpecialActionAppService.absorbMonster()`：吸附成功后调 `applyAbsorbFpChanges(hero, entries, true)`；覆盖旧槽前先调 `applyAbsorbFpChanges(hero, oldEntries, false)` 回退旧属性
  - `BattleSpawnSystem.removeHeroAbsorbByMonsterType()`：祭坛出兵覆盖吸附槽时，清槽前先回退属性

- **对齐程度**：已对齐（2026-03-31）
  - C++ `n32ChangeNum`（固定值）→ Java 直接属性加减（如 `setPhysicalAttack(getPhysicalAttack() + delta)`）
  - C++ `n32Persent`（百分比千分比）→ Java 百分比属性加减（如 `setLifeSteal(getLifeStealPermilleInt() + percentDelta)`）
  - 覆盖范围：effectCate 5(PhyAttack)~41(SpellVamp) 的所有主干属性类型
  - **回归测试**：`AbsorbFpChangeTest`（5 条：固定值加减、百分比加减、空列表守卫、null 守卫、覆盖槽回退）

当你看到某段 Java 逻辑时，可以用下面的关键词反查 C++ 源码：

- **移动稳定性**：`predictStepBlocked/tryTurnDir/repath` → C++ `TestNextStepMove/TryTurnDir/ReFindPath`
- **技能状态机**：`SkillState` / `PREPARING/RELEASING` → C++ `CSSSkill::HeartBeat`
- **效果调度**：`BattleEffectManager` → C++ `CSSEffectMgr::OnHeartBeat`
- **Buff 叠层/驱散**：`BuffManager` / `dispel` → C++ `CSSSkillEffect_Buf` / `CSSSkillEffect_Purification`
- **位移/回城/传送**：`TELEPORT/ForceMove` → C++ `CSSSkillEffect_Move` + `CSSMoveMgr`
- **AOI/Appear/Disappear**：`SightSystem` → C++ `CSSightMgr::CheckObjectInSight`

如果你愿意，我也可以在你指定的某个 Java 文件上做"逐方法"对照（每个方法标注对应 C++ 函数和调用链）。

---

## 11. P0 FLY/RANGE 对齐清单（模块-函数-测试三级矩阵）

> 更新时间：2026-03-03（本轮继续补齐复杂效果组合的被动/表现边界并回归，含 FLY 命中队列时序）。

### 11.1 RANGE（`CSSSkillEffect_Range` ↔ `RangeEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义（本轮） | 回归测试 |
|---|---|---|---|
| RANGE 生命周期 | `RangeEffect.onBegin` | Begin 立即触发一次 interval；首次后 `nextIntervalAt=startTime+interval` | `RangeEffectTest.intervalScanTriggersTargetsInRange` |
| RANGE 生命周期 | `RangeEffect.onUpdate` | `duration` 用严格 `>`；`duration<=0` 在 begin 后下一帧结束 | `RangeEffectTest.rangeHasEffectFalseSkipsDownlinkButKeepsLogic` |
| RANGE releaseTimeDelay | `RangeEffect.onBegin/onUpdate` + `EffectConfig.releaseTimeDelay` | 对齐 C++ `n32ReleaseTimeDelay`：Begin 同拍与整个延迟窗口内都不提前触发命中扫描（C++ `Begin()` 末尾直接调 `Update(now,0)`，而 `Update` 先检查 delay） | `RangeEffectTest.releaseTimeDelayShouldSuppressEarlyScans` |

| RANGE 次数+存活 | `RangeEffect.onUpdate` | 对齐 C++ 三段式：次数用完后仍等 lifeTime 到期才结束（作为视野对象存活） | `RangeEffectTest.rangeTimesExhaustedStillAliveDuringLifeTime` |
| RANGE 次数语义 | `RangeEffect.tryTriggerInterval` | `rangeTimes<=0` 不触发 interval 链；按"触发次数"计数 | `RangeEffectTest.rangeTimesZeroShouldNotTrigger`、`RangeEffectTest.rangeTimesLimitsIntervalTriggers` |
| RANGE next 链路 | `RangeEffect.tryTriggerInterval` | `intervalNextEffects`（结构化）优先于 `intervalNextEffectIds` | `RangeEffectTest.intervalStructuredNextShouldBePreferred` |
| RANGE 表现下行 | `RangeEffect.onBegin/onEnd` | `bIfHasEffect=false` 不下行 `RangeEffect/RangeEffectEnd`，逻辑仍生效 | `RangeEffectTest.rangeHasEffectFalseSkipsDownlinkButKeepsLogic` |
| RANGE 命中被动边界 | `RangeEffect.tryTriggerInterval` + `SkillEffect.triggerHitPassive` | 即使 `intervalNextEffects/Ids` 为空，命中目标仍触发 `OnSkillHitTarget` 语义（`SKILL_ATTACK`）；仅"效果链展开"可为空 | `RangeEffectTest.noIntervalNextShouldStillTriggerHitPassive` |
| RANGE 扇形中心重合 | `RangeEffect.tryTriggerInterval` SECTOR 分支 | 对齐 C++ `checkPos.Equal(m_CurPos)` 特判：目标与 AOE 中心重合时直接命中 | `RangeEffectTest.sectorCenterOverlapShouldHit` |
| RANGE effect 级目标过滤 | `EffectConfig.isTargetAllowed` + `RangeEffect.tryTriggerInterval` | 对齐 C++ `CheckHitTargetCamp + CheckHitTargetType`：场域扫描同时按 camp 与 Hero/Monster/Building 三维过滤，不再只看 `targetType` | `RangeEffectTest.rangeShouldSkipBuildingTargetsWhenAffectBuildingFalse` |



### 11.2 FLY（`CSSSkillEffect_Fly` ↔ `FlyEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义（本轮/P0） | 回归测试 |
|---|---|---|---|
| FLY 发射与分支 | `FlyEffect.onBegin` | 覆盖 `FOLLOW/DIRECT/BOOMERANG/BOUNCE/BOUNCE_NO_REPEAT/AREA/AUTO_FIND`；多投射物角度散射 | `FlyEffectTest.triggersHitNextEffectsWhenArrived_follow` |
| FLY 表现层取点 | `UnitConfigManager.parseHeroCfg/parseNpcCfg/applyTo` + `GameUnit.getEmitPosition/getOnHitPosition` + `FlyEffect.onBegin/updateFollow/updateBounce/updateBoomerang` | 对齐 C++ `GetEmitPos/GetOnHitPos`：Hero/NPC 的 `cEmitPos/cOnHitPos` 已接入运行态，投射物起飞点、追踪命中点、回旋返手点与 emit 协议 targetPos 均改走 `emitPos/onHitPos`（含基类 fallback） | `FlyEffectTest.directShouldStartFromCasterEmitPosition`、`FlyEffectTest.followShouldTrackTargetOnHitPosition` |
| FLY Warmup | `FlyEffect.onUpdate` | 发射后 50ms 内不推进（对齐 C++ 保护窗） | `FlyEffectTest.directShouldHitTargetWithSmallTicks` |

| FLY 命中结算时序 | `FlyEffect.processPendingHits/queueHit` | 对齐 C++ `m_lEmitHitTargetArr`：本帧碰撞仅入队，下一帧统一触发命中被动与 `hitNext` 链 | `FlyEffectTest.triggersHitNextEffectsWhenArrived_follow`、`FlyEffectTest.bounceNoRepeatChainsToNextTarget` |
| DIRECT 碰撞 | `FlyEffect.updateDirect` + `collectHitTargetsAtPoint` | 先碰撞后移动；穿透可多目标，非穿透首目标即结束 | `FlyEffectTest.directPenetrateHitsMultipleTargets`、`FlyEffectTest.directNonPenetrateStopsAtFirstHit` |

| BOUNCE 链路 | `FlyEffect.updateBounce/onBounceHit/findNextBounceTarget` | 命中后按范围选下一跳；`BOUNCE_NO_REPEAT` 去重 | `FlyEffectTest.bounceNoRepeatChainsToNextTarget` |
| BOOMERANG 回旋 | `FlyEffect.updateBoomerang` | lifeTime 到期转向并下行 turn；返回施法者后结束 | `FlyEffectTest.boomerangTurnsBackAndEndsWhenReturned` |
| AREA interval | `FlyEffect.updateArea` | `nextAreaEffectTime` 固定步长推进；周期 AoE 可重复命中 | `FlyEffectTest.areaHitsTargetsByInterval` |
| FLY isDestroyed 守卫 | `FlyEffect` 全 18 处 `isDead()` 检查 | 对齐 C++ `GetExpire()`：在所有目标/施法者存活判断处补充 `isDestroyed()` 前置检查，防止"已标记 destroyed 但 dead 尚未设置"时间窗口内继续命中/追踪 | `FlyEffectTest.followEndsWhenTargetDestroyed`、`FlyEffectTest.directSkipsDestroyedTargetInCollision` |

### 11.3 与视野/广播耦合回归（RANGE 相关）

| 模块 | Java函数（迁移承载点） | 对齐语义 | 回归测试 |
|---|---|---|---|
| RANGE CAMP 可见性 | `BattleSession.notifySkillModelRange/RangeEnd` + `SightSystem.registerOrUpdateRangeModel` | 场域挂载 CAMP sight 后同阵营可见 | `SightRangeLightLifecycleTest` |
| RANGE SPECIAL 路由 | `BattleSession.notifySkillModelRangeInSpecialSight/RangeEndInSpecialSight` + `SightSystem.registerOrUpdateSpecialRangeModel` | SPECIAL sightKey 分组可见与下行路由一致 | `SightSpecialRangeRoutingTest` |

### 11.4 LEADING（`CSSSkillEffect_Leading` ↔ `LeadingEffect`）

| 模块 | Java函数（迁移承载点） | 对齐语义 | 回归测试 |
|---|---|---|---|
| LEADING isUsingSkill 生命周期 | `LeadingEffect.isUsingSkillEffect` | 对齐 C++ `m_isUsingSkill`：构造 TRUE → Begin TRUE → End FALSE（动态状态量，不再硬编码 `return true`） | `LeadingEffectTest.isUsingSkillEffectLifecycle`、`LeadingEffectTest.isUsingSkillEffectFalseAfterInterrupt` |
| **P0 LEADING 中断路径 stopDependentEffects 修复** | `LeadingEffect.onUpdate` + `LeadingEffect.onEnd` | **修复前**：中断条件调 `forceStop()` → `end()` 跳过 `stopDependentEffects()` → 依赖效果泄漏。**修复后**：中断条件直接 `return true`（走正常 `end()` 路径），`end()` 无条件执行 `stopDependentEffects()`；失败时 `onEnd()` 设 `suppressEndNextEffects=true` 对齐 C++ 仅 `eLeading_Success` 时 `AddEffectsFromCfg` | `LeadingEffectTest.interruptShouldStopDependentEffects` |
| **P1 LEADING 目标惰性重选删除** | `LeadingEffect.onUpdate` | 删除 `checkTargetState` 块内 `leadingTarget==null` 时的 `selectTarget()` 重选逻辑，对齐 C++ `target==NULL` 直接 `return eEC_EffectEnd` | `LeadingEffectTest.nullTargetShouldInterruptDirectly_noReselection` |

## 12. 配置二进制布局（CS → SS 结构体内联下发）

> 2026-10-27 新增。C++ 的配置下发不是 protobuf 字段序列化，而是**结构体裸内存 memcpy**；
> Java 侧必须手写偏移，没有任何编译期校验。本节登记已核实过的结构体与落点。

### 12.1 `SSNewSkillCfg`（技能主配置）—— sizeof = 1224

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 线上格式 | CS `FillStrOfCfg`：`resize(sizeof(cfg))` + `memcpy`（`CSBattleMgr.cpp:87-91`）；SS `OnMsgFromCS_NotifyNewSkillCfgList`：`memcpy` 回读（`SSCfgMgr.cpp:1116`） | `CsSkillCfgCodecs#encodeNewSkill/decodeNewSkill`（central-server） + `SkillConfigManager#parseNewSkillCfg`（scene-server） | ✅ 已对齐 |
| sizeof | **1224** = 固定头 72 + `asSkillModelList[16]` × 72（`FBAll_Const.h:2392-2416` / `:2273-2280` / `:127-128`） | `NEW_SKILL_CFG_SIZE=1224`（原为 **1240**，已修正）；`C_NEW_SKILL_CFG_BYTES=1224` | ✅ 已修正 |
| 关键偏移 | `bIsConsumeSkill`=9、`eReleaseWay`=12、`n32UpgradeLevel`=16、`n32UseMP`=20、`n32CoolDown`=36、`n32ReleaseMilsec`=40、`n32SkillLastTime`=44、`fReleaseDist`=48、`eUseWay`=52、`n32TriggerRate`=56、四个 BOOLEAN=60..63、`bIfImpact`=64、`eSkillTargetCate`=68、`asSkillModelList`=72 | 同上三处同步修正（`SkillConfigManager:377-399` 八处偏移） | ✅ 已修正 |
| 对齐规则 | `BOOLEAN` 为 1 字节、4 字节对齐（Win32 `unsigned char`）；enum 底层 `int` 4 字节；10-11 与 65-67 为 padding | 编码侧不写 padding，`ByteBuffer` 初值 0 | ✅ 已对齐 |

- **故障现象（修复前）**：所有技能（含回城 `1100001`）点不动且服务端零日志；`fReleaseDist` 读错位得到 `1.07e-42` 量级 → `castRange` 校验永远超距；回城 `eSkillTargetCate` 读成 `eSTC_None`。
- **【待确认】**：① C++ 结构体无 `bIsInstant`，Java 瞬发判据暂借 `bIfImpact`(64)，未验证 C++ 施法主链是否真按它走瞬发；② `bIsConsumeSkill`(9) / `eUseWay`(52) / `n32TriggerRate`(56) / `bIfCheckTarState`(63) SS 侧仅读不存；③ 未做端到端字节比对（建议补 fixture 测试）；④ `CsSkillCfgCodecs` 里另外 11 个 `*_CFG_SIZE` 常量（`ACCOUNT_CFG_SIZE` … `PASSIVE_SKILL_CFG_SIZE`）**均未逐结构体复算**，存在同类偏移错误风险。
  → **2026-10-28 更新：已处理**，见 12.2 与 `details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` §11。
- 细节沉淀：`details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`（含完整偏移表）。

### 12.2 `SSkillModelBufCfg` / `SSkillModelAccountCfg` 偏移（2026-10-28 修正，commit `a624023d`）

前置复算：基类 `SSkillEffectlBaseCfg` = **1188**（`FBAll_Const.h:2298-2311`，36 字节头 + `asSkillModelList[16] × 72`）；
`SEffectInfo` = **280**（旧注释 284 已订正）；`c_n32MaxNextSkillEffectCfgNum = 16`（`FBAll_Const.h:127`）⇒ 每段 next 列表 1152 字节。

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| `SSkillModelBufCfg` sizeof | **4968**（`FBAll_Const.h:2425-2459`） | `BUF_CFG_SIZE` 4976 → **4968** | ✅ 已修正 |
| `n32FlyEffectID` | **BOOLEAN @1229**（1 字节，紧随 `bIfClearAtDie` @1228；1230-1231 为 padding） | 旧写 INT32 @1232 | ✅ 已修正 |
| `asSkillStartModelList` / `asSkillIntervalModelList` / `asSkillEndModelList` | **1232 / 2384 / 3536** | 旧写 1520 / 2672 / 3824 | ✅ 已修正 |
| `sEffectInfo` | **4688**（280 字节） | 旧写 1236 | ✅ 已修正 |
| `SSkillModelAccountCfg` sizeof | **1468** = 1188 + 280（`FBAll_Const.h:2365-2367`） | `ACCOUNT_CFG_SIZE` 1472 → **1468** | ✅ 已修正 |
| 其余 10 个结构 | NewSkill/Account/Emit/Range/Leading/Summon/Move/Switch/Purification/Link | CS 写 == SS 读 == C++ 偏移 | ✅ 复核无错位 |
| 回归 | — | `CsSkillCfgCodecsTest#bufLayoutMatchesCppStruct`（断言四段偏移 + sizeof=4968） | ✅ 已加 |

- **根因值得单独记住**：SS 侧 `SkillConfigManager.parseSkillModelBufCfg` 用的是 C++ 正确偏移，
  **只有 CS 侧 `CsSkillCfgCodecs.encodeBuf/decodeBuf` 写错**，两侧一错一对，单侧自测永远发现不了。
  跨进程二进制协议必须**两侧同时断言**。
- 细节沉淀：`details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` §11。

### 12.3 payload 编码由 struct 裸内存改为 msgpack（2026-10-29，change `switch-cs-ss-config-to-msgpack`）

> 2026-10-29 追加。本节登记「22 条 CS→SS 配置下发」payload 编码形态的整体切换，
> 12.1 / 12.2 的 offset 记录自此**只作为移植期核对 C++ 数值的只读参考**，不再参与编解码。
> 完整 offset 表另见 `docs/cppToJava/battle/01-CS到SS配置下发-struct偏移对照表.md`。

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 线上格式（C++） | `FillStrOfCfg`：`resize(sizeof(cfg))` + `memcpy`（`CSBattleMgr.cpp:88-93`，memcpy @:92）；proto 只搬 `repeated string cfg` | 已不再复刻；改为 `ConfigPayloadCodec`（common） | ✅ 已切换 |
| payload 结构 | 无版本标记，整块裸内存 | **1 字节格式版本（`FORMAT_VERSION_MSGPACK_MAP=0x01`）+ msgpack map 字节串** | ✅ 已落地 |
| 布局定义份数 | 1 份（C++ 头文件） | 旧：CS 一份 + SS 五个 Manager 各一份；**新：POJO 一份（`common/.../config/cs/` 25 个 `S*Cfg`）** | ✅ 已收敛 |
| proto / 消息 ID / 顺序 | `CSToSS.proto:17-45`、`:244+` | **全部未改**（`git diff d3f9a790 HEAD -- common/src/main/proto/` 为空） | ✅ 保持 |
| 下发条数 | — | 21 条 `Notify*CfgList` + 1 条 `NotifySSGameSwitch` = 22 条；`CsCfgFanoutService#fanoutAll` 顺序不变 | ✅ 保持 |
| 体积（SHeroCfg 同构数据） | struct 定长 **392 B** | msgpack map **235 B**（array 模式可到 103 B，未采用） | ✅ 实测 |
| 依赖约束 | — | `org.msgpack:jackson-dataformat-msgpack` / `msgpack-core` 锁 **0.9.8**（root pom dependencyManagement）；0.9.9 按 jackson 2.18 编译 + 本工程 2.15.3 ⇒ `NoSuchMethodError: MessagePackParser._updateToken` | ⚠️ jackson 升级须重测 |
| CS 侧编码 | — | `CsCfgFanoutService` 全部 encode 走 `codec.encode(...)`（19 处调用点）；已删除 `CsCfgCodecs`(473 行) / `CsSkillCfgCodecs`(736 行)，commit `3baca2ea` | ✅ 已切换 |
| SS 侧解码 | — | `UnitConfigManager`(Hero/NPC/Goods)、`SkillConfigManager`(NewSkill + 10 张 SkillModel)、`PassiveSkillConfigManager`(被动 + 3 种被动效果)、`ShopConfigManager`、`ai/robot/RobotAiConfigManager` 全部改为读 POJO 字段 | ✅ 已切换 |
| 容错 | — | 版本不匹配 / 空 payload / 反序列化失败 → `ConfigPayloadFormatException`；单条损坏记 error 并跳过，不中断整表加载 | ✅ `ConfigPayloadDecodeFailureTest` |
| 回归测试 | — | `ConfigPayloadCodecTest`（往返 + 版本前缀 + float32）、`SkillModelAndPassiveCfgParseTest`、`SkillModelAccountCfgLoadTest`、`UnitCollisionConfigFromCsCfgTest`、`ConfigPayloadDecodeFailureTest` | ✅ 已加 |

- **为什么不再保留 struct 布局**：C++ 老服已下线，wire 两端现在都是 Java，
  没有理由继续为兼容 `memcpy(&cfg, sizeof(cfg))` 保留裸内存布局；
  而「布局定义被复制 5 份」正是 2026-10-27（技能点不动且零日志）与
  2026-10-28（`SSkillModelBufCfg` 偏移错误）两次事故的共同根因。
- **为什么选 map 而不是 array**：array 模式把字段顺序变成 wire 契约，
  等于把 offset 的老问题换个形式留下来；map 模式下新增字段可由
  `FAIL_ON_UNKNOWN_PROPERTIES=false` 直接忽略。
- **【待确认】三处行为变化**（均无 C++ 运行日志实证，需联调）：
  1. `SSkillEffectlBaseCfg.bIsCanMove` / `bIsCanBreak`（base offset 19/20）——旧 CS 编码器未写未读 ⇒ 恒 false；
     C++ 构造默认 TRUE（`FBAll_Const.h:2320-2321`）、POJO 默认 true；切换后可能翻转移动打断判定。
     落点 `SkillConfigManager.java:1021-1024`。
  2. `SPassiveSkillCfg.ifHasStartEffect`（offset 3828）——旧 **SS 侧**未读（CS 侧写了），本次按 C++ 补齐。
     落点 `PassiveSkillConfigManager.java:216`。
  3. `SPassiveSkillCfg.rangeType`（offset 28，`eRangeType`）——旧 CS 编码器漏写、SS 侧至今未读；
     属「Java 侧从未实现」，是否补实现待定。
- 细节沉淀：`servers/common/details/01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md`；
  只读 offset 参考：`docs/cppToJava/battle/01-CS到SS配置下发-struct偏移对照表.md`。

## 13. 战斗内 ID 分配与单位所属战斗绑定（2026-10-30，change `remove-unit-to-session-global-registry`）

> change 已实施、未归档。本节为最新口径；本节之前涉及 `clientVisibleObjGuid` / `battleId` 高位 /
> `UNIT_TO_SESSION` 的旧表述（如 `:89-90`、`:248-257`、`:267`、`:939`）**已过期，保留备查**。
> 细节见 `details/02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 单位持有战斗 | `CSSGameObject` 构造注入 `CSSBattle* m_pcBattle` + `GetCurBattle()`（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.h:46/59/86`） | `GameUnit#battleSession`（final，`:48`）+ `getSession()`（`:55`），构造 `:846`；`NPC`/`Hero` 透传；5 处 NPC 创建点显式传 session（`BattleMapNpcManager:276`、`BattleSpawnSystem:434/741/781/813`、`SkillEffectFactory:324`） | ✅ 已对齐（原为全局反查表 `UNIT_TO_SESSION`，52 处调用已改 `unit.getSession()`） |
| 单位表 | per-battle `m_cGameObjectMap`（`SSBattle.h:48/206`）；`GetGameObjectByGUIDIdx`（`SSBattle.cpp:741-753`，`guidIdx<1` → NULL） | `UnitRegistry` 只维护本 session 内 `units / unitSkillManagers / unitStatusEffectManagers`；`UNIT_TO_SESSION`、`getSessionByUnitId`、`clearUnitToSessionBindings` 已删除 | ✅ 已对齐 |
| 动态单位 objguid | `++m_n64ObjectID`（`SSBattle.h:455`），起点 = `MiniBattleObjNum`（`SSBattle.cpp:45` ← `SSWorkThreadMgr.cpp:77` ← `conf/SSKernel/SSKernelCfg.xml:16`，现网 **60**） | `BattleRuntimeContext#nextSummonObjGuid`（`:80`），起点 = `lastwar.battle.mini-battle-obj-num`（默认 **112**，`application.yml:54`、`BattleSessionRuntimeFactory:37`），首个值 113 | ⚠️ **刻意偏离 C++ 值 60**：1000 图 objIdx 100~111 与动态段相交会持续丢兵（C++ 既有缺陷） |
| 静态建筑 objguid | `sObjGUID = un64ObjIdx`（`SSBattle.cpp:1430-1433`，`<1` 才 `GenerateObjGUID()`） | `BattleRuntimeContext#nextStaticNpcObjGuid`（`:89`，`objIdx<=0` → 0）；`BattleMapNpcManager:202/276` | ✅ 已对齐，对外原值下发 |
| 效果实例 ID | `GetUniqueEffectID()`（`SSBattle.cpp:866-870`，初值 0 见 `:61`，INT_MAX 归零）；调用点 `SSEffectMgr.cpp:207/473`、`SSPassiveSkill.cpp:251`、`SSSkillEffect_Fly.cpp:90/355` | `BattleRuntimeContext#nextUniqueEffectId`（`:97`）；`BattleEffectManager:75`、`BuffManager:234`、`PassiveSkillManager:79`、`FlyEffect:845` | ✅ 已对齐，出口 `& 0x7fffffff` 截断与 `nanoTime` 兜底已删 |
| 对外下发 GUID | 内部值即对外值（客户端按 objIdx 建建筑实体，`unity_lastwar/Assets/Scripts/JxBlGame.cs:286-289`） | `SightNotifyService` / `ActionStateSyncSystem` / `BattleUnitEventBridgeService` / `BattleService` / `BattleFinishRulesService` 一律 `getObjectId()`；`clientVisibleObjGuid` 已删 | ✅ 已对齐（A7「剥离 battleId 高位」检查项自然满足） |
| 撞号语义 | `EnterBattle` → `eEC_GameObjectAlreadyExist`（`SSBattle_Scene.cpp:36/40`），`AddNPC` 返回 NULL；兵线 ELOG + `continue` 且不推进 CD（`SSBattle_Func.cpp:132-141` vs `:150/159/166`） | `UnitRegistry#registerUnit` 保持「覆盖 + `[UNIT_REGISTRY] duplicate objGuid` error 日志」 | ⚠️ **未对齐**：Java 是静默顶掉，C++ 是丢弃新单位；是否移植硬失败语义另开 change |

- **为什么 112 而不是 60**：C++ 的机制（进程级配置常量保证「起点 > 所有静态 objIdx」）是对的，
  错的是取值——`MapObjCfg.xml` 里 1000 图 objIdx = 100~111，与从 61 起的动态计数段相交。
  新增地图若出现 objIdx > 111，必须同步调大该配置。
- **跨战斗 objguid 会重复**：与 C++ 同款代价，日志与断言须自带 `battleId`。
- **客户端契约（下发值不可改）**：`GOAppear` 命中已有 GUID 就跳过新建
  （`unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3139-3148`）、
  `BroadcastBuildingDestory` 查不到实体即丢弃（`:2605-2610`）、
  `BattleFinish.bulidguid` 按 GUID 取实体播基地爆炸（`.../GameState/PlayState.cs:203-227`）。
- **回归测试**：`BattleRuntimeContextObjGuidTest`（三个 ID 的起点与独立性）、
  `BattleObjectGuidExportTest`（GOAppear 出口取值契约）。
- **【待确认】**：客户端冒烟未做（下发值由大整数变为 113/114…）；`src/main` 无 `new Hero(` 生产路径，
  英雄侧「构造注入已验证」不成立。


## 14. 单位注册撞号即创建失败（2026-10-30，change `port-cpp-object-guid-conflict-fail-fast`）

> change 已实施、未归档（commit `fcb118ea`，回归 1010 用例 0 失败）。
> **本节取代 §13 末行「撞号语义 ⚠️ 未对齐」的旧状态**；细节见
> `details/02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md` 第 11 节。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 注册查重总闸 | `EnterBattle` 命中已存在 GUID → `eEC_GameObjectAlreadyExist`（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:36/38/40`） | `UnitRegistry#registerUnit` 返回 `boolean`：另一对象占用 → 保留原单位 + error 日志 + `false`（`:81`/`:94-101`）；同一对象重复注册 → 幂等 `true`（`:95-96`） | ✅ 已对齐（原为「覆盖 + 一条 error 日志」） |
| NPC 创建失败 | `AddNPC`：`EnterBattle` 非 eNormal → ELOG + `delete pcNPC` + `return NULL`（`.../SSBattle.cpp:1452/1455/1456/1458`） | 注册失败 ⇒ 调用方跳过后续装配（见下行各调用点）；新对象不被写入任何索引，等价于 C++ 的 delete | ✅ 已对齐 |
| 英雄创建失败 | `AddHero` 同上（`.../SSBattle.cpp:1503/1506/1507/1509`） | `BattleService.java:1046` 失败 → error 日志 + `continue`，不绑定该英雄 | ✅ 已对齐 |
| 成功才做的动作 | `m_BuildingBaseSet.insert`（`.../SSBattle.cpp:1462`）、`LoadPassitiveSkill`（`:1464` / `:1512`）、`SetOccupyPath`（`.../SSBattle_Func.cpp:143`）都在 return NULL 之后 | `UnitRegistry.java:103-117`（put / skillManager / statusEffectManager / listener / initialize 全在成功分支）；`BattleWorldLifecycleService.java:75`（失败即 return，跳过 `onUnitRegistered` / robotAi / `AIController` / 召唤物补发） | ✅ 已对齐 |
| 静态建筑调用方 | `LoadMapConfigNpc` 的 `Assert(pcGO!=NULL && …)`（`.../SSBattle_Scene.cpp:29/30`） | `BattleMapNpcManager.java:220` 失败 → error 日志 + `continue`：不入 `baseBuildingCampByGuid`（`:231`）、不 `created++`（`:235`） | ⚠️ **刻意偏离**：C++ 用 `Assert` 崩溃，Java 记 error 日志不中断战斗装配 |
| 兵线调用方 | 判空 → ELOG(`samething error…`) → `continue`，且**不推进** `SetNPCNextBornCDMisec`（`.../SSBattle_Func.cpp:136-140` vs `:150/159/166`） | `BattleSpawnSystem.java:453` 返回 null → 调用方 `:351-354` 复用 `skipSolderBorn`（`max(1000, everyTimeSpaceMillis)` 推进 CD + 按 pathId 只打一次 warn） | ⚠️ **刻意偏离**：Java 推进 CD，规避 C++「每 tick 重试 + 日志刷屏」缺陷 |
| 野怪调用方 | `StartBornWildMonster` 判空 → ELOG(`add wild monster error` :298) → `continue`（`.../SSBattle_Scene.cpp:296-299`） | `BattleSpawnSystem.java:848` 失败 → return，不设置巡线中心 | ✅ 已对齐（次序差异见下） |
| 祭坛兵调用方 | `if (NULL != pNpc)` 才发消息 / 更新祭坛 / 设置巡线（`.../SSBattle_Scene.cpp:386-392`） | `BattleSpawnSystem.java:765` 返回 null → 调用方 `:233-236` continue：不 `notifyBornSoler`、不推进 `nextBornTimeMillis`、不 `aliveBornNum++` | ✅ 已对齐 |
| 引导兵调用方 | `.../SSGuideBattle.cpp:378-385`（判空 → ELOG → continue，`SetOccupyPath` 在判空之后） | `BattleSpawnSystem.java:808` 失败 → return，不 `applyOccupyPathMoveIfNeeded` | ✅ 已对齐 |
| 召唤物调用方 | 本轮未核实 C++ 召唤物创建是否同样走 `AddNPC` 判空 | `SkillEffectFactory.java:364` **未判断返回值**，失败仍会发 `SummonEffect` / `notifySummonLifeTime` | ❌ 未收口（越界发现，见下） |

- **本轮行号勘误**（旧口径来自 change 文档与 commit message）：`AddNPC` 失败分支实为 `SSBattle.cpp:1452-1458`
  （旧写 `:1440-1446`）、`AddHero` 失败分支实为 `:1503-1509`（旧写 `:1508-1514`）、
  野怪 ELOG 实为 `SSBattle_Scene.cpp:298`（旧写 `:295`）、静态 `Assert` 实为 `:30`（旧写 `:29-31`）。
- **越界发现（未改代码，仅报告）**：① `SkillEffectFactory.java:364` 召唤物注册未判返回值，可能产生
  「客户端有、服务端世界里没有」的幽灵召唤物；② `UnitRegistry.java:92` 注释仍写「Java 侧暂保持覆盖语义
  只加日志」，与 `:94-101` 实现矛盾；③ 野怪 `registerWildMonsterBornInfo`（`BattleSpawnSystem.java:846`）
  在 `:848` 注册**之前**执行，C++ 是判空之后才 `AddCurtWildMonsterBornInfo`（`SSBattle_Scene.cpp:301-303`），
  注册失败时该刷新点已被标记为「有存活野怪」，是否需挪到成功分支待确认。
- **回归测试**：`BattleUnitRegistrationConflictTest`（撞号拒绝 + 幂等重复注册）、
  `BattleMapNpcManagerTest`（静态建筑注册被拒用例）。
- **【待确认】**：撞号属配置错误、正常流程不触发，本 change 无运行日志实证，验收仅靠单测。

## 15. 战斗状态线程归属与 volatile 对齐（2026-10-31，change `audit-battle-thread-ownership`）

> change 状态：活动（未归档）。本轮只做审计与立规范，**未改任何 Java 代码、未删任何 `volatile`**。
> C++ 考古细节：`details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md`；主文档追加小节：`01-C++消息与线程模型.md` §6。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 阶段推进的线程归属 | 每 actor 自带 100ms 定时器，心跳跑在 actor 线程：`BattleLogicThreadActor.cpp:13` → `SSActive.cpp:181` → `SSBattleMgr.cpp:98` → `SSBattle.cpp:162` | `BattleHeartbeatManager.java:46`（`scene-battle-heartbeat` 1s 调度线程）→ `BattleService.java:401` → `:483`/`:502`/`:852` 直接改 `BattleInfo` | ❌ **未对齐**（应搬进 owner 线程；周期选独立 100ms 还是并入现有 50ms tick 待定） |
| `CreateBattle` 重复建战 | `GetBattle(battleId) != NULL` → warning + `eEc_existBattle`（`SSBattleMgr_CSMsg.cpp:38-41`）；路由表残留走 `Assert`（`BattleLogicThreadActor.cpp:54`） | `EnhancedBattleSessionManager.java:75-84` battleInfo+session 均在 → warn + 返回既有 `BattleInfo`；原 `:77` → `refreshExistingRuntime`（`BattleSessionRuntimeFactory.java:136`，`setBattleInfo` `:145`）运行期重装配路径**已删除** | ✅ **已对齐**（change `align-cpp-reject-duplicate-create-battle`；**实施 commit 前状态：已实施待归档**，详见 §16） |
| 装配期写入（battleInfo/mapId/navMap） | actor 线程内 `new CSSBattle(...)` + `LoadMapData(mapid)`（`SSBattleMgr_CSMsg.cpp:48-59`） | 连接线程 `BattleSessionRuntimeFactory.java:116`/`:198`/`:208`（`setBattleInfo`/`setMapId`/`setNavMap`） | ⚠️ **部分对齐**（写线程不同，但发生在 owner 线程 `start()` 之前，`Thread.start()` 已有发布边 → 对应 `volatile` 判冗余待删）。**2026-10-31 补充**：重复建战路径删除后（含 `refreshExistingRuntime`），`mapId`/`navMap`/`battleInfo` 的**运行期重装配不再存在**，装配期写入成为唯一写点 |
| 删战斗两阶段 | 战斗线程只 push battleId（`SSBattle.cpp:76` → `SSWorkThreadMgr.cpp:281`，`concurrent_queue<INT64>` 见 `SSWorkThreadMgr.h:124`）；主线程独占清表（`SSWorkThreadMgr.cpp:325`）；对象 `erase+delete` 在心跳迭代内（`SSBattleMgr.cpp:105`/`:106`） | `EnhancedBattleSessionManager.java:455`/`:479` 在连接线程写 `battleState` 并 `stop()`；`sessionRegistry` 被多线程直接读写 | ❌ **未对齐**（应改为投递 command 给 owner 线程；`sessionRegistry` 单线程化已登记为后续议题） |
| `volatile BattleInfo battleInfo` | 无对应物：`CSSBattle` 自带 `m_pBattleInfo`，只在 actor 线程读写 | `BattleSession.java:118`；内部字段被心跳线程（路径②）写 | ⚠️ **待收口**（引用可见 ≠ 对象内部可见：`BattleInfo` 内部 20+ 字段零修饰，应改为 command 收口） |
| `volatile Integer mapId` / `volatile GridNavMap navMap` | 无对应物：`mapid` 由 `LoadMapData` 在构造期一次性装载 | `BattleSession.java:121`/`:130`；仅 `refreshExistingRuntime` 会在运行期重设 | ⚠️ **冗余待删**（前提：先删 `refreshExistingRuntime` —— **该前提已于 2026-10-31 满足**，见 §16；装配期写入已有 `Thread.start()` 发布边） |
| 广播线程 | 无：业务线程内联 `BroadMsgToGC`（`SSBattle.cpp:145` 的 `SetBattleState` 内，`:158` 调用点）；`SSBattle_MsgPoster.cpp:17-29` 直接 for 循环 `PostMsgToGCLIULU`，无队列/无独立线程 | `MessageBroadcaster.java:80-82` 独立 `BroadcastThread-N` 虚拟线程 —— **整包 `network/broadcast/` 已删除** | ✅ **已处理**（change `remove-unused-message-broadcaster`；C++ 无对应物、生产代码零调用；**实施 commit 前状态：已实施待归档**，详见 §16） |
| 业务定时器归属 | `AddTimer/RemoveTimer → GetActorByThreaID()`（`SSWorkThreadMgr.cpp:301`/`:315`/`:306`）→ 挂到发起线程所属 actor 的 Timer | 无对应机制（Java 用全局 `scene-battle-heartbeat` 调度 + battle 内 50ms tick） | ❌ **未覆盖**（C++ 有、Java 无「按线程归属的定时器」语义） |

- **本轮行号勘误**（对 change `design.md` 的初稿；design.md 已于同日按本表全部订正）：`Start()` 实测 `SSWorkThreadMgr.cpp:88`（原写 `:89`）、`Update()` `:241`（`:239`）、`AddTimer`/`GetActorByThreaID` `:301`/`:306`（`:290`/`:299`）、`CheckDelBattleCallbackQueue()` 定义 `:325`（`:304`；`:245` 是其在 `Update()` 内的调用点）、100ms 定时器注册 `BattleLogicThreadActor.cpp:13`（`:15`）、`m_pActive->Send()` `:155`/`:165`（`:37`/`:45`）、`Finish()` `SSBattle.cpp:635`（`:634`）、`erase+delete` `SSBattleMgr.cpp:105`/`:106`（`:104`）。
- **结论级修正**（design.md 已同步订正）：初稿记「`atomic` 0」，实测 `SceneServer` 内有 1 处 `boost::atomic<bool> m_IfInitAllCfg`（`SSBattle_Script.h:27` / `.cpp:18`，Lua 全局配置 once-flag）。它不保护战斗状态，故「战斗逻辑层零原子」仍成立，但「C++ 零 atomic」的说法不准确；`mutex` 结论不变（0 处实际使用，仅 `SSObjectPool.h:5` 一个未使用 include）。
- **越界发现（未改代码，仅报告）**：① `MessageBroadcaster.java:81` 直接 `Thread.ofVirtual()`，未走 `VirtualExecutors`（同仓库 `BattleHeartbeatManager.java:46` 用的是 `VirtualExecutors.newVirtualScheduledExecutor`，为合规写法）；`BroadcastThread-N` 在 C++ 无对应物。② `BattleInfo` 内部字段被心跳线程写却零可见性修饰，`BattleSession.java:118` 的外层 `volatile` 容易让人误以为安全。③ `sessionRegistry` 被多条线程直接读写，与 C++「主线程独占路由表、其它线程只投递意图」的口径相反（change 已登记为后续议题）。
- **【待确认】**：`refreshExistingRuntime` 现网是否真的触发过（无运行日志实证；若从未触发则删除为零风险）；C++ 该模型在高压下是否真的零丢包/零竞争（无压测实证）；`m_IfInitAll` 的写点 `SetInitAll` 是否只在主线程；`SSBattle_Script::m_IfInitAllCfg` 的 check-then-set 是否会被多 actor 并发执行两次 `initGameConfig`；阶段推进周期（C++ 100ms vs Java tick 50ms）未定；14 个 `volatile` 的逐字段分类以 change 的审计报告为准，本表未逐条复核。**已产出**：`docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md`（基准 commit `1cca8d55`，23 个字段逐条分类 + 三条越界写入缺口清单）。

## 16. 重复建战拒绝与广播包清理（2026-10-31，change `align-cpp-reject-duplicate-create-battle` + `remove-unused-message-broadcaster`）

> 两个 change 状态：**已实施、待归档**（Java 改动与删除均在工作区，未 commit；openspec change 目录仍未归档，归档由主 agent 单点执行）。
> C++ 考古细节：`details/02.1.1-Battle主循环-CreateBattle到CSSBattle初始化主链.md` §12（本轮新增小节）。
> 本节只登记"已实施条目"；§15 中对应行的状态已同步为 ✅，两处互为索引。

### 16.1 实施条目登记

| 关注点 | C++ 原件（行号，相对 `C:/lastWar/Server_2015021/cpp_lastwar/`） | Java 落点 | 状态 |
| --- | --- | --- | --- |
| 重复 `CreateBattle` 拒绝（既不刷新也不回包） | `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:38-41` 判重 → `return eEc_existBattle`；`:211-214` 的 `CreateBattleResponse` 构造与 `PostMsgToCS` 因早退被跳过 | `BattleMessageService.handleCreateBattle:66-75`（先 `getBattleInfo` 命中即早退：不重设 deadline / 不加玩家 / 不发 `CreateBattleResponse`）；`EnhancedBattleSessionManager.createBattleWithId:75-84`（双在 → warn + 返回既有 `BattleInfo`） | ✅ 已对齐（已实施待归档） |
| battle 类型一次定型（无运行期重装配） | 同文件 `:46`/`:48`/`:52`：建战期按 `battletype == eBattleType_Guide1` 分派 `new CSSGuideBattle` / `new CSSBattle` | `BattleSessionRuntimeFactory`：删除 `refreshExistingRuntime`、`requiresRuntimeReplacement`；`configureSession` 去掉恒为 `true` 的 `resetSeed` 参数 | ✅ 已对齐（已实施待归档） |
| `EnterBattle` 缺失战斗不建占位 | `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp:51-56`，`:55` `return eEC_InvalidBattleID`，无创建分支 | `BattleService.ensureBattleForEnter:161-162`（warn + `return null`）；`EnhancedBattleSessionManager.submitBattleMessage:499-501`（warn + `return false`）；`BattleEntryAppService:63` 已有 null → `ERR_INVALID_BATTLE` | ✅ 已对齐（已实施待归档） |
| 路由层对重复 battleId 的态度 | `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:54` `Assert(m_BattleID2ActorIDMap.find(...battleid())==end())` | Java 无路由表 `Assert` 对应物；只在"只有一半残留"时软收口：`EnhancedBattleSessionManager.java:85-90` warn + `unregisterBattle` 后重建 | ⚠️ **有意偏差**（C++ 崩溃式 vs Java 软收口；方向一致、强度不同，保留 warn 作为观测抓手） |
| 独立广播线程 / 队列 / 连接注册表 | **C++ 无对应物**：`SceneServer/SSBattleMgr/SSBattle.cpp:145-159` `SetBattleState` 内联 `BroadMsgToGC`（`:158`）；`SSBattle_MsgPoster.cpp:17-29` 直接 for 循环 `PostMsgToGCLIULU`。全 `SceneServer/` 目录 grep `BroadcastQueue|BroadcastThread|MsgQueue` 零命中 | `scene-server/.../network/broadcast/` 整包删除（`MessageBroadcaster` / `BroadcastQueue` / `BroadcastMessage` / `BattlePlayerConnection`） | ✅ 已处理（change ②；**无 C++ 语义变更**，按规则第 4 节**不同步 details**，仅登记本表） |
| 虚拟线程规则例外清单同步 | —（Java 侧规范，非移植项） | `.codebuddy/rules/虚拟线程使用规则.md` 第 6 节：移除 `MessageBroadcaster` 条目，保留 `BattleActorRuntime` | ✅ 已处理（已实施待归档） |
| `navMap` / `mapId` / `battleInfo` 三个 `volatile` | 无对应物（C++ 装配期一次性装载，运行期无重设入口） | `BattleSession.java:118` / `:121` / `:130` | ✅ **已删**（2026-11-01，change `align-cpp-battle-thread-ownership`）：三条越界写入路径收口后，battle 域 23 个 `volatile` 全部删除（BattleSession 14 / BattleLifecycleCoordinator 4 / GuideBattleSession 3 / BattleActorRuntime 1 / BattleRuntimeContext 1）；逐字段分类与收口方式见 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 8 节 |

| SS 侧 battleId 水位（发号残留） | **C++ 无 SS 侧水位**：`SceneServer/SSBattleMgr/SSBattleMgr.cpp:25` 仅构造初始化 `m_un64MaxBattleID(1)`，全仓除该行与 `SSBattleMgr.h:29` 声明外**无任何更新点**；上报 CS 的 `maxbattleid` 每次遍历现存战斗现算（`SSBattleMgr_MsgPoster.cpp:25-34`）；发号器只在 CS（`CentralServer/CSBattleMgr/CSBattleMgr.h:41 GenerateBattleID() { return ++m_un64MaxBattleID; }`，初值 0 见 `CSBattleMgr.cpp:21`，续号 `CSBattleMgr_SSMsg.cpp:42-44`） | `EnhancedBattleSessionManager.BATTLE_ID_GENERATOR`（原 `:48`）+ `createBattleWithId` 开头的 `BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId))`（原 `:71`）+ 因此不再使用的 `java.util.concurrent.atomic.AtomicLong` import 一并删除 | ✅ **已对齐**（change `remove-dead-battle-id-generator`，**已实施待归档**；**无 C++ 语义变更**，按规则第 4 节**不同步 details**，仅登记本表） |### 16.2 回归验证

- scene-server 模块 `mvn test` 通过（1014 用例）。
- 新增：`EnhancedBattleSessionManagerDuplicateBattleTest`（重复建战返回同一实例、session 不变、mapId 不被改写、`createStartedRuntime` 只调一次）、`BattleMessageServiceDuplicateCreateBattleTest`（早退：不建战 / 不加玩家 / 不改 deadline）、`BattleServiceEnterBattleMissingTest`（缺失返回 null 且不创建）。
- 删除：`BattleSessionRuntimeFactoryTest` 中的 `refreshExistingRuntime`、`requiresRuntimeReplacement` 两个用例。
- 工作区实测（`git status --porcelain`）：`network/broadcast/` 四个文件为 staged delete（`D`），5 个主源文件 modified，openspec 两个 change 目录仍为 untracked —— 与"已实施待归档"状态一致。

### 16.3 【待确认】

1. **被删路径无运行日志实证**：对 `java_last-war/logs/`（26 个文件）、`all-in-one/logs/`（7 个）、`scene-server/logs/` 全量 `grep -rlE "Refreshed existing battle runtime|Recreating battle runtime|CreateBattle miss detected"` **零命中**。只能说明"现有留存日志里没打过"，不能证明"线上从未触发"（marker 可能本轮才引入、或日志已被轮转清理）。**删除是否零风险需一次联调复验**。（**2026-10-31 日志实证补正，原文保留**：留存日志内建战流程真实跑过 94 次而三条 marker 零命中，结论已修正为「留存日志内未触发」，详见 §16.5。）
2. **拒绝对端回包的语义缺口**：C++ 重复建战不发 `CreateBattleResponse`，Java 现在也不发。但 **CS 是否依赖该响应做超时重试 / 是否把"无响应"误判为建战失败并再次下发 `CreateBattle`** 未确认（CS 在 `central-server`，本轮未查）。
3. **`Assert` 的 release 行为未查**：`BattleLogicThreadActor.cpp:54` 的 `Assert` 宏定义位于 `CommonCPlus/`（按检索规则排除）。若为 no-op，则 C++ release 下重复建战会继续往下走（`:80` 重复 insert 路由表）而非崩溃，会影响"Java 侧是否还需更强防御"的判断。
4. **broadcast 包"生产代码零调用"未能复核**：删除已完成（文件为 staged delete），本轮无法回溯验证"零调用"结论；该结论沿用 change ② 的实施记录。

### 16.4 越界发现（本轮仅报告，未动手改）

1. `BattleService.ensureBattleForEnter`（`:154`）在 change ① 之后只做"查到就返回、查不到返回 null"，方法名里的 `ensure`（字面义"保证存在"）与实际语义相反，容易误导后续调用方以为它仍会兜底创建；建议后续 change 改名或补显式 Javadoc。**未改**。
2. `EnhancedBattleSessionManager.createBattleWithId:71` 的 `BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId))` 位于判重分支（`:75`）**之前**，即"被拒绝的重复建战"也会抬高 ID 生成器水位；C++ 侧 `m_un64MaxBattleID`（`SSBattleMgr.cpp:25` 初值 1）的更新时机本轮未核对。**未改**。
  - **2026-10-31 补记（原文保留，勿再据此重复立项）**：C++ 更新时机已核对完毕——`SceneServer/` 下 `m_un64MaxBattleID` 只有 `SSBattleMgr.cpp:25` 初始化与 `SSBattleMgr.h:29` 声明**两处、无更新点**；该字段已由 change `remove-dead-battle-id-generator` 从 Java 侧删除，见 §16.1 追加行。
3. `02.1.1` 文档 §2 结论第 5 条写的是"无论成败都回 `CreateBattleResponse`（`:211-214`）"—— 这句话只覆盖"装配体内部失败"，**不覆盖判重早退**（早退时也不回包）。已在 §12 中以"完全静默"补正，§2 原文按要求保留未改，阅读时须两处合看。
4. §15 的「越界发现①」仍记录 `MessageBroadcaster.java:81` 未走 `VirtualExecutors` —— 该条目已随 change ② 整包删除而失效；按「只增不改」原则保留原文，**勿再据此重复立项**。

### 16.5 日志实证补充：三条被删路径在留存日志内零触发（2026-10-31）

> 对 §16.3 第 1 条的**补正**：把「无运行日志实证」升级为「**已有留存日志实证 + 仍有覆盖范围边界**」，原文保留。
> 完整版见 `details/02.1.1-Battle主循环-CreateBattle到CSSBattle初始化主链.md` §12.7，本节为同一份统计的登记表口径。

| 检索式（`--include='*.log'`，全仓 35 个文件 / 约 95 MB） | 命中 | 说明 |
|---|---|---|
| `CreateBattleResponse` | **94** | 分布：`logs/all-in-one-server-2026-10-30-1.log` 37、`logs/all-in-one-server.log` 21、`logs/all-in-one-server-2026-10-28-1.log` 17、`all-in-one/logs/all-in-one-server.log` 16、`logs/central-server-2026-10-28-1.log` 2、`logs/scene-server-2026-10-28-1.log` 1 |
| `EnterBattle` | **93** | 建/进战流程在留存日志里真实跑过 |
| `Created new battle session` | **1** | `logs/scene-server-2026-10-28-1.log`：正常新建路径的日志确实会落盘 |
| `Refreshed existing battle runtime` / `Recreating battle runtime` / `CreateBattle miss detected` | **0** | 三条 marker **全部零命中** |

- **前提（已实测）**：三条 marker 均为 `LOGGER.info` / `LOGGER.warn`；`scene-server/src/main/resources/application.yml:32-34` 默认 `com.gzc.just.play.last.war: INFO`，dev `:76-79` / test `:97-100` 为 `DEBUG`、prod `:109-111` 为 `INFO` ⇒ 四个 profile 下都不会被级别过滤，**零命中 = 未触发**。
- **统计口径坑**：必须 `grep -Eo 'a|b'`（BRE 交替 `\|` 在本环境静默 0 匹配），且用 `grep -o … | wc -l` 而非 `grep -c`（后者按行计数，本例 94 vs 78）。

**修正后的结论**：在同一批日志里建战流程跑过 94 次而三条自造路径一次未触发 ⇒ 删除这三条路径**有留存日志实证支撑，风险低**。

**剩余【待确认】（不可外推，必须保留）**：日志只覆盖 2026-10-28 / 2026-10-30 等留存批次（更早时段已被轮转清理），
故结论口径是「**留存日志内未触发**」，**不是**「线上永远不会触发」；§16.3 第 2/3/4 条不受本条实证影响，仍为待确认。

---

## 17. 对账通道触发时机与内容口径核实（2026-10-31，纯文档核实）

> 完整推导与 C++ 证据见 `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` §12；本节**只登记条目**，
> 不改代码、不 commit、不动 openspec。C++ 行号均 `grep -n` 实测，检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
|---|---|---|---|
| 对账（`SSToCS.SyncAllBattleInfo`）触发时机与内容口径 | **触发**：`SceneServer/SSBattleMgr/Net/CentralSession.cpp:41-44` `CCentralSession::OnRealEstablish()` 连发 `EVT_ON_CS_REGISTERED`(`:43`) 与 `EVT_SS2CS_SyncAllGameInfo`(`:44`)，重连会再次进入。**实际生效**的发送在 `SSWorkThreadMgr.cpp:274-277`：`set_maxbattleid(0)`(`:276`) 且**不填** `playbattle`。完整算法 `SSBattleMgr_MsgPoster.cpp:17-36`(`maxbattleid` `:20/25-27/34`、`playbattle` `:29-31`)由 `SSBattleMgr.cpp:117-124` 的 `CSSBattleMgr::OnEvent` 触发，而该 `OnEvent` **全库零调用点** ⇒ 死实现 | **触发**：`scene-server/.../connection/SceneServerConnector.java:50-64` 覆写 `onConnected`，`serverType==CENTRAL_SERVER` → `:60 battleSyncAllBattleInfoService.reportToCentral()`（建链/重连各一次）。**内容**：`scene-server/.../battle/service/BattleSyncAllBattleInfoService.java:47-85` 算真实 `maxBattleId`(`:70`)、`BattleState.IN_PROGRESS` 才 `addPlaybattle`(`:62-65`)。CS 侧 `central-server/.../handler/SyncAllBattleInfoHandler.java:34-49` → `BattleReconciliationService.java:44-60`(`raiseTo` `:45`) | 触发时机 ✅ **已对齐**（对齐 C++ `OnRealEstablish` 建链/重连语义，且有运行日志实证：`logs/scene-server.log:55` → `logs/central-server.log:47`/`:48`，2026-10-31 16:11:57）；内容口径 ⚠️ **已登记偏差**：Java 对齐的是 C++ **死实现**（算法更正确），**刻意不按 C++ 生效路径改成发 0** —— C++ 发 0 会让「续号」与「孤儿识别」同时失效（`CSBattleMgr_SSMsg.cpp:42-45` 对 0 永不成立；`:30-33` 差集不删任何元素 ⇒ `:35-40` 清掉该 SS 名下**全部**战斗），照抄即等于搬入 C++ 缺陷 |
| 孤儿对账的 SS 归属过滤 | C++ `OnMsgFromSS_AllBattleInfo` 第 1 步**只收集属于上报方 SS 的战斗**：`CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:19-26` 的 `if (pBattle->GetSSID() == piSSInfo->GetSSID())`（`:22`）才 `insert`（`:24`），差集 `:28-33` 与 `OnFinish(NULL)` `:35-40` 只作用于该子集 |
| CS→SS 建战实例选路 | C++ `GetMiniBattleNumSS()`（`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:245-273`；判据 `:256` 网络态∈{Free,Busy} / `:259` ping 新鲜 20s / `:262` 已建连 / `:265-269` 取 `m_n32BattleNum` 最小且**平局取先**），全库仅 3 个调用点（匹配 `CSBattleMgr_AskHandler.cpp:31`、房间 `:255`、引导 `CSUserMgr_GCGuideMsg.cpp:73`）；归属落地 `CCSBattle::m_n32SSID = ssId`（`CSBattle.cpp:25`） | Java `SceneServerRegistry.selectLeastLoadedSsid()`（`central-server/.../connection/SceneServerRegistry.java:77`，`LinkedHashMap` 保注册顺序 + `channel.isActive()` + 严格小于才替换）+ 按 ssid 定向发送；归属写入 `MatchmakingService.java:743-756 selectedSceneSsId()` → `Battle.ssId`；回收 `BattleManager.java:339-344 releaseBattleSlot`（-1，`:317`/`:328` 两处） | ✅ **已对齐**（两处刻意差异见 details：**不做 C++ 的 ping 新鲜判据**——Java 的 `SsToCsHeartbeatHandler` 在 `common` 模块无法回调 central 注册表，改用 `channel.isActive()`；**承载计数双向**——不照抄 C++ `AddBattleNum` 只有 +1、无 -1 的缺陷）。**2026-10-31 复核**：三项已落地并复测——`sendCreateBattleToScene` 改为「选实例 → `findChannel` → `NetUtils.sendServerMessage` 定向发送」、成功后 `addBattleNum(+1)`；注册表**已登记实例**但无可用实例时显式失败，注册表**尚未登记任何实例**时退回按服务类型发送（保证未走注册流程的部署与既有单测不受影响）。新增 `SceneServerRegistryTest`（7 用例），全模块 `mvn test` 通过。完整考古与验收清单见 `servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` §10 |
 Java `central-server/.../battle/BattleReconciliationService.java:44-60` 的 `reconcile(...)` 遍历 `battleManager.getBattleIds()`（`:52`；`BattleManager.java:287` 返回**全部** battleId）**不按 SS 归属过滤**；且 `BattleManager` / `Battle` 模型里**无 ssid 字段**（`grep -rnE "ssid\|ssId\|SSID\|sceneServerId\|sceneId" central-server/.../centralserver/battle/` **零命中**；2026-10-31 起该 grep 已非零命中，见状态列与 `details/02-...` §13.7） | ✅ **已对齐**（2026-10-31 修复，change `align-cpp-reconcile-ss-ownership`）：`central-server` 补齐 SS 归属过滤——`Battle` 新增归属字段 `ssId`（`null` = 未登记），上报方身份走**连接（channel）属性**、由 `SceneServerIdentity` 读写，`BattleReconciliationService.reconcile(playBattle, maxBattleId, reporterSsid)` **只把「归属 == 上报方」的战斗纳入孤儿差集**；上报方身份未知或战斗归属未登记时**跳过清理并记 warn**（漏删优于误删）；`maxbattleid` 续号**无条件保留**（C++ `:42-45` 也无归属条件）。修复前判定（原文保留）：单 SS / all-in-one 部署无影响，**多 SS 部署时任一台 SS 的对账会把其它 SS 名下的战斗误判为孤儿清掉**。实施落点与残余前置依赖见 `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` §13.3（就地标注）/ §13.7 |
| 孤儿清除的玩家状态回收（`FinishBattleResponse` / `ReCreateRoom()` / `ReCreateMatch()`） | C++ `CCSBattle::OnFinish(NULL)` 无条件执行三件事：`CSToSS::FinishBattleResponse` `CSBattle.cpp:237-240`、`ReCreateRoom()` `:252`（函数 `:436-449`，`m_Type==eBattleType_Room`）、`ReCreateMatch()` `:253`（函数 `:451-469`，`m_Type==eBattleType_Match`；离线 `TeamStopMatch`+`UserRemoveTeam` `:458-459`、在线 `UserStopTeam`+`ChangeTypeWithState(Match,Wait)` `:464-465`）；调用点 `CSBattleMgr_SSMsg.cpp:37`；不结算依据 `CSBattle.cpp:263` | Java `BattleManager.removeOrphanBattle`（`:309-322`，注释 `:295-300` 明确 SHALL NOT 结算 / 通知 SS）**只清表 + 解玩家归属 + 回收承载计数**，不碰玩家状态 | ✅ **已对齐**（2026-10-31，change `align-cpp-recreate-match-on-orphan`；P2 缺口已补）：`ReCreateMatch()` 两个分支**已补**——落点 `central-server/.../battle/BattleManager.java:362-397` `recycleMatchPlayers(Battle)`，由新增的 `takeOrphanBattle` `:328` 调用（`removeOrphanBattle` `:332-339` 委托之，对外行为不变）；类型来源**确定为战斗对象自带 `battleType`**（`Battle.java:47`，对齐 C++ `CSBattle.h:31`，写入 API `BattleManager.java:347-353`），理由：C++ `OnFinish` 步骤 ③ 已把玩家战斗信息 `Clear(2)`（`CSBattle.cpp:249`）后才进 ⑤ `:253`，按玩家状态反推**在 C++ 侧也不成立**。**`clear(2)` 口径修正**：不用 `changeTypeWithState(Free, Free)`（会抛 `IllegalStateException`，`UserBattleInfo.java:64-68`，即 C++ `Assert(type != eBattleType_Free)`），离线分支改走 `info.clear(2)`（`BattleManager.java:392`），与 C++ `CSBattle.cpp:249` 同参同义。`FinishBattleResponse` 与 `ReCreateRoom()` 维持**暂不补**（理由不变：SS 侧已无该战斗 / 房间战上游链路缺失）。完整实施记录、类型来源决策、越界发现与【待确认】见 `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` **§13.9**（§13.8.4 已就地标注「已实施」，原文保留） |

> **附注：孤儿清除的玩家状态回收（2026-10-31，change `align-cpp-recreate-match-on-orphan`）**
>
> 上一行状态由「⚠️ 未对齐」更新为「✅ 已对齐」。完整落点与【待确认】见
> `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` §13.9；Java 行号均 `grep -n` 实测（change 未提交，行号可能漂移）。
>
> - **越界发现（仅报告，未动手改）**：建战入口 `MatchmakingService` **未**在建战后调用
>   `battleManager.setBattleType(battleId, BattleType.Match)` —— 全库 `grep -rn "setBattleType"` 在该文件零命中，
>   `BattleManager.registerSceneBattle`（`:132-147`）也不写该字段，而 openspec `tasks.md:9-10` 的 2.1 已勾选
>   ⇒ 运行时 `battleType` 恒 `null`，回收门禁（`BattleManager.java:363`）恒跳过，本次实施**在生产路径上尚不生效**；
>   单测通过是因为直接改模型字段（`BattleManagerMatchRecyclerTest.java:118`）。需主 agent 决定是否补这一行。
>
> - **另登记两处文档/注释级偏差**：`tasks.md:17` 写「离线 → `changeTypeWithState(Free, Free)`」与实现的 `clear(2)` 不一致
>   （delta spec 只要求终态、未指定 API，故 spec 文本仍成立）；`BattleManager.java:302-312` 的 Javadoc 块与其后方法错位。
>
> - **触发面不变**：孤儿差集当前仍几乎恒为空（§13.8.5），P2 定级与「多 SS + SS 重连才暴露」的判断均不变。

> **附注：孤儿对账 SS 归属过滤的实施要点（2026-10-31，change `align-cpp-reconcile-ss-ownership`）**
>
> 上一行状态由「⚠️ 未对齐」更新为「✅ 已对齐」。本节**只登记条目与实施要点**，完整落点表与残余依赖见
> `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` §13.7；所有 C++ / Java 行号均 `grep -n` 实测，
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`。
>
> - **C++ 依据（未变）**：`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`
>   —— 第 1 步 `:19-26` 只收集上报方 SS 名下的战斗（条件 `:22`、insert `:24`），差集 `:28-33`，
>   清孤儿 `:35-40`（`OnFinish(NULL)` `:37`、erase `:38`、delete `:39`）；第 4 步续号 `:42-45` 无归属条件。
>   `OnFinish(NULL)` 不结算的依据仍是 `CSBattle.cpp:263` 首行 `if (pFinishMsg==NULL) return;`。
> - **归属字段**：`central-server/.../battle/model/Battle.java:38` 新增 `private Integer ssId`（getter `:53`、setter `:61`），
>   `null` 表示未登记；写入点 `central-server/.../battle/BattleManager.java:124-129`（`registerSceneBattle` 新增 `Integer ssId` 入参）→ `setSsId` `:136`。
> - **上报方身份走 channel 属性**：`central-server/.../connection/SceneServerIdentity.java:19` 持有
>   `AttributeKey<Integer> SS_ID`，`readSsid` `:30` / `writeSsid` `:43`（对齐 C++ `ICSSSInfo::GetSSID()` 的来源，不持有进程级状态）；
>   注册时写入 `SsAskRegisteHandler.java:51`（`request.getSsid()`）→ `:56`；对账时读取
>   `SyncAllBattleInfoHandler.java:45` → `:52` 传入 `reconcile`。
> - **归属来源**：`MatchmakingService.java:739-745` `currentSceneSsId()` → `:747` `registerBattleSnapshot(..., ssId)`
>   → `:760` `registerSceneBattle`（调用点 `:556`）。
> - **未知时跳过**：`BattleReconciliationService.java:49` 新签名；`raiseTo` `:50` 在身份判断**之前**，故续号不受影响；
>   `reporterSsid == null` → warn 并 return `:56-58`；归属未登记（`resolveOwnerSsid` `:96` 返回 null）或不等（`:73`）→ 跳过。
> - **回归**：`central-server/src/test/.../battle/BattleReconciliationServiceTest.java` 原对账用例 `:47`/`:60`/`:71`/`:84` 适配新签名，
>   新增 `:107`（只清上报方名下孤儿）、`:121`（身份未知不清理但仍续号）、`:130`（归属未登记的战斗被跳过）；
>   `mvn test` 通过（scene-server 1014、central-server 109）。
> - **残余前置依赖（未实现）**：多 SS 建连（`ConnectionPool` 多实例）+ **按 SS 实例下发建战**仍缺按 ssid 选路的 API，
>   故该过滤当前**无真实多 SS 场景可验证，仅由单测覆盖**（详见 details §13.7）。
> - **未涉及**：`details` §13.4 的两处 `OnFinish(NULL)` 副作用（`FinishBattleResponse` `:237-240`、
>   `ReCreateRoom()/ReCreateMatch()` `:252`/`:253`）本 change 未处理，仍为 ⚠️ 未对齐。

---

## 18. 地图默认英雄按 mapId 取（2026-11-01，change `align-default-hero-id-with-cpp`，已实施）

> 完整考古与 Java 落点见 `details/02.3.3-Battle主循环-地图默认英雄按mapId配置.md`；本节**只登记一行条目**，
> 不改代码、不 commit、不动 openspec。C++ 行号均 `grep -n` 实测（绝对路径 `C:/lastWar/Server_2015021/cpp_lastwar/`），
> 检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
|---|---|---|---|
| 地图默认英雄按 mapId 取 | `SSCfgMgrExt.cpp:1019-1080` + `SSBattle.cpp:339` | `UserHeroConfigManager` + `BattleHeroTypeAssigner.assign(..., mapId)` | ✅ 已对齐（需 CS 补发 19999 单位配置才真正生效） |


## 19. 英雄技能施放准入/打断 与 英雄死亡自动复活（2026-11-01，change `port-cpp-hero-skill-cast-switch` + `port-cpp-hero-auto-relive`，均已实施未归档）

> 完整考古与 Java 落点见 `details/05.1.1-技能系统-英雄技能施放准入与打断.md` 与
> `details/03.2.2-单位与伤害结算-英雄死亡自动复活链.md`；本节**只按条目登记对齐状态**，
> 不改代码、不 commit、不动 openspec。C++ 行号均 `grep -n` 实测（绝对路径 `C:/lastWar/Server_2015021/cpp_lastwar/`），
> 检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`。两个 change 均由 Unity 联调缺陷驱动：
> ① 英雄打不出普攻/技能（8 次请求全因 `otherRunning=true` 被拒）；② 英雄被打死后不复活（19:23:40.350 `Unit 113 died` 后零 `revived`）。

| 关注点 | C++ 原件（行号） | Java 落点 | 状态 |
|---|---|---|---|
| 施放准入只拒「同名 running」 | `SSAI_Hero.cpp:212-215` | `SkillManager#hasSameRunningSkill`（:539）+ `HeroSkillChaseSupport#isSkillRequestAllowed`（:43-46） | ✅ 已对齐（原 `hasOtherRunningSkill` 方向写反，已纠偏；旧方法仅留诊断日志） |
| 请求新技能先打断其它 running 技能 | `SSAI_Hero.cpp:259`（`StopAllSkill()` 在 `CancleAttack`/`AskStopMoveObjectAll` 之后） | `SkillManager#stopAllSkillExcept`（:499-517）+ `startCastSkill` 闸门（:429-431） | ✅ 已对齐（刻意偏离：C++ 丢弃 `StopAllSkill()` 返回值，Java 在不可打断时拒绝） |
| 不可打断 -> 拒绝 + 英文日志 | `SSAI_Hero.cpp:63/95/162/316`（移动/自动攻击/吸附入口检查返回值） | `stopAllSkillExcept` 返回 false + `LOGGER.debug("Skill {} is not interruptible, reject casting skillId={}")`（:510-512） | ✅ 已对齐 |
| 前摇/引导期间排队，结束后消费 | 写 `SSAI_Hero.cpp:217-222`；消费 `:560-561` → `TryUseSkillWithAnyType:568-580` | `BattleCombatAppService#handleSkillAttackInBattle`（:143-152）→ `SkillManager#setNextSkill`（:326）；消费 `SkillManager#heartBeat`（:307-315） | ✅ 已对齐（消费点在每单位 `SkillManager`，非全局结构；排队目标是 Java 扩展） |
| 死亡单位心跳先 `CheckDeadState` | `SSGameUnit.cpp:85-87`（其后**不 return**，继续 `:89-103`） | `GameUnit#onHeartBeat`（:919-922）/ `Hero#onHeartBeat`（:238-242） | ⚠️ 部分对齐（Java 死亡分支 `return`；已核实 `CheckRecover` 自带 `IsDead` 短路 `SSGameUnit.cpp:107-112`，余下 4 个调用未核实） |
| 英雄到期自动复活 | `SSHero.cpp:1846-1850`（`span >= GetFPData(eEffectCate_ReliveTime)`） | `Hero#checkDeadState`（:250-267）+ `BattleSession#rebornHero`（:1529）单行委托 | ✅ 已对齐（比 C++ 晚一个 tick；被动回生计时起点口径差见 details【待确认】3） |
| 复活动作编排（通知/朝向/Free/复位/满血蓝/同步） | `SSBattle_AskHandler.cpp:131-150` | `BattleRecoveryAppService#autoRebornHero`（:77-100） | ⚠️ 部分对齐（**未做** `BeginAction_Free`+`SyncState`；朝向一律用 `HeroRuntime.getBornAngle()`，C++ 只对奇数阵营强设 (1,0,-1)） |
| 复活时长取单位 FP（baseFp 下标 11） | `SSGUParameterMgr.cpp:55` ← `n32ReliveSecond` ← CS `CSCfgMgr.cpp:274` 读 `n32BaseReliveTime`（`HeroCfg.xml` 真值 **3000 毫秒**） | `UnitConfigManager.FP_INDEX_RELIVE_SECOND=11`（:70）+ `getBaseReliveSecond()`（:200-202）+ `BattleService#resolveReliveTimeMillis`（:1069-1076）+ `Hero.reliveTimeMillis`（:72） | ✅ 已对齐（无硬编码兜底；真值是毫秒，不做 ×1000） |
| NPC 死亡不复活 | `SSNPC.cpp:454-458`（非建筑 `SetExpire(true)`） | `NPC#checkDeadState`（:411-416）无复活分支 | ✅ 已对齐 |
| C++「吸附中禁止施放」门 | `SSAI_Hero.cpp:193-196`（`m_ifAbsorb`） | 无对应 | ❌ 未覆盖（越界发现，需单独一轮考古） |
| 死亡即时 `RebornTimes` 倒计时报文 | `SSHero.cpp:1753-1760`（`remain_times = ReliveTime`，gold = `GetBuyRebornCost()`） | `BattleUnitEventBridgeService:108`（`remainTimes` **恒 0**） | ⚠️ 未对齐（属 buy-reborn 既有链路，不在本轮 change 内；重连补发分支 `BattleSession:1275-1282` 反而算出了真实剩余时间，两处口径不一致） |
| 引导战复活时长百分比加成 | `SSGuideBattle.cpp:279`（`AddPercentValue(eEffectCate_ReliveTime, cfg.reliveTimeCfg)`） | 无（只读 base） | ❌ 未覆盖 |

**回归测试**：`SkillCastSwitchTest`（4 场景：同名判定 / 可打断则打断施放 / 不可打断则拒绝 / 排队被消费）、
`HeroAutoReliveTest`（3 场景：未到期保持死亡 / 到期复活并回血 / NPC 不复活）。

**尚未闭环**：`port-cpp-hero-auto-relive` 的 tasks 4.4（Unity 复测英雄被打死后按配置时间自动复活）未勾选，
表中「✅ 已对齐」均指**源码与单测层面**，不含客户端实测。

## 20. per-battle 业务 service 由 BattleSession 装配（2026-11-02，change `make-battle-services-per-session`，已实施并归档）

> 完整审计见 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 11 节；`BattleFinishRulesService` 的逐项改动与
> C++ 依据见 `details/02.1.3-Battle主循环-战斗结束规则与Finish结算链.md` 第 10 节。本节只登记**落点状态**。
> 本轮**没有 C++ 语义变更**，做的是两件事：① 把 Java 侧三个「名义单例、实际持有 per-battle 状态」的
> service 改为 `BattleSession` 装配（对齐 C++ `CSSBattle` 的成员语义）；② 删掉一处 C++ 不存在的自造死状态。

### 20.1 落点对照

| 关注点 | C++ 原件（行号，`grep -n` 实测） | Java 落点（本轮之后） | 状态 |
|---|---|---|---|
| 全员离线保护 deadline | `CSSBattle::m_BattleFinishProtectTime`（`SSBattle.h:202`；`SSBattle.cpp:38` / `:455` / `:458-460` / `:464`） | `BattleFinishRulesService#allOfflineDeadlineMillis:43`（per-battle 普通 `long`） | ✅ 已对齐（原为 key=battleId 的 `ConcurrentHashMap`，已退化为字段） |
| 上次离线检查时刻 | `CSSBattle::m_tLastCheckPlayTimeout`（`SSBattle.h:201`；`SSBattle.cpp:37` / `:428` / `:430` / `:434` / `:439`） | `BattleFinishRulesService#lastOfflineCheckMillis:46`；`checkAllOfflineTimeout(BattleInfo, long):124` 去掉 battleId 参数 | ✅ 已对齐 |
| 结束规则实例装配 | `CheckPlayTimeout` 是 `CSSBattle` 成员函数（`SSBattle.cpp:426-472`），状态随 `CSSBattle` 析构释放 | `BattleSessionRuntimeFactory:150` 每场 `new`；`BattleSession:151/384/388` 只提供存取器 | ✅ 已对齐 |
| 收尾清理 | C++ 无全局清理表，`CSSBattle` 析构即释放 | `BattleFinishRulesService#reset():156`；`BattleService:600/601` 走 `session.getFinishRules().reset()` | ✅ 已对齐（原 `clear(battleId)` 依赖调用方记得调，漏调即跨战斗残留） |
| 移动拒绝回显节流（100ms） | C++ 无对应全局表（Java 侧为压低客户端抖动自造的表现层状态） | `MoveRejectStateSyncService#moveRejectStateSyncAt:24` 改 `HashMap`；per-battle 实例（factory:151） | ✅ 归属已修正（不与任何 C++ 原件对齐，仅作用域修正） |
| 定向移动意图 | `SSMoveObject::m_askMoveDir` 是**单位字段**（`SSMoveObject.h:254` Get / `:258` Set；写 `SSMoveMgr.cpp:85`、读 `:448/451`），C++ 没有按玩家 guid 索引的全局意图表 | `BattleMovementAppService` 删除 `directionalMoveIntents` + `rememberDirectionalMoveIntent` / `clearMovementIntent` / 内部类 `DirectionalMoveIntent` | ✅ 已删除（只写不读的自造死状态，全库零读取点；删除后 main/test 全库 grep 零命中） |
| 移动 app service 实例 | —— | `BattleMovementAppService` 持有本场 `BattleSession:28` + 构造器注入 `NavigationService:32`（factory:152 每场 new）；`markUserActive:184` 改走 `BattleSession#getPlayerBattleStatsProvider()`，去掉 `BattleService` 依赖 | ✅ 归属已修正 |
| 路径缓存 | —— | `BattlePathCacheService` 保留 `@Service` 与 `ConcurrentHashMap:25`，补字段注释 `:19-24` | ✅ 保留（key 是 `GridNavMap`，由 `NavMapManager` 按 mapId 缓存、多场战斗共享 ⇒ 真全局，非 per-battle） |
| 调用点 | —— | `BattleService:523/526` / `:600/601`；`VirtualThreadBattleMessageHandler#resolveBattleSession:118`、`handlePlayerMove:105-109`、`handleMoveToPosition:469-471`、`handleStopMove:479-481`、`sendFreeStateSnapshotNow:130-134`；`BattleEntryAppService` 删除已失效的 `clearMovementIntent` | ✅ 已改造 |
| 回归测试 | —— | `BattleFinishRulesServiceTest` / `BattleMovementAppServiceTest` / `VirtualThreadBattleMessageHandlerRebornTest` / `VirtualThreadBattleMessageHandlerMoveGateTest` / `BattleServiceFinishRulesTest` | ✅ `mvn -pl scene-server test` 全量通过 |

### 20.2 基线口径（本轮审计的输入）

`scene-server/src/main` 共 **88 个**带 `@Component` / `@Service` 的类，其中 **26 个**持有集合状态字段。
按「状态归属」而不是「容器是否并发」分类：真全局 21（配置表 / 进程级注册表 / 连接表 / command 队列 / static 全局）、
**per-battle 改造 3**、地图级缓存 1。

判定标准已写入 spec `battle-thread-ownership`：per-battle 业务 service SHALL 由 `BattleSession` 装配，
SHALL NOT 注册为 Spring 单例后用 battleId / 玩家 guid 建索引；只有进程级唯一的结构才允许保持单例。

### 20.3 行号勘误（既有引用的实测修正）

`08` §2.1「已补齐（2026-10-27，战斗结束规则 / `Finish` 结算链对齐 C++）」沿用的
`SSBattle.cpp:442-491` 实测为 **`SSBattle.cpp:426-472`**；其中列出的 `Finish(...)` 调用点
`SSBattle.cpp:485` 实测为 **`SSBattle.cpp:467`**。勘误只影响行号，不影响该条目的任何语义结论。

### 20.4 越界发现（本轮仅报告，未动手改）

1. 21 个真全局单例只按「是否持有按 battleId / 玩家 guid 索引的集合」筛过一遍，未逐个复查是否混入 per-battle 状态项；
2. `BattlePathCacheService` 的 LRU 上限 2048 是**按每图**计，多图并存时的总内存占用未评估；
3. 移动入口的 command 投递仍在 handler 侧（调用线程）执行，per-battle 化未改变投递时机，
   跨线程边界仍属 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 缺口 2 的收口范围。





---

## 21. 玩家英雄意图状态归属到单位与 AI 组件（2026-11-03，change `align-cpp-hero-intent-state-ownership`，已实施未归档）

commits `f0e2ceee` → `f4c8b440`（2026-11-03），58 个文件，+1820 / -738。
本节的 C++ 行号均为 `grep -n` 实测（原件路径 `C:/lastWar/Server_2015021/cpp_lastwar/...`，只读）。

### 21.1 落点对照

| 关注点 | C++ 原件（行号，实测） | Java 落点（本轮之后） | 状态 |
|---|---|---|---|
| 锁定目标 | `CSSGameUnit::GetLockedTargetGUID` / `ClearLockedTargetGUID`；读 `SSAI_Hero.cpp:326`、清 `SSBattle_AskHandler.cpp:199` | `gameobject/unit/GameUnit.java:45` `lockedTargetObjGuid` + `get/setLockedTargetObjGuid`（`>0` 才生效） | ✅ 已对齐（原为 `PlayerRegistry.playerLockedTargetObjGuid` Map，已删除；`main` 下 28 个读取点） |
| 自动普攻 | `CSSAI_Hero::m_ifAutoAttack`（`SSAI_Hero.h:32`，14 处使用）+ `m_eAttackState`（`SSAI.h:41`）+ `m_tLastCheckMoveTarTime`（`SSAI.h:45`） | `ai/HeroAiController.java`：`autoAttacking` / `attackState` / `autoAttackTargetObjGuid` / `autoAttackTargetX|Z` / `autoAttackMoveIssueMillis` | ✅ 已对齐（原 `HeroAutoAttackRuntime` + `heroAutoAttackRuntimes` Map 已删除） |
| 站立普攻尾窗 | `CSSAI_Hero::m_ifStandAttack`（`SSAI_Hero.h:43`，16 处使用）；清理条件 `SSAI_Hero.cpp:822` / `:831` | `ai/HeroAiController.java`：`standAttacking` / `standAttackStartedAtMillis` | ✅ 归属已修正（判定基准仍与 C++ 不同，见 21.3） |
| 追击施法 | `CSSAI_Hero::m_pWantUseSkill`（`SSAI_Hero.h:35`；`SSAI_Hero.cpp:15` / `:274` / `:587`）+ `m_pcMoveTarPos`（`SSAI.h:44`，`:275` 初始化） | `ai/HeroAiController.java`：`chasingSkill` / `chaseSkillId` / `chaseTargetObjGuid` / `chaseTargetX|Z` / `chaseMoveIssueMillis` | ✅ 已对齐（原 `HeroSkillChaseRuntime` + `heroSkillChaseRuntimes` Map 已删除） |
| 按路径移动 | `CSSAI_HeroRobot::m_bIfMoveByPath`（`SSAI_HeroRobot.h:31`）+ `m_un8ChoosedPath:33` / `m_un16PathIndex:34` / `m_bIfPathForward:35` | `ai/HeroRobotAiController.java`：`movingByPath` / `pathIndex` / `nodeIndex` / `pathForward` / `pathMoveIssueMillis` | ✅ 已对齐（原 `HeroMoveByPathRuntime` + `heroMoveByPathRuntimes` Map 已删除） |
| 机器人行为树与心跳节流 | `CSSAI_HeroRobot::m_pBTreeRoot`（`SSAI_HeroRobot.h:30`）+ `m_tActionTime`（`:40`）；`class CSSAI_HeroRobot : public CSSAI_Hero`（`:26`） | `ai/HeroRobotAiController.java`：`behaviorTree` / `lastTickMillis` / `AI_TICK_INTERVAL_MS = 100L` / `tickBehaviorTree(nowMillis)`；`Hero#ensureRobotAi():993` 升级 | ✅ 已对齐（原 `RobotAiSystem.playerRobotBehaviorTrees` / `playerRobotLastTickMillis` 两个 Map 已删除） |
| 组件层级 | `CSSAI_Hero` / `CSSAI_HeroRobot` 两层继承；Java 此前无对应物（`AIController` 只服务 NPC） | 新增 `ai/HeroAiController.java` 与 `ai/HeroRobotAiController.java`（后者 `extends` 前者） | ✅ 补齐缺失层级（不是自造结构，见 21.2） |
| 行为树读写锁定目标 | 行为树节点直接操作当前 Hero（`SSBTreeCon_HasTarget` 等） | `ai/robot/` 下 24 个节点改为直读当前 `unit` 的锁定目标 | ✅ 已改造（前提：`RobotAiSystem.tick` 只在 battle 线程驱动） |
| 单位移除时清理他人锁定 | 无反查表：单位随战斗析构，锁定自然不可达 | `BattleWorldLifecycleService.java:119` 时机不变；`:145-151` 改为遍历 `UnitRegistry` 存活单位 | ✅ 已改造（调用点 1 处，查找方式变化，行为不变） |
| `BattleSession` 入口 | —— | 保留 `gateHelper.guardVoid(...)` 门禁 + `resolveHero` / `resolveHeroAi` / `resolveRobotAi` + 单行委托 | ✅ 门禁未下沉（A1：门禁属 `BattleSession` 线程边界职责） |
| service 瘦身 | —— | `BattlePlayerRuntimeService` 只剩 `PlayerRegistry` + `heroRuntimes`，类注释写明已迁出的三类状态及其 C++ 归属 | ✅ 已改造 |
| 回归测试 | —— | 新增 `ai/HeroAiControllerTest.java`、`ai/HeroRobotAiControllerTest.java`；更新 `GameUnitTest` / `RobotAiSystemTest` / `BattleCombatAppServiceTargetingTest` / `HeroWantUseSkillChaseTest` / `BattleUnitTickSystemTickTest` / `RobotHighFreqNodesSemanticTest` / `RobotSkillSelectionTest` / `TargetSelectionServiceTest`；`BattlePlayerRuntimeServiceTest` 删除已迁出状态用例 | ✅ `mvn -pl scene-server test` 全量通过（1044，实施方验收口径） |

### 21.2 两条在本轮定稿的判定

1. **`CSSHero::m_bAutoAttack` 是死代码，不得作为「自动普攻击在 Hero 上」的依据。**
   全库（排除 `CommonCPlus/` 与 `ThirdFunc/`）`grep -rn -E "GetAutoAttack|SetAutoAttack|m_bAutoAttack"` 共 6 处命中：
   `SSHero.cpp:33`（构造初始化）、`SSHero.h:245`（声明）、`SSHero.h:460/462`（`GetAutoAttack`）、`SSHero.h:496/498`（`SetAutoAttack`），
   **零读写调用点**。真身在 `CSSAI_Hero::m_ifAutoAttack`。
2. **Java 缺 `CSSAI_Hero` 这一层，是新建 `HeroAiController` 的充分理由。** 证据：
   `AIController` 只在 `BattleWorldLifecycleService.java:90` 的 `if (unit.isNPC() && unit.getAiController() == null)` 分支创建（英雄拿不到），
   且全库 `main` 下 `grep -rn "extends AIController"` 零命中。

> 复核提示：`search_scene_server.py` 的 `ai` 模块按 `SSAI` / `SSBTree` 前缀过滤，扫不到 `SSHero.h`；
> 且其 `--regex` 交替（`A|B`）在部分环境下静默零命中。做「全库是否存在调用点」这类存在性判断时，
> 必须用 `grep -rn` 全库扫并看全部匹配。

### 21.3 未收敛项（本 change 明确未做）

- tasks `1.5b`：`BattleCombatAppService` 的攻击处理分支（`handleAttackInBattle` 等）仍走 session 委托——
  这些分支中英雄可能缺席或已死，需要 session 侧「解析不到即 no-op」的语义，待评估；
- tasks `2.3b`：`BattleMovementAppService` 的 clear 类调用点仍走 session；
- **站立普攻尾窗判定基准不同**：C++ 比普攻技能 CD（`SSAI_Hero.cpp:822` / `:831`），Java 用 `standAttackStartedAtMillis` 记时间；
- `BattleSession` 表面方法数未下降（本轮只搬状态，入口签名未合并），proposal 中「减少约 100 处委托」的收益尚未兑现。

### 21.4 越界发现（本轮仅报告，未动手改）

1. **`RobotAiSystem#playerIsAiRobot` 仍是按玩家 guid 索引的 Map，而 C++ 的 `IfAI` 是 Hero 字段**
   （`CSSHero::m_bIfAI` `SSHero.h:636`、`IfAI()` `:639`、`SetIfAI` `:643`，使用点 `SSAI_Hero.cpp:36/47/416/551`、`SSBattle.cpp:485/678`）。
   按本轮同一标准，它也应归位到 `Hero`，属后续可再做的一项。
2. `HeroAiController` 的 `autoAttackStartedAtMillis` / `standAttackStartedAtMillis` 在 C++ 无同名字段
   （C++ 用技能对象与 CD 时间戳承载），是 Java 侧的必要工程化表达，但对表时会被误读为「C++ 也有」。
3. 24 个 `ai/robot/` 行为树节点现在同时可见 `unit` 与英雄 AI 组件，未做「只能经 AI 组件访问」的约束；
   若将来有非 battle 线程路径触发节点，会破坏 battle 线程归属。
4. `BattlePlayerRuntimeServiceTest` 本轮净减 48 行：删除的是已迁出状态的用例，
   「迁出后是否有等价覆盖」依赖 `HeroAiControllerTest` / `HeroRobotAiControllerTest`，两处测试是否完全等价未做交叉核对。

## 22. `CSSHero::IfAI` 归属回迁（2026-11-03，change `align-cpp-hero-ifai-ownership`，已实施未归档）

> 本节只增不改，不重编号。对应 openspec change `align-cpp-hero-ifai-ownership`；
> 完整论证见 `details/06.1.1-AI-CSSAI_Hero与CSSAI_HeroRobot的Java落点.md` 第 13 节。
> 本节同时闭合 `21.4` 越界发现第 1 条（`playerIsAiRobot` 可再归位）。

### 22.1 落点对照

| 能力 | C++ 原件（`grep -n` 实测） | Java 落点 | 状态 |
|---|---|---|---|
| 英雄级「是否由 AI 驱动」 | `CSSHero::m_bIfAI`（`SSHero.h:636`）/ `IfAI()`（`:639`）/ `SetIfAI()`（`:643`）；构造时传入（`SSHero.cpp:29`、`:31` 的 `m_bIfAI(IfAI)`） | `Hero#isAiControlled()`（`gameobject/unit/Hero.java:1000`），实现为 `getHeroAi() instanceof HeroRobotAiController` | ✅ 已对齐（原由 `RobotAiSystem.playerIsAiRobot` Map 按玩家 guid 反查） |
| AI 组件升级 / 降级 | `SetIfAI(TRUE)` + `ResetAI()`（`SSBattle.cpp:706-707`）、`SetIfAI(FALSE)` + `ResetAI()`（`SSBattle_MsgPoster.cpp:313-314`） | `Hero#ensureRobotAi()`（`Hero.java:1015`）/ `Hero#demoteRobotAi()`（`:1009`，本轮新增） | ✅ 升级已对齐、降级本轮补齐（`ResetAI()` 等价性见 22.3） |
| 玩家级标记 | `SSBattleUserInfo.ifAI`（`SSBattle.h:88`；`:96` 初始化、`:103` 空座位判定）→ `AddHero(bool ifAI)`（`SSBattle.h:339`、`SSBattle.cpp:1487`）→ `new CSSHero(..., ifAI)`（`SSBattle.cpp:1500`） | `battle/world/PlayerRegistry.java`：`playerIsAiRobot:32` / `setAiRobot:96` / `isAiRobot:113`，与 `playerIsObserver:22` 同类 | ✅ 已归位（不再由驱动行为树的 system 持有） |
| 行为树升级触发 | `SSBattle.cpp:356` 读玩家级 `ifAI` → `AddHero(..., TRUE)`（`:358-359`） | `RobotAiSystem#ensureRobotBehaviorTreeForHeroIfNeeded`（`battle/system/RobotAiSystem.java:108`），触发条件 `:120` 读 `PlayerRegistry.isAiRobot` | ✅ 已对齐（触发条件 SHALL NOT 用英雄级，见 22.2） |
| 对外判定 | 各读取点 `pHero->IfAI()`（`SSAI_Hero.cpp:36/47/416/551`、`SSBattle.cpp:485/678/937`、`SSBattleMgr_GCMsg.cpp:150/177/230/238/272/365` 等） | `RobotAiSystem#isPlayerAi`（`:86`）= 英雄级 `:93` **OR** 玩家级 `:97` | ✅ 已归位 |
| 站立普攻的 AI 判定 | `SSAI_Hero.cpp:36` / `:47` | `battle/system/BattleUnitTickSystem.java:215` 改读 `hero.isAiControlled()` | ✅ 已改（原经 `isPlayerAi` 反查） |
| 配置驱动行为树判定 | `CSSAI_HeroRobot` 只给 AI 英雄建树 | `ai/robot/RobotHeroBehaviorTreeFactory.java:38`：`heroUnit instanceof Hero hero && hero.isAiControlled()` | ✅ 已改 |
| `RobotAiSystem` 形态 | —— | 零 Map，只驱动行为树（三个按玩家 guid 索引的 Map 至此全部归位） | ✅ 已完成 |
| 回归测试 | —— | `mvn -pl scene-server test` 全量通过（实施方验收口径；tasks `4.3` / `4.5` / `4.6` 已勾选） | ✅ |

### 22.2 两条在本轮定稿的约束

1. **升级触发条件 SHALL 用玩家级，SHALL NOT 用英雄级。** `ensureRobotBehaviorTreeForHeroIfNeeded`（`RobotAiSystem.java:120`）
   读 `PlayerRegistry.isAiRobot(playerGuid)`；若改用 `Hero#isAiControlled()` 会死锁：
   没有触发 → 不升级 AI 组件 → 判定永远为 false → 永不触发。C++ 同理：升级的输入来自玩家级 `ifAI`，不来自英雄自身。
2. **对外判定 SHALL 为「英雄级 OR 玩家级」，不能只取英雄级。** `RobotBuyItemAbsorbPrepareSkillTest` 等测试在
   `registerUnit` 之前就调用 `setPlayerIsAi`，此时英雄未注册、AI 组件未升级，只取英雄级会让这些机器人失去行为树；
   语义上 C++ 的 `ifAI` 同样先于英雄存在。

> 复核提示：`search_scene_server.py` 的 `ai` 模块按 `SSAI` / `SSBTree` 前缀过滤，**扫不到 `SSHero.h` / `SSBattle.cpp` /
> `SSBattle_MsgPoster.cpp`**；做 `IfAI` 的存在性判断必须 `grep -rn` 全库（排除 `CommonCPlus/` 与 `ThirdFunc/`）并看完所有匹配。

### 22.3 【待确认】

1. **C++ ask handler 的「AI 英雄吞掉外部指令」语义在 Java 是否已有落点，未核实。** `SSHero.h:589/595/601/607/613/619/628`
   七处 `if (IfAI()) return eNormal;`（`AskMoveDir` / `AskStopMove` / `AskUseSkill` / `AskMoveTar` / `AskStartAutoAttack` /
   `AskAbsorbMonster` / `AskGasExpersion`）。本 change 未涉及该语义，不得据此认为已对齐。
2. **C++ 掉线托管 / 重连回收与 `ResetAI()` 的等价性未比对。** `SSBattle.cpp:481-489`（掉线超 30 秒且未加载完成 →
   `SetIfAI(TRUE)` + `ResetAI()`，`:702-708`）与 `SSBattle_MsgPoster.cpp:311-314`（进 Playing → `SetIfAI(FALSE)` + `ResetAI()`）；
   Java 的 `ensureRobotAi()` / `demoteRobotAi()` 只换组件，是否需要等价复位动作未做比对。
3. **全量测试结果由实施方提供，本文档未重跑**：tasks `4.1`（文档同步）/ `4.2` / `4.4`（定向测试）/ `4.7`（openspec validate）
   在同步时点仍未勾选。
4. **`git status` 未见测试文件改动，而 tasks `3.3`（同步更新受影响的单元测试）已勾选**，未交叉核对。

### 22.4 越界发现（本轮仅报告，未动手改）

1. **openspec change 内部不一致**：`proposal.md` 的 What Changes 与 `tasks.md` 第 2 节仍写「玩家级真值取自 `BattleUserInfo.isAI`、
   完全不要 Map」，而 `design.md` 决策 D1 已明确该初版设想被实测推翻，最终实现用的是 `PlayerRegistry#playerIsAiRobot`。
   本轮只同步 SceneServerAnalysis，未改 openspec；是否把 proposal / tasks 对齐到 D1 需主 agent 决定。
2. **`08-Java迁移代码对照表.md` 存在重复章节**：`## 4. 移动与寻路` 至 `## 12. 配置二进制布局` 在文件内出现两次
   （第二次约自第 974 行起），疑为历史合并重复，未处理。
3. **`21.4` 越界发现第 1 条已闭环，但归位方式与原文表述不同**：不是「全部挂到 Hero」，而是拆成英雄级
   `Hero#isAiControlled()` + 玩家级 `PlayerRegistry#playerIsAiRobot`——与 C++「玩家级 `ifAI` + 英雄级 `m_bIfAI`」同构。



## 23. POJO 贫血化治理的 C++ 对齐结论与 Java 落点（2026-11-10，change `pojo-anemia-gap-audit`，待归档）

> 纯 Java 贫血化治理（POJO 充血方法迁 service / 盘点误报纠正 / 自造死代码清理），**C++ 侧零语义变更、行为不变**；
> 按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1 回写。完整论证、逐批形态、C++ 原件绝对路径与【待确认】见
> `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md`（其 §9 用绝对路径 `C:/lastWar/Server_2015021/cpp_lastwar/` 定位全部 C++ 原件）。本节只登记对齐状态与关键 Java 落点。

### 23.1 对齐状态与关键 Java 落点

| 涉及项 | 批次 | C++ 原件 | Java 落点 | 对齐状态 |
|---|---|---|---|---|
| Impact / 碰撞判定 | 3a | `SSNPC::GetDefalutImpactGruopID`、`SSMoveObjectImpactType_ALL`、`IfPosImpact`、`IfCanImpact`（`cpp_lastwar/SceneServer/SSBattleMgr/`） | `battle/space/BattleUnitImpactService`（4 静态纯判定） | ✅ 逐句迁移、行为不变，C++ 对齐注释随迁保留 |
| 阵营敌对 / 友方判定 | 3b | `CFunction::IfEnemy`（`CommonCPlus/Include/FBAll_Const.h:2935`）、`CSSGameObject::IfEnemy`（`SSGameObject.cpp:118`）、`SSSkillEffect.cpp:90-92` | `battle/space/CampRelationService`（4 静态纯判定）；`GameObjectCamp` 收敛纯值枚举、`GameUnit` 删 2 个实例方法 | ⚠️ 迁移行为不变，但**存在既有语义差异，见 23.2【待确认】** |
| 掉落金币 / 经验 | 4 | **C++ 全库无对应**（`SSHero::ChangeExp` 是英雄升级经验、连杀奖励是 `c_n32EndXxxReward`） | 无（删除 `NPC.getDropGold/getDropExp/setDrop*Range` 4 字段 + 8 访问器 + 4 方法） | ✅ 自造未接线死代码已删；`BattleSpawnSystem.onWildMonsterDead/onAltarBornSoldierDead` 只维护刷新状态、不发放掉落 |
| NPC 出生点 / 路径 / 头顶图标 | 5b | `SetWMBornPos`（`SSBattle_Scene.cpp:357`）、`GetWMBornPos`（`SSAI_Wild.cpp:88`）、`CSSAI_Soldier::SetOccupyPath`（`SSAI_Soldier.cpp:20`，调用 `SSBattle_Func.cpp:139` / `SSBattle_Scene.cpp:456`）、`SetHoldNPCState`（`SSBattle_AskHandler.cpp:281`） | 无新增（5 方法原地保留） | ✅ 值对象防御性拷贝 / 多字段 setter，盘点误报纠正、零生产代码改动，C++ 注释保留 |
| 道具槽 | 5c-1 | `CSSHero::m_asGoodsRunTimeData[]`（`SSHero.cpp` 大量槽位逻辑） | `battle/goods/HeroGoodsSlotService`（6 静态重载 + 2 归一化 helper） | ✅ 逐句迁移、行为不变 |
| Fury 狂暴 | 5c-2 | `CSSHero::ChangeFuryState`（`SSHero.cpp:1368-1381`，`m_tFuryMilsec = GetUTCMiliSecond()`） | `Hero.setFuryState` 去冗余 `System.currentTimeMillis()`；时间基准由 `BattleUnitBehaviorService.tryEnterFuryRunState(unit, currentTime)` 承担 | ✅ 语义对齐、生产行为不变 |
| 仇恨等级 | 6 | `CSSGameUnit::GetHateLevel`（`SSGameUnit.cpp:355`，`eHateLevel_First/Second…` 主干类型优先级） | `battle/target/DefaultHatePolicy` 由 `InBattlePojo` 改判 `InBattleService`（57 行策略体原样保留） | ✅ Java 以 1/2/3/4/6/7/8 对齐、零逻辑改动（纠正架构归属） |
| NPC AI 类型分派 | 7 | `IfSolider()` / `CSSAI_Soldier` / `CSSAI_Wild` 分派语义 | `battle/system/NpcAiKindService`（`resolveAiKind` / `isSoldier`），承接 `BattleUnitBehaviorService.resolveAiKind` 与已删 `NPC.isSoldier()` | ✅ 逐句迁移、行为不变 |
| 攻速变更通知 | 7 | 无新增 C++ 语义 | `GameUnit.setAttackSpeed` 的 `BattleCombatAccess.notifyAttackSpeedChanged` 通知移到 service 层 `addAttackSpeed/multiplyAttackSpeed`（`battle/combat/BattleUnitCombatService`） | ✅ 行为不变 |

### 23.2 【待确认】批 3b 阵营敌对判定的 C++↔Java 语义差异（规则 5）

C++ `CFunction::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`）与
`CSSGameObject::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.cpp:118`）
按「`0` 为和平、相同不敌对、`left % 2 == right % 2` 同奇偶分组不敌对」判定；
Java `CampRelationService` 按「`ALL_PEACE` 不敌对、`ALL_ENEMY` 与所有敌对、其余不同即敌对」判定。
例如 **C++ 的 `CAMP_1` 与 `CAMP_3` 不敌对（同为奇数），Java 判为敌对**。
该差异是既有语义差异，**本轮未做对抗验证**，无法判定它是有意的 Java 侧简化还是移植偏差；
本轮为贫血化重构、遵守行为不变，**SHALL NOT 顺手修正**，**不得写成确定结论**。
**需另开 change 登记该偏差**并做对抗验证后再决定是否对齐 C++。详见
`details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` §8.1 与 `03-C++单位与伤害结算.md` 附录。

### 23.3 越界发现（本轮仅报告，未动手改）

- `design.md` / `proposal.md` / `tasks.md`（2.8）仍把批 7 记为「仍开放 / 待归档」，但本轮只读复核确认
  `NpcAiKindService` 与攻速通知迁移已落地、生产调用点齐全——属文档滞后、非代码缺陷，由主 agent 决定。
- 本文既有 `## 4` ~ `## 12` 重复章节（§22.4 越界发现第 2 条已登记），本轮未处理；新增内容统一追加在文末 §23。

### 23.4 批 3b 阵营语义差异销项与本轮对齐项状态（2026-11-11，change `verify-align-cpp-camp-semantics`）

> 补充 §23.1 表格中「阵营敌对 / 友方判定」行的对齐状态（原文「⚠️ 见 23.2【待确认】」及 §23.2 原文保留不删）；本节为「只增」补充，不覆盖既有条目。
> 下表 C++ 原件沿用 §23.1 简写风格，完整绝对路径见 `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` §11.9。

**§23.2【待确认】销项（规则 5，原文保留不删）**：该差异已由 change `verify-align-cpp-camp-semantics` 用 `-1/0/1..6` 全组合对抗矩阵验证，**确认在实际战斗中暴露**（13 个差异组合：`(-1,-1)`、`(1,3)`、`(1,5)`、`(2,4)`、`(2,6)`、`(3,1)`、`(3,5)`、`(4,2)`、`(4,6)`、`(5,1)`、`(5,3)`、`(6,2)`、`(6,4)`；英雄 `CAMP_1/CAMP_2` 与野怪 `CAMP_3` 同时存在、经 39 处生产调用面判定）；**已于 change `verify-align-cpp-camp-semantics` 修正**，修正后的 Java 落点见下表（`CampRelationService.isEnemy/isAlly` 逐句对齐 C++ `CFunction::IfEnemy` 奇偶分组 + 野怪 camp `CAMP_3 → ALL_ENEMY`）；残余偏差按下文【待确认 / 残余偏差】留待另开 change，未写成已对齐。

| 对齐项 | C++ 原件 | 修正前 | 修正后 Java 落点 | 状态 |
|---|---|---|---|---|
| 敌对判定语义 | `CFunction::IfEnemy`（`CommonCPlus/Include/FBAll_Const.h:2935`） | 不同阵营即敌对 + `ALL_ENEMY` 全敌对 | `CampRelationService.isEnemy(GameObjectCamp,GameObjectCamp)` 取 `getCode()`，0 / 相同 / 同奇偶不敌对 | ✅ 已对齐（A6，13 组合全通过） |
| 友方判定语义 | `SSSkillEffect.cpp:92` 取反 | 独立 `ALL_ENEMY` 特判 | `isAlly = !isEnemy` | ✅ 已对齐 |
| 普通野怪 camp 分配 | `SSBattle_Scene.cpp:350` `eGOCamp_AllEnemy(-1)` | `CAMP_3` | `ALL_ENEMY`（`BattleSpawnSystem.java:864`） | ✅ 已对齐（D7 范围扩大） |
| 6 处野怪标记判断 | C++ 无 `eGOCamp_3` 使用（`stdafx.h:234` 仅定义） | `camp == CAMP_3` | `camp == ALL_ENEMY`：`RobotAbsorbAction.java:55`、`RobotAbsorbingCondition.java:48`、`RobotHasCpForAbsorbCondition.java:44`、`RobotMonsterTypeCondition.java:53`、`BattleSpecialActionAppService.java:47`、`BattleUnitEventBridgeService.java:306` | ✅ 标记等价替换；⚠️ 完整敌对判定等价见下文【待确认】 |

- 单位级 `isEnemy/isAlly(GameUnit,GameUnit)` 委托、`GameObjectCamp` 枚举常量与 `fromCode`、`toGuideCamp`、英雄 `CAMP_1/CAMP_2` 分配均不变；39 处生产调用面无签名变化。
- 回归：定向 12 类 163/0/0/0、模块全量 1094/0/0/0、全模块 `mvn test`、spotless / checkstyle / `git diff --check` / `openspec validate --strict` 全通过。
- 完整验证链、13 个差异组合、设计原因与 C++ 绝对路径见 `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` §11；`03-C++单位与伤害结算.md` 附录已同步销项。

**【待确认 / 残余偏差】（规则 5，不得写成确定结论，须另开 change）**

1. 吸附条件：C++ 语义是 `CFunction::IfEnemy(怪物camp, 英雄camp)` 敌对判定（`SSAI_Hero.cpp:338`），Java 侧仍以「阵营常量标记（现为 `ALL_ENEMY`）」近似，未做完整敌对判定等价；按 change `tasks.md` 5.2 另开 change 登记，本次**不写成「已对齐」**。
2. 联调环境：真实 `robot-client` 端到端联调因 Nacos `127.0.0.1:8848` 不可达未启动，当前以定向测试运行日志作等价实证；如需端到端复现须先启动 Nacos。

### 23.5 吸附条件敌对判定等价销项（2026-11-11，change `align-absorb-condition-if-enemy`，口径 A：保留野怪标记 + 追加 isEnemy）

> 补充 §23.1 表格「6 处野怪标记判断」行的对齐状态——该行（:2081）的「完整敌对判定等价见下文【待确认】」标注与 §23.4 的【待确认 / 残余偏差】第 1 条**原文均保留不删**；本节为「只增」补充，不覆盖既有条目。
> 结论来源：change `align-absorb-condition-if-enemy`；C++ 绝对路径与完整验证链见 `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` §11.9 / §11.10。

**§23.4【待确认 / 残余偏差】第 1 条销项（规则 5，原文保留不删）**：该条「吸附条件：C++ 是 `CFunction::IfEnemy(怪物camp, 英雄camp)`（`SSAI_Hero.cpp:338`）、Java 只以 `ALL_ENEMY` 标记近似」已由 change `align-absorb-condition-if-enemy` 完成第二轮 C++ 全库考古 + 7 例对抗测试并修正，对齐状态与关键落点见下表；**第 2 条（联调环境：Nacos `127.0.0.1:8848` 不可达、真实 `robot-client` 未启动）仍为【待确认】、本轮不销项**（只销「吸附条件敌对判定等价」这一条）。

| 对齐项 | C++ 原件 | 本轮修正后 Java 落点 | 状态 |
|---|---|---|---|
| 吸附目标两层判定（口径 A） | `CSSAI_Hero::AskAbsorbMonster`（`SSAI_Hero.cpp:318-393`）`IfWildNPC()`（:327）+ `IfEnemy`（:338）；`IfWildNPC()` 是 NPC 配置分类 `eNPCCate_WideAnimal`（`SSNPC.h:56-60`）、非阵营判断；`IfEnemy` 为附加敌对校验 | **保留** `camp == ALL_ENEMY` 野怪标记层（近似 `IfWildNPC()`，D7 裁决），在其后**追加** `CampRelationService.isEnemy(target, hero)` 完整复刻两层；**野怪标记未被删除、未被 isEnemy 替换** | ✅ 已对齐（口径 A，7 例对抗测试） |

- **Java 5 处落点（生产）**：`RobotAbsorbAction.java:55-62`、`RobotAbsorbingCondition.java:48-53`、`RobotHasCpForAbsorbCondition.java:44-51`、`RobotMonsterTypeCondition.java:53-60`、`BattleSpecialActionAppService.java:47-54`；两层注释分别引用 `SSAI_Hero.cpp:327` / `:338`。排除 `BattleUnitEventBridgeService.java:306` 的 `shouldCountLastHit`（对应 `SSNPC.cpp:359` LastHit 统计，非吸附条件、无英雄单位，保持不动）。
- **C++ 边界**：`CFunction::IfEnemy`（`FBAll_Const.h:2935-2943`）为「0 / 相同 / 同奇偶不敌对，其余敌对」；`-1 % 2 == -1` ⇒ `IfEnemy(ALL_ENEMY(-1), 英雄 1..6)` 恒 true，C++ 该层对真野怪是恒真冗余层；4 个行为树条件（`SSBTreeAct_Absorb.cpp:14` / `SSBTreeCon_MonsterType.cpp:20` / `SSBTreeCon_HasCpForAbsorb.cpp:17-20` / `SSBTreeCon_Absorbing.cpp:9`）只用 `IfWildNPC()` / `IfAbsorbing()`、**没有** `IfEnemy`，`IfEnemy` 只在服务端 `AskAbsorbMonster`。
- **行为不变结论 / 可观察契约**：现有配置下追加校验对野怪恒真、系统可观察行为不变；但「与英雄敌对却非野怪标记的 CAMP_2 / CAMP_4 / CAMP_6 敌方士兵**仍被野怪标记层拒绝**」是区分口径 A 与「仅以敌对判定替换野怪标记」的可观察契约，已由 `AbsorbTargetEnemyCheckTest`（7 例：`isEnemy` 奇偶边界 + 3 个 Condition 真实 `tick()` 端点）与 delta spec `absorb-monster-target-check` 固化。同步销项于 `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` §11.10 与 `03-C++单位与伤害结算.md` 附录补充。

## 24. 六服入口线程模型对照与全局 actor / 编译期 DI 图收敛（2026-11-16，change `scene-global-actor-and-di-migration`，活动未归档）

> 本节只增不改、不重编号，关联 §2「战斗容器与线程/消息模型」与 §15「战斗状态线程归属与 volatile 对齐」。
> C++ 来源定位统一以只读外部源根 `C:/lastWar/Server_2015021/cpp_lastwar/` 为基准，行号来自 change `design.md`「C++ 线程模型对照」表与 D7.1~D7.4 逐服复核并经本轮 Read/Grep 抽查；下表为可读性省略该统一前缀（与 08 全篇短路径惯例一致），逐条**完整绝对路径**见本轮 `servers/common/details/01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md` §9「源码定位」表。
> 细节沉淀：`servers/common/details/01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md`；主文档追加：`01-C++消息与线程模型.md` §7。

**核心结论**：只有 SceneServer 是 N+1（CPU 核数个 actor、每战斗固定归属一 actor 线程、战斗逻辑零锁）；其余 5 服（gate/login/central/balance/robot）都是单主线程 `while(true){ Update(); Sleep(1); }` 主循环；心跳语义逐服不同（gate 全局 100ms / central 每 tick+`m_BattleTimer` / balance·login·robot 无独立 timer / scene 每战斗 100ms）；网络 I/O 线程是各服共用基础设施、不进业务主循环；`LogServer`/`GSConsole` 是独立进程、Java 侧无对应项。

### 24.1 本轮涉及项对齐状态（已对齐 / 部分对齐 / 未覆盖 三态）

| 项 | C++ 来源定位（绝对路径:行） | Java 承载点 | 对齐程度 |
| --- | --- | --- | --- |
| 六服入口线程模型异构（只有 SceneServer N+1） | `SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:92-110`,`BattleLogicThreadActor.cpp:19-32`; 其余 5 服 `CSKernel_MainThread.cpp:17-71` / `GSKernel_MainThread.cpp:12-47` / `LoginServer.cpp:17-52` / `BalanceServer.cpp:14-48` / `RobotConsole.cpp:33-72` | common `ProcessGlobalActorRuntime`（单虚拟线程+命令队列）+ 各服 `bootstrap/*ProcessGraphEntry` + Dagger 根组件 + 一条全局虚拟线程 | ✅ 已对齐（逐服复核 + 骨架落地） |
| 其余 5 服单主线程 `while(true){Update();Sleep(1);}` | 同上 5 服 `MainLoop()`/`main()` | 各服 `*GlobalActorRuntime`（balance/login 无 tick，对齐无独立 timer） | ✅ 已对齐（骨架） |
| 网络 I/O 线程共用基础设施、不进业务主循环 | `UCore/src/net/linux/connectctrl.cpp:50`,`epollctrl.cpp:81`,`UCore/src/net/win/connectctrl.cpp:86`,`iocpctrl.cpp:55`; `ELogging/ELogging/Logging.cpp:198`; `Share/DbgLib/DebugFx.cpp:81` | Netty boss/worker + 每连接虚拟线程（`ServerSession`）只拆帧，业务状态只归全局/owner 线程 | ✅ 已对齐 |
| `ProcessGlobalActorRuntime` 逐服可配 tick/心跳节拍（D7.3 判定 2） | 逐服心跳差异见下行 | common 8.2c-1 三件套（`ProcessGlobalActorRuntime`+`ProcessGlobalInbox`+`ProcessGlobalCommand`），`tickIntervalMillis`+`LongConsumer` 成对 | ✅ 已对齐 |
| 心跳语义逐服配节拍 | gate `GSKernel_MainThread.cpp:12-47`(`tHeartPack=100`); central `CSKernel_MainThread.cpp:40-70`; scene `BattleLogicThreadActor.cpp:14-16`; robot `RobotMgr.cpp:191-199` | gate 100ms tick / robot 50ms tick / central 50ms 基线 tick+定时注册表 / scene 每战斗 100ms 心跳保留在 `BattleActorRuntime` | ⚠️ 部分对齐（gate 四项 `OnHeartBeat` 语义、robot 三类执行器收敛顺延 follow-up；central 100ms 匹配节拍偏差另开 change） |
| 编译期 DI 图接管业务对象、Spring Boot 仅启动壳（D4） | 无 C++ 直接对应（C++ 无 DI 容器，业务状态由主线程/actor 直接持有） | 各服 `*RootComponent`+`*SingletonModule`+`*ProcessSingletonSeed`；`SpringBridgeModule` 删除；壳保留配置/Nacos/数据源 | ⚠️ 部分对齐（批次 8 / 8.2d 系列父项按裁定保持未勾选，common 死代码与 `TcpSession*` 契约另开 change，9.2 部分验收口径未验证、归档未执行） |
| scene「每场战斗一个 `BattleActorRuntime`」vs C++「N actor 承载多场战斗」 | `SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:92-110`,`BattleLogicThreadActor.cpp:19-32` | `BattleActorRuntime`（每战斗一虚拟线程，50ms tick + 100ms 心跳） | ❌ 未覆盖（**有意差异**：D7.3 判定 4、批次 8.2c-7，SHALL NOT 记为「已完整对齐」） |
| `LogServer` 独立进程 / `ELogging` 日志 actor / `GateServer/GSConsole` 独立进程 | `ELogging/ELogging/Logging.cpp:198`; `GateServer/GSConsole/main.cpp:13` | Java 9 个模块无对应项 | ❌ 未覆盖（范围外，仅登记，D7.3 判定 5） |
| 死代码不移植（A6） | `GSKernel_UIThread.cpp`（全注释）、`SDKAsynHandler.cpp:780`（注释死代码）、`RobotMgr_NetThread.cpp`（零线程）、`SSWorkThreadMgr.cpp:78`（`ThreadNum` 死配置）、`async.cpp`（vendored Redis） | 均未移植 | ✅ 已对齐（按 A6 不照抄 C++ 无调用点死代码） |

> 表中 C++ 路径省略统一前缀 `C:/lastWar/Server_2015021/cpp_lastwar/`；完整绝对路径逐条见 `servers/common/details/01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md` §9。

### 24.2 【待确认】（规则 5，不写成确定结论）

- **central 匹配节拍 10 倍偏差**：C++ `c_matcherDelay=100`（`CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604`）vs Java 1000/2000ms `processMatching`；design.md 8.2c-6 裁定①「属 C++ 语义修正、牵动 `match-ai-fill-wait` 时序，另开 change 对抗验证，SHALL NOT 在本 change 内对齐」⇒ 偏差性质与取值【待确认】，本 change 只换调度来源、保持触发间隔语义。
- **`AsyncPersistenceManager` 10 条 JDBC 消费循环与 C++ 每用户 `CheckDbSaveTimer`（`CSUserMgr.cpp:157`）是否等价需对抗验证**（裁定②）【待确认】；`ProfileReport`（5000ms，`CSKernel.cpp:185`）等主线程 timer 的 Java 覆盖度未给全量对照【待确认】。
- **顺延项**：gate 四项 `OnHeartBeat` 语义（`CheckCSConnect`/`CheckSSConnect`/`ChechUserToken`/`ReportGsInfo`）、robot 三类执行器收敛登记 Workflow follow-up 顺延后续子批，本轮只建带 tick 骨架【待确认 / 顺延】。
- **另开 change 项**：`SDKConnector` 全库零生产调用点（login 死代码）、`BattleManager.asyncGuardTask`/`ASYNC_GUARD_INTERVAL_MILLIS` 死字段、common 25 类疑似死代码、`TcpSession*` 契约补全【待确认 / 另开 change】。
- **死配置/死代码判定**：`ThreadNum` 死配置与 `GSKernel_UIThread.cpp`/`RobotMgr_NetThread.cpp` 死代码沿用 design.md D7.1 复核结论，本轮未逐文件独立全量复跑【待确认】。
- **change 自身未收口**：批次 8 / 8.2d 系列父项未勾选、9.2 部分验收口径未验证、归档未执行 ⇒ 整体标「⚠️ 部分对齐 / 待归档」，SHALL NOT 写成「已完整对齐」【待确认】。

### 24.3 越界发现（本轮仅报告，未动手改）

- **行号口径漂移**：既有 `details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md` §2/§4.1/§10.1 记 `SSWorkThreadMgr.cpp` 的 `Start():88` / `Update():241`、`GetMiniLoadActor():16`；本轮实测（design.md D7.1）为 `Start():92-110` / `Update():281-295` / `GetMiniLoadActor():19-32`。同一批函数两套行号，疑 `cpp_lastwar` 原件在两次考古间被插入注释/内容（`RobotConsole.cpp:26-29` 的中文注释直接引用「见 design D7」可佐证），原因未对抗验证。按只增不改不动既有文档，建议另开 change 核对后行内标注。【待确认】
- 其余模块（消息路由、战斗结束、AOI、技能等）不在本轮主题范围，未做检查。

---

## 25. 服务器间心跳 handler 归服与 SS ping 新鲜选路判据（openspec change `align-cpp-heartbeat-handler-ownership`）

> 本节只增不改、不重编号（承接 §24 之后新增 §25）。两批实施完成、全量回归通过，归档由主 agent 单点执行。
> C++ 行号为本轮对只读外部源根 `C:/lastWar/Server_2015021/cpp_lastwar/` 的 Read / `grep -n` 实测，
> 与 §17、§24 等既有条目的行号体系分别对应不同考古批次，引用时以本节标注为准。
> 细节沉淀：`servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` §12（含【待确认】与越界发现）、
> 索引 `details/00-索引与写作约定.md`「02 - Battle主循环」章节、主文档 `01-C++消息与线程模型.md` §8。

### 25.1 本轮涉及项对齐状态

| 项 | C++ 来源定位（实测） | Java 承载点 | 对齐程度 |
|---|---|---|---|
| 三个服务器间心跳入站 handler 的**模块归属** | C++ 心跳收发分散在各服自己目录：central `CSKernel_MainThread.cpp:146`/`:243`、gate `GSKernel_MainThread.cpp:127`/`:142`、scene `SSWorkThreadMgr.cpp:30-32`；`Share/` 与 `UCore/` 零心跳逻辑，公共的只有 `ThirdFunc/ProtoFile` 协议定义与 `ELogging/ELogging/Timer.h:15` 定时器 typedef | `GsToCsHeartbeatHandler` / `SsToCsHeartbeatHandler` 迁 `central-server/.../handler/`、`GsToSsHeartbeatHandler` 迁 `scene-server/.../handler/`；各服 `CentralHandlerConfiguration`(+2 @Bean) / `SceneHandlerConfiguration`(+1 @Bean) 显式清单；删 common `CommonHandlerModule`/`CommonHandlerComponent`/`CommonHandlerComponentTest`，`AllInOneImportConfiguration` 清单 64→61。common 保留 proto、`ServerConnectionManager`(发送侧)、`HeartbeatTime`、两个 Deserializer 配置 | ✅ 已对齐（分层形态与 C++ 一致） |
| SS→CS 心跳刷新该 SS 实例的**最后 ping 时间** | `OnMsgFromSS_AskPing`（`CSKernel_MainThread.cpp:146-159`）`:156 ResetPing()` → `CSSSInfo.cpp:58-60 `m_tLastPingMilSec = GetUTCMiliSecond()`；注册初值 `Net/SceneSession.cpp:120` | `SceneServerRegistry.Entry.lastPingTimeMillis`、`register()` 初始化为当前时间（登记即新鲜）、新增 `touchPing(int ssid)`；`SsToCsHeartbeatHandler` 用 `SceneServerIdentity.readSsid(ctx.channel())` 取 ssid 后 `touchPing` | ✅ 已对齐 |
| GS→CS 同值 8193 **不刷新** SS 新鲜时间 | `OnMsgFromGS_AskPing`（`CSKernel_MainThread.cpp:243-257`）只回 `CSToGS::AskPing`、不更新任何 ping 时间；与 SS 侧按来源分表注册（`CSKernel.cpp:178`/`:183`） | `GsToCsHeartbeatHandler` 与 `SsToCsHeartbeatHandler` 同为 8193、按 `peer=GS`/`peer=SS` 分表共存，只有 SS 侧回调 `touchPing` | ✅ 已对齐 |
| 建战**选路跳过假死实例** | `GetMiniBattleNumSS()`（`CSKernel_MainThread.cpp:298-334`）`:316 if (m_tLastPingMilSec + c_tSSPingCSCDTick * 2 < curTime) continue;`——选路时过滤，不是定时剔除；取连接路径不受影响 | `SceneServerRegistry.selectLeastLoadedSsid()` 在取最小 `battleNum` 前按新鲜阈值过滤；`findChannel()` / `isUsable()` 不变；全部不新鲜返回「无可用实例」、不退回队首 | ✅ 已对齐 |
| **新鲜阈值 = 心跳周期两倍** | `c_tSSPingCSCDTick = 1000*10`（`FBAll_Const.h:40`）×2 = **20s**（常量注释「20秒…不分配战斗」） | `SS_PING_STALE_THRESHOLD_MILLIS = 60_000L`（`SceneServerRegistry.java:31`）；Java 心跳周期 **30s**（`ServerConnectionManager.java:697 scheduleAtFixedRate(this::heartbeatTick, 5, 30, TimeUnit.SECONDS)`） | ✅ 已对齐（**沿用两倍周期形态、数值调足 60s；照抄 20s 会使两次心跳间所有 SS 被误判假死、选路永远失败**） |
| 回归用例 | — | `SceneServerRegistryTest` +5 例、`CentralHeartbeatHandlersTest` +2 例 | ✅ 已对齐 |

### 25.2 【待确认】（规则 5，不写成确定结论）

- **C++ `SSToGS::AskPingRet`(24577) 全库无构造点**：仅命中解析／注册／定义侧
  （`GSKernel_MainThread_SSMsgHandler.cpp:54`、`GSKernel.cpp:105-106`、`ThirdFunc/ProtoFile/SSToGS.proto:6`），
  GS→SS 链路的 Scene 侧应答实现存疑；本 change 未补齐该链路，仅记录，建议另开 change 对抗验证。
- **心跳回包 `time` 字段**：C++ `CSKernel_MainThread.cpp:155` 回显请求里的 time，Java
  `SsToCsHeartbeatHandler.java:50` 用 `System.currentTimeMillis()`；属既有偏差，本 change 未扩范围修改
  （`design.md` Non-Goals 已登记），建议后续另开 change。

### 25.3 越界发现（本轮仅报告，未动手改）

- 既往 change `2026-10-25-align-server-to-server-heartbeat-with-cpp/design.md` 引用的 C++ 行号与实测有偏差
  （`OnMsgFromGS_AskPing()` 记 `CSKernel_MainThread.cpp:198-206`、实测 `:243`；`CSKernel.cpp:165`
  实测 `:177-178`），本轮文档以实测为准。
- `details/02-...选路与归属绑定.md` §5.1/§9 所记 `:245-273` / `:115-126` 与本轮实测 `:298-334` / `:146-159`
  为两套行号（与 §24.3 登记的 `SSWorkThreadMgr.cpp` 漂移同类），按只增不改不动旧文，留另开 change 核对。

---

## 26. 后续核对结论（2026-11-17）

> 本节为文末「后续核对结论」追加小节，遵守只增不覆盖：**§25.2【待确认】原文保留、不删、不改写**，
> §25.1 对齐表既有行一律不动。本轮（openspec change `align-cpp-heartbeat-ack-and-pong-time-facts`，
> 用户裁定「只做登记更正、不动 Java 代码」）对只读原件 `C:/lastWar/Server_2015021/cpp_lastwar/` 做全库实证，
> 把 §25.2 两点升级为确定结论、并推翻 2026-10-25 归档 change 的考古结论。完整证据链见该 change `design.md`
> 及 `servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` §13；**以本轮实测为准**。

### 26.1 §25.1 澄清（纠正上一轮口头报告）

- **§25.1 对齐表里没有「GS→SS 应答」这一行**。该表 6 行分别是：三个服务器间心跳入站 handler 的
  **模块归属**、SS→CS 刷新 ping 时间、GS→CS 不刷新、选路跳过假死实例、新鲜阈值两倍周期、回归用例。
  **没有任何一行把「GS→SS 应答 / `SSToGS::AskPingRet`(24577)」记为已对齐。**
- 其中「三个服务器间心跳入站 handler 的模块归属」一行标为「已对齐」（分层形态：handler 归服、
  common 只留 proto + 发送侧），**该结论仍成立**，本轮不推翻、不改该行。
- **上一轮口头报告说「§25.1 把 GS→SS 标为已对齐」不准确**，本次一并如实登记，以免后续据此误改表格。

### 26.2 §25.2 第 1 点已确证：C++ GS→SS 无应答，Java 应答登记为「刻意差异」

**确定结论**：C++ 的 GS→SS 心跳**没有应答**——Gate 单向发 `GSToSS::AskPing`(16385)、
Scene 静默吞掉、无任何回包构造；`SSToGS::AskPingRet`(24577) 是未接线的预留协议（全库构造点 0 处）。
§25.2 原写「Scene 侧应答实现存疑」现确定为「C++ 根本不应答」。

> 下表「实测位置」均为只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/` + 所列相对路径。

| 环节 | 实测位置 | 事实 |
|---|---|---|
| Gate 发 ping | `GateServer/GSKernel/GSKernel_MainThread.cpp:142-167` `CheckSSConnect()` | 每 160s（`CommonCPlus/Include/FBAll_Const.h:39` `c_tDefaultPingCDTick=1000*160`）发 16385 |
| Scene 分发表 | `SceneServer/SSBattleMgr/Net/GateSession.cpp:10-15` | 只注册 16386，其余走 `SetUnKnownMsgHandle(Msg_Handle_Dispath)` |
| Scene 兜底 | 同文件 `:65-77` | 仅 16387 转发，16385 直接 `return true` 吞掉，无回包构造 |
| 枚举 | `ThirdFunc/ProtoFile/GSToSS.proto:5-10` | 16384 / 16385 / 16386 / 16387 / 17000 |
| 应答消息 | `ThirdFunc/ProtoFile/SSToGS.proto:6,12` | 定义 24577 + `message AskPingRet`，全库构造点 0 处；只在 `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:54` 解析、`GSKernel.cpp:105-106` 注册 |
| Gate 收尾 | `GSKernel_MainThread_SSMsgHandler.cpp:47-66` | 只算 `tTickSpan` 打日志，不调 `ResetPing()` |
| `ResetPing()` | 全库 | 只在 `CentralServer/CSBattleMgr/CSSSInfo.cpp:58`（SS→CS）；Gate 侧零调用，`GSKernel.h:164 ResetHeartBeatChange` 仅声明 |
| Gate 状态 | `GSKernel_MainThread.cpp:155,161`、`Net/M2CSession.cpp:109`、`Net/M2SSession.cpp:56` | `m_tPingTickCounter` 只做节流 / 连接建立清零，不因 pong 重置 |
| 运行实证 | `Document/knowledge-base/27-SS连接链路深潜.md:119` | 2026-10-07 日志 `SILENT_DROP msgid=16385` |

**对齐状态登记（刻意差异，非「已对齐」）**：

| 项 | C++（只读原件） | Java | 对齐程度 |
|---|---|---|---|
| GS→SS 心跳应答 | 无（Gate 发、Scene 静默丢弃；24577 未接线） | `scene-server/.../handler/GsToSsHeartbeatHandler.java` 回 24577；`common/.../ServerConnectionManager.java:798-808` 解析后 `connectionStatus.set(true)` | **刻意差异**：为 Java 自有 `connectionStatus` / `ConnectionFsm` 健康判定而造，C++ 无对应实现，**SHALL NOT 记为「已对齐」** |

### 26.3 §25.2 第 2 点已确证并扩面（回包 time）

> 下表 C++「实测位置」均为只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/` + 所列相对路径。

C++ 请求侧 `set_time(GetMiliSecond())`、应答侧**回显请求 time**
（`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155` / `:252`、`SceneServer/SSBattleMgr/SSUser.cpp:53`、
`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111`），接收方用 `now - pong.time()` 算完整 RTT
（`GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、
`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53`）。
Java 请求侧正确（`common/.../ServerConnectionManager.java:752-772` 三分支 `.setTime(now)`），
**但 4 处应答全用 `System.currentTimeMillis()`**（§25.2 只记了 `SsToCsHeartbeatHandler.java:50` 一处，本轮确证为 4 处）。
Java 接收侧 `ServerConnectionManager.java:790-813` 把 time 存进 `remoteTime` 只用于 debug 日志，
健康判定只看 `connectionStatus.set(true)`（`:805-808`）、**不计算 RTT** ⇒ **当前无功能影响**。
同仓库正确对照：`gate-server/.../AskPingSSHandler.java:58` `.setTime(askPingSS.getTime())` 回显，
`AskPingSSHandlerTest` 断言「time 必须回显请求中的 time」。

**登记为「刻意差异 / 当前无害的既有偏差」**：debug 日志 `time=` 语义已错；将来补 RTT 监控，
按 C++ 公式 `now - pong.time` 只会得到「应答→接收」单向延迟（≈0）而非 RTT。
**本 change 按用户裁定不修。**

### 26.4 【待改文件清单】（回包 time，4 处；本轮仅登记，未改码）

| # | 文件 | 应改为 |
|---|---|---|
| 1 | `central-server/.../GsToCsHeartbeatHandler.java:44` | `.setTime(remoteTime)` |
| 2 | `central-server/.../SsToCsHeartbeatHandler.java:50` | `.setTime(remoteTime)` |
| 3 | `scene-server/.../GsToSsHeartbeatHandler.java:44` | `.setTime(remoteTime)` |
| 4 | `common/.../connection/ServerConnectionManager.java:820` | `.setTime(remoteTime)` |

> 三个 handler 里 `remoteTime` 变量现成（`HeartbeatTime.extract(...)` 已取出请求 time、却只喂 `LOGGER.debug`）；
> 改 `.setTime(remoteTime)` 即可，清单供后续单独 change 直接取用。

### 26.5 交叉引用与生效口径

- 归档 change `openspec/changes/archive/2026-10-25-align-server-to-server-heartbeat-with-cpp/`
  的 `design.md:10-12,50,79` 与 `proposal.md` 结论有误（「Scene 回 24577；Gate 收尾并 `ResetPing()`」），
  **以本轮实测为准**；主 spec `openspec/specs/server-to-server-heartbeat/spec.md:8,13` 的
  「消息与回包 SHALL 与 C++ 一致」随之失效（由本 change 的 spec delta 订正，不在本文改动范围）。
- **SHALL NOT 改写归档 change 的任何文件**（历史记录保留原貌）。
- 配套登记：`servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` §13、
  `details/00-索引与写作约定.md`「02 - Battle主循环」章节、`01-C++消息与线程模型.md` §8 末。

## 27. 后续实施结论（2026-11-17）：§26.4 四处已修正

> 本节为文末「后续实施结论」追加小节，遵守只增不覆盖：**§26.4【待改文件清单】原文保留、不删、不改写**
> （含 §26.3「本 change 按用户裁定不修」的历史口径）。
> 依据 §26.4 / `servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` §13.4 的 4 处清单，
> openspec change `align-cpp-heartbeat-pong-time-echo` 已实施完成、全量回归通过并提交第一批代码（commit `6758dd31`）。
> 本节与 `02-...选路与归属绑定.md` §14 逐条对应，可互为参照；后续以 §27 为准。

### 27.1 状态升级：「回包 time 偏差」已修正（字段语义已对齐 C++）

§26.3 把「回包 time 偏差」登记为**「刻意差异 / 当前无害的既有偏差」**、§26.4 登记为【待改文件清单】。
本轮 4 处 Java 应答全部改为回显请求 `time` 后，该偏差**升级标注为「已修正（字段语义已对齐 C++）」**：
`time` 现为「请求发起时刻」的回显字段，与 C++ 一致。§26.3 / §26.4 原文按只增不改保留（历史快照），
**生效口径以本节 §27 为准**；「刻意差异」仅保留 §26.2 的 GS→SS 无应答链路（本轮未动）。

### 27.2 四处改动逐条（新行号，本轮实测）

| # | 文件（新行号） | 改法 | 备注 |
|---|---|---|---|
| 1 | `central-server/src/main/java/.../centralserver/handler/GsToCsHeartbeatHandler.java:44` | `.setTime(System.currentTimeMillis())` → `.setTime(remoteTime)` | `remoteTime` 在 `:39` 由 `HeartbeatTime.extract(...)` 取出，此前只喂 `LOGGER.debug` |
| 2 | `central-server/src/main/java/.../centralserver/handler/SsToCsHeartbeatHandler.java:50` | 同上 | `remoteTime` 在 `:45`；`touchPing` 逻辑未动 |
| 3 | `scene-server/src/main/java/.../sceneserver/handler/GsToSsHeartbeatHandler.java:44` | 同上 | `remoteTime` 在 `:39` |
| 4 | `common/src/main/java/.../common/connection/ServerConnectionManager.java:815-830` `handleHeartbeatRequest` | `:818` 新增 `long remoteTime = ping.hasTime() ? ping.getTime() : 0L;`；`:821` 回包改 `.setTime(remoteTime)`；日志 `:826-827` 复用该变量 | 见 27.3 订正 |

### 27.3 §26.4 第 4 格措辞订正（重要）

§26.4 / §13.4 清单第 4 格写「应改为 `.setTime(remoteTime)`」**不准确**：该处改动前**并没有 `remoteTime` 变量**
（清单下「三个 handler 里 `remoteTime` 变量现成」只覆盖前 3 格，不适用第 4 格）。实际改法是：
从 `ping` **提取** `ping.getTime()` 为新的局部变量 `remoteTime`（带 `hasTime()` 缺省 `0L`），
再让回包与 debug 日志都复用它（改动前回包取 `System.currentTimeMillis()`、日志内联 `ping.hasTime() ? ping.getTime() : 0L`）。
即「回显 `ping.getTime()` 并提取为局部变量」，而非「把现成的 `remoteTime` 填进去」。清单原文按只增不改保留，以本节为准。

### 27.4 排除项（未改，属预期）

全库 `grep -rn "setTime(System.currentTimeMillis())" --include=*.java .` 原有 **5 处**；第 5 处
`central-server/src/main/java/.../centralserver/handler/SsAskRegisteHandler.java:68`
是 `CSToSS.AskRegisteRet` 注册应答的 `curtime`（注册时刻），**不是心跳回包、不在 §13.4 / §26.4 清单内、本轮未改**。
修正后该模式全库只剩这一处，属预期，SHALL NOT 一并改动。

### 27.5 C++ 原件定位（只读，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 环节 | 位置 |
|---|---|
| 应答回显请求 time | `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`（SS→CS）、`:252`（GS→CS）、`SceneServer/SSBattleMgr/SSUser.cpp:53`、`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111` |
| 接收方算完整 RTT | `GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53`（均为 `now - pong.time()`） |

即 `time` 是「请求发起时刻」的回显字段，不是应答时刻；完整证据链见 §26.3 与 `02-...选路与归属绑定.md` §13.3 / §14.5。

### 27.6 边界 / Non-Goals

- **不补 RTT 计算**：C++ 接收方按 `now - pong.time()` 算完整 RTT；Java 接收侧
  `common/.../ServerConnectionManager.java:790-813` `handleHeartbeatResponse` 仍只把 `time`（`remoteTime`）
  用于 `LOGGER.debug`（`:809`），健康判定只看 `connectionStatus.set(true)`（`:805-808`）。
  本轮只恢复字段语义、为将来补 RTT 铺路，**不新增 C++ 之外的监控行为**。
- **不改 GS→SS 应答链路**：仍为 §26.2 登记的刻意差异，本轮只改其回包 `time` 字段值，不改链路归属。
- **不改心跳周期 30s、不改 msgId / 消息类型 / 线格式**；`touchPing` / 60s 新鲜判据不受影响。

### 27.7 回归证据

- **4 个语义锁定测试**（断言回包 `time` == 请求 `time` 且 msgId / 消息类型不变）：
  `CentralHeartbeatHandlersTest#scenario3_1_gsToCsPongEchoesRequestTime`、
  `#scenario3_1_ssToCsPongEchoesRequestTime`、
  `SceneHeartbeatHandlersTest#scenario3_1_gsToSsPongEchoesRequestTime`、
  `ServerHeartbeatHandlersTest#scenario3_2_fallbackPongEchoesRequestTime`。
- **真红验证**：4 处临时改回 `System.currentTimeMillis()` 时分模块跑，4 个 `scenario3_*` 用例全部 FAIL
  （expected 请求 time、实际为系统时间戳），其余用例仍全绿；恢复后 15 例全绿。
- **定向 15 例全绿**；**全量 `mvn test` BUILD SUCCESS**（common 93 / scene-server 1135 / gate-server 18 /
  login-server 14 / central-server 172 / balance-server 14 / robot-client 18，0 Failures / 0 Errors）；
  `mvn clean install -DskipTests` BUILD SUCCESS。
- **spec delta**：`openspec/changes/align-cpp-heartbeat-pong-time-echo/specs/server-to-server-heartbeat/spec.md`
  的 ADDED Requirements「回包 time 字段 SHALL 回显请求里的 time」+ Scenario 3.1 / 3.2
  （主 spec 由主 agent 归档时同步，本文不改 spec）。

### 27.8 交叉引用与生效口径

- 本 change：`openspec/changes/align-cpp-heartbeat-pong-time-echo/`（已实施、commit `6758dd31`）；
  delta spec 归档与主 spec 同步由主 agent 单点执行，本文不涉。
- 同步登记：`servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md` 文末 **§14**、
  `details/00-索引与写作约定.md`「02 - Battle主循环」章节 2026-11-17 追加条目、
  `01-C++消息与线程模型.md` §8 末追加指向。
- **SHALL NOT 改写归档 change 的任何文件**（历史记录保留原貌）；§26.4 / §13.4【待改文件清单】原文保留，
  §26.3「当前无害的既有偏差」等历史评估不删，以 §27 / §14 的「后续实施结论」为生效口径。

## 28. 零同步原语对齐状态（2026-11-18，CI 门禁化）

### 28.1 对齐状态

- **battle 逻辑层零锁零并发容器：已对齐且已硬化为 CI 门禁**。C++ 每场战斗固定归属一个 actor 线程、
  battle 逻辑层零同步原语（见 §6 与 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md §10`）；Java 侧运行态
  一律普通 `Map` / `List` / `long` 字段，不加锁、不用并发容器、不用 `volatile` / `Atomic*`。
- **本轮无新的 C++ 考古结论**：本小节只登记既有 §10 结论的硬化落点，§6 / §10 原文不改、仍是权威。
- 交叉引用 change：`openspec/changes/enforce-rules-ci-and-pojo-purity/`（三批已完成、全量回归通过）。

### 28.2 22 项 §10.3 白名单的五类分组（运行态唯一的跨线程边界例外）

> 下列 22 项为 `scripts/ci/check_thread_ownership_no_lock.py` 的 `ALLOWED` 逐文件白名单（对应 §10.3 保留清单），
> 由脚本扫描 scene-server 主源码强制校验；命中违规 API 且不在白名单即 FAIL，白名单失活报 STALE。

1. **框架 command 通道 / 生命周期**：`BattleActorRuntime`、`BattleInbox`、`BattleThreadContext`。
2. **进程级注册表**：`BattleSessionRegistry`、`UserNetRegistry`、`gs/GateServerManager`。
3. **战斗内唯一 ID 序列**：`BattleRuntimeContext`、`SightSystem`（缺口 2 收口为 command 通道后
   再评估降级为普通 `long`，§10.3）。
4. **进程级配置表**：`config/*ConfigManager`、`PassiveSkillConfigManager`、`RobotAiConfigManager`。
5. **static 全局 / 单例服务**：`RobotSkillMemory`、`SceneCfgSyncService`、`DamageCalculator`。

### 28.3 落点与生效口径

- 成文规则：`.codebuddy/rules/线程归属与零额外加锁规则.md`（违规 API 清单、逐文件白名单、
  不扩白名单纪律、stale 销项）。
- CI 门禁：`scripts/ci/check_thread_ownership_no_lock.py`，接入 `scripts/ci/check_all.py` 第 3 步。
- 权威依据：`docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md §10`（10.2 / 10.3 / 10.4）、
  `01-C++消息与线程模型.md §6`；C++ 原件只读 `C:/lastWar/Server_2015021/cpp_lastwar/`。
- **SHALL NOT 扩白名单**：新增越界写入走 command 通道收口（§10.4）；delta spec 归档与
  主 spec 同步由主 agent 单点执行，本文不涉。

## 29. 被动技能射程类型（eRangeType）挂载前过滤对齐（2026-11-24，change `port-passive-skill-range-type-filter`，已实施、活动待归档）

> 兑现 §12.3(:952-954) 与 :1621 的旧待办：`SPassiveSkillCfg.rangeType（offset 28，eRangeType）`
> 「C++ 有使用点、Java 未实现，需另开 change / SS 侧至今未读」。本轮补齐 SS 侧承接 + 挂载前过滤。
> C++ 过滤条件行号按 2026-11-24 全库实测为 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp:117-118`，
> 早期文档写的 `:111-112` 已订正；旧【待确认】按只增不改保留原文，以本节为生效口径。

### 29.1 本轮涉及项对齐状态

| 项 | C++ 事实 | Java 落点 | 状态 |
| --- | --- | --- | --- |
| eRangeType 承接 | `SSPassiveSkilllCfg.eRangeType`，`EPassiveRangeType{All=0,Near=1,Range=2}`（`FBAll_Const.h:2545-2548`，注释 :2560）；`SPassiveSkillCfg.rangeType`（offset 28，XML 键 `eEffectiveAttackWay`）已随 msgpack 下发 | `PassiveSkillRangeType` 枚举（ALL/NEAR/RANGE，`implements InBattlePojo`）；`PassiveSkillConfig.rangeType`（默认 0）；`PassiveSkillConfigManager.toPassiveSkillConfig:214` 承接 `src.rangeType` | ✅ 已对齐（不改 proto / 共享 POJO / `ConfigPayloadCodec`） |
| 挂载前过滤 | `CSSPassiveSkillMgr::AddPassiveSkill`（`SSPassiveSkillMgr.cpp:109-137`）在 `CreatePassiveSkill`(:111) 之后、注册触发索引(:131) / `OnAdd`(:134) 之前按 `:117-118` 原式双条件 `return eNormal`；生产调用点 `SSSkillEffect_Buf.cpp:169`；触发阶段 `CSSPassiveSkill::Trigger` / `SSPassitiveEffect*` 零同类过滤 | `PassiveSkillManager.addPassiveSkill:95-141` 在 `createPassiveSkillInstance` / 注册 `ownerTriggerIndex` / `onAdd` 之前过滤；`isRangeTypeAllowed:330-341` 按原式双条件（非法 rangeType 如 3 放行）；拒绝返回 0 + debug（passiveSkillId/rangeType/ownerAttackWay） | ✅ 已对齐（时机与 C++ 一致） |
| attackWay 首例消费 | `GetAttackWay()`：基类 `EAttackWay_Building(0)`（`SSGameUnit.h:162-165`）；英雄 override 返回 `m_cpsHeroCfg->eAttackWay`（`SSHero.h:517-520`）；NPC override 被注释（`SSNPC.h:199`）⇒ 0 是确知 Building；`EAttackWay{Building=0,Near=1,Range=2}`（`FBAll_Const.h:2066-2069`） | `UnitConfig.attackWay`（`UnitConfig.java:50`，`UnitConfigManager.java:473/:561` 从 Hero/NPC 配置解析填充）此前零消费点，本轮 `resolveOwnerAttackWay:311-324` 首例；经 `configLookup.getUnitConfig()`（`BattleConfigLookup.java:19` / `BattleSession.java:522`）取 `UnitConfigManager`，构造器已持有、无需新增注入 | ✅ 已对齐（首例） |

### 29.2 严格 C++ 口径（用户 2026-11-24 裁定；全库实证确定结论，无【待确认】）

- **attackWay=0 是确知值而非「未下发」**：对 NEAR/RANGE 被动一律拒绝；Java SHALL NOT 把 0 当作未知而放行（早期 spec/design 在此点自相矛盾，已订正）。
- **唯一兜底是「配置入口 / 单位配置取不到」**（`configLookup==null`、`getUnitConfig()==null`、`getConfig(owner)==null`）——C++ `pTarget->GetAttackWay()` 恒有值，这是 Java 特有兜底而非 C++ 语义放宽。
- **哨兵 `ATTACK_WAY_UNKNOWN=-1` SHALL NOT 取 0**（0 是合法 `EAttackWay_Building`；真红验证实证：取 0 会把 Building 误判为「未知」而放行）。
- **实现按 C++ 原式双条件书写**，SHALL NOT 简化为 `rangeType!=0 && attackWay!=rangeType`（仅当 rangeType ∈ {0,1,2} 等价），使非法 rangeType（如 3）按 C++ 一样放行。
- 回归 `PassiveSkillRangeTypeFilterTest`（S1 配置承接 / S2 过滤分支含 attackWay=0 拒绝 / S3 配置缺失兜底不抛异常 / S4 拒绝日志三字段与过滤时机）。

### 29.3 交叉引用与生效口径

- 细节沉淀：`details/05.4.1-被动技能-射程类型过滤与挂载前门禁.md`；索引 `details/00-索引与写作约定.md`「05 - 技能系统」章节；主文档 `05-C++技能与效果系统.md` §9。
- §12.3(:952-954) 与 :1621 的旧 `rangeType` 登记按只增不改保留原文，本节为生效口径（该待办已兑现、行号已订正）。
- delta spec 归档与主 spec 同步由主 agent 单点执行，本文不涉。

## 30. battleId 单点发号与 CS↔SS 对账 change 收尾对齐（2026-11-25，change `port-cpp-battle-id-single-source`）

> 本节为**收尾回写**：openspec 活动 change `port-cpp-battle-id-single-source` 的代码阶段 1-5 组已全部落地，
> 本轮 2026-11-25 只做「产物订正 + 全量回归 + 文档回写 + 归档」，**无新增 Java 改动**。
> 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
> 上文 §2.1（54-66 行）与 §16 的既有原文**一律只增不改、保留原文**，本节只做勘误说明。

### 30.1 对齐状态表（2026-11-25 生效口径）

| 关注点 | C++ 原件（绝对路径 + 实测行号） | Java 落点（2026-11-25 实测） | 状态 |
|---|---|---|---|
| battleId 单点发号 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.h:41` `GenerateBattleID() = ++m_un64MaxBattleID`，初值 0 见 `CSBattleMgr.cpp:21`，首个 = 1；三建战入口共用 | `CentralBattleConfiguration.java:25-26` 显式工厂 + `BattleIdGenerator.java`（`AtomicLong(0)` / `next()` / `raiseTo()` / `current()`）；`BattleManager.java:84` 与 `MatchmakingService.java:500` 共用 | ✅ 已对齐 |
| SS 只消费、不产号 | `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:26`、`:38-40/46-52` | SS 侧无发号器；`EnhancedBattleSessionManager.java:41` 已是 `globalActor`，`BATTLE_ID_GENERATOR` / `updateAndGet` 全库零命中 | ✅ 已对齐 |
| 8229 `SyncAllBattleInfo` 上报 | `SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:17-36`（`playbattle` 只进行中、`maxbattleid` 取见过最大值）；`SSBattleMgr.cpp:121-122`（重）连触发一次，SHALL NOT 周期重发 | `BattleSyncAllBattleInfoService.reportToCentral()`（`IN_PROGRESS` 过滤 + 全部战斗最大值 + `trySendMsg(CENTRAL_SERVER, 8229, payload)`）；`SceneServerConnector.java:61` 挂建链 / 重连回调 | ✅ 已对齐 |
| CS 侧 8229 消费 / 续号 / 孤儿清理 | `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:42-45` 续号、`:31-40` `OnFinish(NULL)` + `erase` + `delete`（**不**触发结算） | `CentralRuntimeBootstrap.java:242` 显式装配 8229 handler；`CentralServerDeserializerConfig` 注册 8229 → `SSToCS.SyncAllBattleInfo`（复用 `common/.../SSToCS.proto:257`，**不改 proto**）；`BattleReconciliationService.java:44` `raiseTo` + 差集孤儿清理；归档 change `align-cpp-reconcile-ss-ownership` 补 `GetSSID()` 归属过滤 | ✅ 已对齐 |
| 拒绝未知 battleId | `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:84` 直接 `break` 丢弃 | `BattleService.java:165-177` `findBattleForEnter(...)` 返回 null + warn（生产调用点 `BattleEntryAppService.java:71`）；`EnhancedBattleSessionManager.java:478-485` `submitBattleMessage(...)` warn + `return false` | ✅ 已对齐 |
| 删两处 C++ 没有的兜底占位建战 | C++ 无此物 | 原 `ensureBattleForEnter` / 占位 session 创建已删；`BattleServiceEnterBattleMissingTest` 已补 | ✅ 已对齐（已归档 change 完成） |
| 死字段不移植 | `SceneServer/SSBattleMgr/SSBattleMgr.cpp:25` `m_un64MaxBattleID(1)` C++ 死字段 | Java 侧无对应物 | ✅ 已对齐（SHALL NOT 照抄） |

### 30.2 去 Spring Boot 口径勘误

- 生效口径：`BattleIdGenerator` 由 `CentralBattleConfiguration.battleIdGenerator()` **显式工厂构造**、
  **编译期 DI 图持有进程级单例**（`new BattleIdGenerator()`）；**SHALL NOT** 引入 Spring 容器注解
  （`@Component` / `@Autowired`）、**SHALL NOT** `getInstance()` 桥接、**不新增任何配置项**（配置由 XML 提供，发号器无需配置）。
- 历史文档 / 旧 change 产物里的「Spring bean」「`@Component`」「`@Autowired`」「application.yml」「进程级 Spring 单例」
  是 2026-10-30 考古快照的过时措辞，按只增不改保留原文，不作为生效口径。
- 行号以 30.1 表 2026-11-25 实测为准；旧行号（`:41`、`:69`、`:517-520`、`:168-175` 等）已漂移。

### 30.3 对 §2.1（54-66 行）与 §16 状态的只增不改勘误说明

- **§2.1（54-66 行）**：该段 2026-10-30 考古登记「Java 现状未对齐、产号分散在两个 `AtomicLong`、
  `SyncAllBattleInfo` 对账通道全库零命中、由此催生两处 C++ 没有的兜底建战」——
  已被后续 change 与归档代码**全部推翻**：现为单一 `BattleIdGenerator`、8229 对账通道已在生产链路触发
  （运行日志实证）、两处兜底占位建战已删除。**旧原文保留不删**，以本节 30.1 为生效口径。
- **§16（1708 行）**：标题与 16.1 / 16.2 登记的「已实施、待归档」状态、以及 `ensureBattleForEnter:161-162`
  / `submitBattleMessage:499-501` 等旧行号，均属 2026-10-31 快照 —— 对应 change
  `align-cpp-reject-duplicate-create-battle` 与 `remove-dead-battle-id-generator` **均已归档**，
  现方法已改名 / 行号已漂移（`findBattleForEnter`、`submitBattleMessage:478-485`）。**旧原文保留不删、不重编号**。
- 归档 change `align-cpp-reject-duplicate-create-battle` 的【待确认】（§16.3 第 1 条 / §16.5）
  **按只增不改保留**，其真机联调部分见本节 30.5。

### 30.4 验证证据（2026-11-25，Java 21）

| 验证项 | 结果 |
|---|---|
| 定向基线 | 14 tests / 0 failures（`BattleIdGeneratorTest` 3 + `BattleReconciliationServiceTest` 7 + `BattleSyncAllBattleInfoServiceTest` 2 + `BattleServiceEnterBattleMissingTest` 2） |
| 模块 / 全量回归 | `mvn -pl central-server test` / `mvn -pl scene-server test` / `mvn clean test` 全绿；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件） |
| CI 门禁 | `python scripts/ci/check_all.py` 8 步 ALL CHECKS PASSED（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 0 / spotless / checkstyle / 契约测试全过） |
| openspec / 工作区 | `openspec validate --changes` 10 passed / 0 failed、`--specs` 117 passed / 0 failed；`git diff --check` CLEAN |
| 运行日志实证 | `logs/scene-server-2026-11-16-1.log` 8 次 `[BATTLE_SYNC] reported SyncAllBattleInfo`；`logs/central-server-2026-11-16-1.log` 8 次 `SyncAllBattleInfoHandler - Received SyncAllBattleInfo`；`EnterBattle rejected` 0 次 |

### 30.5 【待确认】真机联调遗留风险（不得写成已通过）

1. **【待确认】本轮未跑 robot-client 真机全流程联调**：「登录 → 匹配 → 建战 → 选英雄 → 加载完成 →
   移动 / 技能，且日志无 `TrySelectHero` 超时」**未复验**。用户已明确裁定以「定向测试 + 全量回归 +
   运行日志实证」替代、走「收尾归档」路径；该项**留待人工联调**，**SHALL NOT** 写成「联调已通过 / 已验证无超时」。
2. **【待确认】删兜底风险未由真机解除**：归档 change `align-cpp-reject-duplicate-create-battle` 留下的
   【待确认】「删除兜底的风险评估依赖联调复验」**仍未由真机解除**；§16.5 的日志实证仅覆盖留存批次
   （口径「留存日志内未触发」），不可外推为线上永不触发。

> 代码归属：阶段 1-3 由本 change `port-cpp-battle-id-single-source` 早期批次完成；
> 5.1 → `2026-10-31-remove-dead-battle-id-generator`；5.2 / 5.3 / 5.4 → `2026-10-31-align-cpp-reject-duplicate-create-battle`；
> 阶段 2 增强 → `2026-10-31-align-cpp-reconcile-ss-ownership`、`2026-10-31-fix-server-connection-manager-ambiguity`（均**已归档**）。
> 细节沉淀见 `servers/central/details/02-Battle主循环-battleId来源与CS-SS对账.md` §14；索引见 `details/00-索引与写作约定.md`「02」条目 2026-11-25 补充。

## 31. 战斗状态线程归属收尾对齐与形态演化勘误（2026-11-25，change `align-cpp-battle-thread-ownership`）

> 本节为**收尾回写**：openspec 活动 change `align-cpp-battle-thread-ownership` 的代码 1-6 组任务
> 已于 2026-11-01~11-16 全部落地；本轮 2026-11-25 只做「产物订正 + 全套回归 + 文档勘误 + 归档」，
> **无新增任何 Java 改动**。归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
> 上文 §15（1687 行起）/ §16（1724 行）/ §29 / §30、`details/01` §5.4（189-196 行）与
> `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 8 节的既有原文**一律只增不改、保留原文**；
> 本节只补「最终形态」勘误（31.2），并作为 2026-11-25 生效口径。

### 31.1 对齐状态表（2026-11-25 生效口径）

| 关注点 | C++ 原件语义 | Java 落点（2026-11-25 实测） | 状态 |
|---|---|---|---|
| 阶段推进越界写入（心跳线程直接改 `BattleInfo`） | 每 actor 100ms 定时器在 actor 线程内 `CSSBattle::OnHeartBeat`；无进程级调度线程 | `BattleHeartbeatTickSystem.tick` → `BattleService.advanceBattlePhase`，由 owner 线程 100ms 心跳 tick 驱动（详见 31.2） | ✅ 已收口 |
| 状态切换 / `endBattle` 越界写入（CS/GS 连接线程） | `Finish` / `SetBattleState` 全在 actor 线程，内联 `BroadMsgToGC` | `BattlePlayerStateMessageService` 的 `trySelectHero` / `selectHero` / `selectRunePage` / `selectCharacter` / `loadBattleComplete` / `handleQuickBattleEnd` 等 phase 入口均走 `session.submitCommand(...)`；`EnhancedBattleSessionManager.java:402` 用 `FinishBattleCommand` 收口 `endBattle` | ✅ 已收口 |
| 装配期 `processingThread` null 窗口 | 建 actor 先于注册 100ms 定时器，无「已启动但字段仍 null」窗口 | `BattleActorRuntime.java:54-58` `Thread.ofVirtual().name(...).unstarted(...)` 先持有句柄、赋值后再 `start()`（`:58`） | ✅ 已消除 |
| battle 域 23 个 `volatile` | 战斗逻辑层零锁零原子零 `volatile` | §16 已登记 `navMap` / `mapId` / `battleInfo` 三个；本轮确认 battle 域 23 个字段、battle 包内其余 13 处及 `GameUnit` / `Hero` / `RobotSkillMemory` / `NotifySSGameSwitchHandler` 等均已删除 | ✅ 已删 |
| 阶段推进最终形态 | `CSSBattleMgr::OnBattleHeartBeat`（`SSBattleMgr.cpp:98`）在 actor 线程内遍历/`OnHeartBeat` | owner 线程 100ms 心跳 tick + `BattleHeartbeatTickSystem` + `BattleService.advanceBattlePhase`；**无**进程级心跳调度线程、**无**「遍历全部战斗代为判定 / 投递 command」（勘误见 31.2） | ✅ 已对齐 |
| 剩余 `volatile` 白名单 | 唯一 `volatile` 为 `SSCfgMgr.h:160 m_IfInitAll`（读写同主线程、实际冗余） | `scene-server/src/main/java` 全库仅剩 2 处：`BattleThreadContext.java:28/30`（`processingThread` / `commandExecutor`），属 `.codebuddy/rules/线程归属与零额外加锁规则.md` §10.3 白名单（框架 command 通道 / 生命周期跨线程边界）；battle 域外模块按审计报告第 9 节「保留 34 处」口径保留并注明读写线程 | ✅ 按口径保留 |

### 31.2 形态演化勘误（既有文档为中间形态，不是最终代码）

既有 §15 / §16、`details/01` §5.4（189-196 行）与 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 8 节
记录的是 **2026-11-01 收口批次的中间形态**：「心跳调度线程仍每 1s 遍历战斗、对每场战斗只投递 command，
判定移入 `BattleService.processBattlePhaseTick` 由 owner 线程执行」「`BattleHeartbeatManager` 保留周期触发、
保留巡检与统计日志」。**当前代码已再次演化**，最终形态（2026-11-25 实证）：阶段推进由 **owner 线程
100ms 心跳 tick** 驱动，不存在进程级心跳调度线程，也不存在「遍历全部战斗代为判定 / 投递 command」形态。

| 落点（绝对路径均相对 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`） | 行 | 语义 |
|---|---|---|
| `battle/manager/BattleActorRuntime.java` | `:25` | `static final long HEARTBEAT_INTERVAL_MS = 100L` |
| 同上 | `:160` / `:169` | 由 50ms tick 累计到 100ms 触发一次心跳分发（对齐 C++ 每 actor 100ms 定时器） |
| `battle/manager/BattleSession.java` | `:2341` | `heartbeatTickDelegate.accept(nowMillis)`（`:2340` `processHeartbeatTick`） |
| 同上 | `:216` | 字段默认 `NoopLongConsumer`，避免装配前 NPE |
| 同上 | `:1297-1298` | `setHeartbeatTickDelegate` |
| `battle/manager/HeartbeatTickDelegate.java` | `:16-19` | `implements LongConsumer`，`accept` → `system.tick(nowMillis)` |
| `battle/system/BattleHeartbeatTickSystem.java` | `:36-38` | `tick` → `battleService.advanceBattlePhase(battleInfo, nowMillis)` 单行委托；类 Javadoc（`:9-16`）明确「由 owner 线程按 100ms 节拍驱动」「SHALL NOT 由进程级调度线程遍历所有战斗」，实现 `InBattleService` |
| `battle/service/BattleService.java` | `:393` | `public void advanceBattlePhase(BattleInfo, long)` 按 `SELECTING_HERO` / `SELECTING_RUNE` / `LOADING` / `IN_PROGRESS` 分发到 `handleSelectHeroPhase` / `handleSelectRunePhase` / `handleLoadingPhase` / `handleInProgressPhase`，**判定逻辑逐句保留**（design 决策 3 形态） |
| `battle/manager/BattleSessionRuntimeFactory.java` | `:189-193` | `battleSession.setHeartbeatTickDelegate(new HeartbeatTickDelegate(new BattleHeartbeatTickSystem(battleService, battleInfo)))` |

- **已删除**（全库 `scene-server/src/main/java` 生产残留零命中）：`battle/heartbeat/BattleHeartbeatManager.java`、
  `BattleService.processBattleHeartbeat`、`EnhancedBattleSessionManager.onHeartbeat` / `checkTimeoutBattles`、
  `scene-battle-heartbeat` 调度器。
- **演化归属**：已归档 change `2026-11-16-scene-global-actor-and-di-migration` tasks 3.1（新增
  `BattleHeartbeatTickSystem`）/ 3.2（50ms tick 累计 100ms 触发）/ 3.3（删除上述组件）/
  3.4（新增 `BattleHeartbeatTickSystemTest`）/ 3.5（回归）。
- **同名类辨析（坑点，导包须按全限定名）**：`battle/manager/HeartbeatTickDelegate`（`accept` → `system.tick`，
  本节所指、装配 `BattleSessionRuntimeFactory` 实际使用）与 `battle/di/HeartbeatTickDelegate`
  （`accept` → `session.processHeartbeatTick`，旁支同名类）并存，勿混用。
- **2026-11-25 勘误（同名类已消除，生效口径以本条为准）**：上条为改名前的历史登记，按只增不改保留。
  本轮 change `resolve-heartbeat-delegate-name-collision` 已把 `battle/di/HeartbeatTickDelegate` 改名为
  `SessionHeartbeatDelegate`（委托到 `BattleSession.processHeartbeatTick`）、把 `battle/manager/HeartbeatTickDelegate`
  改名为 `BattlePhaseHeartbeatDelegate`（委托到 `BattleHeartbeatTickSystem.tick`）；两处装配点
  `BattleAssembler` / `BattleSessionRuntimeFactory` 同步改用新类名，`setHeartbeatTickDelegate` 方法名与
  `heartbeatTickDelegate` 字段名不变，串联链与 owner 线程 100ms 节拍均不变。当前全库不存在同名 delegate 类，
  导包歧义已消除；本节 31.2 落点表与 `details/01` §12.2 里的旧类名同样按只增不改保留，以本条为准。
- 既有文档里的 `processBattlePhaseTick` / `processBattleHeartbeat` / `handleSelectHeroPhase` 被心跳线程调用等
  **旧方法名与旧行号均为历史中间形态**，按只增不改保留原文，以本节为生效口径。

### 31.3 C++ 对照（既有考古结论，只引用不改写）

- **N+1 线程拓扑**：每场战斗经 `m_BattleID2ActorIDMap` 固定归属一条 actor 线程；
  `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:13` 每 actor
  100ms 定时器；同目录 `SSBattle.cpp:162` `CSSBattle::OnHeartBeat` 在 actor 线程内完成 `SetBattleState`
  （`:145`，内联 `BroadMsgToGC`）与状态下发。
- **网络线程只按 battleId / (gsid,gcnid) 路由**，把字节写进 `Buffer` 后 `Send`，拿不到 `CSSBattle` 指针
  （`BattleLogicThreadActor.cpp:155/165`）——这是 C++ 不需要可见性补丁的结构性根因。
- **同步原语实测**（261 个 `SceneServer` 文件，排除 `CommonCPlus/` 与 `ThirdFunc/`）：实际加锁 0、
  `boost::atomic` 1（`SSBattle_Script.h:27`，Lua 配置 once-flag）、`volatile` 1
  （`SSCfgMgr.h:160 m_IfInitAll`，读写同主线程、实际冗余）。战斗逻辑层零锁零原子零 `volatile`。

### 31.4 验证证据（2026-11-25，Java 21）

| 验证项 | 结果 |
|---|---|
| 定向基线 | 10 个测试类全绿 |
| 模块 / 全量回归 | `mvn -pl scene-server test` / `mvn clean test` 全绿；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件） |
| CI 门禁 | `python scripts/ci/check_all.py` 8 步 ALL CHECKS PASSED |
| openspec / 工作区 | `openspec validate --changes` 9 passed / `--specs` 118 passed；`git diff --check` CLEAN |
| 代码实证 | 31.2 落点逐行核对（`BattleActorRuntime` / `BattleSession` / `BattleHeartbeatTickSystem` / `BattleService` / `BattleSessionRuntimeFactory`）；已删除组件全库零命中；`scene-server/src/main/java` 仅剩 2 处 `volatile` |

### 31.5 【待确认】真机联调遗留风险（不得写成已通过）

1. **【待确认】本轮未跑 robot-client 真机全流程联调**：change tasks 5.2 要求的「选英雄 → 选符文 →
   加载 → 开打的阶段推进时序与广播正常（重点看 `GOAppear` 与状态广播的首帧时序）」**未复验**。
   用户已裁定以「定向测试 + 全量回归 + 现有阶段推进单元测试」替代并走「完整收尾归档」路径；
   该项**留待人工联调**，**SHALL NOT** 写成「联调已通过 / 首帧时序已验证 / 已验证无超时」。
2. **【待确认】无运行日志实证**：scene-server 历史运行日志中 `GOAppear` / `broadcastBattleStateChange` /
   `advanceBattlePhase` / `SELECTING_HERO` / `SELECTING_RUNE` / `IN_PROGRESS` / `BattleHeartbeat` 等
   marker 全部 0 命中；本节结论来自代码结构与回归测试，**不得外推为真机时序已验证**。

> 交叉引用：`details/01` §12、`details/00-索引与写作约定.md`「01 - 消息与线程模型」条目
> 2026-11-25 补充；第 8/9 节 volatile 审计详见 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md`。
> 归档 change / delta spec 同步由主 agent 单点执行，本节不涉。

## 32. AI 座位英雄类型回写与重连一致性（2026-11-26，change `fix-ai-seat-heroid-reconnect`，已实施、活动待归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§31 原文一律不动、不重编号。
> C++ 行号 2026-11-26 经 ss 专用检索脚本实测（SCANNED FILES 非空；`set_heroid` 9 处 / `set_ifselected` 1 处 / `bIfHeroChoosed` 11 处读写点，均非死代码）；
> C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`。细节沉淀见 `details/02.3.1-Battle主循环-AI座位英雄类型回写与重连一致性.md`；
> 索引 `details/00-索引与写作约定.md`「02 - Battle主循环」章节。

### 32.1 本轮涉及项对齐状态

| 项 | C++ 原件（绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`） | Java 落点（2026-11-26 实测） | 状态 |
| --- | --- | --- | --- |
| 出场 / 重连共用英雄类型字段 | `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:235` `set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)`；初值 `SSBattle.h:94` `un32HeroTypeID(0)`；hero panel 同源 `SSBattle_AskHandler.cpp:339` | `BattleUserInfo.characterTypeId`；`BattleService.java:1003` `GOAppear.AppearInfo.setObjTypeId(...)` 与 `BattleReconnectAssembler.java:87` `setHeroid(characterTypeId)` 均取之 | ✅ 已对齐（本轮回写后同源） |
| 自动分配结果回写 | C++ 无「临时分配数组」概念，选人阶段直接写座位字段（`SSBattle.cpp:232` / `:278`） | `BattleService.bootstrapBattleWorldIfNeeded:884` → `assign(...):943-947` → 新增 `applyAssignedHeroTypeIds(...)`（`:951` 调用 / `:1164-1180` 方法体），在 GOAppear 之前回写 `characterTypeId`；真人 >0 不覆盖、分配 0 不写 | ✅ 已对齐（数据侧修复，读取侧 `BattleReconnectAssembler` 未改） |
| 重连 ifselected | `SSBattle_MsgPoster.cpp:236` `set_ifselected(bIfHeroChoosed)`；AI 座位 `SSBattle.cpp:232`（到时随机挑选）/ `:278`（超时强制指派）均置 TRUE | `BattleReconnectAssembler.java:79-82` `getHeroChoosed(info)` 或 `IN_PROGRESS && characterTypeId > 0`，回写后 AI 座位自然为 true；**SHALL NOT 额外 `setHeroChoosed(true)`**（其余 4 个读取点在 SELECTING_HERO 阶段 / 日志） | ✅ 已对齐（对抗验证通过） |
| proto 契约 | `ThirdFunc/ProtoFile/GSToGC.proto`（`heroid=4; ifselected=5;`） | `common/src/main/proto/GSToGC.proto:1682-1688`（字段号一致，未改 proto） | ✅ 已对齐 |
| 结算路径 / HeroList 连带 | 同源单字段，C++ 无割裂 | `BattleService.java:779-781` 由退化 `characterId` 变真实 heroTypeId；`BattleReconnectAssembler.java:39-44` HeroList 回退分支读到 AI 新值 | ✅ 连带修正（不改协议形态） |

### 32.2 修复口径（数据侧，非读取侧）

- `BattleHeroTypeAssigner.assign(...)` 保持**纯分配**（返回 `int[]`、不碰 `BattleUserInfo`），回写由 bootstrap 调用方承担（design 决策 1/2/3）。
- **SHALL NOT 改 `BattleReconnectAssembler` 读取侧**：它读 `characterTypeId` 与 C++ 读 `un32HeroTypeID` 同源同理，问题在数据没写回；改读取侧会造成两处语义分叉。
- **SHALL NOT 额外 `setHeroChoosed(true)`**（tasks 1.5 裁定）：5 个 `getHeroChoosed` 读取点中 4 个在 SELECTING_HERO 阶段 / 日志，bootstrap 在 IN_PROGRESS 之后执行；重连判定自身有 `IN_PROGRESS && characterTypeId > 0` 兜底。

### 32.3 回归证据

- 4 个定向测试 `BattleServiceHeroAppearNotifyTest`：`:332` S1/S2（AI 回写 + 真人不覆盖）、`:353` S3（分配 0 不写）、`:370` S4（重连 heroid == GOAppear.obj_type_id）、`:402` S5（ifselected=true）；覆盖 delta spec `specs/battle-reconnect-hero-info/spec.md` 的 5 个 Scenario。
- 真红验证（回写调用传 null → 4 例 FAIL）、全量 `mvn test` / `check_all.py` / `openspec validate` 见 change `tasks.md` 批次 4 收尾。

### 32.4 【待确认】（规则 5，不写成确定结论）

1. **本轮未跑 Unity 真机联调（AI 座位断线重连）**：以定向测试 + 全量回归替代；`tasks.md` 3.4 标注留待人工。SHALL NOT 写成「客户端英雄与重连前一致已验证 / 真机 heroid 一致已确认」。
2. `ifselected` 客户端语义边界（AI 座位 true 是否触发任何选人态分支）真机未验证；design §5 前瞻风险留待 AI 开放客户端选人时重评。

### 32.5 交叉引用与生效口径

- 细节沉淀 `details/02.3.1-Battle主循环-AI座位英雄类型回写与重连一致性.md`；索引 `details/00-索引与写作约定.md`「02 - Battle主循环」；主文档 `02-C++战斗状态机与Battle生命周期.md` §14。
- 与 §18（地图默认英雄按 mapId 配置，同一 `BattleHeroTypeAssigner` 分配链）互补：§18 讲分配算法，本节讲分配结果的回写与重连消费。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 33. SSFuncSwitch 三路开关与出生门控对齐（2026-11-26，change `port-ss-func-switch-gate`，已实施、活动待归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§32 原文一律不动、不重编号。
> C++ 行号 2026-11-26 经 ss 专用检索脚本 `search_scene_server.py` 实测（SCANNED FILES 非空）；C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`。
> doc-syncer 回写前以 `git status --short` + 全库 `grep -rn` 实证生产调用点齐全（manager / handler / DI 链 / tick gate / CS 六字段 / 测试构造点），未重跑 mvn。
> 细节沉淀 `details/09.1.1-出兵系统-SS功能开关与出生Tick门控.md`；索引 `details/00-索引与写作约定.md`「09 - 出兵系统」；主文档 `02-C++战斗状态机与Battle生命周期.md` §15（并销项 §10.4）。

### 33.1 本轮涉及项对齐状态

| 项 | C++ 原件（绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`） | Java 落点（2026-11-26 实测） | 状态 |
| --- | --- | --- | --- |
| 六字段开关载体 / 默认全关 | `SceneServer/SSBattleMgr/SSCfgMgr.h:38-55` `SSFuncSwitch`（`clear()` memset 全 0）；接收 `SSCfgMgr.cpp:1676-1693` 逐字段 `>0` 转 bool | 新增 `scene-server/.../config/SceneFunctionSwitchManager.java`（`implements InBattleDao`，6 字段默认全关、`update(SSGameFuncSwitch)` 逐字段 `>0`、getter、静态 `allEnabled()` 仅供测试） | ✅ 已对齐 |
| 三路独立 gate | `SSBattle.cpp:588-604` `OnAllNPCFunc` 三个独立 if（无 else / 无短路）：solder→`OnBornNPCFunc`、altar→`DoAltarBornMonster`、monster→`CheckWildMonsterBorn` | `BattleSpawnSystem#tick:152-161` 三段独立 `if(isMonster/Altar/SolderEnabled())` 包 `WILD_BORN` / `ALTAR_BORN` / `SOLDIER_BORN` | ✅ 已对齐 |
| `GUIDE_BORN` 无条件 | 引导战 `CSSGuideBattle` 覆盖基类 / `AddGuideNpc` 独立路径，不在 `SSFuncSwitch` 门控内 | `tick:155` `runTickStage("GUIDE_BORN", …)` 无 gate | ✅ 已对齐（2.1 裁定） |
| 出生总闸 | `SSBattle.cpp:553-568` `m_bIsCanRushNpc` 时间判据（`t - m_tBattleStateTime >= eDelay_Solder`）+ `if(m_bIsCanRushNpc) OnAllNPCFunc(t)` | `tick:149-151` `if (spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis) return;` 四路一并不执行 | ✅ 已对齐（落点见 33.2） |
| 解锁时刻 / UI 补偿量 | 置位时 `m_BattleRushNpcTime = t + GetUICInitSpanTime()`（`SSWorkThreadMgr.h:87`） | `initSolderBorn:323-334` 复用首兵延迟写 `spawnWindowUnlockAtMillis = solderNextBornCdMillis`（`now + solderFirstBornDelayMillis`） | ⚠️ 有意偏差（3.3，【待确认】） |
| CS 发送端六字段 | `CentralServer/CSBattleMgr/CSBattleMgr.cpp:688-699` 逐字段 `set_*`；值 `conf/CSConfig/CSGlobalCfg.cfg:8-14`（三路=1 / log=1 / gm=1 / refresh=120000） | `CsCfgFanoutService.java:273-281` 补齐六字段 + `SS_FUNC_SWITCH_ON=1` / `SS_LOG_REFRESH_TIME_MILLIS=120000`（`:48/:51`）；SHALL NOT 新增 `ServerConfig.xml` 键 | ✅ 已对齐（同批） |
| 装配方式 | `CSSCfgMgr` 进程级单例 `GetSSFuncSwitch()` | 编译期 DI 图：`SceneRuntimeBootstrap:168` 显式 new → `ProcessSingletonSeed:82` → `ProcessSingletonModule:183-184 @Provides @Singleton` → `BattleSessionModule:51/:60` → `BattleAssembler:132/:165-166` → `BattleSpawnSystem`；`NotifySSGameSwitchHandler:26-53` 薄转发 | ✅ 已对齐（SHALL NOT `@Component`） |
| proto 契约 | `ThirdFunc/ProtoFile/CSToSS.proto:65-74` `message SSGameFuncSwitch`（16426，六字段 `log_witch`/`gm_witch`/`solderwitch`/`monsterwitch`/`altarsolderwitch`/`logrefshtime`） | `common/src/main/proto/CSToSS.proto`（字段一致，未改 proto / msgpack） | ✅ 未改动（契约保持） |

### 33.2 两条裁定与关键实证订正

- **裁定 2.1**：`solderSwitch → SOLDIER_BORN`。依据 `SSBattle_Func.cpp:74-76` `OnBornNPCFunc = m_SolderSev->CheckBornSolder(...)`（常规兵线，非引导战）与已落地 `port-ss-solder-wave` 的独立兵线系统（`SolderBornTickAction` / `initSolderBorn` / `solderFirstBornDelayMillis`）；`GUIDE_BORN` 保持无条件。
- **裁定 3.3【待确认】**：Java 全库无 `GetUICInitSpanTime()`（`SSWorkThreadMgr.h:87` 返回 `m_InitSpanTime`）等价量；`BattleSpanTime` 已下发 `battleRushNpcTimeMillis`（= 解锁时刻）作为客户端「战斗已进行时长」起点，登记为**有意偏差 +【待确认】**，SHALL NOT 硬造配置或常量。
- **关键实证订正（本轮最容易复用错的事实）**：原设计把总闸放在 `BattleSession.processSpawnTick` 并直接判 `battleRushNpcUnlocked`。实证推翻：该字段仅在 `startBattle()`（`BattleSession.java:763`）与重连快照 `sendReconnectBattleTimingSnapshots`（`:1414`，`refreshBattleRushTimingState:1419`）里刷新，**正常 tick 不刷新** ⇒ 直接判定会永久关死出兵；且 `BattleSession.java` 是 DI 构造点、已被 `scripts/ci/check_di_contract_coverage.py` 登记为存量 `no-layer-contract`，一经改动增量门禁即要求补齐层次契约（牵连 `BattleLayerContractTest` 形态校验），超出本 change 范围。⇒ **`BattleSession.java` 本轮零改动**，总闸落到非 DI 构造点的 `BattleSpawnSystem`，复用其自身首兵延迟状态；`battleRushNpcUnlocked` 仍只驱动 BattleDelayTime / BattleSpanTime 下行快照。
- **三层节奏 SHALL NOT 合并**：`processSolderBorn:354-365` 的 `solderRushNpcArmed` + `solderNextBornCdMillis`（兵线 CD，对齐 `CheckBornSolder` 第二层节奏）与总闸 `spawnWindowUnlockAtMillis` 是两层不同语义。
- **默认全关不是兜底**：对齐 C++ `SSFuncSwitch::clear()` 全 0；**只改 SS 不改 CS 会把线上出兵全关死**（D5），故两侧必须同批。

### 33.3 回归证据（据 change 收尾记录）

- 定向回归：spawn 相关 **20 用例** + 形态测试 **40 用例** + 新增 **10 用例**（`SceneFunctionSwitchGateTest` 8 + `CsFuncSwitchFanoutTest` 2）全绿。
- 真红：3 个破坏点（去掉 monster gate / 清空 CS `setSolderwitch` / 去掉总闸）均 `RED_EXIT=1`、恢复 `GREEN_EXIT=0`，恢复后字节校验通过。
- 历史 spawn 测试（`SolderWaveSpawnTest` / `SolderBornHpAndMoveTest` / `BattleSpawnSystemDependencyTest` / `BattleSpawnSystemTickTest`）构造点同步传入 `SceneFunctionSwitchManager.allEnabled()`。

### 33.4 【待确认】（规则 5，不写成确定结论）

1. **3.3 有意偏差**：Java 无 `GetUICInitSpanTime()` 等价量，`BattleSpanTime` 用解锁时刻替代；若 Unity 真机联调发现客户端倒计时偏差另开 change 重评。SHALL NOT 写成「UI 补偿量已对齐」。
2. **5.5 真机联调**：本轮未跑 Unity 真机三路开关复测，以定向测试 + 全量回归替代，留待人工复验；SHALL NOT 写成「联调已通过」。
3. **行号口径**：change 口径 `SSBattle.cpp:585-600`/`:548-562`、`SSCfgMgr.cpp:1678-1688`、`CSToSS.proto:70-79` 与 2026-11-26 实测 `:588-604`/`:553-568`、`:1676-1693`、`:65-74` 存在整段位移（非语义变更），以 change 口径为准、回看源码以实测为准。

### 33.5 交叉引用与生效口径

- 细节 `details/09.1.1-出兵系统-SS功能开关与出生Tick门控.md`；索引 `details/00-索引与写作约定.md`「09 - 出兵系统」；主文档 `02-C++战斗状态机与Battle生命周期.md` §15。
- 销项：`08` §157-160 与 `02` §10.4 登记的「`SSGameFuncSwitch(16426)` 三路门控与外门 `m_bIsCanRushNpc` 未落地」遗留项，本节生效后已落地（按只增不改，原文不回改）。
- 与 §30/§31/§32 同为 2026-11-25/26 收尾批次；change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 34. 三作用域线程归属与零额外加锁门禁推广对齐（2026-11-28，change `enforce-thread-ownership-no-lock`，已实施、保持 ACTIVE 待归档）

> 本节按「只增不改、末尾追加」登记本轮成文规则推广的对齐状态；§28 是 2026-11-18
> 战斗内 CI 门禁化的历史口径，原文保留、不回改。本轮为成文规则推广，SHALL NOT 展开新的 C++ 逐服考古。

### 34.1 本轮涉及项对齐状态

| 项 | C++ 语义（既有审计结论，只读引用） | Java 落点（2026-11-28 实证） | 状态 |
| --- | --- | --- | --- |
| 三作用域层内单线程、零额外加锁 | CS 主线程串行 / 每 TCP 会话线程 / 每 battle 一个 `BattleLogicThreadActor`，层内零锁；跨线程只经 `Active` 的 `concurrent_queue`（`docs/topics/thread/01-线程-战斗线程归属审计.md §10`、`01-C++消息与线程模型.md §6`） | `.codebuddy/rules/线程归属与零额外加锁规则.md`：进程级（全局 actor，`Process*`）/ TCP 会话级（每连接虚拟线程，`TcpSession*`）/ 战斗内（每 battle `BattleActorRuntime`，`InBattle*`）三作用域 | ✅ 已对齐（成文规则） |
| 空标记接口不表达线程归属 | C++ 无对应概念（Java DI 契约） | `ProcessService` / `TcpSessionService` / `InBattleService` 只表达 DI 作用域与层次；`implements ProcessService` SHALL NOT 作为「可跨线程写」依据 | ✅ 已对齐（口径澄清） |
| 合法跨线程边界（框架 command 通道） | `Active` 的 `concurrent_queue` 只在基础设施层 | `common/thread/*`（VirtualExecutors）、`ServerSession` / `ClientSession` / `BattleInbox` 的 `ConcurrentLinkedQueue`、`ActorCommandSink` / `globalActor.submit`，逐文件登记基线 | ✅ 已对齐（逐文件基线，SHALL NOT 一刀切改普通集合） |
| 门禁全库化 | C++ 无门禁（Java 侧硬化） | `scripts/ci/check_thread_ownership_no_lock.py` 扫 8 模块 `src/main/java`，按模块 + 包路径判 scope；`thread_ownership_allowlist.txt` 按 `rel_key|scope|allowed_apis|reason` 登记 86 条；`VIOLATION`（MISSING / UNDECLARED_API / SCOPE_MISMATCH）+ `STALE` + `--self-test` 7 CASE | ✅ 已对齐（`check_all.py` 第 3 步 / `openspec/config.yaml` / `change-review.js` 第 7 维度 / `architecture-reviewer.md` 四处执行点） |
| `MatchmakingService` 收口 | C++ `CCSMatchMgr::Update` 全在主线程 timer，无独立线程、无锁（`CSKernel_MainThread.cpp`） | `ReportGCMsgHandler.java:137/146/155/164` 四分支改 `commandSink.accept(new XxxMatchCommand(...))`；4 个具名 `Runnable` 命令；`MatchmakingService.java:69` 降级 `HashMap`、`:309` 去 `volatile`、订正矛盾注释；allowlist 销项 87→86 | ✅ 已对齐（首个落地样本） |

### 34.2 全库盲区与不扩范围（D8）

旧门禁只覆盖 `scene-server` 22 文件；实测全库 87 文件 / 358 处命中，盲区 65 文件 / 300 处
（common 27 / central-server 16 / robot-client 10 / gate 3 / login 4 / balance 3 / all-in-one 2）。
本轮只登记基线 + 逐批销项计划，SHALL NOT 顺手改 65 个存量文件的业务代码，
**SHALL NOT 写成「全库已零锁」**。

### 34.3 【待确认】（规则 5，不写成确定结论）

1. 存量 65 个盲区文件逐批销项：本轮只登记基线、不改业务代码，SHALL 另开 change 逐批处理。
2. 多 GS 部署下 nsid 冲突：`matchPlayers` 按 nsid 索引，多 Gate 实例时可能重复，本轮按单 Gate 收口。
3. 未展开新的 C++ 逐服考古：本轮依据既有审计文档成文，C++ 三作用域逐服行号 SHALL NOT 本轮复核。

### 34.4 交叉引用与生效口径

- 细节沉淀 `servers/common/details/01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md`；
  索引 `details/00-索引与写作约定.md`「规则推广记录（2026-11-28）」；
  导航入口 `docs/cppToJava/servers/scene/00-索引.md`「规则推广记录（2026-11-28）」。
- common 侧互补：`docs/cppToJava/servers/common/details/02-线程模型-进程级与TCP会话级线程归属及命令通道.md`。
- change 保持 ACTIVE，归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 35. AI 选英雄阶段、英雄差异化装配与英雄能力域注入对齐（2026-12-06，change `fix-battle-hero-phase-and-movement`，已完成 A/B/C 三批、活动待归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§34 原文一律不动、不重编号。
> C++ 行号经 ss 专用检索脚本 `search_scene_server.py` 实测（SCANNED FILES 290 / 20，非空）；
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`；`git status --short` 为
> 干净工作树（Java 改动已本地提交），doc-syncer 回写前以全库 grep 复核生产调用点齐全。
> 三个现象（#1 选英雄 UI 看不到 AI 选英雄 / #3 两个 AI 队友英雄一样 / #2 进入战斗后英雄与 AI
> 停在出生点）同属「选英雄 → 开打」链路，按 A/B/C 三批分别落地，本节按三块分别登记对齐状态。
> 细节沉淀：`details/02.3.2-Battle主循环-AI选英雄阶段随机延时与广播.md`、
> `details/06.1.3-AI-英雄能力域注入与配置驱动行为树进攻分支.md`、
> `details/02.3.3-Battle主循环-地图默认英雄按mapId配置.md` §12、
> `details/06.3.1-AI-执行器与机器人行为树.md` 文末指针；索引 `details/00-索引与写作约定.md`
> 「移植结论沉淀（2026-12-06）」。

### 35.1 块一：AI 选英雄阶段（批次 B / 现象 #1，C++ 语义移植）

| 项 | C++ 原件（绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`） | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 阶段驱动挂点 | `SceneServer/SSBattleMgr/SSBattle.cpp:162-176` `OnHeartBeat` → `:172` `CheckSelectHeroTimeout(tUTCMilsec)` | `BattleService.advanceBattlePhase`（`:402`）经 `:483-484` 挂 `AiHeroSelectTickSystem.tick(battle, now)`，由既有 100ms 心跳（`BattleHeartbeatTickSystem`）驱动；`BattleService.java:106` 显式 new 装配 | ✅ 已对齐（SHALL NOT 另起阶段时钟） |
| 阶段驱动主体 | `SSBattle.cpp:206-285`，仅 `eSSBS_SelectHero`（`:208`）生效 | `battle/system/AiHeroSelectTickSystem.java:46-87`（`implements InBattleService`），门禁 `status != SELECTING_HERO` return | ✅ 已对齐 |
| 首轮随机延时 | `:217-224` `dis(10001,99999)`、`tAiNextSelectHeroTime = now + num % 9000`、本轮 `continue` | `AiHeroSelectConsts.RANDOM_MIN=10001` / `RANDOM_RANGE=89999` / `FIRST_DELAY_BOUND=9000`；`AiHeroSelectTickSystem.java:65-72` 首轮只写时间点 | ✅ 已对齐（闭区间长度口径见 35.4） |
| 到点试选 / 最终选定 | `:226-242`：`RandomPickHero(NULL, grpID, 0)` `:229`；`un8AIChooseTimes >= tAiNextSelectHeroTime % 5` → `bIfHeroChoosed=TRUE` + `BroadMsgToGC_SelectHero` `:233`；否则次数++、`dis(1000,5000)` 延时 + `BroadMsgToGC_TrySelectHero` `:240` | `CHOOSE_TIMES_DIVISOR=5` / `RETRY_MIN_DELAY=1000` / `RETRY_RANGE=4001`；`AiHeroSelectTickSystem.java:76-85` → `BattleService.selectHero`（`:294`，21）/ `trySelectHero`（`:241`，28） | ✅ 已对齐（试选可多次、最终广播一次） |
| 广播组包与 OB 分层 | `SSBattle_MsgPoster.cpp:43` `BroadMsgToGC_SelectHero` / `:34` `BroadMsgToGC_TrySelectHero`（声明 `SSBattle.h:470/471`）；真人入口 `SSBattle_AskHandler.cpp:75/88` | `NotifyTryToChooseHero`(28) `BattleService.java:278-279` + `sendMsgToOB`（`:282-286`）；`NotifyBattleHeroInfo`(21) `:331-332`；`common/src/main/proto/GSToGC.proto:30/37` | ✅ 已对齐（proto / 线格式未改） |
| 全选 / 超时收敛 | `:245-285`：`ifAllUserSelect || now - m_tBattleStateTime > GetSelectHeroTimeMs()` `:260` → 未选且 `un32HeroTypeID==0` 者 `RandomPickHero` `:274-276` + 广播 `:280` → `SetBattleState(eSSBS_SelectRune)` `:284`；`c_tSelectHeroTime=60000`（`02` 主文档 §2.2） | 复用 `battle.getSelectHeroDeadline()`（`AiHeroSelectTickSystem.java:50-51`）、`BattleService.advanceBattlePhase:487-494` 的 `deadline || allChosen` 推进、`BattleService.selectHero:343-349` 推进 `SELECTING_RUNE` | ✅ 已对齐（两段协作，非逐句等价） |
| 座位初始化 | 无「建战即已选」路径；AI 的 `bIfHeroChoosed` 由 `:232` / `:278` 置 TRUE，初值 FALSE（`SSBattle.h:94`） | `BattleMessageService.handleCreateBattle`：AI 只 `setLoadComplete(true)`（`:141-142`）、**不再** `setHeroChoosed(true)`；OB 仍已选 + 已加载（`:145-147`） | ✅ 已对齐（本轮修复的偏差） |
| 状态归属 | `m_asBattleUserInfo[]` 座位级字段（`un32AIChooseRandomNum` / `tAiNextSelectHeroTime` / `un8AIChooseTimes`）随 `CSSBattle` 走 | `AiHeroSelectState`（`InBattlePojo`）+ `BattleInfo.java:57` `aiHeroSelectStates` / `:60` `aiHeroSelectRandom`；SHALL NOT 放 `BattleSession` 字段或进程级全局表 | ✅ 已对齐（战斗内状态、零额外加锁） |
| 随机选池 | `SSBattle.cpp:179-204` `RandomPickHero`（池 `GetRobotUseHeroVec()` `:184`；排除判据 `:192-193`） | `AiHeroSelectTickSystem.pickHero`（`:90-114`）用 `UnitConfigManager.getRobotChooseHeroList()`，只排除「已最终锁定」英雄，池空/不足回退 `DEFAULT_HERO_TYPE_ID=10001` | ⚠️ 部分对齐·口径差异（【待确认】，见 35.5） |

### 35.2 块二：英雄差异化装配（批次 A / 现象 #3，Java 侧装配接线）

| 项 | C++ 原件 | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 机器人英雄池与去重随机 | `SSBattle.cpp:179-204` `RandomPickHero`；池由 `AddHeroCfg` 按 `eOT ∈ [10000,15000)` 筛出（`SSCfgMgr.cpp:302`，见 `details/02.3.3-Battle主循环-地图默认英雄按mapId配置.md` §4） | `BattleHeroTypeAssigner.assign(seed, users, mapId)`：真人 `characterTypeId>0` 占坑、机器人从 `UnitConfigManager.getRobotChooseHeroList()` 池随机不重复取、池空/不足回退 10001 | ✅ 已实现（算法本身本轮未改） |
| 工厂方法 / 显式装配 | C++ 无对应概念（Java 编译期 DI 图） | `SceneRuntimeBootstrap.java:180-184` 调 `SceneRuntimeConfiguration.battleHeroTypeAssigner(...)`（`:32-34`）并传入 `SceneServiceConfiguration.battleService(...)`（`:60`/`:66`）→ `BattleService.java:98`/`:104` 5 参构造器赋值 | ✅ 已对齐（本轮修复：工厂此前从未调用、`heroTypeAssigner` 恒 null；SHALL NOT setter 桥接 / 容器反查） |
| 出场消费 / 6 座互异 | C++ 选人阶段写 `un32HeroTypeID` 座位字段（`:229`/`:274`） | `BattleService.java:959-960` `heroTypeAssigner.assign(...)` → `applyAssignedHeroTypeIds(...)` 回写 → GOAppear `setObjTypeId`；与 `details/02.3.1-Battle主循环-AI座位英雄类型回写与重连一致性.md` / §32 同源 | ✅ 已对齐（6 座最终互异由 bootstrap 保证） |
| 回归 | — | `BattleHeroTypeAssignerWiringTest`（3 例）+ 真红（工厂传 null → `Failures: 1`）、`SceneConstructorInjectionTest`、定向 17 例全绿、门禁 `scanned=1293 violations=0` | ✅ 已验证 |

### 35.3 块三：英雄能力域注入与配置驱动行为树（批次 C / 现象 #2）

| 项 | C++ / 配置原件 | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 装配期注入战斗级依赖 | C++ 单位是构造注入所属战斗（`SSGameObject.h` 的 `m_pcBattle` / `GetCurBattle()`，见 `details/02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）；Java 对应 design D4 | `BattleUnitFactory.java:14-16` 契约；`createNpc`（`:61-65`）已传 `BattleCapabilityBundle battleContext`；**本轮修复** `createHero`（`:41-45`）补传 | ✅ 已对齐（一行改动，不改行为树 / 配置加载 / 线程模型） |
| 配置树「进攻」分支 | `conf/CSBattleMgr/RobotAICfg.xml:1389-1423`：`10000` 进攻 Selector / `10001` 进攻等待 Sequence / `10002` 条件 80007 请求移动中 / `10003` 动作 90001 等待 / `10004` 动作 90005 `n32Value=1` 进攻寻路 | `RobotAiConfigManager.tryBuildBehaviorTreeForHero(hero, aiType)`（`:213`）→ `BehaviorTree("HeroRobotBT-Cfg", ...)`（`:279`）；`RobotHeroBehaviorTreeUtils.createForHero`（`:35-74`）门禁 `identity != null && config != null`，否则回退 `HeroRobotBT`（`:71`） | ✅ 已对齐（修复后配置树可用；此前静默回退兜底树、恒 Idle） |
| aiType 分型 | 同一 XML 按三种 aiType 各加载一次（609 条，0=Guide / 1=PvE / 2=Match，`tasks.md` 3.1 日志实证）；C++ `SSHero.cpp ResetAI()` 的 `ERobotAIType` | `RobotAiConfigManager` 按 `parsed.aiType` 分桶（`:141-144`）；`RobotHeroBehaviorTreeUtils.resolveAiTypeFromBattle`（`:84-100`）→ `BattleTypeUtils.toRobotAiType`（`:61-71`，MATCH→2）；`RobotAiConsts.AI_TYPE_MATCH=2` | ✅ 已对齐 |
| 路径点配置 | `RobotAIPathCfg` 按 mapId + camp 提供路径点（197 条含 mapId 1001，`tasks.md` 3.1） | `RobotAiConfigManager.pathByMapIdAndCamp`（`:52`）/ `getPathPoints`（`:61-99`）/ `loadRobotAIPathCfgList`（`:158-199`） | ✅ 已对齐 |
| 移动输入 | 动作 90005「进攻寻路」→ `AskMovePos` | `RobotMoveByPathAction.java:68-71` `setMsgnum(...AskMovePos)` + `session.submitMessage(...)`；`RobotAiSystem.java:133` 挂树、`BattleUnitTickSystem` 每 tick 驱动；`AskMovePosMessageHandler` / `BattleMessageRoutingModule.java:146-147` 路由 | ✅ 已对齐（服务端链路实证完整） |
| proto 契约 | `ThirdFunc/ProtoFile/` 线格式未变 | `common/src/main/proto/GCToSS.proto:35` `eMsgToGSToSSFromGC_AskMovePos = 16409`（未改）；16410 是 `AskAlwaysAutoAtk`（`:36`） | ✅ 未改动（口径勘误见 35.6） |
| 回归 | — | `BattleUnitFactoryHeroContextTest`（2 例，真红移除注入 `Failures: 2`）；全量 `mvn test` 1770 例 0 失败；`battleId=12345` 局 `Unit 114~118 started moving (TARGET/TARGET+PATH), speed=720` + 英雄伤害效果，无相关 ERROR（修复前无英雄移动记录） | ✅ 已验证（服务端侧） |

### 35.4 关键随机参数与配置节点（可复核清单）

- `AiHeroSelectConsts` 六个常量 ↔ C++ 原式：`RANDOM_MIN=10001` / `RANDOM_RANGE=89999`
  ↔ `dis(10001,99999)`（`SSBattle.cpp:219`，闭区间长度）；`FIRST_DELAY_BOUND=9000` ↔ `num % 9000`
  （`:222`）；`CHOOSE_TIMES_DIVISOR=5` ↔ `tAiNextSelectHeroTime % 5`（`:230`，绝对 UTC 毫秒取模）；
  `RETRY_MIN_DELAY=1000` / `RETRY_RANGE=4001` ↔ `dis(1000,5000)`（`:238`，闭区间长度）。
- `RobotAICfg.xml` 「进攻」分支节点 10000/10001/10002(80007)/10003(90001)/10004(90005, `n32Value=1`)；
  aiTypes 0=Guide / 1=PvE / 2=Match；`BattleTypeUtils.toRobotAiType` 把 MATCH 映射到 2。
- 两条广播 msgId：`NotifyTryToChooseHero=28`（试选）、`NotifyBattleHeroInfo=21`（最终选定），
  `GSToGC.proto:30/37`，均未改。

### 35.5 【待确认】（规则 5，不写成确定结论）

1. **Unity 真机选英雄 UI 未验证**：只有服务端广播日志实证（`battleId=7777` 的 21 ×2 / 28 ×1），
   「客户端 UI 能看到 AI 选英雄」由广播等价性推断，SHALL NOT 写成「真机联调已通过」。
2. **`pickHero` 与 C++ `RandomPickHero` 排除判据未做对抗验证**：C++ 按座位 `un32HeroTypeID`
   （含试选临时值）且限同 `grpID` 排除（`SSBattle.cpp:192-193`），Java 只排除「已最终锁定」
   且不分阵营；SHALL NOT 写成「逐句等价复刻」。最终互异由 `BattleHeroTypeAssigner` 保证，
   该差异当前不影响出场结果。
3. **`timeout` 分支广播时序未做真机对抗验证**：Java 在 `tick` 内逐个 `selectHero` 并广播 21，
   C++ 在 `:263-285` 尾部循环强制指派；多 AI 同时超时的广播顺序 / 阶段推进时刻未逐帧核对。
4. **客户端 16387/16409 上行真机未闭环**（`design.md` 剩余口径）：需 Unity 联调日志继续核
   `VirtualStickUI` / `LocalPlayer`；SHALL NOT 写成「客户端移动已联调通过」。
5. **609 条 / 197 条 / 三 aiType 完整加载** 来自 `tasks.md` 3.1 排查日志实证，本轮 doc-syncer
   未重跑配置装载 / 重放日志；`RobotAICfg.xml` 的 `n32NodeID` / `n32Value` 与 Java 节点类型 /
   mode 未逐项对抗验证，SHALL NOT 写成「整份配置已逐节点对齐」。
6. **`details/02.3.3-Battle主循环-地图默认英雄按mapId配置.md` §10.2 不销项**：本轮解决的是
   「分配器未装配」，不是「CS 是否下发 19999 英雄单位配置」，该 Open Question 仍留待后续 change。

### 35.6 越界发现与交叉引用（本轮仅报告，未动手改）

- **口径笔误（仅登记）**：change 行文 `AskMovePos(16410)` 与 proto 实测不符——
  `GCToSS.proto:35` `AskMovePos=16409`、`:36` 16410=`AskAlwaysAutoAtk`；
  `CSToSS.proto:34/35` 的 16409/16410 是 `NotifySkillModel*CfgList`（CS→SS 配置下发）。
  「gate 已注册 16387/16409 转发器」（已按实测订正）指 `gate-server/.../SceneMessageForwarder.java:34,56`
  的 `GCToSS.MsgNum` 两项，不同命名空间，SHALL NOT 混淆；归档 change / 既有原文按只增不改不动。
- 交叉引用：§18（地图默认英雄 / 同一 `BattleHeroTypeAssigner` 分配链）、§32（分配结果回写座位
  与重连一致性）、§23/§29（AI 域 POJO 与配置门禁）、§33/§34（最近两批次收尾）；
  主文档 `02-C++战斗状态机与Battle生命周期.md` §16（§4 选人阶段的 Java 对齐）、
  `06-C++AI系统.md` §10（能力域注入与配置树）。
- 导航入口 `docs/cppToJava/servers/scene/00-索引.md`「移植结论沉淀记录（2026-12-06）」。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 36. 战斗开局经济与四条开局同步对齐（2026-12-06，change `fix-battle-static-and-economy-sync`，已实施、活动待归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§35 原文一律不动、不重编号。
> C++ / 配置行号经 ss 专用检索脚本 `search_scene_server.py` 实测（SCANNED FILES 273 / 199，非空）并逐段 Read 复核；
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`；Unity 只读，未改。
> doc-syncer 回写前以 `git status --short` + 全库 grep 复核生产调用点齐全（常量 / bootstrap / 状态机 / tick 编排 / DI 传参 / 测试构造点）。
> 细节沉淀 `details/02.3.4-Battle主循环-英雄初始CP与开局四条同步.md`；索引 `details/00-索引与写作约定.md`
> 「移植结论沉淀（2026-12-06）：change `fix-battle-static-and-economy-sync`」；主文档 `02-C++战斗状态机与Battle生命周期.md` §17。
> 本轮核心口径：正常开局路径 SHALL 复刻 C++ 四条开局同步，SHALL NOT 只在重连快照路径下发时间快照。

### 36.1 本轮涉及项对齐状态

| 项 | C++ 原件（绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`） | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 英雄初始 CP / `CurCP`(49) | `SceneServer/SSBattleMgr/SSBattle.cpp:404` `ChangeCP(eCPCP_Personnal, c_n32DefaultPerCp * 1000)`（`c_n32DefaultPerCp=400` @ `CommonCPlus/Include/FBAll_Const.h:163`）；`:408` `SyncCpToCl()` → `SSHero.cpp:2127-2134` 组 `CurCP.person_cp=PersonCP` 走 `SendMsgToSelfAndOB` | `BattleServiceConsts.DEFAULT_PERSONAL_CP = 400 * 1000`（`:20`）；`BattleService.java:1108` `GameUnitUtils.setPersonalCp(...)` + `:1109` `session.notifyCurCp(objGuid, personalCp, teamCp)` | ✅ 已对齐（`PersonCP=400000`，客户端 `/1000` 显示 400） |
| 开局出门装倒计时 / `BattleDelayTime`(235) | `SSBattle.cpp:410` 英雄创建循环内 `SyncBattleDelayTime(piUser)` → `SSBattle_Scene.cpp:147-161`：`delayTime = GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId) - spanTime`，`spanTime` 仅 Playing 态、`delayTime<=0` 不下发 | `BattleService.java:1132` 收尾 `session.getReconnectSnapshotService().sendInitialBattleDelayTimeToAll()` → `BattleReconnectSnapshotService.java:110` 下发完整 `battleRushDelayMillis`，复用 `sendBattleDelayTimeToUser`（`:160-172`）组包 | ✅ 已对齐（不依赖 `battleInProgressStartTimeMillis`） |
| 延迟配置来源 | `conf/CSBattleMgr/MapConfig/SS_DelayConfig.xml:9-14` map 1001 `BatmanDelay=15000`；`SSCfgMgrExt.cpp:563-570` `eDelay_Solder` 返回 `mSoldeDelay` | `setBattleRushDelayMillis` 由 `CommonWildMonsterConfigManager.applyToSession` 注入；`initializeRushTiming` 由 `BattleSession.startBattle` 调用（均为既有） | ✅ 已对齐（配置 / 注入链未改） |
| 解锁时游戏计时起点 / `BattleSpanTime`(129) | `SSBattle.cpp:553-562`：`FALSE == m_bIsCanRushNpc && t - m_tBattleStateTime >= eDelay_Solder` 时置位、`m_BattleRushNpcTime = t + GetUICInitSpanTime()`、循环 `SyncBattleSpanTime(piUser)`；`SSBattle_Scene.cpp:135-145` 仅在已解锁时 `set_spantime(m_BattleRushNpcTime)` | `BattleReconnectSnapshotService.tickBattleRushTiming`（`:124-135`）：记 `wasUnlocked` → `refreshBattleRushTimingState` → 首次解锁遍历 `getPlayerToHeroObjGuidMap().keySet()` 调 `sendBattleSpanTimeSnapshotToUser` | ✅ 已对齐（解锁瞬间只广播一次；补偿量偏差见 36.4） |
| 重连补发 | `SSBattle.cpp:919-920` `SyncBattleDelayTime` + `SyncBattleSpanTime` | `sendReconnectBattleTimingSnapshots` 既有路径，本轮未改；`sendBattleDelayTimeSnapshotToUser` 下发剩余值 `battleRushDelayMillis - elapsedMillis` | ✅ 既有对齐（本轮只补开局路径） |
| tick 接线 | `OnHeartBeat` 每 tick 判解锁（`:553-568`），置位后 `OnAllNPCFunc` | `BattleLifecycleCoordinator.updateBattleState:103` → `BattleSession.processRushTimingTick:682-684`（单行 facade）→ `BattleTickDispatcher.dispatchRushTimingTick:111-113` → `tickBattleRushTiming`；`BattleAssembler.java:286-287` 传 `reconnectSnapshotService` 给 dispatcher 构造器（`:36/:48/:55`） | ✅ 已对齐（SHALL NOT 另起阶段时钟、SHALL NOT 给 `BattleSession` 加业务逻辑） |
| 组包复用 | 开局与重连共用同一 `GSToGC.BattleDelayTime` / `BattleSpanTime` | 抽出 `sendBattleDelayTimeToUser(long, long)`；开局 `sendBattleDelayTimeToAll`（`:137-147`）与重连快照同用之 | ✅ 已对齐 |
| 静态建筑实例化责任边界 | `conf/CSBattleMgr/MapObjCfg.xml` map 1001 的 14 条静态 NPC | `loadMapConfigNpc` 14 条与配置一致、`SightNotifyService` 每条 GOAppear `count=1`、gate `Forwarded message 12` 99 次（`battleId=1` 局） | ⚠️ 客户端资源问题，非服务端可修（见 36.4，SHALL NOT 写成服务端已修复） |
| proto 契约 | `ThirdFunc/ProtoFile/GSToGC.proto` 的 `CurCP`(49) / `BattleDelayTime`(235) / `BattleSpanTime`(129) | `common/src/main/proto/GSToGC.proto` 未改 | ✅ 未改动（契约保持） |

### 36.2 关键语义与客户端消费口径

- **四条开局同步的时序**：英雄创建循环内「`ChangeCP` → `SyncCpToCl` → `BroadTipsByType(eTips_ObjAppear)` →
  `SyncBattleDelayTime`」（`SSBattle.cpp:403-410`），加上 tick 解锁时的 `SyncBattleSpanTime`（`:553-562`）。
  开局英雄循环时未置 Playing ⇒ `spanTime=0`、下发完整 `BatmanDelay=15000`；C++ 的两条时间消息本就同时服务开局/重连。
- **`CurCP` 是客户端 CP 标签唯一写入口**：Unity `OnNetMsg_NotifyCurCP`（`MsgHandler.cs:2542-2572`）
  `SetCp(pMsg.person_cp / 1000)` + `BattleingData.AddPlayer(..., BattleDataType.Cp)`（全库仅此 1 处）；
  未下发时 `CPLabel` 保留 UI prefab 初始文本（用户所见「9 万多」），且 `GameUnit.personalCp` 默认 0
  让 `BattleGoodsRuleUtils.consumeBuyGoodsCp` 的 `hero.getPersonalCp() >= cost` 判定恒拒 ⇒ 无法购买道具。
- **客户端计时**：`OnNetMsg_NotifyBattleDelayTime` → `GamePlayCtrl.BattleDelayTimeBegin(delayTime/1000)`
  → `eGameEvent_BattleTimeDownEnter`（15 秒出门装倒计时）；`OnNetMsg_NotifyBattleSpanTime` →
  `GameTimeData.UpdatePlayTime(spanTime)`，`TimeStart = time - STCTimeDiff`，`GetNowTime() - TimeStart`
  每秒推进 `gametTime` ⇒ 游戏时间从 0 起计时。`spanTime` 是服务器绝对毫秒，Java `System.currentTimeMillis()` 同源。
- **修复前缺口**：`BattleReconnectSnapshotService` 已实现 rush 状态机与两个快照组包，但
  `refreshBattleRushTimingState` / `sendBattleDelayTimeSnapshotToUser` / `sendBattleSpanTimeSnapshotToUser`
  只由重连快照路径调用 ⇒ 正常开局 `battleRushNpcUnlocked` 永不为 true、`battleRushNpcTimeMillis=0`；
  `BattleService.bootstrapBattleWorldIfNeeded` 只下发 GOAppear / HPInfo / MPInfo / NotifyHeroInfo。
- **三层节奏 SHALL NOT 合并**：出兵总闸在 `BattleSpawnSystem#tick`（§33）、解锁广播在
  `BattleReconnectSnapshotService.tickBattleRushTiming`（本节），两者同一时刻触发但落点不同。

### 36.3 回归证据与运行实证

- 代码：7 个生产文件 + 1 个新增测试 `BattleOpeningEconomySyncTest`（5 例）；真红验证临时回退 5 处
  ⇒ `Tests run: 5, Failures: 5`，恢复后重绿。
- 门禁（据 change `design.md` 实施复核）：全量 `mvn test` BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED
  （layer-hygiene / java-size scanned=1296 violations=0 stale=0）；`openspec validate --changes --specs` 162 passed 0 failed。
- 修复前 gate 日志 `Forwarded message 49/235/129` 全局计数均为 **0**；修复后注入 `battleId=88900`
  （gate 真实客户端 `session=1051`）：
  ```text
  17:15:41.125 Forwarded message 49  to client 1051   # CurCP
  17:15:41.138 Forwarded message 235 to client 1051   # BattleDelayTime(15000)
  17:15:56.146 cannot forward message 129             # BattleSpanTime，+15s 解锁时刻到达 Gate
  ```
  `[BATTLE_BOOTSTRAP] done: battleId=88900, reason=timeout, heroes=6, players=6` 在 17:15:41.137。
  129 的 `cannot forward` 是注入脚本保持的假客户端连接被 Gate 判定失活，不影响「SS 已在解锁时刻下发」的结论。

### 36.4 【待确认】（规则 5，不写成确定结论）

1. **客户端资源 / #1 箭塔未实例化**：客户端 `output_log.txt` 报
   `can not find the resourceMonsters/Jianta_B`(2 次) / `Monsters/Altar_B`(2 次)，
   随后 `Handle Error msgid: 12`(4 次)；`resources.assets` 中 `Jianta_A/B`、`Altar_A/B` 只出现在 NPC 配置表 XML，
   无对应 prefab。服务端 14 条静态建筑的创建与 GOAppear 下发与 `MapObjCfg.xml` 完全一致，Java 侧无可修项；
   按铁律不改 Unity。本条为**客户端 output 资源包缺失**性质说明，SHALL NOT 写成「服务端已修复 / 箭塔已实例化」，
   Java 侧 SHALL NOT 伪造 `obj_type_id` 映射。
2. **真机联调未闭环**：本轮以定向测试 + 全量回归 + gate 日志实证替代 Unity 真机联调，
   「CP 标签 400 / 出门装倒计时 15s / 游戏时间正常推进」由消息等价性推断，SHALL NOT 写成「联调已通过」；
   129 到达客户端后的表现未复验。
3. **`GetUICInitSpanTime()` 有意偏差**：沿用 §33.3 / §33.4 的登记（Java 无等价量，`BattleSpanTime` 用解锁时刻替代），
   若真机发现客户端计时偏差另开 change 重评，SHALL NOT 写成「UI 补偿量已对齐」。
4. **解锁广播的玩家集**：`getPlayerToHeroObjGuidMap().keySet()` 与 C++ `m_asBattleUserInfo[]`
   （`piUser == NULL` 由 `SyncBattleSpanTime` 首行判空）是否逐座位等价未做对抗验证。

### 36.5 越界发现与交叉引用（本轮仅报告，未动手改）

- 133 `NotifyGoodsCfgInfo` / 89 `NotifyHeroGoodsInfo` 全局 0 次不是本轮缺口：C++ SceneServer 无
  `GoodsBuyCfgInfo` 下发点（`NotifyGoodsCfgList` 是 CS→SS 配置同步）、Unity `MsgHandler` 无这两个 case，
  商店道具列表来自客户端本地配置；C++ `GetHeroGoodsInfo`（`SSHero.cpp:1839-1866`）服务道具私有快照，
  不在四条开局同步内。`SSBattle.cpp:409` 的 `BroadTipsByType(eTips_ObjAppear)` 未显式对齐，留待后续考古。
- 交叉引用：§33（`m_bIsCanRushNpc` 总闸与三层节奏）、§34 / §35（最近两批收尾）、
  §2.1 生命周期高层、`02` 主文档 §15 / §17；重连快照细节
  `details/02.2.2-Battle主循环-重连世界快照与AOI恢复细节.md`；`CurCP` helper
  `details/07.3.2-视野与广播系统-广播分层与消息路由.md`。
- 导航入口 `docs/cppToJava/servers/scene/00-索引.md`「移植结论沉淀记录（2026-12-06）：change `fix-battle-static-and-economy-sync`」。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 37. 订正（2026-12-06，change `fix-battle-building-sight-sync`）：建筑类 NPC 视野同步抑制对齐

> 本节为文末追加小节，遵守只增不改：上文 §1~§36 原文一律不动、不重编号；
> 特别指向并订正 §36.1 表格「静态建筑实例化责任边界」行的 ⚠️「客户端资源问题」定性
> 与 §36.4 第 1 条【待确认】，两处原文保留作为历史记录。C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读；Java 落点经 `git status --short` + 全库 grep 复核。

### 37.1 定性纠错与根因

上一轮「客户端资源包缺失」定性错误，根因是 Java 侧缺少 C++ `IfNotNeedSynSight` 门禁、
错误下发建筑 GOAppear；用户实证（同一 Unity exe 连 C++ 正常显示箭塔、连 Java 才不显示）推翻旧定性。
C++ `SSNPC.cpp:478-493` `OnAppearInSight` 仅在 `FALSE == IfNotNeedSynSight()` 时
`SendAppearMsg`；`SSNPC.cpp:505-509` 定义 `IfNotNeedSynSight() = IfNPC_Building() &&
eNPCCateChild != eNPCChild_Summon(20) && != eNPCChild_Summon_End(30)`，
`SSNPC.h:50-54` 的 `IfNPC_Building()` 即 `eNPCCate == eNPCCate_Building(3)`；
`SSNPC.cpp:495-503` `OnDisappearInSight` 对建筑直接 return。
但 `SendHPMPMsg` / `SyncState` / `CheckGUnitNPCICO` 在 `OnAppearInSight` 中**无条件**调用。

### 37.2 配置实证与客户端报错链

- `conf/CSBattleMgr/MapObjCfg.xml` 每条带 `ReplaceID`（`JLTPS001`/`WLTPS001` 箭塔、
  `JLBYPS001`/`WLBYPS001` 祭坛、`JLZJDPS001`/`WLZJDPS001` 基地）⇒ 客户端建筑由地图场景预置。
- `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 实测 14 个静态建筑 type 全为
  `eNpcType=3`、`eNpcChildType` ∈ {0,10,11,12,13}，均非 20/30 ⇒ C++ 门禁**全部命中**。
- 客户端 `CGLCtrl_GameLogic_MsgHandler.cs:3124-3196` → `EntityManager.cs:195-210` →
  `GameObjectPool.cs:104-124` 报 `can not find the resourceMonsters/Jianta_B`/`Altar_B`
  与 `Handle Error msgid: 12`，是被错误 GOAppear 引导去动态创建场景预置建筑，非缺 prefab。

### 37.3 本轮对齐状态与 Java 落点

| 项 | C++ 原件 | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 抑制判定常量 | `FBAll_Const.h:1113-1114` `eNPCChild_Summon(20)` / `eNPCChild_Summon_End(30)` | `UnitCfgConsts.java:44` / `:47` 增 `NPC_CATE_CHILD_SUMMON=20` / `NPC_CATE_CHILD_SUMMON_END=30` | ✅ 已对齐 |
| 抑制判定 | `SSNPC.cpp:505-509` `CSSNPC::IfNotNeedSynSight` | `NpcUtils.java:131-136` `isNotNeedSynSight(NPC)`，配置缺失返回 false | ✅ 已对齐 |
| GOAppear / DisappearInfo 组包 | `SSNPC.cpp:478-493` / `:495-503` | `SightNotifyService` 的 `isSightSyncSuppressed`（`:574-575`），4 处组包点 `:89` / `:164` / `:215` / `:254` 跳过抑制单位 | ✅ 已对齐（订正 §36.1 该行） |
| 状态快照保留 | `OnAppearInSight` 中三个无条件调用 | HPMP / HeroInfo / SummonLife / State / AltarIcon 按 `validUnits` 全量下发，`msg.getInfoCount()<=0` 不再 return | ✅ 已对齐 |
| 批量 GOAppear（英雄） | 英雄入场 | `BattleService.bootstrapBattleWorldIfNeeded` 只含英雄，不受影响 | ✅ 不受影响 |

定向测试 `BattleBuildingSightSyncTest`（14 个建筑 type 命中、召唤物/野怪/士兵不抑制、组包与快照、
生产落点形态锁定）。本轮为 C++ 语义移植 + Java 联调缺陷修复，未改协议 / 线程模型 / Unity / `BattleSession`。

### 37.4 交叉引用与留档边界

- 完整语义链：新增 details `07.5.2-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`；
  订正段落 `details/02.3.4-Battle主循环-英雄初始CP与开局四条同步.md`、
  主文档 `02-C++战斗状态机与Battle生命周期.md` §18；索引登记 `details/00-索引与写作约定.md`
  与 `docs/cppToJava/servers/scene/00-索引.md` 的「订正追加登记（2026-12-06）」。
- §36.4 第 1 条按「只增不改留档」原文保留；其「客户端 output 资源包缺失」性质说明以 §37 为准，
  SHALL NOT 再据此得出「Java 侧无可修项」。§36.4 其余 3 条与 §36.1 其它行不变。
- 【待确认】（规则 5）：Unity 真机全流程联调由用户实证给出，本轮以定向测试 + 生产落点 +
  配置与客户端链实证替代，SHALL NOT 写成「真机全流程联调已通过」；
  修复后 `[SIGHT_APPEAR]` 不再出现 14 个建筑 type 的运行实证属 change `tasks.md` 2.1 收尾验证。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 38. 开局英雄信息广播与击杀死亡战绩同步对齐（2026-12-06，change `fix-battle-hero-info-broadcast`，已实施、已归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§37 原文一律不动、不重编号（特别不改 §36/§37）。
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号经 ss 专用脚本实测
> （SCANNED FILES 347 / 199，非空）并逐段 Read 复核；Java 落点经 `git status --short` + 全库 grep 复核。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

### 38.1 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 开局广播 `BroadcastBattleHeroInfo`(55) | `SSBattle.cpp:413-420` 英雄初始化循环后逐座位 `PostMsgToGC_BattleHeroInfo(piUser)`；组包 `SSBattle_MsgPoster.cpp:54-88` | `BattleService.bootstrapBattleWorldIfNeeded:1135-1140` 收尾调既有 `BattleReconnectSnapshotService.broadcastBattleHeroInfoSnapshot()`(`:190-241`) | ✅ 已对齐（本轮只补开局调用点，原仅 `BattleCommandAccessImpl.java:76` 重连路径） |
| 55 组包 12 字段 / 出口 | `guid/masterguid/nickname/level/campid/kills/deadtimes/hp/mp/heroid/headid/assist`，`BroadMsgToGC`（OB 时 `SendMsgToOB`） | `playerToHeroObjGuidMap` + `playerBattleStatsProvider`，`getBattleOutboundInternal().broadcast(battleId, 55)`；额外填 `pos` | ✅ 既有实现复用 |
| 重连再发 55 | `SSBattle.cpp:940` | `BattleCommandAccessImpl.java:76` | ✅ 既有实现，本轮未改 |
| 击杀广播 `HeroKills`(47) | `SSGameUnit.cpp:530-543` `AddSSendData_HeroKills()` 后 `BroadMsgToGC`，`guid=killerGUID`、`kills=un32HeroKills` | `BattleNotifyService.notifyHeroKills`(`:527-540`)；`UnitBroadcastListener.syncPlayerKill`(`:208-223`) 在 `recordKill` 后调用 | ✅ 已对齐 |
| 死亡广播 `CurDeadTimes`(48) | `SSHero.cpp:1982-1994` `BroadMsgToGC`，8 字段 | `BattleNotifyService.notifyCurDeadTimes`(`:549-567`)；`UnitBroadcastListener.notifyHeroDeadTimes`(`:178-197`) | ✅ 已对齐（3 个状态字段保持缺省，见 38.4） |
| `pReasonHero` / 击杀者归属 | `SSHero.cpp:1897-1908` `TryCastToHero` + `GetFatherHeroGUID`；`:1942-1945` `GetLastValidHeroHurt` | `UnitBroadcastListener.resolveAssistHeroObjGuid`(`:275-296`) 按 `instanceof Hero` / `getMasterGuid()` 回溯 | ⚠️ 父英雄回溯已对齐，6 秒 fallback 不在本轮 |
| 广播出口分层 | 47/48 走 `BroadMsgToGC` | `outbound.sendMsgToAllWatcher(Message,int)` → `BattleNotifyGatewayImpl:93` → `SightSystem.sendMsgToAllWatcher:1183-1190` → `broadcast(identity.getBattleId(), ...)` | ✅ 已对齐，无额外 battleId 参数 |
| `ifAced`/`herostate`/`herotitle` | `CheckIfAced`(`SSBattle.cpp:873`) / `GetHeroKillState` / `GetCurTitel` | proto2 可选字段保持缺省 | ❌ 本轮不下发，后续批次（见 38.4） |

### 38.2 关键语义与客户端消费口径

- **消息 ID**：`GSToGC.proto:54` `NotifyHeroKills=47`、`:55` `NotifyCurDeadTimes=48`、
  `:62` `BroadcastBattleHeroInfo=55`；字段定义 `:566-592` / `:1278-1283` / `:1286-1297`，
  全为 proto2 `optional`。
- **CP 值正确 ≠ CP 显示正确**：用户局 `battleId=1`（21:13）gate `49` 2 次、`235` 1 次、`129` 1 次，
  但 `55`/`47`/`48`/`96`/`131`/`56` 全 0；临时抓包 `CurCP` payload
  `083110711880b5182000` 解出 `msgid=49, targetguid=113, person_cp=400000, team_cp=0`
  （客户端 `SetCp(person_cp/1000)` 显示 400）。`GamePlayWindow.SetCp()`
  （`GamePlayWindow.cs:380-390`）取 `BattleingData.Instance.GetCamp(...)[player.GameObjGUID].Cp`；
  `BattleingData.AddPlayer`（`BattleingData.cs:85-105`）在 `GetCamp(sGUID)` 无 key 时返回 null 并
  return，还在 `!EntityManager.AllEntitys.ContainsKey(sGUID)` 时再 return ⇒ **不会创建条目**。
  条目唯一建立口是 `OnNetMsg_BroadcastBattleHeroInfo`（`CGLCtrl_GameLogic_MsgHandler.cs:2233-2253`）
  → `AddInitPlayer`（`BattleingData.cs:147`），同时 `UIGameBattleInfo.SetInfoInit` 初始化战绩 UI。
  缺 55 ⇒ `CpDic` 空 ⇒ `CPLabel` 保留 UI prefab 初始文本「9 万多」、战绩 UI 无数据。
- **47/48 的消费**：`OnNetMsg_NotifyHeroKills`(`:2484-2511`)
  `AddPlayer(sguid, kills, BattleDataType.Kills)` + `UIGameBattleInfo`/`UIViewerBattleInfo.SetKillInfo`
  + `eGameEvent_NotifyChangeKills`；`OnNetMsg_NotifyCurDeadTimes`(`:2516-2538`)
  `AddPlayer(targetID, deadtimes, BattleDataType.Deaths)` +
  `MsgInfoManager.SetKillDeathPlayer(herostate, killer_camp, targetID, killID, ifAced,
  (EHeroKillTitle)herotitle)` + 两个 EventCenter 广播。二者都以 `AddPlayer` 写入，依赖 55 先建条目。
- **55 放在英雄循环之后而非循环内**：它组的是全体英雄的榜单快照（遍历所有 `pcHero`），
  必须等座位英雄创建完；`CurCP`/`BattleDelayTime` 是私有态在循环内单播（§36）。
  这解释了四条开局同步已对齐、CP 仍显示 9 万多并不矛盾。
- **C++ 逐座位 N 次广播**：`SSBattle.cpp:413-420` 对每个非空座位各调一次，
  `PostMsgToGC_BattleHeroInfo` 的 `pcUser` 只用于 NULL 判定（非 NULL → `BroadMsgToGC`，
  NULL → `SendMsgToOB`），组的是同一份全量快照 ⇒ 实际下发 N 份；
  `AddInitPlayer`(`:157-182`) 在 key 已存在时覆盖字段但不写 `Cp`，冗余广播不重置 CP；
  Java 收敛为一次广播，未做逐帧等价对抗验证。
- **数值时序**：C++ 47 的 `kills` 是 `AddSSendData_HeroKills()` 后、48 的 `deadtimes` 是
  `AddSSendData_DeadTimes()` 后；Java 取 `recordKill` 后的 `playerStats.getKills()` 与
  `recordDeath` 后的 `playerStats.getDeaths()`，两 notify 都对 `<=0` guid 早退、数值 `Math.max(0, ...)`。
- **分层 SHALL NOT 混淆**：47/48 是 `BroadMsgToGC`（全体 watcher），`CurCP` 是
  `SendMsgToSelfAndOB`（`sendToHeroOwnerAndObservers`），96 `NotifyKillNPC` 也是后者；
  `BattleSession` 保持薄 facade，状态与组包集中在 `BattleReconnectSnapshotService` /
  `BattleNotifyService`，事件接线在 `UnitBroadcastListener`。

### 38.3 回归证据与运行实证

- 代码：新增 `BattleService.java` 开局调用点、`BattleNotifyService.java` 两个 notify、
  `UnitBroadcastListener.java` 两处接线 + 私有方法；定向测试 `BattleHeroInfoBroadcastTest`
  （4 例：47/48 组包、`sendMsgToAllWatcher` 出口、开局 55 接线源码锁）与
  `BattleUnitEventBridgeServiceTest` 补 2 个 verify；真红 5 例 FAILURES 后恢复重绿（10 例 0 失败）。
- 门禁：全量 `mvn test` 1788 例 0 失败；`python scripts/ci/check_all.py` 12 步全绿
  （hotswap-shape scanned=1296 violations=0、java-size allowlist=2 stale=0、docs violations=0）；
  `openspec validate --changes --specs` 164 passed 0 failed。
- 修复后运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89200`
  （gate `session=1026`）：
  ```text
  22:10:59.275 Forwarded message 55         # BroadcastBattleHeroInfo，紧邻 49/235/129
  22:10:15~22:11:28 共 5 次 Forwarded message 48   # CurDeadTimes
  22:11:28.522 Forwarded message 47         # HeroKills，紧随一次 48
  ```
  另一次 `battleId=89100` 的 55 到达 Gate 时假客户端已失活，仅记
  `Client 1007 not found or disconnected`；客户端 `output_log.txt` 21:16 已无
  `can not find the resource` / `Handle Error msgid: 12`（`IfNotNeedSynSight` 修复生效）。

### 38.4 【待确认】（规则 5，不写成确定结论）

1. **`ifAced` / `herostate` / `herotitle` 本轮不下发**：属连杀与团灭状态机制
   （`CheckIfAced`/`SetHeroKillState`/`GetHeroKillState`/`GetCurTitel`），proto2 可选字段保持缺省，
   Unity `MsgInfoManager.SetKillDeathPlayer` 的播报与团灭表现未验证，SHALL NOT 写成已对齐；
   若要补发另开 change。
2. **真机全流程联调未闭环**：由用户实证给出；本轮以定向测试 + 生产落点 + gate 运行实证替代，
   「CP 标签显示 400 / 击杀、被击杀数值实时更新」由消息等价性与客户端消费口径推断，
   SHALL NOT 写成「真机全流程联调已通过」；55/47/48 到达客户端后的 UI 表现未逐项复验。
3. **C++ 逐座位 N 次广播 vs Java 一次广播**：客户端 `AddInitPlayer` 覆盖语义使其看似幂等，
   未做对抗验证逐帧核对。
4. **6 秒 killer fallback**：`GetLastValidHeroHurt()`（`SSHero.cpp:1493`）与
   `m_sRecentlyHurtbyHeroMap` 的兜底归因不在本轮范围，Java 只做父英雄回溯，
   `pReasonHero` 是否逐句等价未做对抗验证。
5. **55 的 `pos` / `goodsinfo`**：Java 组包额外填 `pos`，C++ 组包不设；`goodsinfo` 两侧均未组，
   客户端会遍历它调 `AddPlayer(..., Goods)`，是否后续补齐未验收。

### 38.5 越界发现与交叉引用（本轮仅报告，未动手改）

- `details/03.1.2-伤害结算-击杀与助攻归因链.md` 结论摘要里「未看到完整的 `HeroKills/CurDeadTimes`
  实时协议链」是成文时的历史判断；本轮已补齐 47/48 与开局 55，按「只增不改留档」不回改原文。
- 96 `NotifyKillNPC`（`SSHero.cpp:1800-1807` 的 `AddKillNPC`）走 `SendMsgToSelfAndOB`，
  Java 侧 `BattleNotifyService.notifyKillNPCChanged` 已存在，本轮不动；SHALL NOT 与 47 合并。
- 本轮只修用户选择的块 A；泉水回血与我方箭塔实例化属后续批次，SHALL NOT 记入本轮结论。
- 交叉引用：§36（四条开局同步与 `CurCP` 唯一写入口）、§37（建筑视野抑制订正）；
  主文档 `02-C++战斗状态机与Battle生命周期.md` §19；新增 details
  `details/02.4.2-Battle主循环-开局英雄信息广播与击杀死亡战绩同步.md`；索引登记
  `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md` 的本轮章节。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 39. 泉水范围生命法力恢复对齐（2026-12-06，change `fix-battle-spring-recovery`，已实施、活动待归档）

> 本节为文末追加小节，遵守只增不改：上文 §1~§38 原文一律不动、不重编号（特别不改 §36/§37/§38）。
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号经 ss 专用脚本实测
> （SCANNED FILES 349 / 199 / 129，非空）并逐段 Read 复核；Java 落点经 `git status --short` + 全库 grep 复核。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

### 39.1 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-06 实测） | 状态 |
| --- | --- | --- | --- |
| 每秒结算节拍 | `SSGameUnit.cpp:114-119`、`m_tRecoverTickCounter` 与 `m_tLastRecoverTime` 差 <1000 return；`:172` 收尾 | `BattleUnitTickSystem.processUnitHeartbeat:137-147` → `heartbeatCommon:967-978` → `recoverHealth`/`recoverMana`，每 tick accumulator 平滑累加 | ⚠️ 总量等价、节拍不同（见 39.4 第 1 条） |
| 死亡短路 | `SSGameUnit.cpp:109-112` `CheckRecover` 首行 `IsDead()` return | `heartbeatCommon:968-971` `!unit.isAlive()` → `checkDeadState` + return | ⚠️ 部分对齐（路径不同，§28 既有结论） |
| HP 分支门禁 | `SSGameUnit.cpp:120` `0 < HPRecoverRate && MaxHP > CurHP` | `recoverHealth:797` 首行 `CurHP >= MaxHP` / `rate <= 0` / `deltaTime <= 0` 早退 | ✅ 已对齐（本轮保留） |
| 小数补偿 | `SSGameUnit.cpp:122-128` `n32WouldRec` + `m_n32LastShouldRecHP`/`m_n32LastRecHP`；MP `:149-155` | `accumulator = getHealthRecoverAccumulator() + recoverRate * (deltaTime/1000.0)`，`(int)` 取整、余数存回 | ⚠️ 等效用途、未逐句对抗验证 |
| 泉水判定 | `SSGameUnit.cpp:129-140`/`:156-166` `IfHero()` + `!GetHeroBornPos().IsZero()` + `GetCurPos().CanWatch(500, GetHeroBornPos())` | `BattleUnitCombatService.isHeroInSpring:955-965`：`instanceof Hero hero && hero.isBornPosInitialized()` 且 `(posX-bornX)^2+(posZ-bornZ)^2 < radius^2` | ✅ 已对齐（XZ 平面、忽略 Y、严格小于） |
| `CanWatch` 契约 | `Vector3D.h:49-57` `(dx*dx+dz*dz) < fSight*fSight` | 平方距离直接比较，未复用 `BattleMathUtils.isInCircle:28-36`（`<=` 含边界） | ✅ 已对齐（避免边界点偏差） |
| 泉水 20% 加成 | `SSGameUnit.cpp:136`/`:162` `MaxHP * 20 / 100.0f` / `MaxMP * 20 / 100.0f`，在 `HPRecoverRate > 0` 分支内 | `SPRING_RECOVER_RATIO = 0.20`，`recoverRate += getMaxHealth()*0.20` / `getMaxMana()*0.20`；`rate <= 0` 门禁保留 | ✅ 已对齐（本轮新增） |
| 常量位置 | C++ 字面量 `500` / `20 / 100.0f` | `BattleSystemConsts:50-55` `SPRING_RECOVER_RADIUS = 500.0` / `SPRING_RECOVER_RATIO = 0.20`（`Consts` 顶层类，J1 豁免） | ✅ 已对齐（不在 service 里加 `static final`） |
| 受伤/消耗延迟 | C++ `CheckRecover` 全文无延迟门禁 | `GameUnit.java:221-229` 自造 `healthRecoverDelay=5000`/`manaRecoverDelay=3000`；本轮改为仅 `!inSpring` 生效 | ⚠️ 泉水内绕过、泉水外保留（有意偏差） |
| 回写与下行 | `SSGameUnit.cpp:142-145` `ChangeCurHP(this, RecoverHurt, ...)`、`:167-170` `ChangeCurMP` | `restoreHealth:533`/`restoreMana:576` → `UnitBroadcastListener.onHealthRestored:41`/`onManaRestored:51` → `HPChange`(26)/`MPChange`(27) reason `RecoverHurt` | ✅ 既有链逐字未改 |
| 出生点数据源 | `GetHeroBornPos()`（英雄属性） | `HeroUtils.setBornPos:23-29` 在 `BattleService.bootstrapBattleWorldIfNeeded:1097` 入场写入；`BattleRecoveryAppUtils:55` 复活复位已用 | ✅ 既有实现复用，无全局反查表 |
| 500 口径佐证 | `SSBTreeCon_HeroInSpring.cpp:13`、`SSBTreeAct_MoveByPath.cpp:21`（`SSAI_HeroRobot.cpp:229` 实例化） | 常量 `SPRING_RECOVER_RADIUS = 500.0` | ✅ 全服统一「在家/泉水」口径 |

### 39.2 关键语义与数值口径

- **决定性实证**：修复前 `logs/scene-server.log`（22:11）大量
  `DEBUG BattleUnitCombatService - Unit 116 restored 1 HP, current HP 447` ⇒ 基础恢复在跑，
  但 `GameUnit.java:327-328` 默认 `healthRecoverRate = 1.0`/`manaRecoverRate = 1.0`（1 点/秒），
  加 `GameUnit.java:221-229` 自造 `healthRecoverDelay = 5000`/`manaRecoverDelay = 3000`，
  对上千 MaxHP 的英雄肉眼不可见；缺 C++ 的 20%/秒泉水加成。
- **C++ `CheckRecover` 全文语义**（`SSGameUnit.cpp:107-175`，调用点 `:98` 与 `SSNPC.cpp:66`）：
  `IsDead()` 短路 → `m_tRecoverTickCounter += tTickSpan` → 与 `m_tLastRecoverTime` 差 <1000
  return（**每秒一次**）→ HP 分支 `0 < HPRecoverRate && MaxHP > CurHP`，
  `n32WouldRec = HPRecoverRate * dt / 1000.0f`，
  `n32ThisTimeRecove = n32WouldRec + m_n32LastShouldRecHP - m_n32LastRecHP * 1000`，
  `n32RealRecover = (INT32)(n32ThisTimeRecove / 1000.0f)` 并回写两个补偿字段 →
  `IfHero()` + `!bornPos.IsZero()` + `CanWatch(500, bornPos)` 时
  `n32RealRecover += MaxHP * 20 / 100.0f` → `ChangeCurHP(this, RecoverHurt, n32RealRecover)`；
  MP 分支同构（`MaxMP * 20 / 100.0f`、`ChangeCurMP`）；收尾
  `m_tLastRecoverTime = m_tRecoverTickCounter`。**泉水加成在 `HPRecoverRate > 0` 分支内部**，
  基础恢复率为 0 时不触发；`IfHero()` 使非英雄 NPC 永不触发加成。
- **`CanWatch` 口径**：`Vector3D.h:49-57` 两个重载均为 `(dx*dx + dz*dz) < fSight*fSight`，
  **XZ 平面、严格小于、忽略 Y**；`SSBTreeCon_HeroInSpring.cpp:13` 与
  `SSBTreeAct_MoveByPath.cpp:21` 同款 `CanWatch(500, GetHeroBornPos())`
  （后者注释「如果在家，则随机选择一条路」）佐证 500 是泉水/出生点区域约定，
  不是恢复逻辑私有魔数；条件节点由 `SSAI_HeroRobot.cpp:229` 实例化，为活代码。
- **Java 本轮落点**：`BattleSystemConsts` 两常量；`BattleUnitCombatService.isHeroInSpring:955`
  先判 `instanceof Hero` 再 `isBornPosInitialized()` 再平方距离；`recoverHealth:797` /
  `recoverMana:826` 先算 `inSpring`，delay 门禁改为仅 `!inSpring` 生效，
  `recoverRate` 在泉水内追加 `MaxHP*0.20`/`MaxMP*0.20`；**其余 accumulator、`restoreHealth`/
  `restoreMana`、`notifyHealthRestored`/`notifyManaRestored` 下行链逐字不变**。
  `BattleSystemConsts` 属 `Consts` 顶层类（J1 豁免），不在声明 `InBattleService` 契约的
  service 里加 `static final`。
- **消息 ID 与 reason**：`GSToGC.proto:35-36` `eMsgToGCFromGS_NotifyHPChange = 26` /
  `eMsgToGCFromGS_NotifyMPChange = 27`，消息体 `:1095-1107`；
  C++ `ChangeCurHP`/`ChangeCurMP` 传 `GSToGC::HPMPChangeReason::RecoverHurt`，
  Java `restoreHealth(int)` 默认 `RecoverHurt`（`BattleUnitCombatService.java:528-529`）。
- **分层 SHALL NOT 混淆**：`BattleSession` 保持线程边界 + 系统装配 + 薄 facade；
  恢复逻辑集中 `BattleUnitCombatService`，常量归 `BattleSystemConsts`（J1 豁免）。
- **不复用 `BattleMathUtils.isInCircle`**：其 `:28-36` 为 `dx*dx+dz*dz <= radius*radius`
  （含边界），与 `CanWatch` 严格 `<` 差一个边界点；本轮直接平方距离比较逐字对齐 C++，
  不修改其它调用方（越界发现，见 39.5）。

### 39.3 回归证据与运行实证

- 代码（`git status --short` + 全库 grep 实证生产调用点齐全）：
  `BattleSystemConsts.java` 新增 `SPRING_RECOVER_RADIUS`/`SPRING_RECOVER_RATIO`；
  `BattleUnitCombatService.java` 新增 `isHeroInSpring` 并改 `recoverHealth`/`recoverMana`。
- 定向测试 `BattleSpringRecoveryTest`（6 例）：泉水内 HP 400→601、MP 100→201
  （20% MaxHP/MaxMP + 基础速率，且绕过 delay）；泉水外保持 delay 与 1 点/秒；
  bornPos 未初始化不触发；非英雄不触发；常量与接线源码锁；真红 3 例失败后恢复重绿。
- 门禁：全量 `mvn test` 1794 例 0 失败；`python scripts/ci/check_all.py` 12 步全绿
  （hotswap-shape scanned=1296 violations=0、layer-hygiene 0、
  java-size allowlist=2 stale=0、docs 0）；
  `openspec validate --changes --specs` 165 passed 0 failed。
- 运行实证机制：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89300`，
  预期 scene 日志 `restored` 不再恒为 1、gate 日志 `Forwarded message 26/27`
  在泉水内显著增长（对应 C++ `ChangeCurHP`/`ChangeCurMP` → `RecoverHurt` →
  `HPChange`/`MPChange`）。**最终数值由主 agent 补进归档 `design.md`**，
  本节以【待确认】留档，SHALL NOT 编造具体统计值或写成「真机全流程联调已通过」。

### 39.4 【待确认】（规则 5，不写成确定结论）

1. **C++ 每秒一次批量恢复 vs Java 每 tick accumulator 平滑累加**：C++ 由
   `m_tRecoverTickCounter - m_tLastRecoverTime < 1000` 控制 1 秒节拍、一次
   `ChangeCurHP` 下发整秒恢复量；Java 每 tick 按 `rate * (deltaTime/1000.0)` 累加、
   `(int)` 取整即下发。**总量等价但节拍与广播频次不同**，未做逐帧对抗验证，
   SHALL NOT 写成「节拍已对齐」。
2. **真机全流程联调未闭环**：由用户实证给出；本轮以定向测试 + 生产落点 + 运行实证替代，
   SHALL NOT 写成「真机全流程联调已通过」；Unity 客户端收到 26/27 后血条/蓝条表现
   与泉水视觉范围未逐项复验。
3. **泉水加成依赖 `HPRecoverRate > 0`**：C++ 在 `0 < GetFPData(eEffectCate_HPRecoverRate)`
   分支内部加成，Java 保留 `rate <= 0` 早退；若后续属性系统把基础恢复率置 0，
   泉水加成同样不触发，该耦合是否需解耦未验收。
4. **Java 自造 delay 未删除**：泉水内绕过、`!inSpring` 时仍生效，与 C++
   「无受伤/消耗延迟」仍是有意偏差；是否整体移除留后续批次。
5. **C++ 小数补偿未逐句对齐 Java accumulator**：C++ 用
   `m_n32LastShouldRecHP`/`m_n32LastRecHP` 的「应得 - 已发」对，Java 用余数存回
   accumulator，等价性未对抗验证。
6. **`ifAced` 等战绩状态字段属上一轮 change 的后续批次**：
   `CheckIfAced`/`HeroKillState`/`GetCurTitel` 相关 proto2 可选字段保持缺省，
   SHALL NOT 记入本轮结论；#4 我方箭塔实例化/攻击亦属后续批次。

### 39.5 越界发现与交叉引用（本轮仅报告，未动手改）

- §28「死亡单位心跳先 `CheckDeadState`」记为「⚠️ 部分对齐（Java 死亡分支 `return`；
  余下 4 个调用未核实）」；本轮实证 `SSNPC.cpp:66` 也是 `CheckRecover` 调用点，
  但未展开死亡分支后续 4 个调用的对齐核查，按「只增不改留档」不回改原文。
- `BattleMathUtils.isInCircle`（`:28-36`，`<=` 含边界）与 `CanWatch` 严格 `<`
  差一个边界点；本轮未复用该函数、未修改其它调用方。
- `SSGameUnit.cpp:131` 的 `INT32 tspan` 为未使用局部变量（C++ 死代码），
  按项目约束不移植、不写进 Java 落点。
- 交叉引用：既有总览 `03-C++单位与伤害结算.md` §3「HP/MP 恢复算法：`CheckRecover`」；
  新增 details `details/02.2.3-Battle主循环-泉水范围生命法力恢复与CheckRecover.md`；
  主文档 `02-C++战斗状态机与Battle生命周期.md` §20；索引登记
  `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md` 的本轮章节；
  §36/§37/§38 原文不动。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 40. 建筑 AI 索敌/攻击半径与 SNPCCfg 普攻技能配置链（2026-12-07，change `fix-battle-building-ai-range`，已实施）

> 本节为文末追加小节，遵守只增不改：上文 §1~§39 原文一律不动、不重编号
> （特别不改 §36/§37/§38/§39）。C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号经 ss 专用检索脚本
> （SCANNED FILES 272 / 199 / 120，非空）与 `--server ss --regex`
> （SCANNED FILES 261 / 432，非空）实测并逐段 Read 复核，排除 `CommonCPlus/`
> 与 `ThirdFunc/`；Java 落点经 `git status --short` + 全库 grep 复核。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

### 40.1 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-07 实测） | 状态 |
| --- | --- | --- | --- |
| 建筑索敌半径来源 | `SSNPC.cpp:148-161` `CSSNPC::GetSight()` 返回 `m_cpsNPCCfg->n32GuardDist`（`:160`）；`m_n32BelongPoint > 0` 时返回 `GetPursueDist()` | `BattleAiFactory.applyBuildingRanges:60-77` 取 `UnitConfig.guardDist` → `AIConfigUtils.setDetectionRange` | ✅ 本轮对齐（建筑分支；`GetPursueDist()` 分支见 40.4 第 5 条） |
| 半径进入索敌 | `SSNPC.cpp:233` `fGOSight = GetSight()`；`:241` `FindAroundEmemy(this, GetCurPos(), fGOSight, ...)` | `AiBehaviorService.updateEnemiesInRange:159-180`，`range = Math.max(0f, config.getDetectionRange())` | ✅ 本轮对齐（半径值由工厂注入，门禁比较符未改） |
| 建筑开火准入 | `SSAI_Building.cpp:16-41`：`m_pAttackSkill == NULL` return；`IfSkillUsable() == eNormal` 后 `LookForEnemy(NULL, 0, FatherHeroGUID>0)`，`pcTarGU = pEnemy` 并 `Start()` | `AiBehaviorService.selectTarget:270-303`（`maxLockRange = getAttackRange()`，因 `canChase=false`）、`executeCombat:698-714`、`normalAttack:977-1001` | ⚠️ 语义对齐、节拍与目标过滤特例未逐句验收（见 40.4） |
| 攻击半径来源 | `NPCCfg.xml:1257` / `:1311` `n32AttackDist=1450` 进入 `SSGUParameterMgr.cpp:68` `eEffectCAte_AttackDist` 属性组 | `UnitConfig.getBaseAttackDist():118` → `applyBuildingRanges` 的 `setAttackRange` | ⚠️ 等价映射，边界一致性未对抗验证（40.4 第 6 条） |
| 建筑默认配置 | C++ 无「AI 默认半径」概念，一律读配置 | `AIConfigUtils.java:11-15` 默认 300/150；`createBuildingDefault():84-93` 不覆盖 | ✅ 默认值本轮未改，仅由工厂按配置覆盖 |
| 半径门禁三处 | `GetSight` / `LookForEnemy` 一处半径收集 + 技能准入 | `updateEnemiesInRange:180`、`selectTarget:284`、`executeCombat:714` 三处吃 `detectionRange` / `attackRange` | ✅ 本轮由 1450/1450 贯通三处，未改门禁代码 |
| 普攻技能配置链 | `NPCCfg.xml:1289-1293` `un32SkillType1=1150501`；`SkillCfg_manager.xml:950-984` `bIfNormalAttack=1`；`SSNPC.cpp:103-106` 由 `bIfNomalAttack` 选 `m_pNormalAttackSkill` | `CsCfgManager.loadNpcCfg:162-214` → `CsCfgFanoutService.sendNpcCfg:80-85` → `NotifyNPCCfgListHandler` → `UnitConfigManager.loadNpcCfgList:358-386` / `toNpcConfig:504-531` → `SkillConfigManager.toSkillConfig:397-421` → `HeroAutoAttackUtils.resolveNormalAttackSkillId:52` | ✅ 已实证可用（G2 非根因），本轮只做源码锁回归门禁 |
| AI 装配入口 | `SSNPC.cpp:125-143` `LoadNPCCfg` 的 `IfNPC_Building()` → `new CSSAI_Building(this)` + `SetNormalAttackSkill` + `SetAI` | `BattleWorldLifecycleService:99-101` → `BattleAiFactory.createForUnit:30-35` → `buildNpcConfig:37-54` | ✅ 既有装配链逐字未改，只在 BUILDING 分支追加半径覆盖 |
| 14 条静态建筑 | `conf/CSBattleMgr/MapObjCfg.xml` `un32MapID=1001` 14 条 `un32ObjIdx=1..14`，21004 在 4/5、21005 在 9/10 | `scene-server/src/main/resources/CSBattleMgr/MapObjCfg.xml` 14 条逐条一致；`BattleMapNpcManager.loadMapConfigNpc:220-279` 按 `objIdx` 生成 objGuid | ✅ 既有实现复用，无全局反查表 |
| 常量与分层 | C++ 配置驱动，无 AI 侧硬编码常量 | 未新增 `static final` 常量；`BattleAiFactory` 实现 `InBattleService`（J1），`BattleSession` 保持薄 facade | ✅ 已对齐 |
| 攻击表现下行 | 技能 `Start()` 后由状态同步链下发 | `SkillStateSyncSystem.syncIfNeeded:50`、`:183-218` 组 `UsingSkillState`(240) / `LastingSkillState`(241) | ⚠️ 需 AI 真进入技能状态；次数与状态机节奏未对抗验证 |

### 40.2 关键语义与数值口径

- **决定性实证一（G2 坐实，2026-12-07 10:34）**：classpath 覆盖启动
  （`java -cp "scene-server/target/classes;all-in-one-1.0.0-exec.jar" ...AllInOneApplication`）
  + 临时 `[DIAG_NPCCFG]` / `[DIAG_SKILLCFG]` 日志（已还原、工作区干净）抓真实 CS→SS 下发：
  `[DIAG_NPCCFG] eOT=21004, skillList=[1150501, 0, 0, 0, 0], guardDist=1450,
  attackDist=1450, maxHP=2000`；`eOT=21005, skillList=[1150601, 0, 0, 0, 0],
  guardDist=1450, attackDist=1450, maxHP=2000`；
  `[DIAG_SKILLCFG] skill=1150501 present=true, normalAttack=true`；
  `Load NPCCfg: ok=52 bad=0 total=52`、`Load NewSkillCfg: ok=268 bad=0 total=268`。
  `SkillCfg_manager.xml:950-984` 的 1150501 为「箭塔A攻击」、
  `<bIfNormalAttack>1</bIfNormalAttack>`、`<n32CoolDown>1300</n32CoolDown>`。
  ⇒ **G2（普攻技能配置链）不是根因**，本轮只把它固定为源码锁/契约测试。
- **决定性实证二（G1 根因）**：修复前运行日志 `AI xxx normalAttack(skill=...)`
  473 条 / 60 个单位，**静态建筑 objGuid 1..14 命中 0 次**。
  `AIConfigUtils.createBuildingDefault():84-93` 只设 `patrolRadius=0` /
  `canPatrol=canChase=canFlee=false` / `skillUseProbability=0.2`；
  `detectionRange=300`、`attackRange=150` 沿用 `AIConfigUtils:11-15`。
  三处门禁 `updateEnemiesInRange:180`、`selectTarget:284`
  （`maxLockRange = config.isCanChase() ? chaseRange : attackRange`）、
  `executeCombat:714` 全部吃这两个值 ⇒ Java 建筑只在 300 内收集敌人、
  150 内才攻击，对 1450 射程箭塔等于永不攻击。
- **C++ 半径语义**：`SSNPC.cpp:148-161` `GetSight()` 先判 `m_cpsNPCCfg == NULL` 返回 0，
  `m_n32BelongPoint > 0` 返回 `GetPursueDist()`，否则 `n32GuardDist`。
  `LookForEnemy:225-316` 在 `:233` 取 `fGOSight`，`:241` 传给
  `CSSBattle::FindAroundEmemy`（`SSBattle.cpp:1244`）；`:252-313` 按仇恨等级优先、
  无旧目标时按最近距离挑目标，`:292-295` 的 `maxDist` 二次上限因
  `SSAI_Building.cpp:27` 传 0 而不生效。**建筑 AI 没有独立距离判定**，
  `CSSAI_Building::HeartBeat:16-41` 只做「无技能 return → `IfSkillUsable()`
  → `LookForEnemy` → `Start()`」。
- **配置数值口径**：`NPCCfg.xml:1246-1299` 的 21004（箭塔A，`eCamp=1`）为
  `n32AttackDist=1450`（`:1257`）/ `n32GuardDist=1450`（`:1261`）/
  `n32MaxHP=2000`（`:1270`）/ `un32SkillType1=1150501`（`:1289`）；
  `:1300-1350` 的 21005（箭塔B，`eCamp=2`）为 1450 / 1450 /
  `un32SkillType1=1150601`（`:1343`）。`MapObjCfg.xml` `un32MapID=1001`
  14 条 `un32ObjIdx=1..14`，21004 在 4/5（`n32Camp=1`、`ReplaceID=JLTPS001`），
  21005 在 9/10（`n32Camp=2`、`ReplaceID=WLTPS001`）。
- **Java 本轮落点**：`BattleAiFactory.buildNpcConfig:37-54` 的 `BUILDING` 分支
  构造 `AIConfigUtils.createBuildingDefault()` 后调新增私有
  `applyBuildingRanges(config, npc):60-77`，经
  `GameUnitUtils.getConfigLookup(npc)` 取 `BattleConfigLookup`，
  再 `getUnitConfig().getConfig(npc)` 取 `UnitConfig`（与
  `HeroAutoAttackUtils.resolveNormalAttackSkillId:56-68` 同一入口）；
  `guardDist > 0` → `setDetectionRange(guardDist)`，
  `getBaseAttackDist() > 0` → `setAttackRange(getBaseAttackDist())`；
  `lookup` / `unitConfig` 缺失或值为 0 一律回退默认 300/150。
  **非建筑（SOLDIER/WILD/DEFAULT）分支逐字不变**，未改 `AIConfigUtils`
  默认值、未改 DI 装配、未改 `BattleSession`、未在声明 `InBattleService`
  契约的类里新增 `static final` 常量（J1）。
- **分层 SHALL NOT 混淆**：半径覆盖属 per-battle 工厂装配，不放进
  `AiBehaviorService` 运行时反复查配置；C++ / Unity / 配置原件只读，
  引用一律绝对路径。

### 40.3 回归证据与运行实证

- 代码（`git status --short` + 全库 grep 实证生产调用点齐全）：
  唯一生产改动 `scene-server/.../ai/factory/BattleAiFactory.java`
  （`buildNpcConfig` 的 `BUILDING` 分支接线 + 新增 `applyBuildingRanges`）；
  新增定向测试 `BattleBuildingAiRangeTest.java`（5 例：建筑半径来自 NPCCfg 1450、
  非建筑不受影响、配置缺失/为 0 回退、工厂接线源码锁、G2 配置链源码锁；
  用专用 typeId 91021/91022 隔离 `BattleSessions` 共享 `UnitConfigManager` 单例）。
- 真红：注释 `applyBuildingRanges` 调用后 1 例失败（1450→300），累计变体
  （注释调用 + 两个 setter 改 300/150）2 例失败后恢复重绿。
- 门禁：全量 `mvn test` 1799 例 0 失败；`python scripts/ci/check_all.py` 12 步全绿
  （encoding scanned=3183、hotswap-shape / layer-hygiene / java-size / docs 全 0）；
  `openspec validate --changes --specs` 166 passed 0 failed。
- 运行实证（数值取自归档
  `openspec/changes/archive/2026-12-07-fix-battle-building-ai-range/design.md`
  「实施与验证（2026-12-07 收尾）」，非本节自行推断）：classpath 覆盖启动 +
  注入 `CreateBattle battleId=89400`。修复前（`battleId=89100/89200`）建筑
  objGuid 1..14 的 `normalAttack` 命中 **0 次**；修复后
  `AI 4 normalAttack(skill=1150501)` 5 次（21004 我方箭塔）、
  `AI 9 normalAttack(skill=1150601)` 10 次（21005 对方箭塔），技能 ID 与
  `un32SkillType1` 逐字一致；gate 日志出现 `UsingSkillState`(240) 1 次、
  `LastingSkillState`(241) 8 次，同时 55/47/48/49/235/129 正常下发。
  最终数值由主 agent 补进归档 `design.md`，本节不编造统计值。

### 40.4 【待确认】（规则 5，不写成确定结论）

1. **AI 心跳节拍差异**：C++ `CSSGameUnit::OnGameUnitHeartBeat`
   （`SSGameUnit.cpp:83-105`，`:99-100` 调 `m_pAI->HeartBeat`）与 Java
   `BattleUnitCombatService.heartBeat:855` → `:941 ai.heartBeat` →
   `AiBehaviorService.heartBeat:135` / `HeroAiStateUtils:253`（100ms AI tick）
   的节拍与 accumulator 口径；归档 design.md 记为「C++ 每秒一次 AI 心跳 vs
   Java 每 tick AI tick 的节拍差异」，未做逐帧对抗验证，
   SHALL NOT 写成「节拍已对齐」。
2. **客户端「我方箭塔未实例化」是否按 `n32Camp` / `ReplaceID` 过滤**
   （G4，本轮不动）：14 条配置都带 `n32Camp` 与 `ReplaceID`
   （21004 `JLTPS001`、21005 `WLTPS001`），Unity 侧按阵营与场景预置 ID
   选择模型未在本轮验收，SHALL NOT 写成「客户端实例化已对齐」。
3. **真机全流程联调未闭环**：由用户实证给出；本轮以定向测试 + 生产落点 +
   运行实证替代，SHALL NOT 写成「真机全流程联调已通过」。
4. **`SkillStateSyncSystem` 攻击表现下发需 AI 真进入技能状态**：本轮只放宽半径，
   `UsingSkillState` / `LastingSkillState` 的次数与技能状态机推进节奏未对抗验证，
   SHALL NOT 写成「攻击表现已逐帧对齐 C++」。
5. **`GetSight` 的 `m_n32BelongPoint > 0 → GetPursueDist()` 分支**：Java
   `applyBuildingRanges` 恒取 `guardDist` / `getBaseAttackDist()`，对带归属点
   NPC（如祭坛兵）是否应改取 `pursueDist` 未验收；本轮只对
   `NpcAiKind.BUILDING` 生效，不写成全 AI 已对齐。
6. **`n32AttackDist` → `attackRange` 映射等价性**：C++ 把该值送入
   `SSGUParameterMgr.cpp:68` 的 `eEffectCAte_AttackDist` 属性组并参与技能准入，
   Java 直接用作 `AIConfigUtils.attackRange`；两条链在边界点上的一致性未逐句验证。

### 40.5 越界发现与交叉引用（本轮仅报告，未动手改）

- 归档 `design.md` 的 C++ 行号为近似值（`SSNPC.cpp:145-155` / `:225-300`、
  `SSAI_Building.cpp:16-40`），实测为 `SSNPC.cpp:148-161` / `:225-316`、
  `SSAI_Building.cpp:16-41`；`CsCfgManager.loadNpcCfg` 实测起于 `:162`。
  归档历史文字按「只增不改留档」SHALL NOT 修改，本节只记录实测口径。
- `SSNPC.cpp:265-284` 的 `eNPCChild_NPC_Per_AtkBuilding` /
  `eNPCChild_NPC_Per_Bomb` 优先目标特例与 `:292-295` 的 `maxDist` 二次上限，
  Java 侧未对齐也未验收，不属本轮范围。
- `AIConfigUtils.createBuildingDefault():84-93` 的 `skillUseProbability=0.2`
  在 C++ `CSSAI_Building` 中无对应随机门禁（`IfSkillUsable()` 即可开火），
  属 Java 自造参数，本轮按「不改默认值」保留。
- `BattleSessions` 共享 `UnitConfigManager` 单例导致的测试间污染属测试基建问题，
  本轮由主 agent 在测试中规避，doc-syncer 不改任何 Java 代码。
- 交叉引用：新增 details
  `details/06.4.1-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`；
  主文档 `02-C++战斗状态机与Battle生命周期.md` §21；索引登记
  `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md` 的本轮章节；
  与 `details/07.5.2-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`（GOAppear 门禁）、
  `details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md`（14 条静态建筑与 objGUID）、
  `details/06.3.1-AI-执行器与机器人行为树.md`（AI 角色分工）、
  `servers/common/details/01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md`（配置线格式）
  互补、不覆盖；§36/§37/§38/§39 原文不动。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 41. 建筑 AI 开火节流与普攻释放距离边界对齐（2026-12-07，change `align-battle-building-ai-parity`，已实施）

> 本节为文末追加小节，遵守只增不改：上文 §1~§40 原文一律不动、不重编号
> （特别不改 §40.4【待确认】与 §40.1 对齐状态表）。C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号经 ss 专用检索脚本
> （SCANNED FILES 26，非空）与 `--server ss --regex --include-docs`
> （SCANNED FILES 433，非空）实测并逐段 Read 复核，排除 `CommonCPlus/`
> 与 `ThirdFunc/`（`Vector3D.h` 仅作 `CanWatch` 契约核对例外）；
> Java 落点经 `git status --short` + 全库 grep 复核。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
> 本轮属 P2 逐句对抗验证收尾，销项 §40.4 第 1 / 第 6 条（以新增 41.3 说明，原文保留）。

### 41.1 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-07 实测） | 状态 |
| --- | --- | --- | --- |
| AI 心跳节拍 | `SSGameUnit.cpp:83-105` `OnGameUnitHeartBeat`，`:99-100` 每 tick 调 `m_pAI->HeartBeat`；`:98` `CheckRecover` 才是 1 秒节拍 | `BattleUnitTickSystem` 每 tick → `AiBehaviorService.heartBeat` | ✅ 逐句验证同节拍；§40.4 第 1 条为误述，见 41.3 |
| 开火节流来源 | `SSAI_Building.cpp:23` `IfSkillUsable()`；`SSSkill.cpp:240-275` `DoCoolDown` / `:277-304` `IfInCD`（`:288` CD 门禁）；`n32CoolDown=1300` | `BattleAiFactory.applyAttackIntervalFromSkill:85-97`（`:78` 调用）：从 `UnitConfig.npcSkillList` 第一个 `isNormalAttack() && getCooldownTime() > 0` 的技能取 `cooldownTime` 设 `attackInterval` | ✅ 本轮对齐（AI 层 1000ms 与技能层 1300ms 脱节已消除；技能层既有 CD 链未改） |
| 节流回退与非建筑边界 | C++ 无 AI 默认节流值，一律读技能配置 | 配置缺失 / 冷却为 0 / 非普攻 / `npcSkillList` 为空 → 保留 `AIConfigUtils:20` 默认 1000ms；仅 BUILDING 分支调用 | ✅ 已对齐（SOLDIER/WILD/DEFAULT 逐字不变，定向测试覆盖） |
| 原始碰撞半径 | `SSGameObject.h:125` `GetObjCollideRadius()` 返回 `m_n32CollideRadius`；`SSNPC.cpp:114` 取 `n32CollideRadius`（21004=150）；`SSGUParameterMgr.cpp:68` `n32AttackDist` 进 `eEffectCAte_AttackDist` | `UnitConfig.java:15` 新增 `public int rawCollisionRadius`；`UnitConfigManager.toNpcConfig:512` `cfg.rawCollisionRadius = Math.max(0, src.collideRadius)` | ✅ 本轮补齐；`toWorldRadius:723-728` 除 100（150→1.50）逐字未改，两份单位不混用 |
| 普攻释放距离 | `SSGameUnit.cpp:1197-1219` `IfInReleaseSkillRange`，`:1209-1210` `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist`；`SSSkill.cpp:232` 准入调用 | `AiBehaviorService.isInAttackRange:1070-1081` BUILDING：`range = attackRange + target.rawCollisionRadius`，`distance < range` | ✅ 本轮对齐（1450+150=1600；§40.4 第 6 条销项见 41.3） |
| 距离契约与比较符 | `Vector3D.h:49-53` `CanWatch` = `fX*fX + fZ*fZ < fSight*fSight`（XZ 严格小于） | `getDistance` XZ 欧氏距离；BUILDING `distance < range`，非 BUILDING 逐字保持 `distance <= config.getAttackRange()` | ✅ 本轮对齐边界点；非建筑语义未动 |
| 门禁接线 | `CSSSkill::IfSkillUsableWithNowTarget`（`SSSkill.cpp:206-238`）单点准入 | `selectTarget:297`/`:307`、`executeCombat:718` 改经 `isInAttackRange` 单点判定；`canChase=true` chaseRange 分支不变 | ✅ 已对齐（三处接线源码锁 + 真红） |
| 配置入口 | C++ 走对象链 `m_cpsNPCCfg`，无全局反查 | `resolveUnitConfig:1083-1093` 经 `GameUnitUtils.getConfigLookup(owner).getUnitConfig().getConfig(target)` 复用既有 `BattleConfigLookup` | ✅ 无全局反查表 / 无新增单例 |
| 常量与分层 | C++ 配置驱动 | 未新增 `static final` 常量；`BattleAiFactory` 实现 `InBattleService`（J1），`BattleSession` 保持薄 facade | ✅ 已对齐 |

### 41.2 关键语义与数值口径

- **决定性实证一（节拍订正）**：`SSGameUnit.cpp:83-105` 的 `OnGameUnitHeartBeat` 在 `:98`
  调 `CheckRecover(tTickSpan)`、`:99-100` `if (m_pAI != NULL) m_pAI->HeartBeat(...)`，
  AI 心跳**每 tick**，无 1 秒门禁；1 秒节拍在 `CheckRecover`（`:107-175`，
  `m_tRecoverTickCounter` 与 `m_tLastRecoverTime` 差 <1000 直接 return）。
  Java `BattleUnitTickSystem` 每 tick → `AiBehaviorService.heartBeat` 同节拍。
- **决定性实证二（CD 同源）**：`CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-41`，
  `:23` `IfSkillUsable()`）不自带节流；CD 由 `CSSSkill::DoCoolDown`
  （`SSSkill.cpp:240-275`，普攻 `:250`
  `(cpsCfg->n32CoolDown + cpsCfg->n32ReleaseMilsec) * attackSpeed / 1000`）
  写入 `tCooldownMilsec`，`IfInCD()`（`:277-304`，`:288`）判定。
  `SkillCfg_manager.xml:950` 起 1150501 块 `bIfNormalAttack=1`（`:955`）、
  `n32CoolDown=1300`（`:971`）；`:985` 起 1150601 块同构（`:990` / `:1006`）。
  Java 技能层 `SkillManager.startCastSkill` → `Skill.canCast` → `isInCooldown`
  已有 1300ms 兜底（`SkillConfigManager.toSkillConfig` 从 `src.coolDown` 设置），
  AI 层 1000ms 只是每 1000ms 做一次必然被拒的 `attack()`。
- **决定性实证三（距离边界）**：`SSGameUnit.cpp:1205-1211` 的 `bIfNomalAttack`
  分支用 `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist`
  做 `CanWatch`（`:1207-1208` 是注释掉的旧 `fReleaseDist` 版本，非生效式）；
  非普攻 `:1214` 才用 `pCfg->fReleaseDist + addedDist`。`Vector3D.h:49-53`
  的 `CanWatch` 是 XZ 平方距离严格小于。
  `NPCCfg.xml:1246-1299` 的 21004 为 `n32AttackDist=1450`（`:1257`）/
  `n32GuardDist=1450`（`:1261`）/ `n32CollideRadius=150`（`:1282`）/
  `un32SkillType1=1150501`（`:1289`）；`:1300-1350` 的 21005 同构为 1150601。
  ⇒ 有效射程 1450+150=1600、开火间隔 1300ms。
- **Java 落点分层**：装配期 `BattleAiFactory.applyBuildingRanges:61-79`
  → `applyAttackIntervalFromSkill:85-97`；运行期
  `AiBehaviorService.isInAttackRange:1070-1081` + `resolveUnitConfig:1083-1093`。
  `UnitConfigManager.toNpcConfig:512` 保留原始半径；配置链
  `codec.encode(SNPCCfg)` → `loadNpcCfgList` 由定向测试实证
  `rawCollisionRadius=150` 且 `collisionRadius=1.50`。
  **SHALL NOT 混用** `getCollisionRadius()`（世界半径 1.50）与 1450 相加。
- **分层 SHALL NOT 混淆**：节流值属装配期工厂注入，距离判定属运行期 service，
  均不放进 `BattleSession`；C++ / Unity / 配置原件只读、引用一律绝对路径。

### 41.3 订正 / 销项（只增不改，不改写 §40 原文）

1. **订正 §40.4 第 1 条**：「C++ 每秒一次 AI 心跳 vs Java 每 tick AI tick 的节拍差异」
   是**误述**——`SSGameUnit.cpp:99-100` 与 Java `BattleUnitTickSystem` 都是每 tick
   调 AI 心跳，1 秒门禁属于 `CheckRecover`（`:98`、`:107-175`），不是 AI 心跳。
   该条及 `02-C++战斗状态机与Battle生命周期.md` §21【待确认】第 1 条、
   `docs/cppToJava/servers/scene/00-索引.md` 上一轮【待确认】第 1 条、
   `details/06.4.1-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md` 的对应条目
   **原文保留不改写**，销项以本节说明。
2. **销项 §40.4 第 6 条与 §40.1「攻击半径来源」行**：`n32AttackDist` →
   `attackRange` 映射等价性已逐句验证：数值同源 1450，但
   `IfInReleaseSkillRange` 额外加 `GetObjCollideRadius()`（21004=150）并
   `CanWatch` 严格小于；Java 此前仅 1450、`<=` 准入、
   `SkillManager.startCastSkill` 无第二层技能距离校验，边界保守，
   本轮 BUILDING 分支已对齐（`attackRange + target.rawCollisionRadius`、`distance < range`），
   非 BUILDING 逐字保持 `<=`。
3. **仍待确认项照实留档**：`addedDist` 本轮按 0 处理；`GetPursueDist()` 的
   `GetSight` 分支；真机全流程联调由用户实证给出、SHALL NOT 写成已通过；
   G4「我方箭塔未实例化」属 Unity 场景资源事实（`pvp_001.prefab` 缺 1001 图
   objIdx 8/10），Java 侧无修项。

### 41.4 回归证据与运行实证

- 代码（`git status --short` + 全库 grep 实证生产调用点齐全）：4 个生产文件
  `config/UnitConfig.java` / `config/UnitConfigManager.java` /
  `ai/factory/BattleAiFactory.java` / `ai/AiBehaviorService.java`；
  新增定向测试 `BattleBuildingAiParityTest.java`（7 例：CD 驱动与非建筑不受影响、
  冷却为 0 / 非普攻 / 配置缺失回退、D2 经 `codec.encode(SNPCCfg)` → `loadNpcCfgList`
  得 raw=150 与世界半径 1.50、BUILDING 1450+150 严格小于边界与非 BUILDING `<=`
  逐字保持、接线源码锁、C++ 配置值锁；专用 typeId 91041~91046 / skillId 91505xx
  隔离进程级共享配置管理器）。
- 真红：同时注释 `applyAttackIntervalFromSkill` 调用 /
  `range += targetCfg.rawCollisionRadius` / `cfg.rawCollisionRadius` 赋值并把
  `distance < range` 改为 `<=`，得 **4 FAILURES**；单独把 `<` 改为 `<=` 得
  **2 FAILURES**（精确命中「SHALL 严格小于」断言）；恢复后 7 例重绿。
- 门禁：全量 `mvn test` **1806 例 0 failures / 0 errors**；
  `python scripts/ci/check_all.py` **12 步 ALL CHECKS PASSED**；
  `check_docs.py violations=0`；
  `openspec validate --changes --specs` **167 passed 0 failed**。
- 运行实证（`python scripts/lastwar.py build` + `run`）：本次启动
  `Load NPCCfg: ok=52` / `Load NewSkillCfg: ok=268`；注入
  `CreateBattle battleId=89300` 后 `[BattleSession-89300]` 建筑
  `AI 5 normalAttack(skill=1150501)` **4 次**、`AI 8/10 normalAttack(skill=1150601)`
  **13 次**，共 **17 次**；同塔相邻开火间隔约 **1.30~1.34s**（对齐 1300ms CD）；
  gate `Forwarded message 240/241 to client 1009` 共 **3 条**。
  本轮改动未造成建筑开火或技能状态下行回归。

### 41.5 【待确认】（规则 5，不写成确定结论）

1. **真机全流程联调**由用户实证给出；本轮以定向测试 + 生产落点 + 运行实证替代，
   SHALL NOT 写成「真机全流程联调已通过」。
2. **`addedDist`**：`IfInReleaseSkillRange` 第三参数本轮按 0 处理，
   未逐句验证全部调用点传入值（实测 `SSSkill.cpp:538` 存在传 `1000` 的调用点），
   SHALL NOT 写成「`addedDist` 恒为 0」。
3. **`GetPursueDist()` 的 `GetSight` 分支**仍属上一轮 change 的待确认项，
   本轮只对 `NpcAiKind.BUILDING` 生效，不写成全 AI 已对齐。
4. **C++ `DoCoolDown` 的攻速 / 前摇复合**（`SSSkill.cpp:250`）与 Java
   `attackInterval = cooldownTime` 的节拍等价性未做逐帧对抗验证；
   运行实证的 1.30~1.34s 只支持「约 1300ms」这一量级结论。
5. **G4 客户端「我方箭塔未实例化」**属 Unity 场景资源事实，Java 侧无修项；
   本轮不动 Unity，SHALL NOT 写成服务端已修复。

### 41.6 越界发现与交叉引用（本轮仅报告，未动手改）

- `SSSkill.cpp:538` 的 `IfInReleaseSkillRange(pcTarGU, cpsCfg, 1000)` 传
  `addedDist=1000`（`eSkillState_Releasing >= eSkillState` 分支），说明该参数并非恒 0；
  本轮按 0 处理，登记为 41.5 第 2 条，未改任何 Java 代码。
- C++ `DoCoolDown:250` 的普攻 CD 含 `n32ReleaseMilsec` 与 `attackSpeed` 复合，
  Java `SkillConfig.cooldownTime` 只承接 `src.coolDown`；既有技能层口径差，
  本轮未动，登记为 41.5 第 4 条。
- change 产物 `design.md` 的 Java 行号为实施前快照
  （`AiBehaviorService.getDistance:1065-1073`、`selectTarget:284`、
  `executeCombat:714`、`SkillManager.startCastSkill:442` 等）；本轮新增方法后
  实测 `isInAttackRange:1070`、`resolveUnitConfig:1083`、接线 `:297` / `:307` / `:718`。
  属行号漂移、非代码缺陷；归档历史文字按「只增不改留档」SHALL NOT 修改。
- 交叉引用：新增 details `details/06.4.2-AI-建筑AI开火节流与普攻释放距离边界对齐.md`；
  主文档 `02-C++战斗状态机与Battle生命周期.md` §22；索引登记
  `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md` 的本轮章节；
  与 `details/06.4.1-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`（上一轮 G1/G2）、
  `details/02.2.3-Battle主循环-泉水范围生命法力恢复与CheckRecover.md`（1 秒门禁归属）、
  `details/06.3.2-AI-SkillOutDist候选过滤与自动普攻执行器.md`（普攻射程属性组）
  互补、不覆盖；§36/§37/§38/§39/§40 原文不动。
- change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本节不涉。

## 42. 视野下行消息唯一性与 BuffEffect 模型边界对齐（2026-12-09，change `fix-battle-client-downlink-errors`，已实施）

> 本节为文末追加小节，遵守只增不改：上文 §1~§41 原文一律不动、不重编号。
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号经 ss 专用
> `search_scene_server.py --regex`（SCANNED FILES 36 / 26，非空）与通用
> `--server ss --regex`（SCANNED FILES 261，非空）实测并逐段 Read 复核，
> 排除 `CommonCPlus/` 与 `ThirdFunc/`；Java 生产落点经 `git status --short` + 全库 grep
> 复核（4 个本地 commit 已落地）。change 归档与 delta spec 同步主 spec
> 由主 agent 单点执行，本节不涉。

### 42.1 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-09 实测） | 状态 |
| --- | --- | --- | --- |
| 立即 Appear 与可见登记同源 | `SSightMgr.cpp:82-98` `AddSightObject`：`:91` `info.AddSight(pSight)` 后 `:94` `pObject->OnAppearInSight(...)`；`CheckObjectInSight:278-289` 仅 `false == IfHasSight` 才发 | `SightSystem.addSightObject:2150`（`:2183` `addVisibleObjectForWatcher` 写 `playerVisibleObjGuids` 成功 → `:2184` `onAppearInSight`） | ✅ 本轮对齐（与 `bindChildSightObject:921` / `seedRangeToCurrentWatchers:1886` 共用判重） |
| RangeEffect 唯一性 | `SSkillEffect_Range.cpp:257-280` `RangeEffect`(72) / `:282-292` `RangeEffectEnd`(73)，`uniqueid=m_un32UniqueID`；无 `uniqueid` 二次判重，依赖 sight 登记状态 | `seedRangeToCurrentWatchers:1828` 按 `addVisibleObjectForWatcher:1886` 收集 `needSendWatchers` 后批量 `sendRangeAppearToWatchers` | ✅ 本轮对齐（同一 watcher、同一 `uniqueid` 只发一次，定向测试真红 `expected 1 but was 2`） |
| BuffEffect 下发边界 | `SSkillEffect_Buf.cpp:280-299`/`:302-321` 是 `GSToGC::BuffEffect`(76) 唯一效果类构造点，`m_pCfg` 为 `SSkillModelBufCfg`（`:21-28`） | `SightNotifyService.buildBuffMsg:720`（`:729-731` `!isSkillModelBufCfg()` 返回 null；`:733-735` `effectId<=0` 门禁）；调用方 `:463`/`:493` 判 null 不下发 | ✅ 本轮对齐（等价 C++「非 Buf 模型不发 BuffEffect」） |
| `BuffEffect.effectid` 来源 | `SSkillEffect_Buf.cpp:290`/`:312` `set_effectid(m_pCfg->un32SkillModelID)`；配置链 `SSCfgMgr.cpp:1466-1482` → `AddSkillModelBufgCfg:560-563`（`eSkillEffectType_Buf`） | `EffectConfig.skillModelBufCfg`（`EffectConfig.java:28`/`:597`/`:601`）；`SkillConfigManager.toBufEffectConfig:1296` 由 `SSkillModelBufCfg.skillModelID` 置 `effectId` 并置位（调用点 `:674`） | ✅ 本轮对齐（`effectid = skillModelID = SkillCfg_buff.xml 的 un32ID`） |
| 非 Buf 模型落到 `BUFF` | C++ `SSCfgMgr.cpp:421-422` 把 `SSkillModelAccountCfg` 登记为 `eSkillEffectType_Caculate`，不会构造 `CSSSkillEffect_Buf` | `SkillConfigManager.applyEffectCateToConfig:1370` 兜底成 `EffectType.BUFF`（内部属性链需要），仍会创建 `BuffInstance` | ✅ 刻意保留内部链，仅截断表现层下行（`EffectType` ≠ 模型类型两层契约） |
| appear/disappear 语义 | `SSkillEffect_Buf.cpp:292`/`:314` `EBuffMsgStatus_Start/End`；`:289`/`:311` `uniqueid`；`:298`/`:320` `SendMsgToWatchers` | `buildBuffMsg` `state=0/1`、`uniqueid=buff.getBuffId()`、`time` appear 取剩余毫秒 / disappear 恒 0，`sendMsgToWatchersByType(SightMsgType.ALL, ...)` | ✅ state 0/1 语义未改；`time` 口径等价性见 42.4 |
| 协议与线程边界 | `GSToGC.proto:79-80`/`:83`（72/73/76）、`:1522`/`:1533`/`:1552` | 未改 proto / 未改 `BattleSession` / 未起虚拟线程 / 未新增单例或全局反查表 | ✅ 未触及 A1 / A2 / A7 / A8 |

### 42.2 关键语义与数值口径

- **D1 决定性实证**：`SSightMgr.cpp:265-296` `CheckObjectInSight` 在
  `pSight->IsInSight(pObject)` 且 `false == soInfo.IfHasSight(pSight)`（`:281`）时
  才 `AddSight` + `OnAppearInSight` + childSet 遍历；`AddWatcherAndCheck:43-67`
  与 `AddChildSightObject:101-119` 是另外两条入口，同样围绕同一份
  `SSightObjectInfo`。⇒ C++ 的「谁可见」与「给谁发」是同一份状态。
  Java 修复前 `addSightObject` 不写 `playerVisibleObjGuids`，
  `seedRangeToCurrentWatchers` 按 `addVisibleObjectForWatcher` 恒判「新可见」，
  造成同一 `RangeEffect.uniqueid` 双路径各发一次。
- **D2 决定性实证**：ss 专用脚本 `--module skill --regex` 对
  `BuffEffect|set_effectid|OnAppearInSight|OnDisappearInSight`（SCANNED FILES 36）
  命中 `GSToGC::BuffEffect` 仅在 `SSkillEffect_Buf.cpp:287/309`；其余效果类
  （`Caculate`/`Fly`/`Leading`/`Link`/`Move`/`Purification`/`Range`/`Summon`）
  的 `set_effectid(m_pCfg->un32SkillModelID)` 组的是各自消息类型。
- **客户端消费口径**：`EffectManager.cs:536-546` 用 `m_EffectMap` 按 `id` 去重，
  重复即 `:544` `"the id: ... has already exsited in EffectManager::AddEffect"`；
  `BuffManager.cs:105` `b.buffTypeID = typeID`，`:139`
  `ConfigReader.GetBuffInfo(b.buffTypeID)`，`:157` `if (b != null && bi.eFlyEffectID != 0)`
  未判 `bi` 空；`ConfigReader.cs:406` `ReadBuffConfig("Config/SkillCfg_buff")`、
  `:411-419` 查不到返回 null。
- **配置 ID 集合**：`SkillCfg_buff.xml` 三份实测 ——
  `cpp_lastwar/conf/CSBattleMgr/NewSkill/` 302 条、
  `central-server/src/main/resources/CSBattleMgr/NewSkill/` 302 条（与上者全等）、
  `unity_lastwar/Assets/Resources/Config/` 311 条；服务端集合 ⊆ 客户端集合，
  客户端多 160302~160310 九条。非 Buf 模型的 `skillModelID` 不在这 302 条内。
- **消息 ID**：`72`=`eMsgToGCFromGS_NotifySkillModelRange`、
  `73`=`...RangeEnd`、`76`=`eMsgToGCFromGS_NotifySkillModelBufEffect`
  （`GSToGC.proto:79-80`/`:83`）；`RangeEffect`/`RangeEffectEnd` message 在 `:1522`/`:1533`。

### 42.3 回归证据与运行实证

- 定向测试 `SightRangeEffectVisibilityTest#rangeEffectShouldNotBeSentTwiceForSameUniqueId`
  （旧行为真红 `expected 1 but was 2`）、
  `SightBuffSyncTest#shouldNotSendBuffEffectForNonBufModelConfig`（旧行为真红）；
  4 个本地 commit `24044533` / `ecb88196` / `207fb505` / `03558f4d`，
  每批 `mvn -q -pl scene-server,gate-server -am test`、
  `python scripts/ci/check_all.py` 12 步全绿、`openspec validate --changes` 通过。
- 修复前运行实证（`logs/gate-server.log`，2026-12-09 19:00:08 起）：
  `Forwarded message 72 to client 1023` 34 次、`Forwarded message 73` 32 次，
  成对出现（如 `:1834`/`:1836`、`:1975`/`:1977`、`:2093`/`:2095`），
  恰为 17 个 range 各重复一条；用户 Unity `output_log.txt` 对应
  17 个 "already exsited" LogError、16 个 `BuffManager.cs:157` NRE
  （105 个 NRE 中另 89 个是 `VirtualStickUI.cs:130`，属 C1 客户端固有缺陷）。
- 修复后真机复测一局由用户重启服务后给出，本节 SHALL NOT 写成「日志已收敛 / 联调已通过」。

### 42.4【待确认】

1. C++ `SSightObjectInfo.sightArray`（per object×sight）与 Java
   `playerVisibleObjGuids`（per watcher×object）在多 sight / 多 watcher 场景的等价性
   未逐帧对抗验证；本轮只验证「17 个 range 不再重复」的结果面。
2. `72` 34 次 / `73` 32 次相差 2 条，可推断为 2 个 range 在采样窗口内未消失，
   未逐条核对实例生命周期，不写成确定结论。
3. `BuffEffect.time`：C++ `GetUTCMiliSecond() - m_tBeginDotMilsec - n32EffectInterval`
   （`SSkillEffect_Buf.cpp:291`/`:313`）与 Java 剩余毫秒（appear）/ 0（disappear）
   等价性未逐句验证，本轮未改该字段。
4. 客户端 `SkillCfg_buff.xml` 多出的 9 条 ID（160302~160310）来源与用途未实证，
   不外推到其它配置表。
5. Java `RangeSightObject` 侧除 `playerVisibleObjGuids` 外是否还有等效保护，
   未做全链审计（C++ 无 `uniqueid` 二次判重）。
6. C1 的 89 个 `VirtualStickUI.cs:130` 摇杆 NRE 属 Unity 只读固有缺陷，
   本轮不改服务端时序（bootstrap 静默期属运行环境偶发）；是否另开 change 由用户裁定。

### 42.5 越界发现与交叉引用

- **行号口径（仅报告，未改码）**：`SightNotifyService.java:724` 注释与 change
  `proposal.md` / `design.md` 写的 `SSSkillEffect_Buf.cpp:287/309` 是
  `GSToGC::BuffEffect sMsg;` 构造行；`set_effectid` 实测 `:290`/`:312`，
  函数体 `:280-299` / `:302-321`。属行号口径差异、非代码缺陷。
- `SSkillEffect_Range.cpp:271` 的 `set_effectid(m_pCfg->un32SkillModelID)` 对应
  `SSkillModelRangeCfg` / Range 表，与 `BuffEffect.effectid` 同名不同表；
  Java Range 下行未做「是否 Range 型模型」的同类边界校验，本轮未动、仅登记。
- 交叉引用：新增 details `details/07.3.3-视野与广播系统-RangeEffect唯一性与BuffEffect模型边界.md`；
  主文档 `07-C++视野与广播系统.md` §7、`05-C++技能与效果系统.md` §10；
  索引登记 `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md`
  的本轮章节。与 `details/07.4.2-视野系统-AddSightObject函数分析与Java实现.md`、
  `details/07.3.1-视野系统-AOI与Watcher补发机制.md`、
  `details/05.3.1-Buff系统-互斥覆盖、周期触发与被动挂载边界.md`、
  `details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` 互补、不覆盖。
- change 的 D3（gate 断连上报 `GSToSS.UserOffLine(16388)`）与 D4（AI netinfo /
  进战竞态日志）属 gs / ss 消息门面边界，不在本节两条契约内；按 token 路由
  SHALL 各自落到对应服知识库。
- 本轮 C++ / Unity / 配置原件只读、引用一律绝对路径；未改 Java 代码、未 commit、
  未 push、未归档 change；归档由主 agent 单点执行。
## 43. 入场状态广播顺序订正（2026-12-10，change `fix-battle-enter-state-broadcast-order`，commit `b83b9b14`）

> 本节为文末追加小节，遵守只增不改：上文 §1~§42（含 §42.4 第 6 条
> 「C1 的 89 个摇杆 NRE 属 Unity 只读固有缺陷」）原文一律不动、不重编号。
> C++ / Unity 只读绝对路径根分别为 `C:/lastWar/Server_2015021/cpp_lastwar/`
> 与 `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用
> `search_scene_server.py --module battle --regex --include-docs`
> （SCANNED FILES 28，非空）与通用 `search_cpp_server.py --server ss --regex`
> （SCANNED FILES 436，非空）实测并逐段 Read 复核；Unity `.cs` 按 BOM
> （UTF-16 BOM / UTF-8 BOM）用 Python 解码后核对行号，
> 排除 `CommonCPlus/` 与 `ThirdFunc/`。change 归档与 delta spec 同步主 spec
> 由主 agent 单点执行，本节不涉。

### 43.1 定性纠错与根因

- **用户实证推翻上一轮定性**：同一个 Unity exe 连 C++ 服务器玩不报 89 个
  `VirtualStickUI.cs:130` 摇杆 `NullReferenceException`、连 Java 服务器才报。
  ⇒ **89 个摇杆 NRE 属 Java 侧入场通知顺序偏差，非客户端固有缺陷；
  Unity 仍只读、未改、也不需改**。归档 change
  `2026-12-09-fix-battle-client-downlink-errors/design.md` D4 的历史定性
  按「只增不改留档」冻结、SHALL NOT 改写或删除，以本节为准。
- 根因是「通知消息晚发 / 顺序颠倒」，不是服务端异常：
  `logs/scene-server.log` 全程 ERROR 0 条（WARN 6 条为上一轮已处理的
  netinfo / AI 噪音）。
- C++ 不变量：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:302-442`
  `CheckLoadingTimeOut` 在 `:327` `LoadMapConfigNpc()` 后，于 `:421-437`
  逐座位 `:431-432` 构造只含该玩家的 `cTempUserMap`、`:433`
  `pcHero->OnAppearInSight(cTempUserMap)` 下发英雄 GOAppear，
  `:435` `AddISSUserToSight`，**最后** `:438` `SetBattleState(eSSBS_Playing)`
  → `:144-162` `:150` 组 `BattleStateChange`、`:160` `BroadMsgToGC` 广播全体。
- 客户端口径：`C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs`
  `:3114-3122`（GOAppear 只在 `GS_Play` 处理）、`:3178-3181`
  （`masterguid` 命中 `IsLocalPlayer` 才写 `LocalPlayer`）、`:3281`
  `OnNetMsg_NotifyBattleStateChange` 的非重连分支 `:3378-3384`
  `eBS_Loading` 发 `eGameEvent_Loading`（`NextState=GS_Play`）、
  `:3385-3403` `eBS_Playing` 在 `curState >= GS_Play` 时
  `:3396-3401` `CloseLoading()`；
  `Assets/Scripts/Guis/UIPlay/VirtualStickUI.cs:126-133` `SendMove`
  在 `:130` 不判空直取 `LocalPlayer.RealEntity`。

### 43.2 本轮对齐状态表（登记 change / commit / 关键落点）

| 项 | C++ 原件 | Java 落点（2026-12-10 实测） | 状态 |
| --- | --- | --- | --- |
| 入场顺序：GOAppear 先、Playing 广播后 | `SSBattle.cpp:421-438`：`:433` 逐座位 `OnAppearInSight(cTempUserMap)` 后才 `:438` `SetBattleState(eSSBS_Playing)` → `:160` `BroadMsgToGC` | `BattleService.enterInProgress`（`BattleService.java:864`，修复后 `:888-892`）：`bootstrapBattleWorldIfNeeded` 后再 `broadcastBattleStateChange(IN_PROGRESS, 0)`（`:892`）；GOAppear 在 `bootstrapBattleWorldIfNeeded:908` 末尾 `broadcastToBattle`（`:1125`） | ✅ 本轮对齐（commit `b83b9b14`，定向测试 `BattleServiceHeroAppearNotifyTest#goAppearShouldBeSentBeforePlayingStateBroadcast` 旧顺序真红） |
| bootstrap 耗时可观测 | C++ 无对应日志（同一 actor 线程内顺序执行） | `:888` `bootstrapBegin` + `:890-891` `[BATTLE_BOOTSTRAP] enterInProgress bootstrap cost` INFO | ✅ 刻意补齐（Java 工程化差异，用于下一局实证 5.45s 静默） |
| `setStatus` 写入时机 | `SetBattleState` 在 `:438` 一次性写状态并广播 | `setStatus(IN_PROGRESS)` 仍在 bootstrap 之前（`:880`，供 bootstrap 内部判定） | ✅ 刻意保留（只调整广播语句顺序，不改状态写入 / `startBattle()`） |
| 协议与内容 | `GSToGC::BattleStateChange`（msgid 10）、`GOAppear` 由 `ISSightObject::OnAppearInSight` 组包 | `common/src/main/proto/GSToGC.proto:19`/`:21`（10/12）；`battle/model/BattleState.java:26` `IN_PROGRESS(3)` ↔ `eSSBS_Playing` | ✅ 未改协议、未改 GOAppear 组包内容与 `masterguid` |
| A1 / A2 / A3 / A8 边界 | actor 线程内顺序执行 | 未改 `BattleSession` / 未起虚拟线程 / 未新增单例或全局反查表 / 未改 msgpack 与线格式 | ✅ 未触及 |

### 43.3 回归证据与运行实证

- 修复前 `logs/gate-server.log:323-324` `18:59:40.829` 转发 `msgId=10`
  （state=3）给 client 1023；`:337` `18:59:48.188` 才
  `Forwarded message 12`（首个 GOAppear）⇒ **7.36 秒窗口**（7.359s）；
  `logs/scene-server.log:648-649` `18:59:40.827`
  `Broadcast battle state change: battleId=1, state=3`。
- bootstrap 7 秒构成（`logs/scene-server.log:650-702` 实测）：
  `18:59:40.827` state=3 → `18:59:42.120` 首个静态建筑（1.29s）→
  `18:59:42.597` `loadMapConfigNpc success ... created=14` →
  `18:59:48.047` 首个英雄 `Initialized GameUnit: 113`（5.45s 静默）→
  `18:59:48.073` `[BATTLE_BOOTSTRAP] done` → `18:59:48.188` GOAppear 到客户端。
  逐行核对 bootstrap 全为纯内存操作（配置管理器启动期加载、
  `loadMapConfigNpc` / `heroTypeAssigner.assign` / `calcHeroSpawn` /
  `initHeroRuntime` 无 sleep / wait / IO），剩余延迟属 JVM 层，靠新增耗时日志
  下一局实证，SHALL NOT 写成确定结论。
- 定向测试 `BattleServiceHeroAppearNotifyTest#goAppearShouldBeSentBeforePlayingStateBroadcast`
  （抓 `OrderPostToGC.othermsgid`，断言 GOAppear(12) 早于 state=3(10)），
  旧顺序真红；入场相关测试集与 `check_all.py` 全绿。
- `SSBattle_MsgPoster.cpp:243-304` `PostMsgToGC_EnterBattleState` 的
  `:260-269` 状态取值与 `:304` `case eSSBS_Playing` 属**单用户进场/重连
  当前状态回执**，不是 `:438` 的入场广播，本轮未改。

### 43.4【待确认】

1. 修复后真机复测一局由用户重启 Java 服务后给出（89 个摇杆 NRE 收敛、
   state=3 与 GOAppear 到达序）；本轮以定向测试 + 生产落点 + 修复前日志
   实证替代，SHALL NOT 写成「真机复测已通过 / 报错已全部消除」。
2. bootstrap 内部 5.45s 静默的 JVM 层归因未实证：只确认 bootstrap 全为
   纯内存操作，未锁定 GC / JIT / 类加载 / 线程调度等具体来源；
   本轮不压缩入场语义、不猜测，等 `[BATTLE_BOOTSTRAP] ... cost` 下一局实证。
3. C++ `SSBattle.cpp:431-433` 的 `cTempUserMap` **只含该玩家**、逐座位
   `OnAppearInSight`；Java `broadcastToBattle`（`BattleService.java:1125`）
   把聚合 `appearBuilder` **广播全体战斗用户**。两者在「GOAppear 早于状态
   广播」时序契约上一致，但 per-player 私有下发 vs 全体广播的收件人集合、
   视野建立时机（`AddISSUserToSight` `:435`）等价性未逐帧对抗验证，
   本轮未改该出口，SHALL NOT 写成已完整对齐。

### 43.5 越界发现与交叉引用

- 归档 change `2026-12-09-fix-battle-client-downlink-errors/design.md` 的 D4
  「客户端固有缺陷、Unity 只读不可改」已被用户实证推翻；归档历史文字
  SHALL NOT 修改，以本节与事实来源侧订正节为准。
- 行号漂移（仅报告，未改码）：本轮 change `design.md` 写 bootstrap
  GOAppear 在 `:1117`，当前 `BattleService.java` 实测 `:1125`
  （bootstrap `:908`、`broadcastBattleStateChange` `:1295`）；属实施前快照差异。
- 交叉引用：`details/07.3.3-视野与广播系统-RangeEffect唯一性与BuffEffect模型边界.md`
  文末「入场状态广播顺序订正（2026-12-10）」；主文档
  `07-C++视野与广播系统.md` §8、`02-C++战斗状态机与Battle生命周期.md` §23；
  索引登记 `details/00-索引与写作约定.md` 与
  `docs/cppToJava/servers/scene/00-索引.md` 的本轮章节。
  与 `details/07.3.2-视野与广播系统-广播分层与消息路由.md`、
  `details/02.2.1-Battle主循环-生命周期与重连恢复.md` 互补、不覆盖；
  §36/§37/§38/§39/§40/§41/§42 原文不动。
- 本轮 C++ / Unity / 配置原件只读、引用一律绝对路径；未改 Java 代码、
  未 commit、未 push、未归档 change；归档由主 agent 单点执行。

## 44. BattleBaseInfo(8) 唯一来源与进战时序订正（2026-12-10，change `align-battle-base-info-source`，commit `f2070370`）

> 本节为文末追加小节，遵守只增不改：上文 §1~§43（含 §42.4 第 6 条与 §43
> 既有结论）原文一律不动、不重编号。C++ / Unity 只读绝对路径根分别为
> `C:/lastWar/Server_2015021/cpp_lastwar/` 与
> `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用
> `search_scene_server.py --module battle --regex`（SCANNED FILES 20，非空）与
> 通用 `search_cpp_server.py --server cs`（SCANNED FILES 117 / MATCHES 0，
> 非空、真零命中）实测并逐段 Read 复核；Unity `.cs` 按 BOM（UTF-16 LE）用
> Python 解码后核对行号；Java 行号经 `grep -n` 实测、生产调用点经全库 grep +
> `git status --short` 复核，排除 `CommonCPlus/` 与 `ThirdFunc/`。
> change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

### 44.1 竞态根因与 C++ 唯一归属（D1）

- **日志时序实证**（`18:59:11.0 - 11.6`，`proposal.md` 重建）：
  CS `18:59:11.163` 提前发 msg 8 → 客户端 `18:59:11.207`
  `AskEnterBattle`(16386) → SS `18:59:11.210`
  `EnterBattle ignored: cannot resolve guid by netinfo: gsid=1, nsid=1023`
  回 `AskRet(2)` → SS `18:59:11.413/.414` `initSolderBorn` /
  `Created new battle session` → SS `18:59:11.439` 再发 msg 8 →
  客户端 `18:59:11.461/.464` 重试成功 ⇒ **254ms 重试是覆盖手段而非修复**。
- C++ 唯一来源：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:262-280`
  （`:263` 组 `CreateBattleResponse`、`:266` `PostMsgToCS`、`:268`
  `GSToGC::BattleBaseInfo sMsgBattle`、`:269-271` 填 battleid/mapid/
  `ifreconnect=false`、`:272-276` 循环、`:275`
  `PostMsgToGCLIULU` 逐真人下发）；
  `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:123-180`
  `CCSBattle::Start()` 只发 msg 9 与 `CSToSS.CreateBattle`
  （`:169` `PostMsgToGC(sBattleSeatPosInfoMsg, ...)`），
  `cpp_lastwar/CentralServer` 全库 `BattleBaseInfo` **零命中**
  （`--server cs` SCANNED FILES 117 / MATCHES 0）。
- C++ GS 绑定：`C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:19-32`
  （`:27` 判 msg 8、`:29` `m_User2SSInfoMap[n32GcNetID] = piSSInfo`、
  `:31` `PostToGameClient`）、`GSKernel_MainThread_GCMsgHandler.cpp:118-119`
  （`:124` `TransToSS`）⇒ 「可以进战」与「路由已就绪」同绑一条来自 SS 的 msg 8。
- 客户端口径：`C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`
  `OnNetMsg_NotifyBattleBaseInfo`，`:3458` 非重连分支立刻
  `EmsgToss_AskEnterBattle(pMsg.battleid)`，无延时/重试前置判断。

### 44.2 本轮对齐状态表

| 项 | C++ 原件 | Java 落点（2026-12-10 实测） | 状态 |
| --- | --- | --- | --- |
| msg 8 唯一来源 | `SSBattleMgr_CSMsg.cpp:268-276` 由 SS 建战成功后 `PostMsgToGCLIULU` 下发；`cpp_lastwar/CentralServer` 零命中 | 删除 `MatchmakingService.createBattle` 与 `GuideBattleCreationService.create` 的 `sendBattleBaseInfo` 调用及私有方法；全库生产构造点只剩 `BattleMessageService.sendBattleBaseInfo`（`:170` 调用、`:220` 方法、`:239-245`/`:254-259` 组包） | ✅ 本轮对齐（commit `f2070370`，`MatchmakingServiceBattleBaseInfoSourceTest` 真红验证 `expected: <true> but was: <false>`） |
| CS 座位表下发 | `CSBattle.cpp:125` / `:169` `PostMsgToGC(BattleSeatPosInfo)`（msg 9） | `MatchmakingService` `:368-381`（私有 `sendBattleSeatPosInfo` `:437`）、`GuideBattleCreationService` `:195-201`（私有 `:337`）保留；组包 / `CSToSS.CreateBattle` / 实例选择 / `registerBattleSnapshot` / `markPlayersAsync` 未改 | ✅ 未改（spec delta「座位表下发不受影响」Scenario） |
| SS 建战收尾顺序 | `SSBattleMgr_CSMsg.cpp:266` 先回 CS、`:268-276` 再发 msg 8 | `BattleMessageService` `:126-134` `updateUserNetInfo` → `:155` `addPlayerToBattle` → `:168` `startBattle` → `:169-171` `sendBattleBaseInfo` → `:173` `sendCreateBattleResponse`（本轮未改） | ✅ 既有即正确（msg 8 发出时 `(gsid,gcnid)` 必然可解析） |
| 进战兜底可观测 | C++ 分发层要求 `(piGSInfo, n32GCNSID)` 先解析出用户，未登记消息不入 battle | `ReportGCMsgHandler.handleAskEnterBattle`（`:168`，兜底 `:175-183`）：由 INFO `EnterBattle deferred to client retry` 恢复为 `:179` `LOGGER.warn("[BATTLE_FLOW] EnterBattle ignored: ...")` + 防御性注释（`:176-178`），`:181` `sendAskRet(..., 2)` 不变 | ✅ 本轮订正（上一轮 INFO 降级属噪音处理，非根治） |
| 协议常量 | `GSToGC::NotifyBattleBaseInfo` = 8、`NotifyBattleSeatPosInfo` = 9 | `common/src/main/proto/GSToGC.proto:17`/`:18`（未改） | ✅ 未触及 |
| A1 / A5 / A6 / A8 边界 | SS 唯一持有 msg 8、CS 无该下行 | 未改 `BattleSession` 线程边界 / 未起虚拟线程 / 未新增单例或全局反查表 / 未改 msgpack 与两种线格式 / 未照抄 C++ 无调用点死代码 | ✅ 未触及 |

### 44.3 Java SS 侧正确链与回归证据

- 顺序不变量（`BattleMessageService.java`，`grep -n` 实测）：`:122-134`
  `guid -> (gsid,gcnid)` 映射（`:126-129` 五重门禁、`:130-133`
  `updateUserNetInfo`，AI/占位玩家不登记）→ `:155` `addPlayerToBattle` →
  `:161-164` `pendingBaseInfo` 延后下发 → `:168` `startBattle` →
  `:169-171` 循环 `sendBattleBaseInfo` → `:173` `sendCreateBattleResponse`。
  `sendBattleBaseInfo`（`:220`）组 `GSToGC.BattleBaseInfo`（`:241` msgid、
  `:243` `setIfReconnect(false)`）与 `SSToGS.OrderPostToGC`
  （`:257` `setOthermsgid(...NotifyBattleBaseInfo_VALUE)`），`:261-266` 定向或广播下发。
- 唯一归属实证：全库 `grep -rnE --include=*.java`（`central-server` /
  `scene-server` / `gate-server` / `common` 的 `src/main`）对
  `sendBattleBaseInfo` / `NotifyBattleBaseInfo` /
  `eMsgToGCFromGS_NotifyBattleBaseInfo` 只剩 `central-server` 两处注释引用
  （`MatchmakingService.java:374`、`GuideBattleCreationService.java:198`）与
  `scene-server/BattleMessageService.java` 的 `:170`/`:220`/`:241`/`:257`。
- 定向测试：`MatchmakingServiceBattleBaseInfoSourceTest`（`createBattle`
  SHALL NOT 下发 msg 8、SHALL 仍下发 msg 9）、`GuideBattleCreationServiceTest`
  S5 改为「`times(1)` 且 CS 不下发 msg 8」；`tasks.md` 2.1/2.2 已勾
  （`check_all.py` 12 步全绿、`openspec validate --changes --specs` 通过），
  2.3 文档回写、2.4 归档未勾。本轮已本地 commit `f2070370`、工作区干净、
  change 活动待归档。

### 44.4【待确认】（规则 5，共 2 项）

1. 修复后真机复测一局由用户重启 Java 服务后给出：客户端首次
   `AskEnterBattle` 一次成功、`[BATTLE_FLOW] EnterBattle ignored: cannot resolve
   guid by netinfo` 不再出现、无需 254ms 重试；本轮以定向测试 + 生产落点 +
   修复前日志实证 + 全库构造点归零替代，SHALL NOT 写成「真机复测已通过 /
   竞态已实测消除」。
2. C++ GS `m_User2SSInfoMap` 客户端→SS 路由登记在 Java 侧无等价物：
   `gate-server/.../SceneMessageForwarder.java:107-110` 按
   `ConnectionServerType.SCENE_SERVER` 转发，无 `(nsid -> SS 实例)` 映射。
   日志实证 `18:59:11.207` 第一次 `AskEnterBattle` 已正确到 SS、只因 netinfo
   未登记被回 `AskRet(2)`、`18:59:11.464` 第二次成功 ⇒ 不属本轮成因；
   补等价映射属多实例路由治理，另开 change（design.md D3），本轮不改 gate
   路由，SHALL NOT 写成「Java 已完成等价对齐」。

### 44.5 越界发现与交叉引用

- 本轮改动跨 `cs`（建战时序）与 `ss`（进战通知）两服；按
  `.codebuddy/rules/移植文档沉淀规则.md` token 路由，CS 侧结论 SHALL 另落
  `docs/cppToJava/servers/central/`，不得全部堆到 `ss`；`proposal.md` Impact
  亦写「回写 `cs`（建战时序）与 `ss`（进战通知）知识库」。本节只登记 `ss` 份，
  不改 `servers/central/` 下任何文件，由主 agent 另行派单。
- 上一轮 change `fix-battle-client-downlink-errors` 把该 WARN 降级 INFO 的措辞
  「实测 254ms 后重试成功即可」随本轮源头修复失效；归档历史文字按
  「只增不改留档」SHALL NOT 改写或删除，以本节与事实来源侧订正节为准。
- 交叉引用：`details/07.3.3-视野与广播系统-RangeEffect唯一性与BuffEffect模型边界.md`
  文末「BattleBaseInfo(8) 唯一来源与进战时序订正（2026-12-10）」；索引登记
  `details/00-索引与写作约定.md` 与 `docs/cppToJava/servers/scene/00-索引.md`
  的本轮章节。与 `details/07.3.2-视野与广播系统-广播分层与消息路由.md`、
  `details/01.1.1-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md`、
  `details/02-Battle主循环-CS侧建战状态机Wait-Async-Play.md` 互补、不覆盖；
  §36/§37/§38/§39/§40/§41/§42/§43 原文不动。
- 本轮 C++ / Unity / 配置原件只读、引用一律绝对路径；未改 Java 代码、
  未 commit、未 push、未归档 change；归档由主 agent 单点执行。

## 45. 引导战 301 击杀表现对齐（2026-12-22，change `port-cpp-guide-battle-go-hall`，已实施、活动待归档）

### 45.1 本轮对齐状态表

| 项 | C++ 原件（绝对路径 + 实测行号） | Java 落点（`git status --short` 与全库 grep 复核） | 状态 |
|---|---|---|---|
| 301 条件与组包 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGuideBattle.cpp:287-329`（`:289` 条件、`:298-300` `GuideKillsInfo{guid=击杀者, npctype=死者}`） | `scene-server/.../battle/system/GuideKillNotifyService.java:57-74`（引导战门禁 + 两个条件分支 + 组包） | ✅ 已对齐（本轮新增） |
| 死亡事件入口 | `SSBattle.h:525` 虚声明、`SSGuideBattle.h:46` 覆写；`SSHero.cpp:2067` / `SSNPC.cpp:429` / `SSBattle_Func.cpp:315` 三个虚调用点 | `battle/system/UnitBroadcastListener.java:68` 单行委托 `owner.guideKillNotify.onUnitDead(unit, killer);` | ✅ 已对齐（薄委托，D2） |
| 下发通道 | `:308` `PostMsgToGCLIULU(pInfo->piUser->GetUserNetInfo(), pMsg, pMsg.msgid())` 给真人 | `BattleNotifyGateway.sendMsgToAllWatcher(msg, GuideKillConsts.MSG_ID_GUIDE_KILLS_INFO)`（D3） | ✅ 已对齐（下发对象按 D6 不照抄笔误） |
| 301 常量 | `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:166/290-295`（`eMsgToGCFromCS_GuideKillsInfo = 301`） | `battle/system/GuideKillConsts.java`（`MSG_ID_GUIDE_KILLS_INFO = 301`，J1） | ✅ 已对齐（新增常量类） |
| DI / 线程归属 | `CSSGuideBattle : CSSBattle` 虚函数覆写，由战斗线程死亡事件虚调用 | `@BattleScope` + 恰好一个 `InBattleService` + `@Inject`，`BattleUnitEventBridgeService` 构造参数经编译期图解析，全库无 `new GuideKillNotifyService` | ✅ 已对齐（A1 / A2 / DI 单轨） |
| 结束主链 | `SSBattleMgr_GCMsg.cpp:375-391`(16412) → `SSBattle.cpp:655-665` → `SSBattle_MsgPoster.cpp:112-148`(8310) | `AskQuickBattleEndMessageHandler` / `BattlePlayerStateMessageService.handleQuickBattleEnd` / `BattleService.finishBattle` / `reportFinishBattleToCentral` | ✅ 已实现（D1，本轮 SHALL NOT 重复补、零改动） |
| 薄钩子 | — | `GuideSpecializedLifecycle` 仅三个状态字段 | ✅ 未触及 |
| A5 / A6 / A8 边界 | 301 只在引导战覆写；`:324` `return` 后祭坛超级兵分支为死代码 | 五个 `.proto` 零改动、无第二个 301 认领者、未移植死代码、未补 16434 / 16407 / 8225 / `CompSSGuideBattle` | ✅ 未触及 |

### 45.2 关键语义与数值口径

- 条件逐字对齐 `SSGuideBattle.cpp:289` 的 `deadObj->IfHero() && pcReasonGO->IfHero() ||
  deadObj->IfNPC_Building()`（Java：`(unit instanceof Hero && killer instanceof Hero)` 或
  `(unit instanceof NPC && unit.getObjectType() == GameObjectType.BUILDING)`），
  外加 `guideAccess.supportsGuideBattleSpecialization()` 等价「只有 `CSSGuideBattle` 覆写才有 301」。
- `guid` 取击杀者（`killer.getObjectId()` 对齐 `pcReasonGO->GetObjGUID()`），
  `npctype` 取死者对象类型（`unit.getObjectType().getCode()` 对齐 `deadObj->GetObjType()`）；
  Unity 生成类 `C:/lastWar/Server_2015021/unity_lastwar/Assets/ProtobuMsg/GSToGC.cs:494-501/8050-8051`
  有 `GuideKillsInfo` 与 301 枚举但业务解析零命中（留【待确认】）。
- **D6**：`:308` 用 `pInfo`（而非 `pInfo[i]`）取 `GetUserNetInfo()` 属下标笔误，
  Java 按 `sendMsgToAllWatcher` 给每个真人各发一次；与 F3 的 `bFlag`/`aw` 跨玩家累积
  （有意状态累积，见 `servers/central/details/10-引导结算-专属结算奖励302与CS_Award配置.md` D5）
  性质不同，SHALL NOT 混为「一律照抄原件缺陷」。
- **D2**：业务规则与组包落 `@BattleScope` `InBattleService`，`onDead` 只做单行委托；
  SHALL NOT 注入 `BattleMessageOutbound`（`InBattleController`）造成 service → controller
  反向依赖；SHALL NOT 由 `new` 产生战斗内层次实例。
- **D5 数值口径（仅登记，属 `cs` 份）**：C++/Unity `BattleState`（`waiting=1, finish=5`，
  `GSToGC.proto:882-890` / `GSToGC.cs:8128-8140`）与 Java proto
  （`common/src/main/proto/GSToGC.proto:887-894`，`finish=4`）错位；8226 消费侧按 C++ 数值
  组包，Java 既有 `BattleStateChange` 广播口径不动，详见
  `servers/central/details/11-引导回大厅-8226消费侧双状态与协议数值错位.md`。

### 45.3 回归证据与运行实证

- 具名测试 `GuideKillNotifyServiceTest`（S29 英雄击杀英雄 / 建筑击毁各一条 301 且 guid /
  npctype 正确；S30 士兵或野怪死亡 / 非引导战 / 击杀者为 NPC 时零 301）、
  `BattleUnitEventBridgeServiceTest`（适配器构造器）；
  `GuideGoHallContractTest.s35` 源码语义锁（`@BattleScope` / `InBattleService` / `@Inject` /
  全库无 `new GuideKillNotifyService` / `onDead` 单行委托 / listener 无 `GuideKillsInfo`）。
- 四处真红（`tasks.md 3.2`，TR1 proto 追加字段 / TR2 SS 侧 8226 发送 /
  TR3 `new GuideKillNotifyService` / TR4 16434 发送）均使对应判据 FAIL（RED）、
  字节级恢复后 GREEN；`tasks.md 3.3` 实测 S6 / S12 / S20 三个既有语义锁无 301 / 8226
  零命中判据，本轮未改任何既有断言。
- `tasks.md` 组 1-3 与 4.1/4.2 已勾选，4.3 文档沉淀 / 4.4 本地提交未勾选；
  本节 SHALL NOT 写成「全量回归全绿 / 真机联调已通过 / 已归档」。

### 45.4 【待确认】（规则 5，不写成确定结论）

1. Unity 客户端对 `GuideKillsInfo`(301) 的业务解析与 `npctype` 数值口径未交叉验证，
   SHALL NOT 写成「客户端已对齐」。
2. `SSGuideBattle.cpp:308` `pInfo` 未下标化笔误的真机表现与 Java 逐真人各发一次的差异未实证。
3. `:322-327` 祭坛超级兵分支 `return` 后死代码的原意；本轮 SHALL NOT 移植。
4. 真机「英雄击杀 → 301 → 结束 → 8226 → 双状态 → 回大厅」全流程联调 AI 无法代跑，
   永远留【待确认】（与 F5 / `cs` 份 `details/11`【待确认】4 同源）。

### 45.5 越界发现与交叉引用

- 本轮改动跨 `cs`（8226 消费侧）与 `ss`（301 战斗内表现）两服；按
  `.codebuddy/rules/移植文档沉淀规则.md` token 路由，CS 侧结论 SHALL 另落
  `docs/cppToJava/servers/central/details/11-引导回大厅-8226消费侧双状态与协议数值错位.md`
  并登记 `servers/central/00-索引.md` `### 11`，不得全部堆到 `ss`；本节只登记 `ss` 份。
- 事实来源侧新增 `details/02.4.3-Battle主循环-引导战301击杀表现与SetCaseDeadReasonInfo.md`，
  索引登记 `details/00-索引与写作约定.md`「移植结论沉淀（2026-12-22）：change
  `port-cpp-guide-battle-go-hall`」（`### 02 - Battle主循环` 新增条目 + `### 同步登记位置`），
  导航入口 `docs/cppToJava/servers/scene/00-索引.md` 文末追加节；上文 §1~§44 原文不动。
- `details/02.1.3-Battle主循环-战斗结束规则与Finish结算链.md` 既有【待确认】
  「`SetCaseDeadReasonInfo` 未移植」已被本轮实施推翻，按「只增不改」保留原文段落；
  与 `details/02.4.2`（47/48 广播）、`details/02.1.2`（子类分派）、
  `details/03.1.2`（击杀归因）、`details/07.3.2`（广播分层）互补、不覆盖。
- `GuideKillConsts.java` 类注释行号写作 `GSToGC.proto:171`（实测 `:166` 才是 301、
  `:171` 为 `eMsgToGCFromGS_AddOneTask = 402`）属 Java 注释笔误，本轮只报告不改码。
- 协议契约归 `proto`（`docs/cppToJava/servers/common/`）、GS 转发通用机制归 `gs`；
  归档 change 历史文字冻结不改。本轮 C++ / Unity / 配置原件只读、引用一律绝对路径；
  未改 Java 代码、未 commit、未 push、未归档 change；归档由主 agent 单点执行。

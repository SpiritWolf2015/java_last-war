# 02-Battle主循环-CSSBattle与CSSGuideBattle子类分派

## 背景与范围

本文沉淀 C++ `SceneServer/SSBattleMgr` 中 `CSSBattle` 与 `CSSGuideBattle` 的子类分派逻辑，以及 Java `scene-server` 本轮对齐的 runtime specialization 边界。

本文聚焦：

- `SSBattle.h` 中 `CSSBattle` 的基类职责与扩展点；
- `SSGuideBattle.h/.cpp` 中 `CSSGuideBattle` 的 guide-only 状态与重写函数；
- `CreateBattle` 与 guide step 消息入口如何确保只有 `Guide1` 进入引导子类语义；
- Java 侧应如何通过 `GuideBattleSession` / factory 分派避免 guide 分支污染普通 battle。

不覆盖：完整技能、伤害、移动、视野算法细节；这些仍在对应模块文档中维护。

## 结论摘要

1. C++ 普通 battle 的主承载是 `CSSBattle`，它持有地图、效果、被动、视野、移动、出生、玩家槽位、状态计时等核心运行态。
2. C++ 引导 battle 不是通过普通 battle 上散落 `if (Guide)` 实现，而是通过 `CSSGuideBattle : public CSSBattle` 集中承接 guide-only 逻辑。
3. `SSBattleMgr_CSMsg.cpp::OnMsgFromCS_CreateBattle` 只在 `battletype == eBattleType_Guide1` 时创建 `CSSGuideBattle`，其余类型（包括 `Guide2`）走普通 `CSSBattle`。
4. `SSBattleMgr_GCGuideMsg.cpp::OnMsgFromGC_AskSSGuideStepComp` 通过 `dynamic_cast<CSSGuideBattle*>` 与 `GetBattleType() == eBattleType_Guide1` 双重校验，防止普通 battle 误处理 guide step。
5. `CSSGuideBattle` 的主要差异集中在：禁用选人/符文超时、受击规则、guide step 驱动出生与建筑可受击、guide NPC 出兵、祭坛刷兵、guide 结束与离线超时。
6. Java 本轮用 `GuideBattleSession extends BattleSession` 对齐 C++ 子类边界；`BattleSessionRuntimeFactory` 根据 `BattleType.GUIDE1` 创建 guide runtime，普通 `FREE/ROOM/MATCH/GUIDE2` 仍创建普通 runtime。
7. Java 的 `BattleState` 不因 guide runtime 分叉；guide 差异通过 hook 和 guide façade 承接，保持 `ESSBattleState` 对齐契约。

## 关键类与职责

### C++ `CSSBattle`

源码：`SceneServer/SSBattleMgr/SSBattle.h`

关键职责：

- 保存 battle 类型与状态：`m_eBattleType`、`m_eBattleState`、`m_tBattleStateTime`、`m_tBattlePlayTime`。
- 持有核心系统：`CSSEffectMgr`、`CSSPassiveSkillMgr`、`CSSightMgr`、`CSSMoveMgr`、`CSSVMBornMgr`、`CSSAltarSev`、`SSSolderSev`。
- 承接主生命周期：`OnHeartBeat`、`DoPlayHeartBeat`、`SetBattleState`、`Finish`。
- 暴露可被子类改写的虚函数：
  - `CheckSelectHeroTimeout(...)`
  - `CheckSelectRuneTimeout(...)`
  - `CheckPlayTimeout(...)`
- 提供大量 Ask API：选英雄、选符文、移动、购买复活、技能/攻击等。

### C++ `CSSGuideBattle`

源码：`SceneServer/SSBattleMgr/SSGuideBattle.h/.cpp`

关键成员：

- `m_ObjCompTask`：记录对象完成过的 guide 任务。
- `m_CurtBornSolder`：当前正在进行的 guide 出兵任务。
- `m_CurtBuildBeHurt`：当前允许受击的建筑阶段配置。
- `m_NoHurtHero`：处于新手保护/无敌态的玩家英雄。
- `m_BrokenAltarId`：已破坏祭坛集合，用于超级兵逻辑。

关键函数：

- `CheckObjCanBeHurt(...)`：guide 专用受击规则。
- `CheckBornSolderOrHero(...)`：guide step 主入口。
- `AddGuideHero(...)`：按配置出生 guide AI 英雄。
- `AddGuideNpc(...)` / `OnBornNPCFunc(...)`：按 step 注册并周期出 guide 士兵/NPC。
- `CheckStopBornSolder(...)`：按 closeTaskId 关闭出兵。
- `CheckAndSetAltarBeHurt(...)`：按 step 放开指定建筑受击。
- `DoAltarBornMonster(...)`：祭坛刷兵。
- `CheckPlayTimeout(...)`：所有玩家离线时以 guide 结束类型收尾。
- `OnBattleFinish()`：调用 `Finish(eBattleEnd_Guide, 1)`。

### Java 承载点

- `BattleSession`：普通 `CSSBattle` 对应的 runtime façade。
- `GuideBattleSession`：本轮新增，对齐 `CSSGuideBattle` 的 guide runtime 边界。
- `BattleSessionRuntimeFactory`：本轮新增/更新分派点，按 `BattleType` 决定创建普通或 guide runtime。
- `BattleGuideEventService`：guide step 到规则/出兵状态的编排服务。
- `GuideBattleEventRule` / `BattleHurtRuleService`：guide 受击规则与运行态。
- `BattleSpawnSystem`：guide born soldier / common wild monster / altar born soldier 的 tick 承载点。

## 核心函数与调用链

### C++ 建战分派链

```text
CSSBattleMgr::OnMsgFromCS_CreateBattle
  -> parse CSToSS::CreateBattle
  -> if battletype == eBattleType_Guide1
       new CSSGuideBattle(battleid, battletype, this)
     else
       new CSSBattle(this, battletype, battleid)
  -> LoadMapData(mapid)
  -> InsertUser / AddUser / AI slot init
  -> 注册到 battle map
```

关键点：`Guide1` 是唯一显式进入 `CSSGuideBattle` 的 battle type。

### C++ guide step 链

```text
CSSBattleMgr::OnMsgFromGC_AskSSGuideStepComp
  -> m_pMsgBattle->GetUserBattleInfo(m_pMsgUser)->pcHero
  -> parse GCToSS::AskSSGuideStepComp
  -> dynamic_cast<CSSGuideBattle*>(pHero->GetCurBattle())
  -> 校验 pBattle != NULL
  -> 校验 pBattle->GetBattleType() == eBattleType_Guide1
  -> CSSGuideBattle::CheckBornSolderOrHero(pHero, msg)
  -> 记录 guide step battle log
```

这个入口体现了两层防护：runtime 类型必须是 guide 子类，battle type 也必须是 `Guide1`。

### Java 本轮分派链

```text
BattleMessageService.handleCreateBattle
  -> EnhancedBattleSessionManager.createBattleWithId
  -> BattleSessionRuntimeFactory.createStartedRuntime
  -> if battleType == GUIDE1
       new GuideBattleSession(...)
     else
       new BattleSession(...)
  -> registerBattle(battleId, battleInfo, battleSession)
```

占位 battle 被真实 `CreateBattle` 刷新时，如果普通/guide specialization 不匹配，`EnhancedBattleSessionManager` 会重建 runtime，避免普通占位 session 被错误刷新成 guide battle。

### Java guide step 链

```text
ReportGCMsgHandler.handleGuideStepComp
  -> EnhancedBattleSessionManager.submitPlayerMessageByUser
  -> VirtualThreadBattleMessageProcessor.handleGuideStepComp
  -> VirtualThreadBattleMessageHandler.handleGuideStepComp
  -> BattleSession.submitCommand(s -> s.handleGuideStepComp(uid, msg))
  -> BattleSession.handleGuideStepComp
       校验 supportsGuideBattleSpecialization()
       校验 battleType == GUIDE1
       -> BattleGuideEventService.handleGuideStepComp
```

这对应 C++ `dynamic_cast + Guide1` 双重校验。

## 算法语义 / 技术细节

### 1. `CSSGuideBattle` 构造时直接切到 Loading

`CSSGuideBattle(UINT64 bid, EBattleType btype, CSSBattleMgr* owner)` 调用基类构造后：

- 初始化 guide 运行态 map；
- `SetBattleState(eSSBS_Loading, FALSE)`；
- 清理破坏祭坛列表。

这说明引导战斗不完全走普通战斗的选英雄/选符文倒计时。Java 当前仍保持统一 `BattleState.SELECTING_HERO` 起点，后续如果要逐字补齐，需要谨慎评估 `BattlePhase` 与客户端进场流程影响。本轮只建立 specialization hook，不直接改变状态起点。

### 2. `CheckObjCanBeHurt` 是 guide 子类的核心差异

C++ 规则包括：

- 玩家英雄处于 `m_NoHurtHero` 时不可受击；
- 建筑未开放阶段时不可受击；
- 配置命中的祭坛/基地/箭塔才可受击；
- 建筑攻击者可直接放行；
- 非 AI 玩家英雄攻击默认放行。

Java 已用 `GuideBattleEventRule` 承接：

- `invincibleHeroGuids` 对应 `m_NoHurtHero`；
- `hurtableBuildingConstraints` 对应 `m_CurtBuildBeHurt`；
- `npcTypeId + objType + atkType` 对齐配置维度。

本轮把 rule 的默认启用归属收口到 `GuideBattleSession`，普通 runtime 不再因 guide step 误触发而隐式创建 rule。

### 3. guide step 是脚本状态推进器

`CheckBornSolderOrHero` 按 `dtype` 分发：

- `NextStep`：检查是否关闭出兵；
- `CompTask`：记录任务完成、关闭出兵、放开建筑受击；
- `BornSolder`：读取 `SGuideSolderCfg` 并调用 `AddGuideNpc`；
- `BornHero`：读取 `SGuideHeroCfg`，出生 AI 英雄，必要时给玩家英雄加怒气并加入无敌集合。

Java 侧 `BattleGuideEventService` 已覆盖主干：`ebornhero`、`ebornsolder`、`nextstep`、`ecomptask`，并与 `GuideBornNpcConfigManager`、`GuideHurtBuildConfigManager`、`BattleSpawnSystem` 形成闭环。

### 4. guide 出兵是 battle tick 中的运行态

C++ `m_CurtBornSolder` 由 guide step 添加，`OnBornNPCFunc(tTickSpan)` 周期检查：

- 到时后按 `vecObjIdCfg[curtBornSolderPos]` 创建 NPC；
- 普通阵营设置路径；
- `AllEnemy` 野怪设置出生点/归属点并注册到 `VMBornMgr`；
- 根据 `bornAheadTimeCfg` / `bornSpaceTimeCfg` 更新下一次出生时间。

Java 已由 `BattleSpawnSystem` 与 `BattleSession.processGuideBornSoldier` 承接，本轮不重复实现，只把 guide 行为归属放到 `GuideBattleSession` 的 specialization 边界。

### 5. guide 生命周期 hook 不改变状态枚举

C++ `CSSGuideBattle` 继承 `CSSBattle`，复用 `ESSBattleState`，只改写若干行为：

- `CheckSelectHeroTimeout` / `CheckSelectRuneTimeout` 空实现；
- `CheckPlayTimeout` 所有玩家离线时 `Finish(eBattleEnd_Guide, 0)`；
- `OnBattleFinish` 使用 guide end type。

Java 本轮新增 `processSpecializedHeartbeat`、`processSpecializedTimeout`、`onBattleFinished` hook，为后续逐步补齐这些差异提供落点，同时保持 `BattleState` 不分叉。

## 为什么这样设计

C++ 用继承表达“普通 battle 与 guide battle 的职责隔离”，不是在所有战斗函数中到处判断 battle type。Java 之前以组合服务逐步迁移 guide 规则是合理的，但缺少最上层 runtime 边界；一旦继续迁移 `CSSGuideBattle.cpp` 长尾函数，普通 battle 会越来越容易被 guide 分支污染。

本轮选择 `GuideBattleSession extends BattleSession` 是低风险做法：

- 外部 registry / manager 仍只暴露 `BattleSession`；
- factory 是唯一创建分派点；
- 已有 `GuideBattleEventRule`、`BattleGuideEventService`、`BattleSpawnSystem` 不重复实现；
- 子类只承接能力标识、默认 guide rule、生命周期 hook。

## 优点 / 局限 / 坑点

### 优点

- 对齐 C++ 的子类边界，后续迁移 `CSSGuideBattle` 长尾函数有稳定落点。
- 普通 battle 的默认路径更干净，`FREE/ROOM/MATCH/GUIDE2` 不隐式启用 guide rule。
- guide step 入口具备类似 C++ `dynamic_cast + Guide1` 的双重保护。

### 局限

- `CSSGuideBattle` 构造即进入 `Loading` 的语义尚未直接改 Java 状态起点。
- `CheckPlayTimeout` 与 `OnBattleFinish` 当前只建立 hook，完整 guide end type、日志、奖励/通知语义仍需后续继续迁移。
- `GUIDE2` 当前按 C++ SceneServer 创建路径暂保持普通 runtime；如果其它链路要求其成为 guide runtime，需要单独验收。

### 坑点

- 不要把 `BattleType.GUIDE1/GUIDE2` 都直觉性地视作 `CSSGuideBattle`；当前 C++ `SSBattleMgr_CSMsg.cpp` 只对 `Guide1` 特化。
- 不要在普通 `BattleSession.handleGuideStepComp` 中直接调用 `BattleGuideEventService`，否则普通 battle 会因为异常消息隐式创建 guide rule。
- `BattleState` 不应因 guide 子类新增枚举值；C++ guide 也是复用 `ESSBattleState`。

## Java 迁移提示

本轮 Java 已落地：

- 新增 `GuideBattleSession extends BattleSession`；
- `BattleSessionRuntimeFactory` 按 `BattleInfo.BattleType.GUIDE1` 创建 guide runtime；
- `EnhancedBattleSessionManager` 在占位 runtime 与真实建战类型 specialization 不一致时重建 runtime；
- `BattleSession.handleGuideStepComp` 增加 `supportsGuideBattleSpecialization()` 与 `BattleType.GUIDE1` 双重校验；
- guide runtime 构造时默认启用 `GuideBattleEventRule`；
- 新增 specialization heartbeat / timeout / finish hook；
- 回归覆盖普通 runtime、guide runtime、guide step gating、guide rule 隔离与 `BattleState` 契约。

后续继续迁移建议：

1. 深挖 `CSSGuideBattle::CheckPlayTimeout` 与 `CSSBattle::CheckPlayTimeout` 的完整差异，再决定 Java timeout hook 是否需要真实结束 battle。
2. 深挖 `CSSGuideBattle::OnBattleFinish` 的结果上报、日志、奖励和客户端通知，再补 `onBattleFinished` hook。
3. 如果要处理 `GUIDE2`，必须先从 CentralServer 创建链和客户端触发链确认它是否应进入 guide runtime。

## 源码定位

### C++

- `SceneServer/SSBattleMgr/SSBattle.h`
  - `EBattleType`：119-126
  - `ESSBattleState`：128-135
  - `CSSBattle`：137 起
  - 虚函数：`CheckSelectHeroTimeout`、`CheckSelectRuneTimeout`、`CheckPlayTimeout`
- `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp`
  - `CSSBattleMgr::OnMsgFromCS_CreateBattle`
  - `eBattleType_Guide1 -> new CSSGuideBattle`
- `SceneServer/SSBattleMgr/SSBattleMgr_GCGuideMsg.cpp`
  - `CSSBattleMgr::OnMsgFromGC_AskSSGuideStepComp`
  - `dynamic_cast<CSSGuideBattle*>` 与 `eBattleType_Guide1` 校验
- `SceneServer/SSBattleMgr/SSGuideBattle.h`
  - `CSSGuideBattle : public CSSBattle`
  - guide-only 成员与函数声明
- `SceneServer/SSBattleMgr/SSGuideBattle.cpp`
  - 构造与 `SetBattleState(eSSBS_Loading, FALSE)`
  - `CheckObjCanBeHurt`
  - `CheckBornSolderOrHero`
  - `AddGuideHero` / `AddGuideNpc` / `OnBornNPCFunc`
  - `CheckStopBornSolder` / `CheckAndSetAltarBeHurt`
  - `DoAltarBornMonster`
  - `CheckPlayTimeout`
  - `OnBattleFinish`

### Java

- `battle/manager/BattleSession.java`
  - 普通 runtime facade
  - guide step gating
  - specialization hook
- `battle/manager/GuideBattleSession.java`
  - guide runtime 边界
- `battle/manager/BattleSessionRuntimeFactory.java`
  - runtime 创建分派
- `battle/manager/EnhancedBattleSessionManager.java`
  - specialization 不匹配时重建 runtime
- `battle/system/BattleGuideEventService.java`
  - guide step 编排
- `battle/system/GuideBattleEventRule.java`
  - guide 受击规则
- `battle/system/BattleHurtRuleService.java`
  - guide rule lazy-init 与 checker 挂载
- `battle/system/BattleSpawnSystem.java`
  - guide born soldier / altar/common wild monster tick

---
status: current
owner: lastwar-docs
token: ss
updated: 2026-11-28
---

# SSBattle.h 接口分析文档

> 本文档详细分析 C++ 场景服务器的 `SSBattle.h` 文件，包括所有类、结构体、枚举、字段、函数，按业务逻辑模块分组说明，并标注每个函数体所在的 cpp 实现文件。

**头文件**: `SceneServer/SSBattleMgr/SSBattle.h`
**实现文件**:
- `SSBattle.cpp` - 核心实现（构造/析构、心跳、状态管理、视野、消息发送、GameObject 管理、移动代理）
- `SSBattle_AskHandler.cpp` - 用户操作处理（选英雄、移动、攻击、技能、购买复活等）
- `SSBattle_Func.cpp` - 功能函数（NPC 出生/死亡、野怪、祭坛、OB 系统、提示）
- `SSBattle_Log.cpp` - 战斗日志
- `SSBattle_MsgPoster.cpp` - 消息广播（发给 GC、CS）
- `SSBattle_Scene.cpp` - 场景相关（地图加载、进入/离开战斗、同步状态、野怪/出兵）

---

## 1. 依赖与前向声明

### #include 依赖
- `stdafx.h`
- `boost/shared_ptr.hpp`
- `hash_map`, `set`, `random`

### 前向声明（Forward Declarations）
以下类仅声明指针，不引完整头文件，降低编译依赖：
- `CSSGameObject`, `CSSGameUnit`, `CSSNPC`, `CSSHero`, `CSSArea`
- `CSSAltarSev`, `CSSEffectMgr`, `CSSEffectSightCB`, `CSSOBSev`
- `CSSPassiveSkillMgr`, `CSSight`, `ISSightObject`, `ISSightLight`
- `SFindPathInfoNew`, `CSSMoveMgr`, `CSSightMgr`, `ISSMoveObject`
- `CSSVMBornMgr`, `CSSBattleMgr`, `SSSolderSev`

---

## 2. 类型定义（Typedefs）

| 别名 | 原始类型 | 说明 |
|------|----------|------|
| `GameObjectMap` | `std::hash_map<UINT64, CSSGameUnit*>` | GameObject 的快速查找表，key=GUID |
| `GuideNPCHeroReBornDelayTime` | `std::map<INT32, NPCHeroCfg>` | 引导模式 NPC 英雄复活延迟时间 |
| `GuideNPCHeroRebornTime` | `std::map<INT32, NPCHeroCfg>` | 引导模式 NPC 英雄复活时间 |

---

## 3. 结构体（Structs）

### 3.1 SBattleResult
**用途**: 记录单个玩家在战斗中的统计数据。

| 字段 | 类型 | 说明 |
|------|------|------|
| `un32SaveTime` | `UINT32` | 保存时间 |
| `un32DeadTimes` | `UINT32` | 死亡次数 |
| `un32KillHero` | `UINT32` | 击杀英雄数 |
| `un32KillNpcs` | `UINT32` | 击杀 NPC 数 |
| `un32KillBuilding` | `UINT32` | 击杀建筑数 |
| `un32ContinueKills` | `UINT32` | 连续击杀数 |
| `un32MaxKills` | `UINT32` | 最大连杀 |
| `un32CpGet` | `UINT32` | 获取 CP 量 |
| `un32CpUsed` | `UINT32` | 使用 CP 量 |
| `un32Lv` | `UINT32` | 等级 |

### 3.2 SBattleUserInfo
**用途**: 存储战斗内每个座位对应的玩家信息。

| 字段 | 类型 | 说明 |
|------|------|------|
| `piUser` | `CSSUser*` | 关联的用户对象 |
| `pcHero` | `CSSHero*` | 关联的英雄对象 |
| `un32HeroTypeID` | `UINT32` | 选择的英雄类型 ID |
| `bIfHeroChoosed` | `BOOLEAN` | 是否已选英雄 |
| `un16GrpID` | `UINT16` | 组 ID（阵营） |
| `un16RunePage` | `UINT16` | 符文页索引 |
| `bIfOB` | `BOOLEAN` | 是否 OB 观察者 |
| `bIfGM` | `BOOLEAN` | 是否 GM |
| `asBattleResult` | `SBattleResult` | 战斗结果统计 |
| `bIfLoadComplete` | `BOOLEAN` | 是否加载完成 |
| `bIfReconnect` | `BOOLEAN` | 是否重连 |
| `un16Pos` | `UINT16` | 座位位置（1-based） |
| `un64Guid` | `UINT64` | AI 机器人需要 |
| `stNickName` | `string` | 昵称 |
| `offLineTime` | `TIME_MILSEC` | 掉线时间 |
| `ifAI` | `BOOLEAN` | 是否 AI 托管 |
| `un32AIChooseRandomNum` | `UINT32` | AI 选英雄随机延迟 |
| `tAiNextSelectHeroTime` | `TIME_MILSEC` | AI 下次选英雄时间 |
| `un8AIChooseTimes` | `UINT8` | AI 选英雄尝试次数 |

**方法**:
- `IfNoGameUnit()` - 判断该座位是否没有玩家/AI（`piUser==NULL && ifAI==FALSE`）

### 3.3 CSSBattle::DelaySendMsg（内部结构体）
**用途**: 延迟发送消息给一批用户，用于 timing 控制。

| 字段 | 类型 | 说明 |
|------|------|------|
| `beginSendTime` | `TIME_MILSEC` | 开始发送时间 |
| `delayTime` | `INT32` | 延迟毫秒数 |
| `msgStr` | `string` | 序列化后的消息内容 |
| `n32MsgID` | `INT32` | 消息 ID |
| `pUsers` | `vector<SUserNetInfo>` | 目标用户网络信息列表 |

---

## 4. 枚举（Enums）

### 4.1 EBattleType
**用途**: 战斗类型。

| 值 | 名称 | 说明 |
|----|------|------|
| 0 | `eBattleType_Free` | 自由模式 |
| 1 | `eBattleType_Room` | 房间模式 |
| 2 | `eBattleType_Match` | 匹配模式 |
| 3 | `eBattleType_Guide1` | 引导1 |
| 4 | `eBattleType_Guide2` | 引导2 |

### 4.2 ESSBattleState
**用途**: 战斗状态机状态。

| 值 | 名称 | 说明 |
|----|------|------|
| 0 | `eSSBS_SelectHero` | 选择英雄阶段 |
| 1 | `eSSBS_SelectRune` | 选择符文阶段 |
| 2 | `eSSBS_Loading` | 加载中 |
| 3 | `eSSBS_Playing` | 战斗中 |
| 4 | `eSSBS_Finished` | 已结束 |

---

## 5. CSSBattle 类完整分析

### 5.0 静态常量

| 常量 | 值 | 说明 |
|------|-----|------|
| `c_tSelectHeroTime` | `60000` ms | 选英雄阶段超时时间 |
| `c_tSelectRuneTime` | `10000` ms | 选符文阶段超时时间 |
| `c_tLoadTime` | `10000` ms | 加载阶段超时时间 |

---

### 5.1 构造 / 析构

#### `CSSBattle()`
- **实现文件**: `SSBattle.cpp:31`
- **说明**: 默认构造函数（内联，基本为空）。

#### `CSSBattle(CSSBattleMgr* pOwner, EBattleType type, UINT64 battleID)`
- **实现文件**: `SSBattle.cpp:35-71`
- **说明**: 带参构造函数，初始化所有成员：
  - 设置战斗状态为 `eSSBS_SelectHero`
  - 创建 `CSSEffectMgr`、`CSSPassiveSkillMgr`、`CSSightMgr`、`CSSMoveMgr`、`CSSVMBornMgr`、`CSSAltarSev`、`CSSOBSev`、`SSSolderSev`
  - 初始化随机引擎 `m_Generator`

#### `~CSSBattle()`
- **实现文件**: `SSBattle.cpp:73-129`
- **说明**: 析构函数，清理所有资源：
  - 踢出所有用户 `KickoutAllUser()`
  - 删除所有 `CSSGameUnit` 对象
  - 删除 `m_pPassiveSkillMgr`、`m_pEffectMgr`、`m_pSightMgr`、`m_pMoveMgr`、`m_SSVMMgr`、`m_SolderSev`
  - 删除 `m_cGameObjectArray`
  - 清理 `m_DealySendMsgSet` 中的延迟消息

---

### 5.2 Getter 方法（内联，SSBattle.h 中直接实现）

| 方法 | 返回类型 | 说明 |
|------|----------|------|
| `GetEffectMgr()` | `CSSEffectMgr*` | 获取效果管理器 |
| `GetPassiveSkillMgr()` | `CSSPassiveSkillMgr*` | 获取被动技能管理器 |
| `GetSightMgr()` | `CSSightMgr*` | 获取视野管理器 |
| `GetVMBornMgr()` | `CSSVMBornMgr*` | 获取虚拟怪物出生管理器 |
| `GetMoveMgr()` | `CSSMoveMgr*` | 获取移动管理器 |
| `GetMapCfg()` | `const SMapCfg*` | 获取地图配置 |
| `GetRandomEngine()` | `std::default_random_engine&` | 获取随机数引擎 |
| `GetBattleMapId()` | `UINT32` | 获取地图 ID |
| `GetBattleID()` | `UINT64` | 获取战斗 ID |
| `GetBattleType()` | `EBattleType` | 获取战斗类型 |
| `GetBattleState()` | `ESSBattleState` | 获取当前战斗状态 |
| `GetBattleStateStartTime()` | `TIME_MILSEC` | 获取当前状态开始时间 |
| `GetIfAced()` | `INT32` | 是否已被团灭（Aced） |
| `GetIfFirstBlood()` | `INT32` | 是否已有首杀 |
| `GetBattleUserInfo()` | `SBattleUserInfo*` | 获取战斗用户信息数组 |
| `GetLastSaveLogTime()` | `INT64` | 获取最后保存日志时间 |
| `GetGONum()` | `UINT32` | 获取游戏对象数量 |
| `GetSSAltarSev()` | `CSSAltarSev*` | 获取祭坛服务 |
| `GetSSOBSev()` | `CSSOBSev*` | 获取 OB 服务 |
| `GetBattleGameObjectList()` | `GameObjectMap&` | 获取所有游戏对象 |

---

### 5.3 战斗状态管理

#### `SetBattleState(ESSBattleState state, BOOLEAN ifSendToClient = TRUE)`
- **实现文件**: `SSBattle.cpp:145-160`
- **说明**: 切换战斗状态，记录状态开始时间；若 `ifSendToClient==TRUE`，广播 `BattleStateChange` 消息给所有用户。

#### `Finish(EBattleEndType ebe, INT32 n32WinCampID = 0)`
- **实现文件**: `SSBattle.cpp:635-644`
- **说明**: 结束战斗：
  1. 调用 `FinishCallScript()` 执行脚本清理
  2. 调用 `PostMsgToCS_BattleEnd()` 通知 CS 战斗结束
  3. 记录战斗时长 `m_tBattlePlayTime`
  4. 设置状态为 `eSSBS_Finished`
  5. 调用 `PostMsgToGC_BattleResult()` 广播战斗结果

#### `CheckBattleFinish(CSSNPC* pNPC, CSSGameUnit* pcReasonGO)`
- **实现文件**: `SSBattle_Func.cpp:314-330`
- **说明**: 检查战斗是否因某建筑（基地）被摧毁而结束；若被摧毁，调用 `Finish()`。
- **调用时机**: NPC 死亡时由 `CSSNPC::OnDead()` 调用链触发。

#### `CheckIfAced(EGameObjectCamp CampID)`
- **实现文件**: `SSBattle.cpp:840-864`
- **说明**: 检查某个阵营是否已被团灭（3 个或更多同阵营英雄死亡）。

#### `SetIfFirstBloodState(bool bState)`
- **实现文件**: 内联（`SSBattle.h:289-293`）
- **说明**: 设置首杀状态。

---

### 5.4 心跳与超时检测

#### `OnHeartBeat(TIME_MILSEC tUTCMilsec, TIME_TICK tTickSpan)`
- **实现文件**: `SSBattle.cpp:162-175`
- **说明**: 战斗主心跳，每帧调用：
  1. 调用 `CheckPlayTimeout()` 检查是否因所有用户离线而结束
  2. `CheckSelectHeroTimeout()` 处理选英雄超时
  3. `CheckSelectRuneTimeout()` 处理选符文超时
  4. `CheckLoadingTimeOut()` 处理加载超时
  5. `DoPlayHeartBeat()` 执行战斗中的持续逻辑

#### `CheckSelectHeroTimeout(TIME_MILSEC tCurUTCMilsec)`
- **实现文件**: `SSBattle.cpp:204-283`
- **说明**: 处理选英雄阶段超时逻辑：
  - AI 模拟选英雄（随机延迟后选择）
  - 超时后未选的英雄随机分配
  - 所有玩家选完后进入 `eSSBS_SelectRune` 状态

#### `CheckSelectRuneTimeout(TIME_MILSEC tCurUTCMilsec)`
- **实现文件**: `SSBattle.cpp:285-297`
- **说明**: 选符文阶段超时后进入 `eSSBS_Loading` 状态。

#### `CheckLoadingTimeOut(TIME_MILSEC tUTCMilsec)`
- **实现文件**: `SSBattle.cpp:299-439`
- **说明**: 加载阶段超时或所有玩家加载完成后：
  1. 调用 `LoadMapConfigNpc()` 加载地图静态 NPC
  2. 为每个玩家创建英雄 `AddHero()`
  3. 应用符文页属性
  4. 设置英雄出生位置和方向
  5. 进入战斗状态 `eSSBS_Playing`
  6. 广播战斗开始信息

#### `CheckPlayTimeout(TIME_MILSEC tCurUTCMilsec)`
- **实现文件**: `SSBattle.cpp:444-490`
- **说明**: 检查战斗中是否所有用户都已离线超过保护时间（默认由 `m_BattleFinshProtectTimeSpan` 决定），若是则结束战斗。

#### `DoPlayHeartBeat(TIME_MILSEC tUTCMilsec, TIME_TICK tTickSpan)`
- **实现文件**: `SSBattle.cpp:492-569`
- **说明**: 战斗进行中的心跳逻辑：
  1. 检测掉线超过 30 秒的玩家，将其替换为 AI
  2. `m_pMoveMgr->OnHeartBeat()` 移动系统心跳
  3. 遍历所有 `m_cGameObjectMap` 中对象执行 `OnHeartBeat()`
  4. `m_pEffectMgr->OnHeartBeat()` 效果系统心跳
  5. `m_pPassiveSkillMgr->OnHeartBeat()` 被动技能心跳
  6. `m_pSightMgr->OnHeartBeat()` 视野系统心跳
  7. 清理过期（`GetExpire()==true`）的游戏对象
  8. 判断是否进入出兵阶段，触发 `OnAllNPCFunc()`
  9. 处理 `m_DealySendMsgSet` 中的延迟消息

#### `OnAllNPCFunc(TIME_TICK tTickSpan)` / `OnBornNPCFunc(TIME_TICK tTickSpan)`
- **实现文件**: `SSBattle.cpp:571-587` / `SSBattle_Func.cpp:77-173`
- **说明**: 根据功能开关，分别调用：
  - `OnBornNPCFunc()` - 出兵逻辑（普通兵、超级兵）
  - `DoAltarBornMonster()` - 祭坛出兵
  - `CheckWildMonsterBorn()` - 野怪刷新

---

### 5.5 用户管理

#### `InsertUser()`
- **实现文件**: `SSBattle.cpp:646-656`
- **说明**: 在 `m_asBattleUserInfo[]` 中找一个空位，返回该座位的 `SBattleUserInfo*`。

#### `OnUserOnline(UINT32 pos, SUserNetInfo& netInfo)`
- **实现文件**: `SSBattle.cpp:658-670`
- **说明**: 用户上线处理：设置网络信息，发送 `BattleBaseInfo` 消息邀请重新加入战斗。

#### `OnUserOffline(UINT32 pos)`
- **实现文件**: `SSBattle.cpp:672-698`
- **说明**: 用户掉线处理：
  1. 记录掉线时间 `offLineTime`
  2. 从视野系统中移除该用户 `RemoveISSUserToSight()`
  3. 清除用户网络信息
  4. 若在战斗中，记录掉线时间用于后续 AI 替换

#### `UserReconnectToBattleSS(CSSUser* piUser)`
- **实现文件**: `SSBattle.cpp:872-931`
- **说明**: 用户重连处理：
  1. 发送当前战斗状态 `BattleStateChange`
  2. 同步战斗延迟时间和 span 时间
  3. 重新将英雄加入视野系统 `AddISSUserToSight()`
  4. 同步英雄状态 `SyncState()`
  5. 若英雄在复活中，发送复活信息
  6. 记录重连日志

#### `GetUserSeatPos(CSSUser* piUser)`
- **实现文件**: `SSBattle.cpp:709-721`
- **说明**: 获取用户在战斗中的座位位置（1-based），用于消息定位。

#### `GetUserBattleInfo(CSSUser* piUser)` / `GetUserBattleInfo(INT32 index)`
- **实现文件**: `SSBattle.cpp:723-739`（`CSSUser*` 版本）；内联（`SSBattle.h:299-303`）（`INT32` 索引版本）
- **说明**: 获取用户的战斗信息结构体 `SBattleUserInfo*`。

#### `RandomPickHero(vector<INT32>* pPickHeroVec, INT32 grpID, INT32 exceptID)`
- **实现文件**: `SSBattle.cpp:177-202`
- **说明**: 随机选取一个未被同组玩家选用的英雄；AI 选英雄时使用。

---

### 5.6 英雄选择相关（Ask 系列）

#### `AskTrySelectHero(CSSUser* piUser, INT32 heroType)`
- **实现文件**: `SSBattle_AskHandler.cpp:54-62`
- **说明**: 用户"尝试选择"英雄（尚未确认），广播 `TryToChooseHero` 消息给其他玩家。

#### `AskSelectHero(CSSUser* piUser, INT32 heroType)`
- **实现文件**: `SSBattle_AskHandler.cpp:66-76`
- **说明**: 用户确认选择英雄，设置 `bIfHeroChoosed=true`，广播 `HeroInfo` 消息。

#### `AskSelectRunePage(CSSUser* piUser, INT32 pageIndex)`
- **实现文件**: `SSBattle_AskHandler.cpp:78-85`
- **说明**: 用户选择符文页。

#### `IfCanSelectHero(CSSUser* piUser, INT32 heroType, bool ifCheckChange)`
- **实现文件**: `SSBattle_AskHandler.cpp:18-52`
- **说明**: 检查用户是否可以选该英雄（状态检查、英雄是否在可选列表、是否已被同组选用）。

#### `AskGetHerosBattleInfo(CSSUser* pUser)`
- **实现文件**: `SSBattle_AskHandler.cpp:272-308`
- **说明**: 请求获取所有英雄的战斗信息（击杀/死亡/装备等），发送给请求用户。

---

### 5.7 移动操作处理（Ask 系列）

#### `AskMoveDir(CSSUser* piUser, const CVector3D& crsDir)`
- **实现文件**: `SSBattle_AskHandler.cpp:87-97`
- **说明**: 用户请求向某方向持续移动，转发给 `CSSHero::AskMoveDir()`。

#### `AskMoveTar(CSSUser* piUser, const CVector3D& sPos)`
- **实现文件**: `SSBattle_AskHandler.cpp:99-106`
- **说明**: 用户请求移动到目标点。

#### `AskStopMove(CSSUser* piUser)`
- **实现文件**: `SSBattle_AskHandler.cpp:108-117`
- **说明**: 用户请求停止移动。

#### `AskStartMoveDir(ISSMoveObject* pMObject, const CVector3D& dir)`
- **实现文件**: `SSBattle.cpp:1122-1125`
- **说明**: 内部调用 `m_pMoveMgr->AskStartMoveDir()`。

#### `AskStartMoveToTar(ISSMoveObject* pMObject, const CVector3D& pos, bool ifMoveToBlackPos, bool bIfFliter)`
- **实现文件**: `SSBattle.cpp:1127-1131`
- **说明**: 内部调用 `m_pMoveMgr->AskStartMoveToTar()`。

#### `AskStartMoveForced(ISSMoveObject* pMObject, const CVector3D& dir, FLOAT speed, bool bIfImpact)`
- **实现文件**: `SSBattle.cpp:1133-1136`
- **说明**: 强制移动（如被击退）。

#### `AskStopMoveObjectAll/ISSMoveObject* pMObject)` / `AskStopMoveObjectDir()` / `AskStopMoveObjectTar()` / `AskStopMoveObjectForceMove()`
- **实现文件**: `SSBattle.cpp:1138-1156`
- **说明**: 停止不同类型移动请求，转发给 `m_pMoveMgr`。

---

### 5.8 战斗操作处理（Ask 系列）

#### `AskAttack(CSSUser* piUser, const SGUID_KEY& crsTarGUID)`
- **实现文件**: `SSBattle_AskHandler.cpp:119-128`
- **说明**: 用户请求攻击目标，转发给 `CSSHero::AskStartAutoAttack()`。

#### `AskRebornHero(CSSHero* pcHero)`
- **实现文件**: `SSBattle_AskHandler.cpp:130-151`
- **说明**: 英雄复活：设置位置、回满 HP/MP、同步状态。

#### `AskLockTar(CSSUser* piUser, const SGUID_KEY& crsTarGUID)`
- **实现文件**: `SSBattle_AskHandler.cpp:153-181`
- **说明**: 用户请求锁定目标；检查目标是否可被锁定（某些 NPC 不允许锁定）。

#### `AskUseSkill(CSSUser* piUser, UINT32 un32SkillID)`
- **实现文件**: `SSBattle_AskHandler.cpp:183-192`
- **说明**: 用户请求使用技能，转发给 `CSSHero::AskUseSkill()`。

#### `AskAbsorbMonster(CSSUser* piUser, INT32 n32ToRemoveIndex)`
- **实现文件**: `SSBattle_AskHandler.cpp:254-261`
- **说明**: 请求吸收野怪为召唤物。

#### `AskRemoveAbsorb(CSSUser* piUser, UINT32 un32MonsterID)`
- **实现文件**: `SSBattle_AskHandler.cpp:263-270`
- **说明**: 请求移除吸收的野怪。

#### `AskGasExplosion(CSSUser* piUser)`
- **实现文件**: `SSBattle_AskHandler.cpp:242-250`
- **说明**: 请求使用"气体爆炸"技能（引导关卡的特定机制），同时移除无敌状态。

#### `ReportStrawSolder(CSSUser* piUser, INT32 crsAltarIdex, EObjectType eOT)` / `StrawSolder(CSSHero* pcHero, INT32 crsAltarIdex, EObjectType eOT)`
- **实现文件**: `SSBattle_AskHandler.cpp:194-239`
- **说明**: 请求从祭坛出兵；检查条件后调用 `CSSAltarSev::AddAltarSolderIdx()`。

#### `AskBuyReborn(CSSHero* piUser)`
- **实现文件**: `SSBattle_AskHandler.cpp:310-334`
- **说明**: 使用钻石购买立即复活；检查条件后调用 `AskRebornHero()`，扣除钻石。

---

### 5.9 地图与 NPC 管理

#### `LoadMapData(UINT32 un32MapID)`
- **实现文件**: `SSBattle.cpp:589-632`
- **说明**: 加载地图数据：
  1. 获取地图配置 `SMapCfg`
  2. 获取地图静态数据 `MapStaticData`
  3. 将地图阻挡信息（静态阻挡、三角阻挡）加入 `m_pMoveMgr`

#### `LoadMapConfigNpc()`
- **实现文件**: `SSBattle_Scene.cpp:21-34`
- **说明**: 根据地图配置 `SMapObjCfg` 加载所有静态 NPC（如基地、炮塔、祭坛）。

#### `DoAltarBornMonster(TIME_MILSEC tUTCMilsec)`
- **实现文件**: `SSBattle_Scene.cpp:363-397`
- **说明**: 祭坛出兵心跳：遍历所有祭坛，到达出兵时间则调用 `AddNPC()` 出兵。

#### `CheckWildMonsterBorn(TIME_MILSEC tUTCMilsec)`
- **实现文件**: `SSBattle_Scene.cpp:245-254`
- **说明**: 检查野怪刷新：遍历野怪配置，若到达刷新时间则调用 `DoWildMonsterBorn()`。

#### `DoWildMonsterBorn(EWMLevel el, TIME_MILSEC tUTCMilsec)`
- **实现文件**: `SSBattle_Scene.cpp:256-288`
- **说明**: 执行野怪刷新：遍历野怪点配置，若当前无存活野怪且到达刷新时间，调用 `StartBornWildMonster()`。

#### `StartBornWildMonster(INT32 pointId, const SGameWildMonsterCfg& wmcfg)`
- **实现文件**: `SSBattle_Scene.cpp:290-306`
- **说明**: 在指定野怪点出生野怪；设置 `BelongPoint` 和 `WMBornPos`；记录刷新信息到 `m_SSVMMgr`。

#### `DoNPCBuildDead(CSSNPC* pNPC, CSSGameUnit* pUnit)`
- **实现文件**: `SSBattle_Func.cpp:42-75`
- **说明**: 建筑类 NPC 死亡处理：
  - 若为祭坛兵，更新祭坛出兵数量
  - 若为祭坛本身，清理祭坛信息，触发超级兵提示和出兵逻辑

#### `DoWildMonsterDead(CSSNPC* pNPC)`
- **实现文件**: `SSBattle_Func.cpp:308-335`
- **说明**: 野怪死亡处理：更新 `m_SSVMMgr` 中的野怪信息，设置下次刷新时间。

#### `SetWildNPCGroupCurEnemy(CSSGameUnit* pcMasterObj, CSSGameUnit* pcReasonGO)`
- **实现文件**: `SSBattle_Scene.cpp:337-360`
- **说明**: 设置野怪的当前敌人（用于 AI 仇恨）。

#### `OnBornNPCFunc(TIME_TICK tTickSpan)`
- **实现文件**: `SSBattle_Func.cpp:77-173`
- **说明**: 普通出兵逻辑：遍历所有出兵路径，按配置出兵（普通兵/超级兵/战车兵）。

#### `InitBattleParamCfg()`
- **实现文件**: `SSBattle_Func.cpp:222-232`
- **说明**: 初始化战斗参数配置（野怪刷新延迟、出兵间隔等）。

---

### 5.10 GameObject 管理

#### `AddNPC(EObjectType eOT, UINT64 un64ObjIdx, const CVector3D& crsPos, const CVector3D& crsDir, EGameObjectCamp eCampID, INT32 altar, INT32 summonEndTime)`
- **实现文件**: `SSBattle.cpp:1421-1465`
- **说明**: 创建 NPC 对象：
  1. 获取 NPC 配置 `SNPCCfg`
  2. 生成 GUID（若 `un64ObjIdx<1`）
  3. `new CSSNPC()` 并加载配置
  4. 调用 `EnterBattle()` 加入战场
  5. 若为建筑基地，加入 `m_BuildingBaseSet`
  6. 加载被动技能

#### `AddHero(EObjectType eOT, const CVector3D& crsPos, const CVector3D& crsDir, CSSUser* piWatchUser, SGUID_KEY rsMasterGUID, EGameObjectCamp eCampID, INT32 seat, bool ifAI)`
- **实现文件**: `SSBattle.cpp:1468-1515`
- **说明**: 创建英雄对象：
  1. 获取英雄配置 `SHeroCfg`
  2. `new CSSHero()` 并加载配置
  3. 设置用户指针、座位 ID
  4. 调用 `EnterBattle()` 加入战场
  5. 加载被动技能，重置 AI

#### `GetHeroCampByGrp(INT32 grpID)`
- **实现文件**: `SSBattle.cpp:1517-1520`
- **说明**: 根据组 ID 返回对应的阵营枚举（直接强制类型转换）。

#### `RemoveGameUnit(CSSGameUnit* pcGO)`
- **实现文件**: `SSBattle.cpp:761-773`
- **说明**: 移除游戏对象：调用 `LeaveBattle()`，从 `m_cGameObjectArray` 释放槽位，删除对象。

#### `GetGameObjectByGUIDIdx(INT64 guidIdx)` / `GetGameUnitByGUID(const SGUID_KEY& crsGUID)`
- **实现文件**: `SSBattle.cpp:741-758`
- **说明**: 根据 GUID 查找游戏对象（从 `m_cGameObjectMap` 哈希表查找）。

#### `CreateNPCAndAdd(CSSGameUnit* pcMasterObj, UINT32 eOT, const CVector3D& tarPos, INT64 summonEndTime)`
- **实现文件**: `SSBattle_Func.cpp:22-39`
- **说明**: 在召唤者周围找空位创建 NPC（用于技能召唤）。

#### `EnterBattle(CSSGameUnit* pcGO, const CVector3D& crsPos, const CVector3D& crsDir)`
- **实现文件**: `SSBattle_Scene.cpp:36-86`
- **说明**: 将游戏对象加入战场：
  1. 检查 GUID 是否已存在
  2. 获取碰撞分组，找可站立位置 `GetAroundFreePos()`
  3. 加入 `m_cGameObjectMap` 和 `m_cGameObjectArray`
  4. 加入视野系统（`AddSightLight()` + `AddSightObject()`）
  5. 加入移动系统（若可碰撞）
  6. 若为英雄，同步技能状态、狂怒值、开始恢复 CP

#### `LeaveBattle(CSSGameUnit* pcGO)`
- **实现文件**: `SSBattle_Scene.cpp:88-115`
- **说明**: 将游戏对象离开战场：从视野系统、移动系统中移除。

#### `AddGameArray(CSSGameUnit* pUnit)` / `DelGameArray(CSSGameUnit* pUnit)`
- **实现文件**: `SSBattle.cpp:1377-1419`
- **说明**: 管理 `m_cGameObjectArray` 的快速访问数组（有释放槽位复用机制）。

#### `GenerateObjGUID()`
- **实现文件**: 内联（`SSBattle.h:452`），`SSBattle.cpp:452`
- **说明**: 生成唯一的 GameObject GUID（原子递增）。

---

### 5.11 移动系统接口（转发给 CSSMoveMgr）

| 方法 | 实现文件 | 说明 |
|------|----------|------|
| `AddMoveObject(ISSMoveObject* pMObject, UINT8 ui8GrpID)` | `SSBattle.cpp:1112` | 加入移动系统 |
| `RemoveMoveObject(ISSMoveObject* pMObject)` | `SSBattle.cpp:1117` | 移除移动对象 |
| `GetAroundFreePos(const CVector3D& pos, CVector3D& outPos, ISSMoveObject* pGU, UINT8 ui8MoveGrpID)` | `SSBattle.cpp:1158-1169` | 找可站立位置 |
| `ResetPos(CSSGameUnit* pGU, const CVector3D& pos, bool bIfImpact)` | `SSBattle.cpp:1171-1179` | 重置位置（带碰撞检测） |
| `FindAroundGU(const CVector3D& startPos, FLOAT radios, vector<CSSGameUnit*>& objVec)` | `SSBattle_Scene.cpp:1180-1203` | 找周围游戏单位 |
| `FindAroundEnemy(...)` | `SSBattle_Scene.cpp:1205-1226` | 找周围敌人 |
| `GetFirstFreePosByPath(...)` / `GetLastFreePosByPath(...)` | `SSBattle.cpp:1230-1274` / `1275-1329` | 沿路径找可站立点 |

---

### 5.12 空间查询函数

| 方法 | 实现文件 | 说明 |
|------|----------|------|
| `IsInRect(...)` | `SSBattle.cpp:775-806` | 判断点是否在矩形区域内 |
| `IsInCircle(...)` | `SSBattle.cpp:808-811` | 判断点是否在圆形区域内 |
| `IsInFan(...)` | `SSBattle.cpp:813-838` | 判断点是否在扇形区域内 |
| `IsPointInCircularSector(...)` (static) | `SSBattle.cpp:1336-1364` | 判断点是否在圆形扇区内 |
| `GetAroundHero(...)` | `SSBattle_Scene.cpp:166-181` | 获取周围英雄 |
| `GetAroundEnemyHero(...)` | `SSBattle_Scene.cpp:202-220` | 获取周围敌方英雄 |
| `GetAroundFriendHero(...)` | `SSBattle_Scene.cpp:223-242` | 获取周围友方英雄 |
| `GetAllEnemyHero(...)` | `SSBattle_Scene.cpp:183-200` | 获取所有敌方英雄 |

---

### 5.13 视野系统接口

#### `GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild = FALSE, bool bIfOBSight = FALSE)`
- **实现文件**: `SSBattle.cpp:934-961`
- **说明**: **核心视野接口**，根据阵营获取或创建 `CSSight*`：
  1. 从 `m_pSightMap` 查找阵营视野
  2. 若找到且 `bIfOBSight=true`，设置类型为 `ESightType_OB`
  3. 若未找到且 `bIfAutoBuild=true` 且不是 `eGOCamp_AllEnemy`，创建新 `CSSight`
  4. 否则返回 `NULL`

#### `RemoveSightByCamp(EGameObjectCamp eCamp)`
- **实现文件**: `SSBattle.cpp:963-971`
- **说明**: 移除指定阵营的视野对象。

#### `AddISSUserToSight(CSSUser* pIUser, EGameObjectCamp eCamp, bool bIfOBSight = FALSE)`
- **实现文件**: `SSBattle.cpp:973-991`
- **说明**: 将用户加入到对应阵营的视野中（作为 watcher）；调用 `GetSightByCamp()` 获取/创建视野，然后 `CSSightMgr::AddWatcherAndCheck()`。

#### `RemoveISSUserToSight(EGameObjectCamp eCamp, CSSUser* pWatcher)`
- **实现文件**: `SSBattle.cpp:983-991`
- **说明**: 将用户从对应阵营视野中移除。

#### `AddSightObject(ISSightObject* pSO)`
- **实现文件**: `SSBattle.cpp:993-996`
- **说明**: 将可被发现的对象加入视野系统（如英雄、NPC）。

#### `AddChildSightObject(ISSightObject* pFather, ISSightObject* pChild)`
- **实现文件**: `SSBattle.cpp:998-1001`
- **说明**: 添加子视野对象（如坐骑）。

#### `RemoveSightObject(ISSightObject* pSO)` / `RemoveChildSightObject(...)`
- **实现文件**: `SSBattle.cpp:1003-1011`
- **说明**: 移除（子）视野对象。

#### `AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)`
- **实现文件**: `SSBattle.cpp:1013-1042`
- **说明**: 将光源（如英雄、NPC 的可见范围）加入对应阵营视野；调用 `GetSightByCamp()` 后 `CSSight::AddSightLight()`。

#### `RemoveSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)`
- **实现文件**: `SSBattle.cpp:1023-1031`
- **说明**: 移除光源。

---

### 5.14 消息发送接口

#### `SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID, CSSGameUnit* pGU)`
- **实现文件**: `SSBattle.cpp:1033-1043`
- **说明**: 发送给能看见 `pGU` 的所有 watcher（通过 `CSSightMgr::GetWatcher()` 获取）。

#### `SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID)` (重载)
- **实现文件**: `SSBattle.cpp:1097-1102`
- **说明**: 发送给所有 watcher（通过 `CSSightMgr::GetAllWatcher()`）。

#### `SendMsgToWatchers(google::protobuf::Message& sMsg, int n32MsgID, vector<CSSUser*>& cTempUserMap, TIME_MILSEC delayTime = 0)`
- **实现文件**: `SSBattle.cpp:1045-1076`
- **说明**: 发送给指定的一批用户；若 `delayTime>0`，加入 `m_DealySendMsgSet` 延迟发送。

#### `SendMsgToSelfAndOB(google::protobuf::Message& sMsg, int n32MsgID, CSSUser* pISelfUser)`
- **实现文件**: `SSBattle.cpp:1078-1087`
- **说明**: 发送给用户自身 + 所有 OB 观察者。

#### `SendMsgToOB(google::protobuf::Message& sMsg, int n32MsgID)`
- **实现文件**: `SSBattle.cpp:1089-1095`
- **说明**: 发送给所有 OB 观察者。

#### `SetPos(const CVector3D& pos, GSToGC::Pos& toPos)` (static)
- **实现文件**: `SSBattle.cpp:1366-1370`
- **说明**: 将 `CVector3D` 转换为 Protobuf `Pos`（X/Z 映射）。

#### `SetDir(const CVector3D& dir, GSToGC::Dir& toDir)` (static)
- **实现文件**: `SSBattle.cpp:1372-1375`
- **说明**: 将方向向量转换为 Protobuf `Dir`（angle = atan2(z,x) * 10000）。

---

### 5.15 消息广播（MsgPoster，实现在 `SSBattle_MsgPoster.cpp`）

| 方法 | 实现文件 | 说明 |
|------|----------|------|
| `BroadMsgToGC(Message& sMsg, int n32MsgID)` | `SSBattle_MsgPoster.cpp:17-32` | 广播给所有战斗内用户 |
| `BroadMsgToGC_TrySelectHero(int pos, int heroType)` | `SSBattle_MsgPoster.cpp:34-41` | 广播"尝试选英雄"消息 |
| `BroadMsgToGC_SelectHero(int pos, int heroType)` | `SSBattle_MsgPoster.cpp:43-52` | 广播"确认选英雄"消息 |
| `PostMsgToGC_EnterBattleState(CSSUser* pcUser, int64_t clientTime)` | `SSBattle_MsgPoster.cpp:242-333` | 发送进入战斗状态消息（含重连处理） |
| `PostMsgToGC_NotifyReconnectInfo(CSSUser* piUser)` | `SSBattle_MsgPoster.cpp:222-240` | 发送重连信息 |
| `PostMsgToGC_BattleHeroInfo(CSSUser* pcUser)` | `SSBattle_MsgPoster.cpp:54-87` | 广播所有英雄信息 |
| `PostMsgToGC_NotifyHeroReborn(CSSUser* piUser)` | `SSBattle_MsgPoster.cpp:148-153` | 发送英雄复活通知 |
| `SyncMsgToGC(Message&, int, const SGUID_KEY&, CSSGameUnit*, CSSUser*)` | `SSBattle_MsgPoster.cpp:155-172` | 同步消息给指定用户的视野 |
| `SyncMsgToGC(Message&, int, const SGUID_KEY&, map<CSSUser*,INT32>&)` | `SSBattle_MsgPoster.cpp:174-191` | 同步消息给指定用户集合 |
| `SyncSpeedMsgToGC(CSSGameUnit*, vector<CSSGameUnit*>&)` | `SSBattle_MsgPoster.cpp:193-220` | 同步攻速变化消息 |
| `PostMsgToGC_BattleResult(int n32WinCampID)` | `SSBattle_MsgPoster.cpp:89-109` | 发送战斗结果 |
| `PostMsgToCS_BattleEnd(int n32WinCampID)` | `SSBattle_MsgPoster.cpp:112-146` | 通知 CS 战斗结束（含统计数据） |
| `PostMsgToGC_BattleResultHeroInfo(int n32WinCampID)` | `SSBattle_MsgPoster.cpp:335-372` | 发送战斗结果英雄详情 |

---

### 5.16 同步状态接口（实现在 `SSBattle_Scene.cpp`）

| 方法 | 实现文件 | 说明 |
|------|----------|------|
| `SyncBattleDelayTime(CSSUser* pUser)` | `SSBattle_Scene.cpp:128-139` | 同步出兵延迟时间给指定用户 |
| `SyncBattleSpanTime(CSSUser* pUser)` | `SSBattle_Scene.cpp:118-126` | 同步出兵间隔给指定用户 |
| `SyncState(CSSGameUnit* pcGO, bool spot = false)` | `SSBattle_Scene.cpp:141-150` | 同步对象状态给能看见它的所有 watcher |
| `SyncState(CSSGameUnit* pcGO, vector<CSSUser*>& cTempUserMap)` | `SSBattle_Scene.cpp:152-164` | 同步对象状态给指定用户集合 |

---

### 5.17 祭坛与出兵相关

| 方法 | 实现文件 | 说明 |
|------|----------|------|
| `SendAltarIco(INT32 altarIdx, EObjectType eOT, EAltarBornNpcType etype)` | `SSBattle_Func.cpp:284-294` | 发送祭坛图标更新消息 |
| `SendMsgWhenAltarBornSolder(INT64 objIdx, INT32 eOt, INT32 camp, const CVector3D& bornPos)` | `SSBattle_Func.cpp:296-312` | 祭坛出兵时广播消息 |

---

### 5.18 OB 系统接口

#### `SyncOBSystems(EOBSystemFunc eOb, const SGUID_KEY& guid, Message& sMsg, int n32MsgID, CSSUser* piUser = NULL, void* p = NULL)`
- **实现文件**: `SSBattle_Func.cpp:175-220`
- **说明**: OB 系统同步接口：
  - `eOb == eOB_InitUserSeat`：初始化 OB 用户的座位
  - `eOb == eOB_AddUser`：添加 OB 用户到视野系统

---

### 5.19 提示广播

#### `BroadTipsByType(ETipsType et, INT32 campId = 0)`
- **实现文件**: `SSBattle_Func.cpp:235-271`
- **说明**: 按类型广播游戏提示（如"野怪已刷新"、"超级兵已出现"等），每种类型只广播一次（通过 `m_mapTips` 去重）。

---

### 5.20 日志接口（实现在 `SSBattle_Log.cpp`）

#### `GetBattleHeroLog()`
- **实现文件**: `SSBattle_Log.cpp:10-27`
- **说明**: 记录战斗开始日志（所有英雄信息）。

#### `GetBattleEndLog(INT32 campId)`
- **实现文件**: `SSBattle_Log.cpp:28-64`
- **说明**: 记录战斗结束日志（所有英雄详细统计数据）。

#### `UpdateSaveLogTime()` / `GetLastSaveLogTime()`
- **实现文件**: 内联（`SSBattle.h:446-447`）
- **说明**: 更新/获取最后保存日志时间。

---

### 5.21 虚函数（可被子类覆盖）

这些虚函数主要用于特殊战斗模式（如引导模式）的定制化行为：

| 方法 | 说明 |
|------|------|
| `CheckObjCanBeHurt(CSSGameUnit* beHurtObj, CSSGameUnit* atkObj)` | 检查对象是否可被伤害（引导模式可能重写） |
| `OnBattleStateChange()` | 战斗状态变化回调 |
| `OnBattleFinish()` | 战斗结束回调 |
| `ResetAIAtOnUserOffline(CSSHero* pHero)` | 用户掉线时重置 AI |
| `SetCaseDeadReasonInfo(CSSGameUnit* deadObj, CSSGameUnit* pcReasonGO)` | 设置死亡原因信息 |
| `PostMsgToGC_BattleResultHeroInfo(INT32 n32WinCampID)` | 发送战斗结果英雄信息（可重写） |
| `DelHeroNoHurtStateAtDead(CSSHero* deadObj)` | 死亡时移除无敌状态 |
| `IsGuideBattle()` | 是否引导战斗（默认 `m_eBattleType == eBattleType_Guide1`） |

---

### 5.22 其他

#### `FinishCallScript()`
- **实现文件**: `SSBattle_Func.cpp:274-282`
- **说明**: 调用脚本清理战斗（当前已注释掉）。

#### `GetUniqueEffectID()`
- **实现文件**: `SSBattle.cpp:866-870`
- **说明**: 生成唯一的效果 ID（用于 `CSSEffect` 对象标识）。

#### `SetIfFirstBloodState(bool bState)` / `GetIfFirstBlood()`
- **实现文件**: 内联
- **说明**: 首杀状态管理。

---

## 6. 成员变量完整清单

### Private 成员（子类不可访问）

| 类型 | 名称 | 说明 |
|------|------|------|
| `CSSBattleMgr*` | `m_pCSSBattleMgr` | 父级 BattleMgr 指针 |
| `CSSEffectMgr*` | `m_pEffectMgr` | 效果管理器 |
| `CSSPassiveSkillMgr*` | `m_pPassiveSkillMgr` | 被动技能管理器 |
| `CSSightMgr*` | `m_pSightMgr` | 视野管理器 |
| `CSSMoveMgr*` | `m_pMoveMgr` | 移动管理器 |
| `std::default_random_engine` | `m_Generator` | 随机数引擎 |
| `const SMapCfg*` | `m_cpsMapCfg` | 地图配置指针 |
| `ESSBattleState` | `m_eBattleState` | 当前战斗状态 |
| `bool` | `m_bIsCanRushNpc` | 是否可以出兵 |
| `UINT64` | `m_un64BattleID` | 战斗 ID |
| `EBattleType` | `m_eBattleType` | 战斗类型 |
| `TIME_MILSEC` | `m_tBattleStateTime` | 当前状态开始时间 |
| `TIME_MILSEC` | `m_tBattlePlayTime` | 战斗总时长 |
| `TIME_MILSEC` | `m_tLastCheckPlayTimeout` | 上次检查超时时间 |
| `TIME_MILSEC` | `m_BattleFinishProtectTime` | 战斗结束保护时间 |
| `TIME_MILSEC` | `m_BattleRushNpcTime` | 出兵阶段开始时间 |
| `SBattleUserInfo[20]` | `m_asBattleUserInfo` | 战斗用户信息（最多20人） |
| `INT32` | `m_BattleHero` | 非 AI 英雄数量 |
| `GameObjectMap` | `m_cGameObjectMap` | 所有游戏对象的哈希表 |
| `CSSGameUnit**` | `m_cGameObjectArray` | 游戏对象快速数组 |
| `UINT32` | `m_cGameObjectCount` | 当前对象数量 |
| `UINT32` | `m_cGameObjectCountMax` | 快速数组最大容量 |
| `UINT32[100]` | `m_cGameReleased` | 已释放的数组槽位缓存 |
| `UINT32` | `m_cGameReleasePos` | 释放槽位缓存的当前位置 |
| `UINT32` | `m_un32MapID` | 地图 ID |
| `CSSVMBornMgr*` | `m_SSVMMgr` | 虚拟怪物出生管理器 |
| `CSSAltarSev*` | `m_cpAltarSev` | 祭坛服务 |
| `CSSOBSev*` | `m_cpOBSev` | OB 观察者服务 |
| `SSSolderSev*` | `m_SolderSev` | 出兵服务 |
| `INT64` | `m_n64TotalCashPledge` | 总押金（未知用途） |
| `bool` | `m_bIfFirstBlood` | 是否已有首杀 |
| `bool` | `m_bIfAced` | 是否已被团灭 |
| `map<INT32, CSSight*>` | `m_pSightMap` | 阵营→视野对象映射 |
| `UINT64` | `m_n64ObjectID` | 对象 ID 生成器 |
| `INT32` | `m_n32EffectID` | 效果 ID 生成器 |
| `GuideNPCHeroReBornDelayTime` | `m_NPCHeroReBornDelayTime` | 引导 NPC 复活延迟 |
| `GuideNPCHeroRebornTime` | `m_GuideNPCHeroRebornTime` | 引导 NPC 复活时间 |
| `set<CSSGameUnit*>` | `m_BuildingBaseSet` | 基地建筑集合（用于判断战斗结束） |
| `map<ETipsType, INT32>` | `m_mapTips` | 提示去重记录 |
| `set<DelaySendMsg*>` | `m_DealySendMsgSet` | 延迟消息集合 |
| `time_t` | `m_lastSaveLogTime` | 最后保存日志时间 |

---

## 7. Java 移植进度总览

根据现有 Java 代码（`java_last-war/scene-server/src/main/java/.../battle/system/SightSystem.java` 等），移植进度如下：

| 功能模块 | C++ 方法 | Java 移植状态 | 说明 |
|----------|-----------|--------------|------|
| 视野 - 获取阵营视野 | `GetSightByCamp()` | ✅ 已完成 | `SightSystem.getSightByCamp()` |
| 视野 - 加入用户到视野 | `AddISSUserToSight()` | ✅ 已完成 | `SightSystem.addWatcherToCampSight()` |
| 视野 - 加入光源 | `AddSightLight()` | ✅ 已完成 | `SightSystem.addSightLightToCamp()` |
| 战斗状态管理 | `SetBattleState()` | ⚠️ 部分 | 状态机已移植，但超时逻辑可能不完整 |
| 心跳系统 | `OnHeartBeat()` | ⚠️ 部分 | `BattleSession` 有心脉搏，但具体逻辑待确认 |
| 英雄选择 | `AskSelectHero()` | ⚠️ 部分 | 消息处理在 `BattleRequestHandler` |
| 移动系统 | `AskMoveDir()` 等 | ❌ 未移植 | 移动系统 `CSSMoveMgr` 未见对应 Java 实现 |
| NPC 管理 | `AddNPC()` / `AddHero()` | ⚠️ 部分 | GameObject 基础类已移植 |
| 消息发送 | `SendMsgToGC()` 等 | ⚠️ 部分 | `BattleNotifyService` 部分实现 |
| 战斗日志 | `GetBattleHeroLog()` | ❌ 未移植 | |
| OB 系统 | `SyncOBSystems()` | ❌ 未移植 | |
| 野怪系统 | `DoWildMonsterBorn()` | ❌ 未移植 | |
| 祭坛出兵 | `DoAltarBornMonster()` | ❌ 未移植 | |
| 被动技能 | `CSSPassiveSkillMgr` | ❌ 未移植 | |

> **注**: 本评估基于头文件分析，具体 Java 移植进度需结合实际代码检查。建议按业务优先级逐步完成剩余模块移植。

---

*生成时间: 2026-05-18*
*对应 C++ 源码版本: `SceneServer/SSBattleMgr/SSBattle.h` + 6 个 .cpp 实现文件*

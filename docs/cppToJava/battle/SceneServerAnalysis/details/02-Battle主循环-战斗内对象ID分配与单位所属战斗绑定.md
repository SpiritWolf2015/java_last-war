# 02-Battle主循环：战斗内对象 ID 分配与单位所属战斗绑定

> 沉淀时间：2026-10-30（openspec change `remove-unit-to-session-global-registry`，已实施未归档）
> 关联 commit：`5394f969`（构造注入）、`611dd2de`（52 处反查切换）、`c11591ef`（删全局表）、
> `8a1ba882`（ID 改 per-battle 序号）、`1ba5ec43`（GOAppear 出口取值契约测试）

## 1. 背景与范围

本文解释两件在 C++ 里“天然合一”、在 Java 里却曾经被拆开又退回的事：

1. **战斗内对象 ID 怎么分配**——动态单位 objguid / 静态建筑 objguid / 效果实例 ID 三种值的来源与边界；
2. **一个单位怎么知道自己在哪场战斗**——C++ 是构造注入 `CSSBattle*`，Java 曾自造进程级全局反查表
   `UnitRegistry.UNIT_TO_SESSION`，本轮已删除。

Java 侧历史形态（本轮已废弃，仅备查）：为了让“手里只有一个 objGuid 的模块也能反查战斗”，
给 battle 内所有 ID 打上 `battleId` 高位（`(battleId<<32)|…`），并派生出
`composeObjGuid / staticObjIdxOf / clientVisibleObjGuid` 与出口的 `(int)(x & 0x7fffffffL)` 截断兜底。
C++ 原件里**这三样一个都不存在**，本 change 是向 C++ 收敛。

本文不覆盖：`battleId` 本身的分配、`UserNetRegistry` / Gate 路由的 ID 体系、英雄实体化
（`src/main` 至今没有 `new Hero(` 生产路径，属另一条移植缺口）。

## 2. 结论摘要

1. **单位是构造注入所属战斗的，全局零反查**：`CSSGameObject` 构造函数直接收 `CSSBattle*`
   并保存为 `m_pcBattle`，`GetCurBattle()` 原样返回
   （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.h:46/59/86`）；
   单位表是 **per-battle** 的 `unordered_map<UINT64, CSSGameUnit*> m_cGameObjectMap`
   （`.../SSBattle.h:48/206`）。
2. **三个 ID 语义互不相干**（都在 `CSSBattle` 上）：
   - 动态单位 objguid = `++m_n64ObjectID`（`.../SSBattle.h:455`），起点 = 配置常量 `MiniBattleObjNum`
     （`.../SSBattle.cpp:45` ← `.../SSWorkThreadMgr.cpp:77` ←
     `C:/lastWar/Server_2015021/cpp_lastwar/conf/SSKernel/SSKernelCfg.xml:16`，现网 **60**）；
   - 静态建筑 objguid = **配置的 `un32ObjIdx`**，只有 `objIdx < 1` 才退化成动态生成
     （`.../SSBattle.cpp:1430-1433`）；
   - 效果实例 ID = 另一个独立的 per-battle **INT32** 计数器 `++m_n32EffectID`
     （`.../SSBattle.cpp:866-870`，初值 `0` 见 `:61`，到 `INT_MAX` 归零）。
3. **查重是硬失败**：`EnterBattle` 命中已存在 GUID 直接 `return eEC_GameObjectAlreadyExist`
   （`.../SSBattle_Scene.cpp:36/40`），`AddNPC` 因此返回 `NULL`；查表侧 `guidIdx < 1` 直接 `NULL`
   （`.../SSBattle.cpp:741-746`）。
4. **C++ 有既有缺陷**：`MiniBattleObjNum=60` 只覆盖 objIdx ≤ 26 的图
   （1001 图 1~14、1002 图 15~26），而 `MapObjCfg.xml` 里 1000 图的 objIdx 是 **100~111**，
   与动态计数段相交 ⇒ 开战约 1~2 分钟后新刷的动态单位撞上静态建筑，`AddNPC` 返回 `NULL`，
   兵线侧打一条 ELOG 后 `continue` **且不推进 `SetNPCNextBornCDMisec`**（`.../SSBattle_Func.cpp:132-141`
   对比 `:150/:159/:166`）⇒ 下一 tick 继续重试，表现为**持续丢兵 + 刷屏**。
5. **Java 刻意偏离 C++ 配置值**：`lastwar.battle.mini-battle-obj-num` 默认 **112**（不是 60），
   首个动态 GUID = 113，覆盖三张图最大 objIdx 111。这是**修复**而非差异，原因必须在评审时说清。
6. **Java 现状**：`GameUnit` 持 `final BattleSession battleSession` + `getSession()`；5 处 NPC 创建点
   构造注入；`UNIT_TO_SESSION` / `getSessionByUnitId` / `clearUnitToSessionBindings` /
   `composeObjGuid` / `staticObjIdxOf` / `clientVisibleObjGuid` 全部删除
   （`grep -rn "getSessionByUnitId|clientVisibleObjGuid|composeObjGuid|staticObjIdxOf" scene-server/src` 现为 0 命中）；
   对外下发一律取 `getObjectId()`。
7. **对外下发必须等于客户端本地建的 GUID**：Unity 建筑实体 GUID 恒等于配置 objIdx
   （`C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/JxBlGame.cs:286-289`）；
   `GOAppear` 里已有该 GUID 就跳过新建（`.../GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3139-3148`）；
   `BroadcastBuildingDestory` 查不到实体直接丢弃（`:2605-2610`）；`BattleFinish.bulidguid`
   按 GUID 取实体播基地爆炸（`.../GameState/PlayState.cs:203-227`）。

## 3. 关键类与职责

### 3.1 C++ 侧

| 类 / 函数 | 职责 | 位置 |
| --- | --- | --- |
| `CSSGameObject::m_pcBattle` | 单位持有的所属战斗指针，构造时赋值，无 setter | `.../SSGameObject.h:46`、构造 `:59`、`GetCurBattle()` `:86` |
| `CSSBattle::m_cGameObjectMap` | per-battle 单位表（`GameObjectMap` = `unordered_map<UINT64, CSSGameUnit*>`） | `.../SSBattle.h:48`（typedef）、`:206`（成员） |
| `GetGameObjectByGUIDIdx / GetGameUnitByGUID` | 单位查找唯一入口；`guidIdx<1` → NULL | `.../SSBattle.cpp:741-753`、`:755-758` |
| `GenerateObjGUID()` | `virtual UINT64 … { return ++m_n64ObjectID; }` | `.../SSBattle.h:455` |
| `GetUniqueEffectID()` | 独立 INT32 计数器，INT_MAX 归零 | `.../SSBattle.cpp:866-870`（初值 `m_n32EffectID(0)` `:61`） |
| `AddNPC(...)` | 静态建筑 `sObjGUID = un64ObjIdx`；`<1` 才 `GenerateObjGUID()` | `.../SSBattle.cpp:1418-1468`，关键行 `:1430-1433` |
| `EnterBattle(...)` | 单位表查重，撞号返回错误码 | `.../SSBattle_Scene.cpp:36-43` |
| `LoadMapConfigNpc()` | Loading 阶段按 `MapObjCfg` 建静态 NPC，唯一调用点 `SSBattle.cpp:324` | `.../SSBattle_Scene.cpp:21-36` |
| `CSSWorkThreadMgr::GetMiniBattleObjNum()` | 进程级配置常量，作为每场战斗 objguid 起点 | `.../SSWorkThreadMgr.cpp:77` → `.../SSWorkThreadMgr.h:79` |

### 3.2 Java 侧（本轮之后）

| 类 / 方法 | 职责 |
| --- | --- |
| `GameUnit#battleSession` / `getSession()` | 对齐 `m_pcBattle` / `GetCurBattle()`，`final` 字段、只构造赋值（`GameUnit.java:48/55`，构造 `:846/848`） |
| `NPC` / `Hero` 构造 | 透传 session 参数 |
| `BattleRuntimeContext` | per-battle 双计数器：`objectIdSeq`（初值 = `miniBattleObjNum`）与 `uniqueEffectIdSeq`（初值 0）；`nextSummonObjGuid()` `:80`、`nextStaticNpcObjGuid(int)` `:89`、`nextUniqueEffectId()` `:97` |
| `BattleSession#nextSummonObjGuid/nextStaticNpcObjGuid/nextUniqueEffectId` | 转发给 `runtimeContext`（`:2177/:2186/:2194`） |
| `UnitRegistry` | 只维护**本 session 内** `units / unitSkillManagers / unitStatusEffectManagers`，无静态字段 |
| `BattleSessionRuntimeFactory` | `@Value("${lastwar.battle.mini-battle-obj-num:112}")`（`:37`），注入 `BattleSession` / `GuideBattleSession`（`:147/:149`） |
| `BattleMapNpcManager#createStaticNpc` | 静态建筑创建（`:276 new NPC(..., session)`），objguid 来自 `session.nextStaticNpcObjGuid(cfg.objIdx())`（`:202`） |
| `BattleSpawnSystem` / `SkillEffectFactory` / `BattleService` | 动态单位创建点，objguid 来自 `session.nextSummonObjGuid()`（`BattleSpawnSystem.java:345/734/776/806`、`SkillEffectFactory.java:319`、`BattleService.java:928`） |

## 4. 核心函数与调用链

### 4.1 战斗创建：计数起点的注入链

```
BattleSessionRuntimeFactory(:37 @Value mini-battle-obj-num)
  → new GuideBattleSession(battleId, battleName, miniBattleObjNum)   :147
  → new BattleSession(battleId, battleName, miniBattleObjNum)        :149
      → new BattleRuntimeContext(battleId, miniBattleObjNum)         BattleSession.java:410
          → objectIdSeq = new AtomicLong(miniBattleObjNum)           BattleRuntimeContext.java:43
```

### 4.2 静态建筑（objguid = objIdx）

```
BattleService#bootstrapBattleWorldIfNeeded
  → BattleMapNpcManager#loadMapConfigNpc
      → session.nextStaticNpcObjGuid(cfg.objIdx())   :202   // 直接返回 objIdx，<=0 返回 0
      → createStaticNpc → new NPC(..., session)      :276
      → session.registerUnit(npc)
```

### 4.3 动态单位（objguid = 战斗内递增序号）

| 分支 | 入口 |
| --- | --- |
| 英雄 | `BattleService.java:928` |
| 兵线小兵 | `BattleSpawnSystem.java:345`（`:434 new NPC`） |
| 祭坛兵 | `BattleSpawnSystem.java:734`（`:741`） |
| 引导兵 | `BattleSpawnSystem.java:776`（`:781`） |
| 野怪 | `BattleSpawnSystem.java:806`（`:813`） |
| 召唤物 | `SkillEffectFactory.java:319`（`:324`） |

```
session.nextSummonObjGuid()  →  ++objectIdSeq（首个值 = 起点 + 1）
  → new NPC(objGuid, ..., session)
  → session.registerUnit(npc)
```

### 4.4 效果实例 ID（与 objguid 独立的 INT32）

`BattleEffectManager.java:75`、`BuffManager.java:234`、`PassiveSkillManager.java:79`、
`FlyEffect.java:845` 等 → `session.nextUniqueEffectId()`。
C++ 对应调用点：`SSEffectMgr.cpp:207/473`、`SSPassiveSkillMgr.cpp:118`、`SSPassiveSkill.cpp:251`、
`SSSkillEffect_Fly.cpp:90/355`（全部形如 `pMaster->GetCurBattle()->GetUniqueEffectID()`，
即“先有单位、再问它的战斗要 ID”，与 Java 现在的 `session.nextUniqueEffectId()` 同形）。

### 4.5 单位 → 战斗（唯一途径）

```
unit.getSession()   // 构造注入，永不为 null（只要创建点传了 session）
```

原先的 `UnitRegistry.UNIT_TO_SESSION → BattleSession.getSessionByUnitId(unitId)` 52 处调用已全部改写；
`GameUnit#findAttachedBattleSession()`（旧回表兜底）也已删除。

## 5. 算法语义 / 技术细节

### 5.1 三个 ID 的完整对照

| ID | C++ 表达式 | C++ 位置 | Java 落点 | 对外下发 |
| --- | --- | --- | --- | --- |
| 动态单位 objguid | `++m_n64ObjectID`，起点 = `MiniBattleObjNum` | `SSBattle.h:455`、`SSBattle.cpp:45`、`SSWorkThreadMgr.cpp:77`、`conf/SSKernel/SSKernelCfg.xml:16` | `BattleRuntimeContext#nextSummonObjGuid`（`:80`），起点 = `mini-battle-obj-num`（默认 112） | 原值（113、114…） |
| 静态建筑 objguid | `sObjGUID = un64ObjIdx`（`<1` 才 `GenerateObjGUID()`） | `SSBattle.cpp:1430-1433` | `BattleRuntimeContext#nextStaticNpcObjGuid`（`:89`），`objIdx<=0` 返回 0 | 原值（= objIdx） |
| 效果实例 ID | `++m_n32EffectID`（INT32，INT_MAX 归零，初值 0） | `SSBattle.cpp:866-870`、初值 `:61` | `BattleRuntimeContext#nextUniqueEffectId`（`:97`） | 原值，无截断 |

**关键性质**：三者都挂在 `CSSBattle` 实例上 ⇒ **per-battle**，跨战斗允许重复；
单位表本来就是 per-battle 的，所以“全局唯一”从来不是需求。
代价是日志与排查必须自带 `battleId`。

### 5.2 1000 图撞号缺陷的完整时序（C++ 侧，Java 已规避）

`MapObjCfg.xml` 实测 objIdx 分布（`C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/MapObjCfg.xml`）：

| 地图 | objIdx 范围 | 数量 |
| --- | --- | --- |
| 1000 | 100 ~ 111 | 12 |
| 1001 | 1 ~ 14 | 14 |
| 1002 | 15 ~ 26 | 12 |

全局最大 objIdx = **111**，三张图共用同一段编号空间。

C++ `MiniBattleObjNum=60` ⇒ 动态计数从 61 起，1001/1002 图安全，1000 图必撞：

```
t0     : 静态建筑以 objIdx 100~111 建好并进 m_cGameObjectMap
t0+~90s: 动态计数涨到 100（四条兵线持续出兵）
       → AddNPC 得到 sObjGUID=100 → EnterBattle → GetGameUnitByGUID 命中静态建筑
       → return eEC_GameObjectAlreadyExist → AddNPC 返回 NULL
       → SSBattle_Func.cpp:136-141：ELOG + continue
         （continue 跳过了 :150/:159/:166 的 SetNPCNextBornCDMisec）
       → 下一 tick 用同一 objIdx 重试 → 同一条 ELOG
       ⇒ 持续丢兵 + 日志刷屏，直到动态计数越过 111
```

客户端侧的连带表现：即使撞号单位侥幸注册成功，`GOAppear` 也会因
`EntityManager.AllEntitys.ContainsKey(sObjGUID)` 命中而 `continue`，**不建实体** ⇒ 单位“隐形”。

Java 侧把起点设为 **112**（首个动态 GUID = 113）正是为了覆盖这段。
这是**刻意偏离 C++ 配置值 60**，原因记为：`1000 图 objIdx 100~111 与动态计数段相交`。

### 5.3 ID 域口径：从“三/四域”收敛为“一域”

旧口径（`02-Battle主循环-静态建筑创建与祭坛兵刷新链.md` §5.1/5.1.1、
`02-C++战斗状态机与Battle生命周期.md` §10.3 记录的那版）已被本 change 作废：

| 域 | 旧取值（已废弃） | 现取值 |
| --- | --- | --- |
| 单位表域（静态建筑） | `(battleId<<32)|objIdx` | `objIdx` |
| 单位表域（动态单位） | `(battleId<<32)|(0x80000000|seq)` | `seq`（起点 112） |
| 配置域 | 裸 objIdx（需 `staticObjIdxOf` 还原） | 裸 objIdx（无需还原） |
| 对外域 | `clientVisibleObjGuid` 剥高位 | 原值（`getObjectId()`） |

现在“配置里的 objIdx = 单位表 key = 对外下发的 objGUID”，与 C++ 完全同形，
祭坛兵上报链（`BattleSpawnSystem#reportAltarStrawSolder:173` 按 `nextStaticNpcObjGuid(altarId)` 查表）
不再需要任何跨域转换。

### 5.4 客户端契约（下发值为什么不能改）

| 客户端位置 | 行为 | 位置 |
| --- | --- | --- |
| 建场时按配置建建筑实体 | `int index = configInfp.un32ObjIdx; UInt64 sGUID = (UInt64)index;` | `unity_lastwar/Assets/Scripts/JxBlGame.cs:286-289` |
| `GOAppear` | 若 `AllEntitys.ContainsKey(sObjGUID)` 就 `continue`（仅英雄额外 `ShowEntity`） | `.../GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3139-3148` |
| `BroadcastBuildingDestory` | `buildingguid` 查不到实体 → `Debug.LogError("null entity!")` 并 return | 同上 `:2605-2610` |
| `BattleFinish` | `sGUID = ObjID;` → `GetEntity(sGUID)` → 命中才播 `BaseDaBomb` | `.../GameState/PlayState.cs:203-227` |

⇒ **静态建筑下发值必须是 objIdx**，任何“内部再加一层 ID”的方案都会让这四处全部落空。

## 6. 为什么这样设计

- **构造注入而不是全局反查**：C++ 里单位的生命周期严格被 battle 包含（`AddNPC` 里 `new`、
  战斗结束销毁），“所属战斗”是构造期常量。全局反查表是 Java 为了迁就“手里只有 objGuid 的调用点”
  自造的，代价有三个：(1) 依赖 `registerUnit` 已发生，**构造后、注册前的窗口期反查为 null**；
  (2) 对外下发必须再剥一层高位；(3) effectId 出口到处要 `& 0x7fffffff` 兜底。
  实测那 52 处调用**全部**形如 `getSessionByUnitId(unit.getObjectId())`——调用方本就持有 unit，
  全局表没有解决任何真实问题。
- **起点配置化照搬 C++ 机制，取值刻意偏离**：C++ 用“配置常量 > 所有静态 objIdx”来保证两段不相交，
  这个**机制**是对的，只是 60 这个**值**对 1000 图不够。Java 保留机制、修值（112）。
  替代方案“保留 `0x80000000` 分段”被否：属 Java 自造，且下发值又变成大整数。
- **effectId 与 objguid 分开**：C++ 就是两个独立计数器（`m_n64ObjectID` vs `m_n32EffectID`），
  混用会让“效果 ID 撞上单位 ID”变成新的隐患；分开之后出口不需要任何截断。
- **不保留第二次绑定（无 setter、无注册期回填）**：C++ 的 `m_pcBattle` 只在构造赋值。
  实施中曾为让 8 个失败测试通过而加过 `bindSessionIfAbsent` 兜底，被明确否决——
  它等于把“注册才有 session”的空窗期换皮保留；最终改为测试显式注入 session。

## 7. 优点 / 局限 / 坑点

**优点**

- 内部值 = 对外值，出口零转换（`SightNotifyService` / `ActionStateSyncSystem` /
  `BattleUnitEventBridgeService` / `BattleService` / `BattleFinishRulesService` 直接 `getObjectId()`）。
- 删掉 52 处反查 + 一个静态可变全局态，架构原则 A2/A6/A7 同时收敛；A7 的
  “对外 GUID 是否已剥离 battleId 高位”检查项在本 change 后自然满足。
- 顺带修掉 C++ 在 1000 图的丢兵缺陷（Java 侧不会重现）。

**局限 / 坑点**

- **跨战斗 objguid 会重复**（与 C++ 同款代价）：多场战斗会同时存在 113 号单位；
  排查和断言都必须带 `battleId`，或直接断言“battle 内唯一 + 大于起点”。
- **新增地图时必须复查配置**：若新图出现 objIdx > 111，必须同步调大
  `lastwar.battle.mini-battle-obj-num`，否则会重现 C++ 的撞号。
- **撞号时的行为与 C++ 不一致**：`UnitRegistry#registerUnit` 保持“覆盖 + error 日志”
  （`[UNIT_REGISTRY] duplicate objGuid`），而 C++ 是直接失败丢单位。
  即 Java 撞号是“后注册的静默顶掉前一个”，C++ 是“新单位被丢弃”——排查时不要互相套用。
- **客户端侧撞号表现为“隐形”而非报错**（`GOAppear` 的 `ContainsKey → continue`），
  只靠服务端日志不容易发现。

## 8. Java 迁移提示

1. 新建单位：`new NPC(..., session)` / `new Hero(..., session)`，**session 是必填参数**；
   NPC 创建点目前就是那 5 处（`BattleMapNpcManager:276`、`BattleSpawnSystem:434/741/781/813`、
   `SkillEffectFactory:324`），英雄 objguid 在 `BattleService:928` 分配（英雄实体仍由 `HeroRuntime` 承载）。
2. 需要“单位 → 战斗”时一律 `unit.getSession()`；**禁止**新增任何以 objGuid 为 key 的全局 map，
   也禁止给 `GameUnit` 加 session setter。
3. 对外下发（GOAppear / HPMP / ActionState / BuffEffect / EmitSkill / BroadcastBuildingDestory /
   BattleFinish）直接取 `getObjectId()`；不要再加 `clientVisibleObjGuid` 之类的转换层。
4. 效果 / 弹道 / 被动实例 ID 一律 `session.nextUniqueEffectId()`，不要复用 objguid 计数器，
   也不要用 `System.nanoTime()` 兜底。
5. 新增地图 / 改 `MapObjCfg` 后，核对 `mini-battle-obj-num` > 全局最大 objIdx（当前 111）。
6. 测试断言不要依赖大整数 GUID，改为「battle 内唯一 + `> MiniBattleObjNum`」；
   跨战斗场景应显式断言“两场战斗 GUID 允许重复”。

## 9. 【待确认】与越界发现

**待确认（本轮未验证，不要当结论用）**

1. **客户端冒烟未做**：下发值由大整数变为 113/114… 后，Unity 侧 GOAppear / 建筑摧毁 /
   基地爆炸三条路径尚未实测（change tasks 5.3 未勾选）。
2. **C++ 的“撞号直接失败”语义是否移植**：Java 目前是覆盖 + error 日志（设计文档决策 5），
   与 C++ `eEC_GameObjectAlreadyExist` 不等价；是否会在祭坛兵 / 召唤物路径也造成丢单位，仍为开放问题。
3. **英雄路径**：`src/main` 无 `new Hero(` 生产路径，`Hero` 构造虽已预留 session 位，但“英雄路径已验证”
   本轮不成立。

**越界发现（不在本轮改动范围，仅登记，未动手改）**

1. `SceneConfig.java:15/31` 存在同名字段 `miniBattleObjNum`，默认值为 **10**，且
   `getMiniBattleObjNum()` 在 `src/main` **无任何消费者**（真正的取值走
   `BattleSessionRuntimeFactory:37` 的 `@Value` 与 `application.yml:54` 的 112）。
   三处数字不一致（10 / 112 / 112），极易被误读成“默认 10”。
2. `UnitRegistry` 类注释仍写“并提供 unit->session 反查”，该功能已删除，注释过期。
3. `02-C++战斗状态机与Battle生命周期.md` §10.3 与
   `02-Battle主循环-静态建筑创建与祭坛兵刷新链.md` §5.1/5.1.1 记录的“双轨 GUID / 三域口径”
   已被本 change 作废（两文已在文末追加说明，原文保留备查）。
4. **既有行号勘误（不影响结论，供下次引用时订正）**：
   - 旧文档写的 `SSBattle.cpp:1428-1432`（`sObjGUID = un64ObjIdx`）实际为 **:1430-1433**
     （`:1430` 赋值、`:1431` 判 `<1`、`:1433` `GenerateObjGUID()`）；
   - `EnterBattle` 起始行是 `SSBattle_Scene.cpp:36`（旧写 `:38`），错误码返回在 `:40`；
   - 客户端 `GOAppear` 判定行旧写 `:3142`，实际是 `:3139`（`ContainsKey`）~`:3148`（`continue`）。
5. 工作区未提交改动：`.codebuddy/agents/architecture-reviewer.md` 与
   `openspec/architecture-principles.md`（A7 措辞修订）；change tasks 5.1 / 5.2 / 5.4 未勾选完成。

## 10. 源码定位

**C++（只读参考，绝对路径）**

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.h:46/59/86`
  —— `m_pcBattle` / 构造 / `GetCurBattle()`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:48/206/455`
  —— `GameObjectMap` typedef / `m_cGameObjectMap` / `GenerateObjGUID()`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:45/61/324/741-758/866-870/1418-1468`
  —— objguid 起点 / effectId 初值 / `LoadMapConfigNpc` 调用点 / 单位查找 / 效果 ID / `AddNPC`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:21-43`
  —— `LoadMapConfigNpc` + `EnterBattle` 查重
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Func.cpp:132-166`
  —— 兵线出兵：`AddNPC` 失败 → ELOG + `continue`，CD 未推进
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:77`（`.h:79`）
  —— `MiniBattleObjNum` 读取
- `C:/lastWar/Server_2015021/cpp_lastwar/conf/SSKernel/SSKernelCfg.xml:16` —— `MiniBattleObjNum=60`
- `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/MapObjCfg.xml` —— 1000 图 objIdx 100~111

**Unity（只读参考，绝对路径）**

- `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/JxBlGame.cs:286-289`
- `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3139-3148`、`:2605-2610`
- `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameState/PlayState.cs:203-227`

**Java 落点**

- `scene-server/.../gameobject/unit/GameUnit.java:48/55/846` —— `battleSession` / `getSession()` / 构造
- `scene-server/.../battle/manager/BattleRuntimeContext.java:41/80/89/97` —— 双计数器与三个 ID 方法
- `scene-server/.../battle/manager/BattleSession.java:410/2177/2186/2194` —— 构造转发与 ID 转发
- `scene-server/.../battle/manager/BattleSessionRuntimeFactory.java:37/147/149` —— 配置注入
- `scene-server/.../battle/manager/BattleMapNpcManager.java:202/276` —— 静态建筑
- `scene-server/.../battle/system/BattleSpawnSystem.java:173/345/734/776/806` —— 祭坛查表 + 四类动态单位
- `scene-server/.../skill/SkillEffectFactory.java:319/324` —— 召唤物
- `scene-server/.../battle/service/BattleService.java:928` —— 英雄 objguid
- `scene-server/src/main/resources/application.yml:54` —— `mini-battle-obj-num: 112`
- 测试：`BattleRuntimeContextObjGuidTest`、`BattleObjectGuidExportTest`（GOAppear 出口取值契约）


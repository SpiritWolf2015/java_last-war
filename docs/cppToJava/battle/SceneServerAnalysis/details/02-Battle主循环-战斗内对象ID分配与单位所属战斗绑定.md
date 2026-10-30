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



## 11. 补充（2026-10-30）：撞号即创建失败 —— Java 侧 fail-fast 语义落地

> 对应 openspec change `port-cpp-object-guid-conflict-fail-fast`（已实施、未归档），落地 commit `fcb118ea`
> （回归 `mvn -pl scene-server -am test` → 1010 用例 0 失败）。
> 本文 §2 结论 3/4 只说明了「C++ 撞号是硬失败」这一**语义事实**，本节把它推进到「Java 已实现」，
> 并记录两处刻意偏离与本轮未收口的边角。

### 11.1 背景：为什么「覆盖」必须换成「失败」

Java 原实现是 `units.put(objGuid, unit)` 直接覆盖，并在 `previous != unit` 时打一条 error 日志。
后果与 C++ 完全不同：

1. 撞号时**已经在场上的单位凭空消失**——注册表里换成新对象，但视野 / AI / 巡线等模块仍持有旧引用；
2. 调用方**完全感知不到失败**，仍会继续执行一批「只有创建成功才该做」的动作：
   `SetOccupyPath`（`SSBattle_Func.cpp:143`）、`SendMsgWhenAltarBornSolder` / `UpdateAltarBornSolder`
   （`SSBattle_Scene.cpp:388/390`）、`m_BuildingBaseSet.insert`（`SSBattle.cpp:1462`）、
   `LoadPassitiveSkill`（`SSBattle.cpp:1464`）。C++ 原件里这些动作全部位于 `AddNPC` 返回 NULL 之后，
   由调用方判空天然拦住。

§2 记录的 1000 图事故（objIdx 100~111 与动态段相交；日志 6 条 `duplicate objGuid`、两个基地被顶掉、
units=14 而非 20）就是覆盖语义的直接后果：它不是「掩盖问题」，而是**把配置错误变成静默的运行时错乱**。

### 11.2 结论摘要

1. **注册总闸改为 boolean**：`UnitRegistry#registerUnit` 现返回 `boolean`；objguid 已被**另一个**单位占用时
   不覆盖、保留原单位、记 error 日志并返回 `false`（`UnitRegistry.java:81` 签名、`:94-101` 判定）；
   **同一对象**重复注册视为幂等成功返回 `true`（`:95-96`，且不重复初始化）。
2. **初始化动作只在成功分支执行**：`units.put`、skillManager / statusEffectManager 装配、`addListener`、
   `unit.initialize()` 全部排在撞号判定 `return false` **之后**（`UnitRegistry.java:103-117`），
   对齐 C++ `AddNPC` 失败后 `delete pcNPC`、不再 `LoadPassitiveSkill()`。
3. **返回值贯通三层**：`BattleWorldLifecycleService#registerUnit`（`:60`）在 `unitRegistry.registerUnit`
   返回 false 时立即 return（`:75`），因此 `sightSystem.onUnitRegistered`、`robotAiSystem` 装配、
   `AIController.createForUnit`、召唤物视野补发 `onSummonAdded` 一律不执行（`:75-92`）；
   `BattleSession#registerUnit`（`:1833`）仍是「线程门禁 + 单行委托」，未塞业务逻辑（守 A1）。
4. **六类创建调用点按 C++ 判空分支收口**：静态建筑不入 `baseBuildings`、不计入 `created`
   （`BattleMapNpcManager.java:220-235`）；兵线 `spawnSolderNpc` 返回 `null` 并复用既有 `skipSolderBorn`
   （`BattleSpawnSystem.java:453` + 调用方 `:351-354`）；野怪（`:848`）/ 引导兵（`:808`）/ 祭坛兵（`:765`）
   失败即 `return`，跳过巡线与后续装配；英雄失败 `continue`、不绑定为战力（`BattleService.java:1046`）。
5. **两处刻意偏离 C++**（见 11.6）：兵线失败**要推进出兵 CD**（C++ 不推，会每 tick 重试刷屏）；
   静态建筑记 error 日志而非 `Assert` 崩溃。
6. **仍有 1 处收口遗漏 + 若干次序差异**：召唤物 `SkillEffectFactory.java:364` 未判断返回值；
   野怪 `registerWildMonsterBornInfo` 在注册**之前**执行（C++ 在判空之后）。见 11.9。

### 11.3 C++ 原件逐条对照（含本轮行号勘误）

| 环节 | C++ 语义 | 绝对路径 + 行号 |
| --- | --- | --- |
| 查重总闸 | `EnterBattle`：`GetGameUnitByGUID` 命中已存在 GUID → `return eEC_GameObjectAlreadyExist` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:36`（声明）/`:38`（if）/`:40`（return） |
| 创建 NPC | `AddNPC`：`EnterBattle` 非 eNormal → ELOG + `delete pcNPC` + `return NULL` | `.../SSBattle.cpp:1452`（调用）/`:1455`（ELOG）/`:1456`（delete）/`:1458`（return NULL） |
| 基地入集合 / 被动装配 | `if (eNPCChild_BUILD_Base == …) m_BuildingBaseSet.insert(pcNPC);` 与 `LoadPassitiveSkill()` | `.../SSBattle.cpp:1459-1464`（insert `:1462`）——**都在 return NULL 之后** |
| 创建英雄 | `AddHero`：同上，`delete pcHero` + NULL；成功后 `LoadPassitiveSkill` / `ResetAI` | `.../SSBattle.cpp:1503`（调用）/`:1506`/`:1507`/`:1509`；成功分支 `:1512-1514` |
| 兵线调用方 | `AddNPC` → `if (NULL == pcGO)` → ELOG(`samething error ,when born npc…`) → `continue`；`SetOccupyPath` 与三处 `SetNPCNextBornCDMisec` 都在 continue 之后 | `.../SSBattle_Func.cpp:132-134`/`:136`/`:138-139`/`:140`；`SetOccupyPath :143`；CD `:150/:159/:166` |
| 野怪调用方 | `StartBornWildMonster`：判空 → ELOG(`add wild monster error:%d`) → `continue`；`SetBelongPoint` / `SetWMBornPos` / `AddCurtWildMonsterBornInfo` 在判空之后 | `.../SSBattle_Scene.cpp:295`（AddNPC）/`:296`/`:298`（ELOG）/`:299`（continue）；成功分支 `:301-303` |
| 祭坛兵调用方 | `if (NULL != pNpc)` 才发消息 / 更新祭坛 / 设置巡线 | `.../SSBattle_Scene.cpp:386` → `:388`（SendMsgWhenAltarBornSolder）/`:390`（UpdateAltarBornSolder）/`:392`（SetOccupyPath） |
| 静态建筑调用方 | `LoadMapConfigNpc`：`AddNPC` + `Assert(pcGO!=NULL && …)` | `.../SSBattle_Scene.cpp:29`（AddNPC）/`:30`（Assert） |
| 引导兵（同类分支） | 判空 → ELOG(`samething error…`) → continue；`SetOccupyPath` 在判空之后 | `.../SSGuideBattle.cpp:377`（AddNPC）/`:378`/`:379`/`:380`；`SetOccupyPath :383-385` |

**本轮行号勘误（旧口径来自 change 文档与 commit message，不影响结论）**：

- `AddNPC` 失败分支旧写 `SSBattle.cpp:1440-1446`，实际是 **:1452-1458**（`:1440-1446` 是 `LoadNPCCfg` 失败分支）；
- `AddHero` 失败分支旧写 `SSBattle.cpp:1508-1514`，实际是 **:1503-1509**（`:1512-1514` 是成功分支）；
- 野怪 ELOG 实际在 `SSBattle_Scene.cpp:298`（旧写 `:295`，`:295` 是 AddNPC 调用行）；
- 静态 `Assert` 在 `SSBattle_Scene.cpp:30`（旧写 `:29-31`）。

### 11.4 Java 落点（逐调用点）

| 调用点 | 注册失败时的行为 | 对齐的 C++ 分支 |
| --- | --- | --- |
| `UnitRegistry#registerUnit`（`:81`/`:94-101`） | 不覆盖、保留原单位、error 日志、返回 false；同对象重复注册返回 true | `EnterBattle` → `eEC_GameObjectAlreadyExist`（`SSBattle_Scene.cpp:36-40`） |
| `BattleWorldLifecycleService#registerUnit`（`:60`/`:75`） | 立即 return false，跳过 `onUnitRegistered` / robotAi / `AIController` / 召唤物补发 | `AddNPC` 返回 NULL 后不再 `EnterBattle` 后续装配 |
| `BattleSession#registerUnit`（`:1833`） | 门面透传 boolean；`objGuid<=0` 走既有 `gateHelper.guardVoid` 返回 false；不新增业务逻辑 | 守 A1（BattleSession 只做门禁 + 委托） |
| `BattleMapNpcManager#loadMapConfigNpc`（`:220`） | error 日志 + `continue`：不入 `baseBuildingCampByGuid`（`:231`）、不 `created++`（`:235`） | `SSBattle_Scene.cpp:30` 的 Assert（偏离：不崩溃）+ `SSBattle.cpp:1462` 的 base insert 只在成功后 |
| `BattleSpawnSystem#spawnSolderNpc`（`:453`）→ 调用方 `:351-354` | 返回 `null`；调用方走 `skipSolderBorn(…, "spawnSolderNpc returned null")` | `SSBattle_Func.cpp:136-140` |
| `BattleSpawnSystem#spawnWildMonsterNpc`（`:848`） | return，不设置巡线中心（`setPatrolCenter` 在注册之后） | `SSBattle_Scene.cpp:296-299` |
| `BattleSpawnSystem#spawnGuideNpc`（`:808`） | return，不 `applyOccupyPathMoveIfNeeded`（`:813`） | `SSGuideBattle.cpp:378-385` |
| `BattleSpawnSystem#spawnAltarBornNpc`（`:765`）→ 调用方 `:232-240` | 调用方 npc==null 时 continue：不 `notifyBornSoler`、不推进 `nextBornTimeMillis`、不 `aliveBornNum++` | `SSBattle_Scene.cpp:386-392` |
| `BattleService` 英雄装配（`:1046`） | error 日志 + `continue`，不绑定该英雄 | `AddHero` 返回 NULL（`SSBattle.cpp:1509`） |

### 11.5 设计原因（change 的五条决策）

1. **区分「同对象重复注册」与「不同对象撞号」。** C++ 不存在二次注册（`EnterBattle` 每个对象只调一次），
   Java 装配流程可能出现；把无害的重复调用判成失败会引入假故障 ⇒ 幂等返回 `true` 且**不重复初始化**。
2. **用 boolean 而不是异常。** C++ 用「返回 NULL + 调用方判空」表达失败，Java 最贴近的等价物是返回值；
   抛异常会把「预期内的配置错误」变成控制流异常，并逼所有调用点写 try/catch。
3. **兵线失败要推进 CD**（刻意偏离，见 11.6）。
4. **静态建筑用 error 日志而不是 `Assert` 崩溃**（刻意偏离，见 11.6）。
5. **初始化只在注册成功分支执行**，保证「注册失败 ⇒ 这个对象从未进入战斗世界」这条不变量成立，
   与 C++ 「`delete pcNPC` 后什么都不做」同形。

### 11.6 两处刻意偏离 C++（评审时必须能说出理由）

1. **兵线：失败也推进出兵 CD。** C++ 的 `continue`（`SSBattle_Func.cpp:140`）会跳过三处
   `SetNPCNextBornCDMisec`（`:150/:159/:166`），于是下一 tick（50ms）继续用同一个撞号 GUID 重试，
   表现为**持续丢兵 + 日志刷屏**。Java 沿用 7d848ef0 的既有修复：`skipSolderBorn` 先
   `setSolderNextBornCdMillis(now, max(1000, everyTimeSpaceMillis))`（`BattleSpawnSystem.java:84/407-411`），
   再按 pathId 只打一次 warn、之后转 debug。这是**修复**而非差异。
2. **静态建筑：error 日志而非 `Assert`。** C++ 在 `LoadMapConfigNpc` 用 `Assert`（`SSBattle_Scene.cpp:30`）；
   Java 不引入断言式崩溃，改为 error 日志 + 不入基地集合，与「兵线是可选能力、异常不得中断战斗装配」
   的既有取向一致。代价是配置错误不会立刻打断战斗，需要靠日志观测。

### 11.7 优缺点与坑点

**优点**

- 撞号从「静默错乱」变成「可观测的创建失败」，场上单位不再凭空消失；
- 与 C++ 同构的返回值语义让「创建成功才做的动作」有了明确的收口点；
- error 日志保留 C++ `ELOG` 的信息量，兵线路径叠加既有 pathId 节流，不会刷屏。

**坑点**

- **boolean 是软契约**：新增创建路径若忘了判断返回值，就会退化成 C++ 里不存在的
  「对象已构造但不在世界内」的半残单位（召唤物就是现成一例，见 11.9）；
- **撞号本身是配置错误**（同图重复 objIdx 或 ID 生成器被破坏），fail-fast 只保证「不错乱」，
  不修配置仍会周期性失败；排查要看 `[UNIT_REGISTRY] duplicate objGuid=… rejected` 这一条 error，
  而不是兵线的 `born-solder skipped` warn（后者被 CD 节流掩盖了频次）；
- **幂等分支掩盖重复装配**：同对象二次注册静默成功，若想审计装配流程是否有重复注册，
  需要临时把该分支也打 debug。

### 11.8 Java 迁移提示（给后续维护者）

- 新增任何「`new NPC/Hero` + `session.registerUnit`」路径时，**必须**判断返回值并在失败时 return/continue；
  否则等于重新引入覆盖语义的变体。
- 「只有创建成功才应执行」的动作清单（可直接复用本节的判据）：入基地集合、计入创建数、设置巡线 /
  占位路径、发创建相关广播（祭坛兵 / 召唤物）、更新祭坛或刷新点状态、绑定英雄为战力。
- 若将来要移植 `SSSkillEffect` 系召唤物的失败分支，先确认 C++ 侧召唤物创建是否也走 `AddNPC` 判空，
  再决定返回值收口方式（不要凭 Java 现状推断）。

### 11.9 【待确认】与越界发现

1. **【越界发现·未收口】** `SkillEffectFactory.java:364` 召唤物仍是 `session.registerUnit(npc);`
   **不判断返回值**，失败时会继续发 `SummonEffect` 与 `notifySummonLifeTime`，
   造成「客户端有召唤物、服务端世界里没有」的幽灵单位。C++ 侧召唤物创建对应的判空分支本轮未核实
   （未做全量 grep），不做结论；建议下一轮按 A6 补齐。
2. **【越界发现·注释过期】** `UnitRegistry.java:92` 的行内注释仍写
   「C++ 是直接失败，Java 侧暂保持覆盖语义只加日志」，与 `:94-101` 的实现**矛盾**；
   方法级 Javadoc（`:69-80`）已是正确的失败语义描述。
3. **【待确认·次序差异】** 野怪分支 `BattleSpawnSystem.java:846` 的 `registerWildMonsterBornInfo`
   在 `:848` 注册**之前**执行；注册失败时该刷新点的 `aliveMonsterTypeIds` / `nextBornTimeMillis`
   已被写入，而 C++ 是判空之后才 `AddCurtWildMonsterBornInfo`（`SSBattle_Scene.cpp:301-303`）。
   可能表现为「该点被判定为已有存活野怪而不再刷新」。是否挪到注册成功之后需确认。
4. **【待确认·可接受差异】** 兵线 `spawnSolderNpc` 在返回 null 前已执行 `setOccupyPath` / `resetPos`，
   C++ 是判空后才 `SetOccupyPath`。因新对象被丢弃、无外部副作用，判定为可接受（Java 无法 `delete` 对象）。
5. **【待确认】** `EnterBattle` 的其它副作用（如 `SetEnterBattleUTCMilsec`，`SSBattle_Scene.cpp:62`）
   在 Java 失败路径上是否完全不发生，本轮未逐项核对。
6. **【待确认·无运行实证】** 撞号属配置错误，正常流程不触发，本 change 无运行日志实证；
   验收只能依赖单测 `BattleUnitRegistrationConflictTest`（撞号拒绝 + 幂等）与
   `BattleMapNpcManagerTest` 的注册被拒用例。
7. **【越界发现·工作区】** 仓库根存在未跟踪文件 `.tmp_r1.py`，疑似临时脚本残留，建议清理。

### 11.10 源码定位

**C++（只读参考，绝对路径）**

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:29/30/36/38/40`、`:295-303`、`:385-392`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:1452-1464`、`:1503-1514`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Func.cpp:132-143`、`:150/159/166`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGuideBattle.cpp:377-385`

**Java 落点**

- `scene-server/.../battle/world/UnitRegistry.java:69-118`（Javadoc `:69-80`、签名 `:81`、撞号判定 `:94-101`、注释过期点 `:92`）
- `scene-server/.../battle/world/BattleWorldLifecycleService.java:60/75-92`
- `scene-server/.../battle/manager/BattleSession.java:1833-1841`
- `scene-server/.../battle/manager/BattleMapNpcManager.java:220-235`
- `scene-server/.../battle/system/BattleSpawnSystem.java:84/351-354/407-419/453/765/808/846/848`
- `scene-server/.../battle/service/BattleService.java:1046`
- `scene-server/.../skill/SkillEffectFactory.java:364`（未收口，见 11.9-1）
- 测试：`BattleUnitRegistrationConflictTest`、`BattleMapNpcManagerTest`

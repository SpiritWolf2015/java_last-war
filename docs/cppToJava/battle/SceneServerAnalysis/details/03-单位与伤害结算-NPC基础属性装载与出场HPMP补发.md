# 03-单位与伤害结算-NPC基础属性装载与出场HP/MP补发

> 沉淀时间：2026-10-28（联调后修复，commit `14d28611`）
> 关联文档：`06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md`（`LoadNPCCfg` 的 AI 装配部分）、
> `07-视野系统-AOI与Watcher补发机制.md`（`OnAppearInSight` 触发时机）

---

## 背景与范围

这篇文档解释 2026-10-28 联调暴露的两个 NPC 语义缺口：

1. **NPC 的 MaxHP / MaxMP / MoveSpeed 到底从哪来**——Java 原先在各 spawn 点硬编码 `new NPC(..., 1000, 0, 30, 10, 4)`，
   而 C++ 全部来自 `NPCCfg` 的 `SFightProperty`，出生时 `CurHP = MaxHP`。
2. **单位进入视野时为什么必须随发 HP/MP**——只填 `GOAppear.hp` 血条一定是空的，客户端压根不读这个字段。

本文不展开：

- 伤害公式层与最终扣血链（见 `03-伤害结算-公式层与最终扣血链.md`）
- `LoadNPCCfg` 里的 AI 分型装配（见 `06-AI-小兵实体创建与CSSAI_Soldier巡线AI接管.md`）
- 视野对象的 appear/disappear 触发时机与 diff 算法（见 07 系列文档）

---

## 结论摘要

1. **NPC 的基础属性只有一条来源**：`CSSNPC::LoadNPCCfg` 里一句
   `m_sFpMgr.AddBaseGroup(m_cpsNPCCfg->sBaseFP, TRUE)`（`SSNPC.cpp:108`）。
   Java 侧任何"spawn 时写死血量/速度"的写法都是错的，会同时打歪血条与移动表现。
2. **`SFightProperty` 是全 INT32 顺序结构**（`FBAll_Const.h:1614-1634`，**20 个字段，下标 0..19**）：
   下标 4 = `n32MoveSpeed`、7 = `n32MaxHP`、8 = `n32MaxMP`，没有编译期字段名可依赖，只能按声明顺序取下标。
3. **出生满血不是"初始化 CurHP 字段"，而是走 `FullHP()/FullMP()` 的恢复语义**
   （`SSGameUnit.cpp:176` / `:182`）：`ChangeCurHP(MaxHP - CurHP)`，带 `HPMPChangeReason::RecoverHurt`。
4. **单位进视野必须随发 `NotifyHPInfo` + `NotifyMPInfo`**：C++ 在 `OnAppearInSight` 里
   `SendAppearMsg` 之后立刻调 `SendHPMPMsg`（`SSGameUnit.cpp:1022`）；NPC 是 `SSNPC.cpp:413`，
   英雄是 `SSHero.cpp:1809-1811`。Java 原先只对英雄发过，NPC 一条都没有。
5. **只填 `GOAppear.hp` 血条必空**：客户端 `OnNetMsg_NotifyGameObjectAppear` 完全不读 `AppearInfo.hp`
   （全文件唯一的 `info.hp` 在 `:2250`，属于 `BroadcastBattleHeroInfo.HeroInfo`，是另一条消息）；
   `Ientity.HpMax` 只在 `OnNetMsg_NotifyHpInfo` 里由 `SetHp/SetHpMax` 赋值
   （`CGLCtrl_GameLogic_MsgHandler.cs:3894-3895`），血条是 `Hp / HpMax`（`XueTiaoUI.cs:78`）。HpMax 恒为 0 时血条就是 `0/0`。
6. **C++ 对"不发 Appear 的建筑"照样发 HP/MP**：`SendHPMPMsg` 在 `IfNotNeedSynSight()` 判断**之外**
   （`SSNPC.cpp:406-413`），与 appear 消息不是同一个门禁。Java 落地时改成了"只对已发 appear 的单位发"，
   属于刻意的工程化差异（见 §8）。

---

## 关键类与职责

| 类 / 结构 | 职责 | 位置 |
| --- | --- | --- |
| `SNPCCfg` | NPC 配置，含 `sBaseFP`（`SFightProperty`）、`aun32SkillList`、`n32CollideRadius`、`eNPCCateChild` | `FBAll_Const.h` / `CSCfgMgr::LoadNPCCfg`(`CSCfgMgr.cpp:90`) |
| `SFightProperty` | **20 个** INT32 的裸顺序结构（下标 0..19），基础战斗属性 | `FBAll_Const.h:1614-1634` |
| `CSSGUParameterMgr` | 单位 FP 容器 `paras[eEffectCate_*]`；`AddBaseGroup` 把 `SFightProperty` 铺进各 `eEffectCate` | `SSGUParameterMgr.cpp:41`（`AddBaseGroup`） |
| `CSSGameUnit::SendHPMPMsg` | 进视野时下发 `NotifyHPInfo` / `NotifyMPInfo` | `SSGameUnit.cpp:1022` |
| `CSSNPC::OnAppearInSight` | NPC 进视野回调：appear → HP/MP → SyncState → 祭坛头像 | `SSNPC.cpp:406-419` |

---

## 核心函数与调用链

### 1. 属性装载主链

```
CSSBattle::AddNPC(...)                       SSBattle.cpp:1420
  ├─ GetNPCCfg(eOT)
  ├─ new CSSNPC(...)
  ├─ LoadNPCCfg(cpsNPCCfg)                   SSNPC.cpp:73
  │    ├─ 填 m_aspSkillArr[]（顺带按 bIfNomalAttack 选出普攻技能，:94）
  │    ├─ m_n32CollideRadius（下限 c_n32MiniCollideRadius，:103-106）
  │    ├─ m_sFpMgr.AddBaseGroup(sBaseFP, TRUE)   :110
  │    │     ├─ AddBaseValue(eEffectCate_MoveSpeed, fp.n32MoveSpeed)   SSGUParameterMgr.cpp:46
  │    │     ├─ AddBaseValue(eEffectCate_MaxHP,    fp.n32MaxHP)        :51
  │    │     └─ AddBaseValue(eEffectCate_MaxMP,    fp.n32MaxMP)        :52
  │    ├─ SetValueChangeCallBack(eEffectCate_AttackSpeed, 普攻技能)      :111
  │    ├─ FullHP()  → ChangeCurHP(MaxHP - CurHP)  :110 / SSGameUnit.cpp:176
  │    ├─ FullMP()  → ChangeCurMP(MaxMP - CurMP)  :113 / SSGameUnit.cpp:182
  │    └─ AI 分型装配（Soldier/Building/Wild）      :116-124
  └─ EnterBattle(pos, dir)                   SSBattle.cpp:1450
```

### 2. 出场 HP/MP 下发主链

```
ISSightObject::OnAppearInSight(watchers)
  └─ CSSNPC::OnAppearInSight                 SSNPC.cpp:406
       ├─ if (!IfNotNeedSynSight())
       │     ├─ SendAppearMsg(cTempUserMap, m_cpsNPCCfg->eOT)   :409
       │     └─ CheckSummonGUNEndLife(eSummonFunc_One, NULL)    :411
       ├─ SendHPMPMsg(cTempUserMap)          :413  ← appear 门禁之外，无条件发
       │     ├─ NotifyHPInfo{guid, curhp, maxhp}               SSGameUnit.cpp:1024-1028
       │     └─ NotifyMPInfo{guid, curmp, maxmp}               SSGameUnit.cpp:1030-1034
       ├─ GetCurBattle()->SyncState(this, cTempUserMap)         :415
       └─ CheckGUnitNPCICO(eAltarBornNPCType_Add, ...)          :418
```

---

## 算法语义 / 技术细节

### 1. `SFightProperty` 的下标就是协议

`FBAll_Const.h:1614-1634` 的声明顺序（全 `INT32`，无 padding，共 20 槽）：

| 下标 | 字段 | `AddBaseGroup` 写入的 `eEffectCate` |
| --- | --- | --- |
| 0 | `n32PhyAttPower` | PhyAttack |
| 1 | `n32MagicAttPower` | MagicAttack |
| 2 | `n32PhyDefAbility` | PhyDefense |
| 3 | `n32MagicDefAbility` | MagicDefense |
| 4 | `n32MoveSpeed` | **MoveSpeed** |
| 5 | `n32AttackSpeed` | AttackSpeed（`isBaseValue=TRUE` 走 base，否则走 percent） |
| 6 | `n32AttackDist` | `eEffectCAte_AttackDist`（C++ 此处枚举名拼写为 `eEffectCAte`，非笔误改写） |
| 7 | `n32MaxHP` | **MaxHP** |
| 8 | `n32MaxMP` | **MaxMP** |
| 9 | `n32HPRecover` | HPRecoverRate |
| 10 | `n32MPRecover` | MPRecoverRate |
| 11 | `n32ReliveSecond` | ReliveTime |
| 12 | `n32CriPersent` | CriPersent |
| 13 | `n32CriHarm` | CriHarm |
| 14 | `n32CPRecover` | CPRecover |
| 15 | `n32DizzinessCounter` | Dizziness |
| 16 | `n32SilenceCounter` | Silence |
| 17 | `n32DisarmCounter` | Disarm |
| 18 | `n32RestrainCounter` | Restrain |
| 19 | `n32InvisibleCounter` | Invisible |

⇒ 由此 `attackDist = baseFp[6]`、`pursueDist` 一类需求也按同一张表取，不需要另找来源。

**越界风险（最危险的失败模式）**：`baseFp` 只有 **20 槽（0..19）**，而 `eEffectCate_AttackDist` 这类的
`EEffectCate` 枚举下标早已超过 20。**拿 `EEffectCate` 下标去取 `baseFp` 不会抛异常，只会静默拿到另一个字段**
（例如把 `invisibleCounter` 当成攻击距离）。这是两个不同的编号空间，必须显式区分。

**权威来源**：以 `CsCfgCodecs#putFightProperty`（`CsCfgCodecs.java:403-414` 的 `values[]` 顺序）为准，
`UnitConfigManager` 顶部 `FP_INDEX_*` 常量的 javadoc 也指向它；**本表格只是快照**，改 C++ 结构体时
必须回到 `putFightProperty` 复核（刻意不在注释里抄全 20 个字段，避免两份口径腐化）。

**`n32AttackDist` 在 wire struct 里被写两处且同源**：`SNPCCfg` 头部 offset 24
（`CsCfgCodecs.NPC_ATTACK_DIST`，encode `:126` / decode `:164`）与 `baseFp[6]`（offset 76），
都来自 `CsCfgManager.java:184` 的 XML 解析——两条路都能取到值，取其一即可，不要当成两个不同字段。

Java 侧配置解析拿到的是 `int[] baseFp`，**只能按下标取**，所以 `UnitConfigManager` 显式定义
`FP_INDEX_MOVE_SPEED=4 / FP_INDEX_MAX_HP=7 / FP_INDEX_MAX_MP=8` 三个常量并注释对齐来源。

### 2. "出生满血"是恢复语义，不是字段赋值

`FullHP()` 的实现是 `ChangeCurHP(this, RecoverHurt, MaxHP - CurHP)`，走完整的变化回调链
（`MaxHP` 变化回调会联动 `CurHP`，见 `SSGUParameterMgr.cpp:30-31` 的 `SetMaxValueChangeCallback`）。
Java 侧 `setMaxHealth(cfgMaxHp); setCurrentHealth(cfgMaxHp);` 是等价收口，但必须保证**先 Max 后 Cur**，
否则 Cur 会被旧的 Max clamp 掉。

### 3. 客户端血条的唯一数据源

| 客户端位置 | 事实 |
| --- | --- |
| `CGLCtrl_GameLogic_MsgHandler.cs:3124-3156` | `OnNetMsg_NotifyGameObjectAppearCoroutine` 只读 masterguid/objguid/camp/pos/dir/obj_type/obj_type_id，**不读 hp/mp** |
| `:3887-3899` | `OnNetMsg_NotifyHpInfo` → `entity.SetHp(curhp)` + `entity.SetHpMax(maxhp)` + `OnUpdateHp()` |
| `:3837-3839` | `NotifyAFPData` 的 `EnumFpType.MaxHP` 分支也会 `SetHpMax` |
| `Assets/Scripts/Guis/UIPlay/XueTiaoUI.cs:78` | `hpSprite.fillAmount = xueTiaoOwner.Hp / xueTiaoOwner.HpMax;` |

结论：**`HpMax` 只有 `NotifyHPInfo` 与 `NotifyAFPData` 两个来源**，`GOAppear` 不在其中。
`0 / 0` 在 Unity 侧得到 0，血条就是空的（不是"血条满"也不是"血条随机"）。

---

### 4. `CheckMaxValue`：**`CurHP` 的 base 上限是被 `MaxHP` 反向锁住的**（2026-10-28 补）

`SSGUParameterMgr.cpp:131-138`：

```cpp
VOID CSSGUParameterMgr::CheckMaxValue(INT32 type){
    if(type == eEffectCate_MaxHP || type == eEffectCate_None){
        paras[eEffectCate_CurHP]->SetMaxBaseValue(GetValue(eEffectCate_MaxHP));   // :133
    }
    if(type == eEffectCate_MaxMP || type == eEffectCate_None){
        paras[eEffectCate_CurMP]->SetMaxBaseValue(GetValue(eEffectCate_MaxMP));   // :135
    }
}
```

即 `AddBaseValue(MaxHP)` 之后会触发 `CheckMaxValue`，把 `CurHP` 这个参数的 **base 上限**
直接设成 `MaxHP`。调用点共 5 处：`AddBaseValue / AddPercentValue / RemoveBaseValue / RemovePercentValue`
尾部各一次（`:99` / `:110` / `:121` / `:128`），以及 `SyncFPToGC` 里的全量刷新 `:152`
（`CheckMaxValue(eEffectCate_None)`，即 MaxHP 与 MaxMP 一起刷）。

**两半机制要严格区分（容易写错的地方）**：
- 第一半 `AddBaseGroup` → `CheckMaxValue`：**只把 CurHP 的「天花板」抬到 MaxHP**（`SetMaxBaseValue`），
  **不填值**——此时 CurHP 仍是 0；
- 第二半 `FullHP()`：`ChangeCurHP(this, RecoverHurt, MaxHP - CurHP)`（`SSGameUnit.cpp:176-179`），
  才真正把 CurHP 补到 MaxHP。

`FullHP()` 全库只有三个调用点：`SSNPC.cpp:110`（NPC 出生）、`SSHero.cpp:870`（英雄装载）、
`SSBattle_AskHandler.cpp:147`（英雄侧，按请求触发）。讲「出生满血」时 NPC 侧的锚点就是 `SSNPC.cpp:110`。

**另一个别写错的参数**：`AddBaseGroup(sBaseFP, TRUE)` 的第二个参数 `isBaseValue = TRUE` ⇒
`AttackSpeed` 走 `AddBaseValue`（绝对值）而非 `AddPercentValue`（百分比）
（`SSGUParameterMgr.cpp:47-50` 的 `if(isBaseValue) ... else ...`）。其余字段不受该参数影响。

Java 侧只有 `setMaxHealth/setCurrentHealth` 两个字段，没有「base 上限」这一层，
因此**必须保证 Max 先写、Cur 后写**，否则 Cur 会被旧的 Max clamp 掉（§8 已写）。

### 5. 配置真值（`NPCCfg.xml`，本轮实测）

`C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/NPCCfg.xml`：

| un32ID | n32MoveSpeed | n32MaxHP | 行号 |
| --- | --- | --- | --- |
| 20010（小兵） | 590 | 340 | :511 / :514 |
| 20011（小兵） | 590 | 250 | :561 / :564 |
| 20012（小兵） | 590 | 340 | :611 / :614 |
| 20013（小兵） | 590 | 250 | :661 / :664 |
| 20001（野怪） | 560 | 400 | :24 / :27 |
| 20009（野怪） | 570 | 1400 | :457 / :460 |

这组数字有两个用途：① 校验 Java 解析出的 `baseFp[4]/[7]` 是否正确；② 说明原先硬编码
`1000/4` 错得有多离谱——小兵速度 590 被写成 4，等于原地不动。

---

## 为什么这样设计

- **属性集中装载**：`AddBaseGroup` 一次把 20 个属性铺进 FP 容器，避免每个 spawn 点各写一份初值，
  也保证后续 `AddPercentValue / Buff` 都在同一套 `paras[]` 上叠加。
- **appear 与 HP/MP 分两条消息**：appear 是"这个东西出现了"，HP/MP 是"它的当前状态"。
  后者有独立的变更通道（受伤/回复都会单独发 `NotifyHPInfo`），入场时复用同一条消息最省事，客户端也只需一处赋值逻辑。
- **HP/MP 不分 NPC/英雄**：`SendHPMPMsg` 定义在 `CSSGameUnit` 基类上，NPC 与英雄共用，
  不存在"英雄需要、NPC 不需要"的分支。Java 原先只对英雄发过，属于漏实现而非设计差异。

---

## 优点 / 局限 / 坑点

### 优点

- 属性单一来源（配置），便于数值调整与跨单位复用。
- HP/MP 复用状态变更通道，客户端只需一套赋值。

### 局限与坑点

1. **裸下标依赖**：`SFightProperty` 没有字段名可用，C++ 侧插入字段会静默打歪 Java 的 `baseFp[4/7/8]`。
   建议 Java 侧把下标常量与 C++ 行号写在注释里（已做）。
2. **`GOAppear.hp` 是陷阱字段**：协议里有、服务端填了、客户端不读。排查"血条为空"时极易误判为"值算错了"。
3. **`IfNotNeedSynSight()` 与 HP/MP 的门禁不同**：C++ 里非召唤建筑不发 appear 但仍发 HP/MP，
   客户端 `EntityManager.AllEntitys.TryGetValue` 会失败并静默丢弃。这是 C++ 自身的冗余下发，**不要照抄**。
4. **`NotifyAFPData` 是第二条 HpMax 来源**（客户端 `:3837-3839`），Java 目前只在 `GSToGC.proto:718`
   有定义、没有下发点。属性变更（升级、Buff 改 MaxHP）目前没有第二条通道 —— 见【待确认】。
5. **检索 Unity / 配置源码时的编码陷阱**：`unity_lastwar/Assets/Scripts/**/*.cs` 是 **UTF-16** 编码，
   `bash grep` 对它完全失配（返回 0 行），必须用 `PowerShell Select-String` / `Get-Content -Encoding Unicode`
   或工具层自带的 Grep/Read。曾有人因此误判成「客户端根本没处理 NotifyHPInfo」，差点写成错误结论。
   `NPCCfg.xml` 之类的配置文件同理，不要直接 bash grep。

---

## Java 迁移提示

| C++ 语义 | Java 落点 | 状态 |
| --- | --- | --- |
| `AddBaseGroup(sBaseFP, TRUE)` 取 MoveSpeed/MaxHP/MaxMP | `UnitConfigManager.UnitConfig#getBaseMoveSpeed/getBaseMaxHp/getBaseMaxMp`（`FP_INDEX_*` 常量）+ NPC 配置应用处（`scene-server/.../config/UnitConfigManager.java:427` 附近：`cfgMaxHp>0 → setMaxHealth+setCurrentHealth`、`cfgMoveSpeed>0 → setSpeed+setMoveSpeed`） | ✅ 已对齐 |
| `FullHP()/FullMP()` 出生满血 | 同上：先 `setMaxHealth` 再 `setCurrentHealth` | ✅ 已对齐 |
| `OnAppearInSight → SendHPMPMsg` | `SightNotifyService#sendHpMpInfoToWatchers`（GOAppear 之后调用；内部用 `BattleRuntimeContext.clientVisibleObjGuid` 还原对外 GUID） | ✅ 已对齐 |
| 回归测试 | `battle/system/SolderBornHpAndMoveTest`（锁定 NPC 血量装载 + 出场下发 + 移动收敛） | ✅ 已加 |

刻意的工程化差异（**不要"对齐"回去**）：

- Java 只对"已经发了 appear 的 validUnits"下发 HP/MP，没有复刻 C++ 对不发 appear 建筑的冗余下发。
- Java 把 HP/MP 合并成批量消息（一条 `NotifyHPInfo` 里 add 多个 `hpinfo`），C++ 是一条消息一个 unit；
  语义等价，减少报文数。
- `setSpeed` 与 `setMoveSpeed` 必须同时覆盖：`moveToPositionWithPath` 里有 `Math.min(speed, this.speed)`，
  只改一个仍会被旧值压住。

---

## 源码定位

### C++（只读，绝对路径）

| 文件 | 位置 |
| --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp` | 73 `LoadNPCCfg`、94 `bIfNomalAttack`、103 碰撞半径、**108** `AddBaseGroup`、109 `SetValueChangeCallBack`、**110-111** `FullHP/FullMP`、406-419 `OnAppearInSight` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGUParameterMgr.cpp` | 30-31 Max 变化回调、41 `AddBaseGroup`、46 MoveSpeed、51 MaxHP、52 MaxMP、99/110/121/128 `CheckMaxValue(type)` 调用、131-138 `CheckMaxValue` 定义（:133 CurHP、:136 CurMP）、152 `CheckMaxValue(eEffectCate_None)` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp` | 176 `FullHP`、182 `FullMP`、1022 `SendHPMPMsg` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp` | 1420 `AddNPC`、1441 `LoadNPCCfg` 调用、1450 `EnterBattle` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | 1614-1634 `SFightProperty`（20 个 INT32） |

### Java

| 文件 | 位置 |
| --- | --- |
| `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitConfigManager.java` | `FP_INDEX_MOVE_SPEED/MAX_HP/MAX_MP`、`getBaseMoveSpeed/getBaseMaxHp/getBaseMaxMp`、NPC 配置应用 |
| `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/notify/SightNotifyService.java` | `sendHpMpInfoToWatchers`（GOAppear 之后调用） |
| `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SolderBornHpAndMoveTest.java` | NPC 血量/移动回归 |

### Unity（只读，绝对路径）

| 文件 | 位置 |
| --- | --- |
| `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs` | 3114 `OnNetMsg_NotifyGameObjectAppearCoroutine`（不读 hp）、2250 `info.hp`（属 BroadcastBattleHeroInfo）、3837-3839 `NotifyAFPData.MaxHP`、3880-3902 `OnNetMsg_NotifyHpInfo` |
| `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/Guis/UIPlay/XueTiaoUI.cs` | 78 `hpSprite.fillAmount = Hp / HpMax` |

---

## 【待确认】—— 不要当作结论使用

1. **`NotifyAFPData`（MsgId 85）Java 侧完全没有下发点**：只在 `common/src/main/proto/GSToGC.proto:718` 有定义。
   客户端 `:3831-3839` 依赖它更新 `AtkDis / AtkSpeed / HpMax`，`Iselfplayer.cs:916-920` 也用 `Hp / HpMax` 算血条。
   属性变更类消息（升级、Buff 改 MaxHP、攻击距离变化）目前是否有其它通道承载，**未核实**，属越界发现，本文未改代码。
2. **技能起手但无效果尚未实证**：已加 `[SKILL_EFFECT]` 日志，等下次联调确认。
3. **机器人自造索敌节点 `RobotAcquireTargetAction` 已裁决保留**（扫描半径 60.0 → 2000.0，commit `88037038`）：
   普攻/技能侧的自动索敌兜底**已删除并定稿**（commit `80c65b7b`），`DEFAULT_MAX_ACQUIRE_RANGE` 常量已不存在；
   C++ 依据是 `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）要求 `GetLockedTargetGUID() >= 1`，
   `DoStandNormalAttack`（`:649`，`:651` 判 `> 0`）与 `SSSkill.cpp:80` 同理。
   机器人自造节点 `RobotAcquireTargetAction`（C++ 无对应 action）**已裁决保留**，扫描半径由 60.0 对齐为
   **`ACQUIRE_SCAN_RANGE = 2000.0`**（20 米，commit `88037038`，对齐 C++ 行为树配置 `parameters[0]*100`）；
   保留原因：无联调证据前不改变机器人行为。遗留差异是排序语义（Java 仇恨优先 vs C++ 纯最近优先）。
   相关但**已修正**的一条（commit `1c3db908`）：兜底行为树 `DEFAULT_SCAN_RADIUS_FACTOR` 由 1 米改为 20 米
   （`RobotHeroBehaviorTreeFactory.java:20`），对齐 C++ `RobotAICfg.xml` 里 80025 节点 8 处 `n32Value=20,<类型>`；
   配置树（主路径）本来就是 20 米，只有兜底树错成 1 米——不要写成「机器人索敌失效」。
   兜底树常量已在 commit `1c3db908` 改为 20，是否进一步去掉兜底树仍待 team-lead 裁决。
   C++ 自动索敌的源码级细节见 `06-AI-SkillOutDist候选过滤与自动普攻执行器.md` §11.3；
   完整定稿口径见 `05-技能系统-目标解析与释放方式(AUTO与锁定目标).md`。
4. **小兵是否会真的开始普攻没有测试证据**：现有用例只 tick 一只小兵、敌方远在 6000+ 外，
   未覆盖小兵进入攻击距离后的普攻链路（与 probe-skill-effect 的普攻修复重叠）。
4. **`SendHPMPMsg` 对"不发 appear 建筑"的冗余下发**是否有客户端副作用（例如基地血条是否因此初始化），
   本次只记录 C++ 事实，未做客户端行为验证。

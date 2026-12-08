---
status: current
owner: lastwar-docs
token: all
updated: 2026-12-08
---

# CS→SS 配置下发：C++ struct offset 对照表（只读参考）

> **本文是只读参考，不参与任何编解码。**
>
> 从 openspec change `switch-cs-ss-config-to-msgpack` 起，CS→SS 的 22 条配置下发
> 的 payload 已经**不再使用 C++ struct 的裸内存布局**，改为
> 「1 字节格式版本（0x01）+ msgpack map 字节串」，编解码统一走
> `common/src/main/java/com/gzc/just/play/last/war/common/config/cs/ConfigPayloadCodec.java`。
> 旧的两份 struct 编解码器 `CsCfgCodecs.java` / `CsSkillCfgCodecs.java` 已在
> commit `3baca2ea` 删除。
>
> **保留本文的原因**：移植期仍需要拿 C++ 原件（`FBAll_Const.h`）的数值、
> 数组容量、默认值与 Java 侧 POJO / 领域对象做交叉核对；offset 表是这次核对的唯一索引。
>
> **冲突时的取信顺序**：C++ `FBAll_Const.h` 原件 > 本文 offset 表 > Java POJO。
> 若发现本文与 POJO 不一致，**以 POJO + C++ 原件为准，不要反过来改代码**。
> 若发现本文与 C++ 原件不一致，请直接在本文追加勘误段落（不要改已有行）。

## 数据来源

1. C++ 原件（只读）：`c:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h`
   —— 结构体定义、字段类型、数组容量常量（`c_n32MaxHeroSkillNum` 等）。
2. Git 历史里已删除的旧编码器（本次 offset 与 sizeof 常量的来源）：

        git show d3f9a790:central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsCfgCodecs.java
        git show d3f9a790:central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsSkillCfgCodecs.java

   （`HEAD~1` 即 `3baca2ea` 已经是删除提交，取不到文件；删除前的父提交是 `d3f9a790`。）
3. 当前 Java POJO：`common/src/main/java/com/gzc/just/play/last/war/common/config/cs/`。

## 约定

- **字节序**：小端（x86/x64 Windows / VS2010）。
- **对齐**：默认 4 字节对齐；`INT64` 按 8 字节对齐，前面会留 4 字节 padding（见 `SHeroCfg`）。
- **BOOLEAN**：C++ `BOOLEAN` 是 1 字节（`unsigned char`），不是 4 字节 int。
  历史上踩过坑：`SSkillModelBufCfg.n32FlyEffectID` 字段名带 `n32` 但类型其实是 `BOOLEAN`。
- **enum**：底层为 `int`，占 4 字节。
- **`CVector3D`**：3 个 `float`，12 字节，无 padding。
- **padding**：旧编码器显式写 0，解析时跳过，不依赖其取值；表中以「(padding)」标出。
- **行号**：一律指 `FBAll_Const.h` 的绝对行号。

### 数组容量常量（FBAll_Const.h）

| 常量 | 值 | 行号 |
|---|---|---|
| `c_un32MaxGoodsDownInfoNum` | 10 | 73 |
| `c_un32MaxItemEffectNum` | 10 | 74 |
| `c_un32MaxGoodsChildNum` | 512 | 76 |
| `c_n32MaxNPCSkillNum` | 5 | 85 |
| `c_n32MaxHeroSkillNum` | 7 | 86 |
| `c_n32MaxHeroPassitiveSkillNum` | 3 | 89 |
| `c_n32MaxNextSkillEffectCfgNum` | 16 | 127 |
| `c_n32MaxDependSkillEffectCfgNum` | 16 | 128 |
| `c_n32MaxEffectCaculateCateNum` | 16 | 129 |
| `n_c32SkkEffectNum` | 32 | 135 |
| `n_c32NPCNum` | 5 | 136 |
| `n_cPassiveSkillTriggerNum` | 64 | 159 |

---

## 1. 基础内嵌结构

### 1.1 `SFightProperty`（80 字节）—— FBAll_Const.h:1614

全 `INT32` 顺序结构，无 padding。被 `SHeroCfg`（`sBaseFP` / `sGrowthFP`）与
`SNPCCfg`（`sBaseFP`）内嵌。

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SFightProperty） | 行号 |
|---|---|---|---|---|---|
| `n32PhyAttPower` | 0 | INT32 | 4 | `phyAttPower` | 1615 |
| `n32MagicAttPower` | 4 | INT32 | 4 | `magicAttPower` | 1616 |
| `n32PhyDefAbility` | 8 | INT32 | 4 | `phyDefAbility` | 1617 |
| `n32MagicDefAbility` | 12 | INT32 | 4 | `magicDefAbility` | 1618 |
| `n32MoveSpeed` | 16 | INT32 | 4 | `moveSpeed` | 1619 |
| `n32AttackSpeed` | 20 | INT32 | 4 | `attackSpeed` | 1620 |
| `n32AttackDist` | 24 | INT32 | 4 | `attackDist` | 1621 |
| `n32MaxHP` | 28 | INT32 | 4 | `maxHP` | 1622 |
| `n32MaxMP` | 32 | INT32 | 4 | `maxMP` | 1623 |
| `n32HPRecover` | 36 | INT32 | 4 | `hpRecover` | 1624 |
| `n32MPRecover` | 40 | INT32 | 4 | `mpRecover` | 1625 |
| `n32ReliveSecond` | 44 | INT32 | 4 | `reliveSecond` | 1626 |
| `n32CriPersent` | 48 | INT32 | 4 | `criPersent` | 1627 |
| `n32CriHarm` | 52 | INT32 | 4 | `criHarm` | 1628 |
| `n32CPRecover` | 56 | INT32 | 4 | `cpRecover` | 1629 |
| `n32DizzinessCounter` | 60 | INT32 | 4 | `dizzinessCounter` | 1630 |
| `n32SilenceCounter` | 64 | INT32 | 4 | `silenceCounter` | 1631 |
| `n32DisarmCounter` | 68 | INT32 | 4 | `disarmCounter` | 1632 |
| `n32RestrainCounter` | 72 | INT32 | 4 | `restrainCounter` | 1633 |
| `n32InvisibleCounter` | 76 | INT32 | 4 | `invisibleCounter` | 1634 |

> 下标口径（与 `03.2.1-单位与伤害结算-NPC基础属性装载与出场HPMP补发.md` 一致）：
> 下标 4 = MoveSpeed、下标 7 = MaxHP、下标 8 = MaxMP。

### 1.2 `SGoodsEffect`（12 字节）—— FBAll_Const.h:1991

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32Atrr` | 0 | INT32 | 4 | `GoodsEffect.attr` | 1995 |
| `n32Val` | 4 | INT32 | 4 | `GoodsEffect.val` | 1996 |
| `n32Percent` | 8 | INT32 | 4 | `GoodsEffect.percent` | 1997 |

### 1.3 `SDownInfo`（8 字节）—— FBAll_Const.h:1970

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `un32Child1Type` | 0 | UINT32 | 4 | `GoodsCompose.child1Type` | 1975 |
| `un32Child2Type` | 4 | UINT32 | 4 | `GoodsCompose.child2Type` | 1976 |

### 1.4 `SUpInfo`（8 字节）—— FBAll_Const.h:1979

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `un32ParentType` | 0 | UINT32 | 4 | `UpInfo.parentType` | 1984 |
| `un32BrotherType` | 4 | UINT32 | 4 | `UpInfo.brotherType` | 1985 |

### 1.5 `SGoodsCompose`（88 字节）—— FBAll_Const.h:1987

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `sDownInfo` | 0 | SDownInfo | 8 | `compose.child1Type` / `child2Type` | 1988 |
| `sUpInfo[10]` | 8 | SUpInfo[10] | 80 | `compose.upInfo[10]` | 1989 |

### 1.6 `SGoodCPInfo`（12 字节）—— FBAll_Const.h:2127

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `un32GoodsID` | 0 | UINT32 | 4 | `GoodCPInfo.goodsID` | 2128 |
| `un8CPType` | 4 | UINT8 | 1 | `GoodCPInfo.cpType` | 2129 |
| (padding) | 5 | — | 3 | — | — |
| `n32CPCost` | 8 | INT32 | 4 | `GoodCPInfo.cpCost` | 2130 |

---

## 2. 单位 / 商品 / 机器人配置

### 2.1 `SHeroCfg` —— sizeof = **392**，FBAll_Const.h:2104

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SHeroCfg） | 行号 |
|---|---|---|---|---|---|
| `eOT` | 0 | EObjectType(enum) | 4 | `eOT` | 2105 |
| (padding) | 4 | — | 4 | — | — |
| `n64Cost` | 8 | INT64 | 8 | `n64Cost` | 2106 |
| `eMagicCate` | 16 | EMagicCate | 4 | `magicCate` | 2107 |
| `eAttackWay` | 20 | EAttackWay | 4 | `attackWay` | 2108 |
| `n32BaseExp` | 24 | INT32 | 4 | `baseExp` | 2109 |
| `n32ExpGrowth` | 28 | INT32 | 4 | `expGrowth` | 2110 |
| `sBaseFP` | 32 | SFightProperty | 80 | `baseFP` | 2111 |
| `sGrowthFP` | 112 | SFightProperty | 80 | `growthFP` | 2112 |
| `n32CPRecover` | 192 | INT32 | 4 | `cpRecover` | 2113 |
| `n32CollideRadius` | 196 | INT32 | 4 | `collideRadius` | 2114 |
| `aun32SkillList[7]` | 200 | UINT32[7] | 28 | `skillList` | 2115 |
| `aun32PassitiveSkillList[3]` | 228 | UINT32[3] | 12 | `passitiveSkillList` | 2116 |
| `cEmitPos` | 240 | CVector3D | 12 | `emitPos` | 2117 |
| `cOnHitPos` | 252 | CVector3D | 12 | `onHitPos` | 2118 |
| `aun32BuyItemList[32]` | 264 | UINT32[32] | 128 | `buyItemList` | 2119 |

尾部 = 392，无尾部 padding。
> 注意 `aun32SkillList` 是 **7** 项（`c_n32MaxHeroSkillNum`，FBAll_Const.h:86），不是 6。

### 2.2 `SNPCCfg` —— sizeof = **464**，FBAll_Const.h:2072

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SNPCCfg） | 行号 |
|---|---|---|---|---|---|
| `eOT` | 0 | EObjectType | 4 | `eOT` | 2073 |
| `eRace` | 4 | ERace | 4 | `race` | 2074 |
| `eAttendantCate` | 8 | EAttendantCate | 4 | `attendantCate` | 2075 |
| `eMagicCate` | 12 | EMagicCate | 4 | `magicCate` | 2076 |
| `eNPCCate` | 16 | ENPCCate | 4 | `npcCate` | 2077 |
| `eNPCCateChild` | 20 | ENPCCateChild | 4 | `npcCateChild` | 2078 |
| `n32AttDist` | 24 | INT32 | 4 | `baseFP.attackDist`（旧解析写进 FP.attackDist） | 2079 |
| `eAICate` | 28 | EAICate | 4 | `aiCate` | 2080 |
| `un32AITarID` | 32 | UINT32 | 4 | `aiTarID` | 2081 |
| `n32PursueDist` | 36 | INT32 | 4 | `pursueDist` | 2082 |
| `n32GuardDist` | 40 | INT32 | 4 | `guardDist` | 2083 |
| `eAttMode` | 44 | EAttackMode | 4 | `attMode` | 2084 |
| `eAttackWay` | 48 | EAttackWay | 4 | `attackWay` | 2085 |
| `sBaseFP` | 52 | SFightProperty | 80 | `baseFP` | 2086 |
| `n32GotExp` | 132 | INT32 | 4 | `gotExp` | 2087 |
| `n32KillGotCP` | 136 | INT32 | 4 | `killGotCP` | 2088 |
| `n32ConsumeCP` | 140 | INT32 | 4 | `consumeCP` | 2089 |
| `bIfCanControl` | 144 | BOOLEAN | 1 | `ifCanControl` | 2090 |
| (padding) | 145 | — | 3 | — | — |
| `n32CollideRadius` | 148 | INT32 | 4 | `collideRadius` | 2091 |
| `aun32SkillList[5]` | 152 | UINT32[5] | 20 | `skillList` | 2092 |
| `lun32PassiveSkillID[16]` | 172 | UINT32[16] | 64 | `passiveSkillID` | 2093 |
| `n32CampID` | 236 | INT32 | 4 | `campID` | 2094 |
| `un32ShopID` | 240 | UINT32 | 4 | `shopID` | 2095 |
| `eWMGroupCate` | 244 | EWMGroup | 4 | `wmGroupCate` | 2096 |
| `n32ConsumePer[23]` | 252 | INT32[23] | 92 | `consumePer` | 2097 |
| `n32AbsorbAttriChange[23]` | 344 | INT32[23] | 92 | `absorbAttriChange` | 2098 |
| `cEmitPos` | 436 | CVector3D | 12 | `emitPos` | 2099 |
| `cOnHitPos` | 448 | CVector3D | 12 | `onHitPos` | 2100 |
| `bIsLocked` | 460 | BOOLEAN | 1 | `isLocked` | 2101 |
| (padding) | 461 | — | 3 | — | — |

> `n32ConsumePer` / `n32AbsorbAttriChange` 的容量是 `eEffectCate_Restrain+1` = **23**。

### 2.3 `SGoodsCfg` —— sizeof = **336**，FBAll_Const.h:2000

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SGoodsCfg） | 行号 |
|---|---|---|---|---|---|
| `un32GoodsID` | 0 | UINT32 | 4 | `goodsID` | 2001 |
| `eOT` | 4 | EObjectType | 4 | `eOT` | 2002 |
| `un8TypeID` | 8 | UINT8 | 1 | `typeID` | 2003 |
| (padding) | 9 | — | 3 | — | — |
| `sGoodsEffect[10]` | 12 | SGoodsEffect[10] | 120 | `effectList` | 2004 |
| `n32UseTimes` | 132 | INT32 | 4 | `useTimes` | 2005 |
| `bUsedDestory` | 136 | BOOLEAN | 1 | `usedDestory` | 2006 |
| (padding) | 137 | — | 3 | — | — |
| `un32SkillID` | 140 | UINT32 | 4 | `skillID` | 2007 |
| `lun32PassiveSkillID[16]` | 144 | UINT32[16] | 64 | `passiveSkillID` | 2008 |
| `bUsedAfterBuyed` | 208 | BOOLEAN | 1 | `usedAfterBuyed` | 2009 |
| (padding) | 209 | — | 3 | — | — |
| `un32CDTime` | 212 | UINT32 | 4 | `cdTime` | 2010 |
| `bUniqueID` | 216 | BOOLEAN | 1 | `uniqueID` | 2011 |
| (padding) | 217 | — | 3 | — | — |
| `n32OverlapTimes` | 220 | INT32 | 4 | `overlapTimes` | 2012 |
| `n32CPCostType` | 224 | INT32 | 4 | `cpCostType` | 2013 |
| `n32CPCost` | 228 | INT32 | 4 | `cpCost` | 2014 |
| `un8FunctionType` | 232 | UINT8 | 1 | `functionType` | 2015 |
| (padding) | 233 | — | 3 | — | — |
| `un32UniqueTypeID` | 236 | UINT32 | 4 | `uniqueTypeID` | 2016 |
| `n32CombineCPCost` | 240 | INT32 | 4 | `combineCPCost` | 2017 |
| `sGoodsCompose.sDownInfo` | 244 | SDownInfo | 8 | `compose.child1Type` @244 / `child2Type` @248 | 2018 / 1975-1976 |
| `sGoodsCompose.sUpInfo[10]` | 252 | SUpInfo[10] | 80 | `compose.upInfo[i].parentType` @252+i*8 / `brotherType` @256+i*8 | 2018 / 1979-1986 |
| `bIfCanBuyWhenDeath` | 332 | bool | 1 | `ifCanBuyWhenDeath` | 2019 |
| (padding) | 333 | — | 3 | — | — |

### 2.4 `SShopCfg` —— sizeof = **6148**（4 + 512×12），FBAll_Const.h:2132

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SShopCfg） | 行号 |
|---|---|---|---|---|---|
| `eOT` | 0 | EObjectType | 4 | `eOT` | 2133 |
| `sGoodCPInfo[512]` | 4 | SGoodCPInfo[512] | 6144 | `goodCPInfo` | 2134 |

每项 12 字节：`goodsID` @+0、`cpType`(UINT8) @+4、`cpCost` @+8。

### 2.5 `SRobotAICfg` —— sizeof = **84**，FBAll_Const.h:2037

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SRobotAICfg） | 行号 |
|---|---|---|---|---|---|
| `n32AiType` | 0 | ERobotAIType | 4 | `aiType` | 2038 |
| `n32ID` | 4 | INT32 | 4 | `id` | 2039 |
| `n32ModelID` | 8 | INT32 | 4 | `modelID` | 2040 |
| `n32NodeType` | 12 | INT32 | 4 | `nodeType` | 2041 |
| `n32ParentID` | 16 | INT32 | 4 | `parentID` | 2042 |
| `an32Parameters[16]` | 20 | INT32[16] | 64 | `parameters` | 2043 |

### 2.6 `SRobotAIPathCfg` —— sizeof = **28**，FBAll_Const.h:2046

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SRobotAIPathCfg） | 行号 |
|---|---|---|---|---|---|
| `un32ID` | 0 | INT32 | 4 | `id` | 2047 |
| `n32MapID` | 4 | INT32 | 4 | `mapID` | 2048 |
| `n32CampID` | 8 | INT32 | 4 | `campID` | 2049 |
| `n32PahtID`（C++ 原文即此拼写） | 12 | INT32 | 4 | `pathID` | 2050 |
| `fX` | 16 | float | 4 | `x` | 2051 |
| `fY` | 20 | float | 4 | `y` | 2052 |
| `fZ` | 24 | float | 4 | `z` | 2053 |

---

## 3. 技能系统结构

### 3.1 `SSNextSkillEffectCfg` —— sizeof = **72**，FBAll_Const.h:2273

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SNextSkillEffectCfg） | 行号 |
|---|---|---|---|---|---|
| `un32SkillEffectID` | 0 | UINT32 | 4 | `skillEffectID` | 2274 |
| `n32Delay` | 4 | INT32 | 4 | `delay` | 2275 |
| `n32DependedArr[16]` | 8 | INT32[16] | 64 | `dependedArr` | 2276 |

### 3.2 `SEffectInfo` —— sizeof = **280**，FBAll_Const.h:2243

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SEffectInfo） | 行号 |
|---|---|---|---|---|---|
| `eEffectCate` | 0 | EEffectCate | 4 | `effectCate` | 2244 |
| `n32EffectBaseValue` | 4 | INT32 | 4 | `effectBaseValue` | 2245 |
| `n32EffectRate` | 8 | INT32 | 4 | `effectRate` | 2246 |
| `eEffectAddCacuCate[16]` | 12 | enum[16] | 64 | `addCacuCate` | 2247 |
| `eEffectAddCacuValue[16]` | 76 | INT32[16] | 64 | `addCacuValue` | 2248 |
| `eEffectMultCacuCate[16]` | 140 | enum[16] | 64 | `multCacuCate` | 2249 |
| `eEffectMultCacuValue[16]` | 204 | INT32[16] | 64 | `multCacuValue` | 2250 |
| `bIfBlastAttack` | 268 | BOOLEAN | 1 | `ifBlastAttack` | 2251 |
| (padding) | 269 | — | 3 | — | — |
| `n32BlastAttPercent` | 272 | INT32 | 4 | `blastAttPercent` | 2252 |
| `n32BlastAttRate` | 276 | INT32 | 4 | `blastAttRate` | 2253 |

> 旧注释曾写 284，实测 280（12 + 16*4*4 + 1(+pad) + 4 + 4），已在
> `details/05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md` §11 订正。

### 3.3 `SSNewSkillCfg` —— sizeof = **1224**，FBAll_Const.h:2392

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SSNewSkillCfg） | 行号 |
|---|---|---|---|---|---|
| `un32SkillID` | 0 | UINT32 | 4 | `skillID` | 2393 |
| `eSkillType` | 4 | ESkillType | 4 | `skillType` | 2394 |
| `bIfNomalAttack` | 8 | BOOLEAN | 1 | `ifNomalAttack` | 2395 |
| `bIsConsumeSkill` | 9 | BOOLEAN | 1 | `isConsumeSkill` | 2396 |
| (padding) | 10 | — | 2 | — | — |
| `eReleaseWay` | 12 | ESkillReleaseWay | 4 | `releaseWay` | 2397 |
| `n32UpgradeLevel` | 16 | INT32 | 4 | `upgradeLevel` | 2398 |
| `n32UseMP` | 20 | INT32 | 4 | `useMP` | 2399 |
| `n32UseHP` | 24 | INT32 | 4 | `useHP` | 2400 |
| `n32UseCP` | 28 | INT32 | 4 | `useCP` | 2401 |
| `n32PrepareMilsec` | 32 | INT32 | 4 | `prepareMilsec` | 2402 |
| `n32CoolDown` | 36 | INT32 | 4 | `coolDown` | 2403 |
| `n32ReleaseMilsec` | 40 | INT32 | 4 | `releaseMilsec` | 2404 |
| `n32SkillLastTime` | 44 | INT32 | 4 | `skillLastTime` | 2405 |
| `fReleaseDist` | 48 | FLOAT | 4 | `releaseDist` | 2406 |
| `eUseWay` | 52 | ESkillUseWay | 4 | `useWay` | 2407 |
| `n32TriggerRate` | 56 | INT32 | 4 | `triggerRate` | 2408 |
| `bIfAffectBuilding` | 60 | BOOLEAN | 1 | `ifAffectBuilding` | 2409 |
| `bIfAffectHero` | 61 | BOOLEAN | 1 | `ifAffectHero` | 2410 |
| `bIfAffectMonster` | 62 | BOOLEAN | 1 | `ifAffectMonster` | 2411 |
| `bIfCheckTarState` | 63 | BOOLEAN | 1 | `ifCheckTarState` | 2412 |
| `bIfImpact` | 64 | BOOLEAN | 1 | `ifImpact` | 2413 |
| (padding) | 65 | — | 3 | — | — |
| `eSkillTargetCate` | 68 | ESkillTargetCate | 4 | `skillTargetCate` | 2414 |
| `asSkillModelList[16]` | 72 | SSNextSkillEffectCfg[16] | 1152 | `skillModelList` | 2415 |

### 3.4 公共前缀 `SSkillEffectlBaseCfg` —— sizeof = **1188**，FBAll_Const.h:2298

10 个 `SSkillModel*Cfg` 全部以它为基类，派生字段从 offset **1188** 起算。

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SSkillModelBaseCfg） | 行号 |
|---|---|---|---|---|---|
| `un32SkillModelID` | 0 | UINT32 | 4 | `skillModelID` | 2299 |
| `eSkillModelType` | 4 | ESkillEffectType | 4 | `skillModelType` | 2300 |
| `bIsCoolDown` | 8 | BOOLEAN | 1 | `isCoolDown` | 2301 |
| (padding) | 9 | — | 3 | — | — |
| `n32TriggerRate` | 12 | INT32 | 4 | `triggerRate` | 2302 |
| `bIfAffectBuilding` | 16 | BOOLEAN | 1 | `ifAffectBuilding` | 2303 |
| `bIfAffectHero` | 17 | BOOLEAN | 1 | `ifAffectHero` | 2304 |
| `bIfAffectMonster` | 18 | BOOLEAN | 1 | `ifAffectMonster` | 2305 |
| `bIsCanMove` | 19 | BOOLEAN | 1 | `isCanMove`（C++ 构造默认 TRUE） | 2306 |
| `bIsCanBreak` | 20 | BOOLEAN | 1 | `isCanBreak`（C++ 构造默认 TRUE） | 2307 |
| (padding) | 21 | — | 3 | — | — |
| `eTargetType` | 24 | ESkillModelTargetCate | 4 | `targetType` | 2308 |
| `eBuffTarget` | 28 | ESkillBuffTarCate | 4 | `buffTarget` | 2309 |
| `n32ReleaseTimeDelay` | 32 | INT32 | 4 | `releaseTimeDelay` | 2310 |
| `asSkillModelList[16]` | 36 | SSNextSkillEffectCfg[16] | 1152 | `skillModelList` | 2311 |

> **历史坑**：旧的 CS 侧 `CsSkillCfgCodecs.putBase/readBase` **没有读写 offset 19 / 20**
> （`bIsCanMove` / `bIsCanBreak`），所以 struct 链路上这两个字段恒为 0（false）。
> 而 C++ 构造函数默认值是 `bIsCanMove(TRUE)` / `bIsCanBreak(TRUE)`（FBAll_Const.h:2320-2321）。
> 改走 msgpack 后以 POJO 为准（POJO 默认 true），这是一处**有意的行为变化**，见第 6 节。

### 3.5 派生结构（offset ≥ 1188 部分）

#### `SSkillModelAccountCfg` —— sizeof = **1468**，FBAll_Const.h:2365

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `sEffectInfo` | 1188 | SEffectInfo | 280 | `effectInfo` | 2366 |

#### `SSkillModelEmitCfg` —— sizeof = **1240**，FBAll_Const.h:2338

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMP` | 1188 | INT32 | 4 | `useMP` | 2339 |
| `n32UseHP` | 1192 | INT32 | 4 | `useHP` | 2340 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2341 |
| `eEmitType` | 1200 | ESkillModelEmitType | 4 | `emitType` | 2342 |
| `n32ProjFlySpeed` | 1204 | INT32 | 4 | `projFlySpeed` | 2343 |
| `n32FlyPar1` | 1208 | INT32 | 4 | `flyPar1` | 2344 |
| `n32FlyPar2` | 1212 | INT32 | 4 | `flyPar2` | 2345 |
| `n32FlyPar3` | 1216 | INT32 | 4 | `flyPar3` | 2346 |
| `bIsPenetrate` | 1220 | BOOLEAN | 1 | `isPenetrate` | 2347 |
| (padding) | 1221 | — | 3 | — | — |
| `n32ProjectileLifeTime` | 1224 | INT32 | 4 | `projectileLifeTime` | 2348 |
| `n32ProjectileCollideRadius` | 1228 | INT32 | 4 | `projectileCollideRadius` | 2349 |
| `n32ProjectileNum` | 1232 | INT32 | 4 | `projectileNum` | 2350 |
| `n32ProjectileAngle` | 1236 | INT32 | 4 | `projectileAngle` | 2351 |

#### `SSkillModelLeadingCfg` —— sizeof = **1196**，FBAll_Const.h:2370

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `eLeadingTime` | 1188 | INT32（C++ 声明是 INT32，字段名带 e 前缀） | 4 | `leadingTime` | 2371 |
| `bIsCheckTargetSta` | 1192 | BOOLEAN | 1 | `isCheckTargetSta` | 2372 |
| (padding) | 1193 | — | 3 | — | — |

#### `SSkillModelRangeCfg` —— sizeof = **1272**，FBAll_Const.h:2459

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMp` | 1188 | INT32 | 4 | `useMp` | 2461 |
| `n32UseHp` | 1192 | INT32 | 4 | `useHp` | 2462 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2463 |
| `eSkillAOECate` | 1200 | ESkillAOECate | 4 | `skillAOECate` | 2465 |
| `n32RangeInterval` | 1204 | INT32 | 4 | `rangeInterval` | 2466 |
| `n32RangeTimes` | 1208 | INT32 | 4 | `rangeTimes` | 2467 |
| `eSkillShapeType` | 1212 | ESkillShapeType | 4 | `skillShapeType` | 2468 |
| `n32RangePar1` | 1216 | INT32 | 4 | `rangePar1` | 2469 |
| `n32RangePar2` | 1220 | INT32 | 4 | `rangePar2` | 2470 |
| `n32MaxEffectObj` | 1224 | INT32 | 4 | `maxEffectObj` | 2471 |
| `n32LifeTime` | 1228 | INT32 | 4 | `lifeTime` | 2472 |
| `szattackEffect[32]` | 1232 | char[32] | 32 | `attackEffect`（Java 侧是 String，旧编码按 ISO-8859-1 逐字节） | 2473 |
| `n32ReleaseDist` | 1264 | INT32 | 4 | `releaseDist` | 2475 |
| `bIfHasEffect` | 1268 | BOOLEAN | 1 | `ifHasEffect` | 2477 |
| (padding) | 1269 | — | 3 | — | — |

#### `SSkillModelBufCfg` —— sizeof = **4968**，FBAll_Const.h:2425

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMp` | 1188 | INT32 | 4 | `useMp` | 2427 |
| `n32UseHp` | 1192 | INT32 | 4 | `useHp` | 2428 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2429 |
| `eBuffType` | 1200 | EBuffType | 4 | `buffType` | 2431 |
| `n32EffectLastTick` | 1204 | INT32 | 4 | `effectLastTick` | 2432 |
| `n32EffectInterval` | 1208 | INT32 | 4 | `effectInterval` | 2433 |
| `eReplaceType` | 1212 | EReplaceType | 4 | `replaceType` | 2434 |
| `n32ReplaceTimes` | 1216 | INT32 | 4 | `replaceTimes` | 2435 |
| `n32RejectId` | 1220 | INT32 | 4 | `rejectId` | 2436 |
| `n32ReplaceId` | 1224 | INT32 | 4 | `replaceId` | 2437 |
| `bIfClearAtDie` | 1228 | BOOLEAN | 1 | `ifClearAtDie`（C++ 构造默认 TRUE） | 2438 |
| `n32FlyEffectID` | 1229 | **BOOLEAN**（不是 INT32！） | 1 | `flyEffectID` | 2439 |
| (padding) | 1230 | — | 2 | — | — |
| `asSkillStartModelList[16]` | 1232 | SSNextSkillEffectCfg[16] | 1152 | `startModelList` | 2440 |
| `asSkillIntervalModelList[16]` | 2384 | SSNextSkillEffectCfg[16] | 1152 | `intervalModelList` | 2441 |
| `asSkillEndModelList[16]` | 3536 | SSNextSkillEffectCfg[16] | 1152 | `endModelList` | 2442 |
| `sEffectInfo` | 4688 | SEffectInfo | 280 | `effectInfo` | 2443 |

#### `SSkillModuleSummonCfg` —— sizeof = **1256**，FBAll_Const.h:2486

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMp` | 1188 | INT32 | 4 | `useMp` | 2488 |
| `n32UseHp` | 1192 | INT32 | 4 | `useHp` | 2489 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2490 |
| `eSummonType` | 1200 | ESummonType | 4 | `summonType` | 2491 |
| `eSummonWayType` | 1204 | ESummonWayType | 4 | `summonWayType` | 2492 |
| `nNPCId[5]` | 1208 | INT32[5] | 20 | `npcId` | 2494 |
| `n32SummonNum[5]` | 1228 | INT32[5] | 20 | `summonNum` | 2495 |
| `n32Distance` | 1248 | INT32 | 4 | `distance` | 2496 |
| `n32LifeTime` | 1252 | INT32 | 4 | `lifeTime` | 2497 |

#### `SSkillModelMoveCfg` —— sizeof = **1224**，FBAll_Const.h:2641

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMP` | 1188 | INT32 | 4 | `useMP` | 2642 |
| `n32UseHP` | 1192 | INT32 | 4 | `useHP` | 2643 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2644 |
| `eMoveType` | 1200 | ESkillEffectMoveType | 4 | `moveType` | 2645 |
| `eMovedTargetType` | 1204 | ESkillEffectMovedTargetType | 4 | `movedTargetType` | 2646 |
| `eMoveToTargetType` | 1208 | ESkillEffectMoveToTargetType | 4 | `moveToTargetType` | 2647 |
| `n32Angle` | 1212 | INT32 | 4 | `angle` | 2648 |
| `n32Distance` | 1216 | INT32 | 4 | `distance` | 2649 |
| `n32Speed` | 1220 | INT32 | 4 | `speed` | 2650 |

#### `SSkillModelSwitchCfg` —— sizeof = **1264**，FBAll_Const.h:2654

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMP` | 1188 | INT32 | 4 | `useMP` | 2655 |
| `n32UseHP` | 1192 | INT32 | 4 | `useHP` | 2656 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2657 |
| `lPassitiveEffectList[16]` | 1200 | INT32[16] | 64 | `passitiveEffectList` | 2658 |

#### `SSkillModelPurificationCfg` —— sizeof = **1272**，FBAll_Const.h:2672

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMP` | 1188 | INT32 | 4 | `useMP` | 2673 |
| `n32UseHP` | 1192 | INT32 | 4 | `useHP` | 2674 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2675 |
| `ePurType` | 1200 | EPurificationType | 4 | `purType` | 2676 |
| `lPurParameters[16]` | 1204 | INT32[16] | 64 | `purParameters` | 2677 |
| `n32MaxNum` | 1268 | INT32 | 4 | `maxNum` | 2678 |

#### `SSkillModelLinkCfg` —— sizeof = **3524**，FBAll_Const.h:2691

| C++ 字段 | offset | 类型 | sizeof | POJO 字段 | 行号 |
|---|---|---|---|---|---|
| `n32UseMP` | 1188 | INT32 | 4 | `useMP` | 2692 |
| `n32UseHP` | 1192 | INT32 | 4 | `useHP` | 2693 |
| `n32UseCP` | 1196 | INT32 | 4 | `useCP` | 2694 |
| `bIfCanBeBreak` | 1200 | BOOLEAN | 1 | `ifCanBeBreak` | 2695 |
| (padding) | 1201 | — | 3 | — | — |
| `eStartPointType` | 1204 | ELinkStartPointType | 4 | `startPointType` | 2696 |
| `bIfMoveBreak` | 1208 | BOOLEAN | 1 | `ifMoveBreak` | 2697 |
| (padding) | 1209 | — | 3 | — | — |
| `n32FarthestDistance` | 1212 | INT32 | 4 | `farthestDistance` | 2698 |
| `n32LastTime` | 1216 | INT32 | 4 | `lastTime` | 2699 |
| `asBreakModelList[16]` | 1220 | SSNextSkillEffectCfg[16] | 1152 | `breakModelList` | 2700 |
| `asFinishModelList[16]` | 2372 | SSNextSkillEffectCfg[16] | 1152 | `finishModelList` | 2701 |

---

## 4. 被动技能 / 被动效果

### 4.1 `SPassiveSkillCfg`（C++ 名 `SSPassiveSkilllCfg`，注意原文有 3 个 l）—— sizeof = **3832**，FBAll_Const.h:2551

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SPassiveSkillCfg） | 行号 |
|---|---|---|---|---|---|
| `un32PassiveSkillID` | 0 | UINT32 | 4 | `passiveSkillID` | 2553 |
| `eReleaseWay` | 4 | ESkillReleaseWay | 4 | `releaseWay` | 2554 |
| `n32UpgradeLevel` | 8 | INT32 | 4 | `upgradeLevel` | 2555 |
| `n32UseMP` | 12 | INT32 | 4 | `useMP` | 2556 |
| `n32UseHP` | 16 | INT32 | 4 | `useHP` | 2557 |
| `n32UseCP` | 20 | INT32 | 4 | `useCP` | 2558 |
| `n32Cooldown` | 24 | INT32 | 4 | `cooldown` | 2559 |
| `eRangeType` | 28 | EPassiveRangeType | 4 | `rangeType` | 2560 |
| `lePassiveSkillTriggerType[64]` | 32 | enum[64] | 256 | `triggerType` | 2561 |
| `n32TriggerRate` | 288 | INT32 | 4 | `triggerRate` | 2562 |
| `n32TriggerInterval` | 292 | INT32 | 4 | `triggerInterval` | 2563 |
| `bIfAffectBuilding` | 296 | BOOLEAN | 1 | `ifAffectBuilding` | 2564 |
| `bIfAffectHero` | 297 | BOOLEAN | 1 | `ifAffectHero` | 2565 |
| `bIfAffectMonster` | 298 | BOOLEAN | 1 | `ifAffectMonster` | 2566 |
| (padding) | 299 | — | 1 | — | — |
| `ePassiveSkillTargetType` | 300 | EPassiveSkillTargetType | 4 | `passiveSkillTargetType` | 2567 |
| `bIfEffectOnDis` | 304 | BOOLEAN | 1 | `ifEffectOnDis` | 2568 |
| (padding) | 305 | — | 3 | — | — |
| `asStartSkillModelList[16]` | 308 | SSNextSkillEffectCfg[16] | 1152 | `startSkillModelList` | 2569 |
| `asEndSkillModelList[16]` | 1460 | SSNextSkillEffectCfg[16] | 1152 | `endSkillModelList` | 2570 |
| `asSkillModelList[16]` | 2612 | SSNextSkillEffectCfg[16] | 1152 | `skillModelList` | 2571 |
| `lPassitiveEffectList[16]` | 3764 | INT32[16] | 64 | `passitiveEffectList` | 2572 |
| `bIfHasStartEffect` | 3828 | BOOLEAN | 1 | `ifHasStartEffect` | 2575 |
| `bIfHasReleaseEffect` | 3829 | BOOLEAN | 1 | `ifHasReleaseEffect` | 2576 |
| `bIfSendColdDown` | 3830 | BOOLEAN | 1 | `ifSendColdDown` | 2578 |
| (padding) | 3831 | — | 1 | — | — |

> **历史坑**：旧的 CS 侧 `CsSkillCfgCodecs` **没有写 offset 28（`eRangeType`）**，
> 该 4 字节在 payload 里恒为 0。改走 msgpack 后 `rangeType` 会被真实携带
> （但 SS 侧 `PassiveSkillConfigManager` 目前仍未读它）。

### 4.2 `SPassiveEffectCfg` —— 三种形态共用同一个 Java POJO

#### `SSPassiveEffectCfg_BloodSeek` / `SSPassiveEffectCfg_Rebound` —— sizeof = **20**，FBAll_Const.h:2587 / :2597

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SPassiveEffectCfg） | 行号 |
|---|---|---|---|---|---|
| `n32PassitiveEffectID` | 0 | INT32 | 4 | `passitiveEffectID` | 2589 / 2599 |
| `n32BaseValue` | 4 | INT32 | 4 | `baseValue` | 2590 / 2600 |
| `n32Percent` | 8 | INT32 | 4 | `percent` | 2591 / 2601 |
| `n32TargetHealthPercent` | 12 | INT32 | 4 | `targetHealthPercent` | 2592 / 2602 |
| `n32SelfHealthPercent` | 16 | INT32 | 4 | `selfHealthPercent` | 2593 / 2603 |

#### `SSPassiveEffectCfg_Relive` —— sizeof = **24**，FBAll_Const.h:2607

| C++ 字段 | offset | 类型 | sizeof | POJO 字段（SPassiveEffectCfg） | 行号 |
|---|---|---|---|---|---|
| `n32PassitiveEffectID` | 0 | INT32 | 4 | `passitiveEffectID` | 2609 |
| `n32WaitMilSec` | 4 | INT32 | 4 | `waitMilSec` | 2610 |
| `n32BaseHP` | 8 | INT32 | 4 | `baseHP` | 2611 |
| `n32PercentHP` | 12 | INT32 | 4 | `percentHP` | 2612 |
| `n32BaseMP` | 16 | INT32 | 4 | `baseMP` | 2613 |
| `n32PercentMP` | 20 | INT32 | 4 | `percentMP` | 2614 |

---

## 5. sizeof 汇总速查

| 结构 | sizeof | FBAll_Const.h 行号 |
|---|---|---|
| `SFightProperty` | 80 | 1614 |
| `SDownInfo` | 8 | 1970 |
| `SUpInfo` | 8 | 1979 |
| `SGoodsCompose` | 88 | 1987 |
| `SGoodsEffect` | 12 | 1991 |
| `SGoodsCfg` | 336 | 2000 |
| `SRobotAICfg` | 84 | 2037 |
| `SRobotAIPathCfg` | 28 | 2046 |
| `SNPCCfg` | 464 | 2072 |
| `SHeroCfg` | 392 | 2104 |
| `SGoodCPInfo` | 12 | 2127 |
| `SShopCfg` | 6148 | 2132 |
| `SEffectInfo` | 280 | 2243 |
| `SSNextSkillEffectCfg` | 72 | 2273 |
| `SSkillEffectlBaseCfg`（公共前缀） | 1188 | 2298 |
| `SSkillModelEmitCfg` | 1240 | 2338 |
| `SSkillModelAccountCfg` | 1468 | 2365 |
| `SSkillModelLeadingCfg` | 1196 | 2370 |
| `SSNewSkillCfg` | 1224 | 2392 |
| `SSkillModelBufCfg` | 4968 | 2425 |
| `SSkillModelRangeCfg` | 1272 | 2459 |
| `SSkillModuleSummonCfg` | 1256 | 2486 |
| `SSPassiveSkilllCfg` | 3832 | 2551 |
| `SSPassiveEffectCfg_BloodSeek` | 20 | 2587 |
| `SSPassiveEffectCfg_Rebound` | 20 | 2597 |
| `SSPassiveEffectCfg_Relive` | 24 | 2607 |
| `SSkillModelMoveCfg` | 1224 | 2641 |
| `SSkillModelSwitchCfg` | 1264 | 2654 |
| `SSkillModelPurificationCfg` | 1272 | 2672 |
| `SSkillModelLinkCfg` | 3524 | 2691 |

**共 10 个顶层下发结构 + 10 个 SkillModel 派生结构 + 6 个内嵌子结构 = 26 张表。**

---

## 6. 行为变化清单（已按 C++ 原件逐项核实）

payload 已从 struct 布局切到 msgpack。以下三处旧 struct 链路与 C++ 语义不一致，
已对 C++ 原件做全量检索核实，结论如下（判定标准：C++ 使用则 Java 使用，C++ 未使用则 Java 不使用）。

1. **SSkillEffectlBaseCfg.bIsCanMove / bIsCanBreak（base offset 19 / 20）——按 C++ 补齐，正确**
   - C++ 使用点：SceneServer/SSBattleMgr/SSSkillEffect_Leading.h:19-20
     IsCanStopUsing(){return m_pCfg->bIsCanBreak && FALSE == m_pCfg->bIsCanMove;}
     IfCanMove(){return m_pCfg->bIsCanMove;}
     （SSEffectMgr.cpp:64/111 里引用这两个字段的行已被注释掉，不是使用点）
   - C++ 赋值：CSCfgMgr.cpp 8 处 get<bool>("bIsCanMove", 1)，默认 TRUE；
     Java POJO SSkillModelBaseCfg 同样默认 true，CS 侧 CsSkillCfgManager:506-507 从 XML 读取。
   - Java 消费端：LeadingEffect#canStopUsing、SkillEffect#canStopUsing/#ifCanMove，
     调用点 Skill.java:423，并有 SkillManagerTest 覆盖。
   - 结论：旧 struct 链路因 CS 侧 putBase 未写 offset 19/20 而恒为 false，偏离 C++；
     msgpack 链路取 POJO 值，与 C++ 一致。属修正，不是回归。

2. **SPassiveSkillCfg.ifHasStartEffect（C++ offset 3828）——按 C++ 补齐，正确**
   - C++ 使用点：SceneServer/SSBattleMgr/SSPassiveSkill.cpp:301
     （CSSPassiveSkill::OnAdd → AddChildSightObject）与 :313
     （OnRemove → RemoveChildSightObject）。
   - 旧 SS 侧 offset 解析没读它（CS 侧编码器写了），此前恒 false；本次补齐。
   - Java 消费端：PassiveSkillConfig#hasStartEffect，PassiveSkillChildSightTest 有对应测试。
   - 结论：与 C++ 一致，保留。

3. **SPassiveSkillCfg.rangeType（C++ offset 28，eRangeType）——Java 尚未实现，需另开 change**
   - C++ 使用点：SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp:111-112
     按 pTarget->GetAttackWay() 与 eRangeType（0 通用 / 1 近战 / 2 远程）过滤被动触发目标。
   - C++ 赋值：CSCfgMgr.cpp:1600 get<INT32>("eEffectiveAttackWay", 0)。
   - 旧 CS 侧编码器跳过 offset 28，payload 恒 0；改走 msgpack 后真实携带，
     但 SS 侧 PassiveSkillConfigManager 仍未读取。
   - 结论：属「C++ 有使用点、Java 未实现」的缺失项，按“C++ 使用则 Java 使用”应补齐，
     不在本 change（wire 格式切换）范围内，待单开 change 实现被动触发的目标筛选。

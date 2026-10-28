# 05-技能系统-SSNewSkillCfg二进制布局与CS/SS编解码偏移

> 沉淀时间：2026-10-27（联调后修复，commit `c9092916`，change `fix-skill-cast-blocked`）
> 主题：**在线上协议里，技能主配置不是 protobuf 结构，而是 C++ 结构体的裸内存 `memcpy`**。
> 本文给出 `SSNewSkillCfg` 的完整偏移表，供以后任何「改技能配置解析 / 加字段 / 调 sizeof」直接对照。

---

## 1. 背景与范围

**解释什么问题**

2026-10-27 联调出现「所有技能（包括回城 `1100001`）点不动，且服务端零日志」。排查结论是
`CS -> SS` 下发的 `NotifyNewSkillCfgList` 每个 `cfg` 元素其实是**结构体裸内存**，
Java 侧 `CsSkillCfgCodecs.NEW_SKILL_CFG_SIZE` 与 `SkillConfigManager.parseNewSkillCfg`
的字段偏移与此前 C++ 布局不一致，导致：

- `fReleaseDist`（释放距离）读成了 `n32SkillLastTime` 的位模式（`1.07e-42`）→ `castRange`
  校验永远超距 → 全部技能被拒；
- `eSkillTargetCate` 读成 `eSTC_None(0)` → 回城的目标类型判定失效。

本文覆盖：结构体布局推导、线上格式（谁写谁读）、Java 双侧的落点偏移表。

**本文不覆盖**

- `SkillModel*` 派生结构（Account/Emit/Range/Leading/Buf/Summon/Move/Switch/Purification/Link）
  的布局——它们由 `NotifySkillModel*CfgList` 独立下发，各自一套 sizeof；
- 被动技能 `SSPassitiveSkillCfg`；
- `SkillCfg_manager.xml` 的 XML 解析（CS 侧 `CSCfgMgr` 读 XML → 填结构体 → 再 memcpy 下发）。

---

## 2. 结论摘要

1. **线上格式 = 结构体裸内存**：CS 侧 `FillStrOfCfg` 用 `memcpy((char*)pCfg->data(), &cfg, sizeof(cfg))`
   写入 proto 的 `bytes` 字段（`CSBattleMgr.cpp:87-91`）；SS 侧
   `OnMsgFromCS_NotifyNewSkillCfgList` 用 `memcpy(&sTempCfg, pMsg->cfg(i).c_str(), size())`
   原样回读（`SSCfgMgr.cpp:1109-1121`）。**没有任何字段级序列化**，改结构体会直接改变线上字节布局。
2. **`sizeof(SSNewSkillCfg) = 1224`，不是 1240**：固定头 72 字节 + `asSkillModelList[16]`
   × `sizeof(SSNextSkillEffectCfg)==72` = 72 + 1152 = 1224（`FBAll_Const.h:2392-2416`）。
3. **`BOOLEAN` 是 1 字节**（Win32 `unsigned char` 体系，`FBAll_Const.h:3` 注释指向 `ucwin32.h`），
   但接下来若紧跟 4 字节对齐成员则**补 3 字节 padding**——这是偏移表里最容易算错的一处。
4. 四个连续 `BOOLEAN`（`bIfAffectBuilding/Hero/Monster/CheckTarState`）天然打包在 60~63，
   不各占 4 字节。
5. **C++ 结构体里没有 `bIsInstant` 字段**：Java 的「瞬发」判据目前借用 `bIfImpact`(64)，
   属**待确认**的语义替代（见第 10 节）。
6. 字节序：C++ 是 x86 小端；Java 侧 `SkillConfigManager` 用 `ByteOrder.LITTLE_ENDIAN`，
   `CsSkillCfgCodecs.buffer()` 同样按小端读写。

---

## 3. 关键类与职责

| 侧 | 类 / 文件 | 职责 |
| --- | --- | --- |
| 公共 | `CommonCPlus/Include/FBAll_Const.h` | 定义 `SSNewSkillCfg`(:2392)、`SSNextSkillEffectCfg`(:2273)、`BOOLEAN`、`ESkillTargetCate`(:953) 等**CS/SS 共用**布局 |
| CS | `CCSBattleMgr::FillStrOfCfg` (`CSBattleMgr.cpp:87-91`) | 模板函数：`resize(sizeof(cfg))` + `memcpy` 把结构体灌进 proto `bytes` |
| CS | `CCSCfgMgr::m_cNewSkillCfgMap` (`CSCfgMgr.h:43`) | 技能主表（skillID → `SSNewSkillCfg`），XML 解析后的权威源 |
| SS | `CSSCfgMgr::OnMsgFromCS_NotifyNewSkillCfgList` (`SSCfgMgr.cpp:1109-1121`) | 收包 → `memcpy` 回读 → `AddSkillCfg` |
| SS | `CSSCfgMgr::GetSkillCfg` (`SSCfgMgr.cpp:131`) / `GetSkillFromOriSkillAndNewLevel` (:484) | 运行时取配置（技能本体 / 按英雄等级升级后的技能） |
| Java(CS) | `CsSkillCfgCodecs` (`central-server`) | `NEW_SKILL_CFG_SIZE=1224`；`encodeNewSkill` / `decodeNewSkill` |
| Java(SS) | `SkillConfigManager#parseNewSkillCfg` (`scene-server`) | 按偏移解析成 `SkillConfig`（`castRange` ← `fReleaseDist`） |

---

## 4. 核心函数与调用链

```
[CS 启动/加载配置]
CSCfgMgr 解析 SkillCfg_manager.xml  →  m_cNewSkillCfgMap: map<UINT32, SSNewSkillCfg>
        │
        ├─ CCSBattleMgr::PostMsgToSS_NotifyNewSkillCfgList
        │      └─ FillStrOfCfg<Msg, SSNewSkillCfg>(sMsg, cfg)      CSBattleMgr.cpp:87-91
        │             pCfg->resize(sizeof(cfg));                   // = 1224
        │             memcpy(pCfg->data(), &cfg, sizeof(cfg));     // 裸内存
        ▼
proto: CSToSS.NotifyNewSkillCfgList{ repeated bytes cfg = ... }
        ▼
[SS 收包]
CSSCfgMgr::OnMsgFromCS_NotifyNewSkillCfgList                       SSCfgMgr.cpp:1109
        for i in 0..cfg_size():
            SSNewSkillCfg sTempCfg;
            memcpy(&sTempCfg, pMsg->cfg(i).c_str(), pMsg->cfg(i).size());   :1116
            AddSkillCfg(sTempCfg);                                 :1117
        ▼
[运行时取用]
CSSCfgMgr::GetSkillCfg(skillID)                                    SSCfgMgr.cpp:131
CSSCfgMgr::GetSkillFromOriSkillAndNewLevel(oriSkillID, level)      SSCfgMgr.cpp:484
        │  （SSSkill::cpsCfg / CSSAI_Hero / CSSHero::AskUseSkill 全部走这两个入口）
        ▼
[Java 等价路径]
CsSkillCfgCodecs.encodeNewSkill  →  NotifyNewSkillCfgList  →  SkillConfigManager.loadNewSkillCfgList(:333)
                                                            →  parseNewSkillCfg(:357)
```

---

## 5. 技术细节：完整偏移表

### 5.1 前置常量

| 常量 | 值 | 位置 |
| --- | --- | --- |
| `c_n32MaxNextSkillEffectCfgNum` | 16 | `FBAll_Const.h:127` |
| `c_n32MaxDependSkillEffectCfgNum` | 16 | `FBAll_Const.h:128` |
| `sizeof(SSNextSkillEffectCfg)` | 72 | = 4(`un32SkillEffectID`) + 4(`n32Delay`) + 16×4(`n32DependedArr`) |
| `sizeof(SSNewSkillCfg)` | **1224** | = 72(固定头) + 16×72 |

`BOOLEAN` 来自 Win32 平台的 `typedef unsigned char BOOLEAN`（非 Win32 走 `ucwin32.h`，
`FBAll_Const.h:1-6`），**1 字节、4 字节对齐**；`ESkillType` / `ESkillReleaseWay` /
`ESkillUseWay` / `ESkillTargetCate` 都是无名 enum，在 MSVC 下底层类型 `int`，**4 字节**。

### 5.2 `SSNewSkillCfg` 偏移表（`FBAll_Const.h:2392-2416`）

| 偏移 | 字节 | C++ 字段 | 类型 | Java(CS) 写入 | Java(SS) 读取 |
| --- | ---: | --- | --- | --- | --- |
| 0 | 4 | `un32SkillID` | UINT32 | `buf.putInt(0, skillID)` | `buf.getInt(0)`（≤0 视为坏包丢弃） |
| 4 | 4 | `eSkillType` | enum | `putInt(4, skillType)` | `getInt(4)` |
| 8 | 1 | `bIfNomalAttack` | BOOLEAN | `put(8, …)` | `bytes[8] != 0` |
| 9 | 1 | `bIsConsumeSkill` | BOOLEAN | `put(9, …)` | `buf.get(9) != 0`（CS）/ SS 侧**未解析**，待确认 |
| 10 | 2 | *(padding)* | — | 不写 | 不读 |
| 12 | 4 | `eReleaseWay` | enum | `putInt(12, releaseWay)` | `getInt(12)` |
| 16 | 4 | `n32UpgradeLevel` | INT32 | `putInt(16, …)` | `getInt(16)` → `skillLevel` |
| 20 | 4 | `n32UseMP` | INT32 | `putInt(20, …)` | `getInt(20)` → `manaCost` |
| 24 | 4 | `n32UseHP` | INT32 | `putInt(24, …)` | `getInt(24)` → `healthCost` |
| 28 | 4 | `n32UseCP` | INT32 | `putInt(28, …)` | `getInt(28)` → `consumeCp` |
| 32 | 4 | `n32PrepareMilsec` | INT32 | `putInt(32, …)` | `getInt(32)` → `prepareDuration` |
| 36 | 4 | `n32CoolDown` | INT32 | `putInt(36, …)` | `getInt(36)` → `cooldownMs` |
| 40 | 4 | `n32ReleaseMilsec` | INT32 | `putInt(40, …)` | `getInt(40)` → `releaseDuration` |
| 44 | 4 | `n32SkillLastTime` | INT32 | `putInt(44, …)` | `getInt(44)` → `lastingDuration` |
| 48 | 4 | `fReleaseDist` | FLOAT | `putFloat(48, …)` | `getFloat(48)` → `castRange`（**本轮修复的关键位**） |
| 52 | 4 | `eUseWay` | enum | `putInt(52, …)` | CS 已解析，SS 侧**未解析**，待确认 |
| 56 | 4 | `n32TriggerRate` | INT32 | `putInt(56, …)` | CS 已解析，SS 侧**未解析**，待确认 |
| 60 | 1 | `bIfAffectBuilding` | BOOLEAN | `put(60, …)` | `bytes[60] != 0` |
| 61 | 1 | `bIfAffectHero` | BOOLEAN | `put(61, …)` | `bytes[61] != 0` |
| 62 | 1 | `bIfAffectMonster` | BOOLEAN | `put(62, …)` | `bytes[62] != 0` |
| 63 | 1 | `bIfCheckTarState` | BOOLEAN | `put(63, …)` | CS 已解析，SS 侧**未解析**，待确认 |
| 64 | 1 | `bIfImpact` | BOOLEAN | `put(64, …)` | `bytes[64] != 0` → **Java 暂当「瞬发」判据**（待确认） |
| 65 | 3 | *(padding)* | — | 不写 | 不读 |
| 68 | 4 | `eSkillTargetCate` | enum | `putInt(68, …)` | `getInt(68)` → `targetCateCode` |
| 72 | 1152 | `asSkillModelList[16]` | `SSNextSkillEffectCfg` ×16 | `putNextSkillEffectList(buf, 72, …)` | `parseNextList(buf, C_NEW_SKILL_FIXED_BYTES=72)` |
| **1224** | | **sizeof** | | `NEW_SKILL_CFG_SIZE` | `C_NEW_SKILL_CFG_BYTES` |

### 5.3 `SSNextSkillEffectCfg` 偏移表（`FBAll_Const.h:2273-2280`）——每项 72 字节

| 偏移（项内） | 字节 | 字段 | 类型 |
| --- | ---: | --- | --- |
| 0 | 4 | `un32SkillEffectID` | UINT32 |
| 4 | 4 | `n32Delay` | INT32 |
| 8 | 64 | `n32DependedArr[16]` | INT32 ×16 |

### 5.4 错一个偏移会发生什么（本轮实测现象）

`fReleaseDist` 若按错误的偏移去读（例如读到 `n32SkillLastTime` 的 4 字节），
INT32 的小整数位模式被按 IEEE-754 float 解释后就是 `1.07e-42` 量级的**极小正数**；
`SkillConfigManager:411` 的 `cfg.setCastRange(Math.max(0f, releaseDist))` 会把它原样设成
`castRange`，于是 `IfInReleaseSkillRange` 类的距离校验**无一通过** → 技能全部点不动。
同时 `eSkillTargetCate` 若整体后移/前移，回城（`ESkillType_TransHome = 5`，
`FBAll_Const.h:2388`）会拿到 `eSTC_None = 0`（`FBAll_Const.h:954`），目标选择直接失效。

**这类故障的特征是「零日志」**：配置解析阶段不报错，只是把合法字节解释成了另一个合法值，
只有到施法校验阶段才静默失败。排查时应直接打印 `skillId / releaseDist / targetCate`
三个值比对 XML。

---

## 6. 为什么这样设计

- **CS/SS 共用同一份结构体定义**：`SSNewSkillCfg` 放在 `CommonCPlus/Include/` 而不是
  SS 私有头（`Document/knowledge-base/05-配置与数值资产.md:231` 已记录该约定）。CS 解析 XML 后
  只下发一次，SS 不重复解析 XML，避免两侧解析规则漂移。
- **用 `memcpy` 而不是 protobuf 字段**：技能配置字段多、嵌套数组（16×16 依赖表）多，
  逐字段定义 proto 成本高且要同步维护；裸内存一发一收最省事，代价是**结构体与线上字节强耦合**。
- **padding 由编译器决定**：`bIfNomalAttack`(8) 与 `bIsConsumeSkill`(9) 之所以紧挨着，
  是因为它们同为 1 字节且后面才是需要 4 字节对齐的 enum；而 `bIfImpact`(64) 后面要补 3 字节
  才能让 `eSkillTargetCate` 落在 68。**任何"每个 BOOLEAN 占 4 字节"的假设都会整体错位**。

---

## 7. 优点 / 局限 / 坑点

**优点**
- 一份结构体定义，CS/SS/Robot 三端复用（`Robot/RobotConsole/CfgMgr.cpp:766` 同样 memcpy）。
- 无解析开销，配置量大时启动快。

**局限 / 坑点**
1. **改结构体 = 改线上协议**：加减字段必须同时改 CS 与 SS，且两端进程版本必须一致，
   否则静默错位（不会崩，只会行为异常）。
2. **跨平台/编译器差异**：`sizeof` 依赖对齐规则与 enum 底层类型；Java 侧必须手写常量，
   没有编译期校验（本项目用 `NEW_SKILL_CFG_SIZE` / `C_NEW_SKILL_CFG_BYTES` 两个常量各自维护，
   **已出现一次不一致**：CS 侧原来是 1240、真实值 1224）。
3. **没有版本号**：`NotifyNewSkillCfgList` 里没有 schema 版本字段，无法做兼容判断。
4. **静默失败**：如第 5.4 节，偏移错不会抛异常，只会产出荒谬数值。

---

## 8. Java 迁移提示

1. **两个 sizeof 常量必须同源**：`CsSkillCfgCodecs.NEW_SKILL_CFG_SIZE`（CS 侧编码）与
   `SkillConfigManager.C_NEW_SKILL_CFG_BYTES`（SS 侧解码）当前都写成 1224，
   但它们是**两个类里的两个常量**，改任何一个都要同步另一个。建议后续抽成一处（如公共常量类）
   或加一条单测断言 `encodeNewSkill(...).length == C_NEW_SKILL_CFG_BYTES`。
2. **改偏移时同时改三处**：`encodeNewSkill`、`decodeNewSkill`、`parseNewSkillCfg`。
   本轮修复的八处偏移就在 `parseNewSkillCfg`（`SkillConfigManager.java:377-399`）。
3. **padding 不要填数据**：偏移 10-11 与 65-67 是 padding，`ByteBuffer` 初值 0 即可，
   写入任何值都会被 C++ 侧忽略（但会破坏「未使用字节恒 0」的可比性，排查时更麻烦）。
4. **加新字段的正确做法**：先确认它在 C++ 结构体里的声明顺序与对齐，再按上表重算后续所有偏移，
   **不能只在末尾追加**——`asSkillModelList` 在结构体尾部，插入字段会把它整体推移。
5. **排查技能"点不动"**：优先打印 `skillId / castRange(releaseDist) / targetCate`，
   比对 `SkillCfg_manager.xml`；`1.07e-42` 这类量级的 `castRange` 是偏移错位的典型指纹。

---

## 9. 源码定位

**C++（只读原件，绝对路径）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | `:2392-2416` | `struct SSNewSkillCfg`（本文偏移表的唯一权威源） |
| 同上 | `:2273-2280` | `struct SSNextSkillEffectCfg`（每项 72 字节） |
| 同上 | `:127` / `:128` | `c_n32MaxNextSkillEffectCfgNum=16` / `c_n32MaxDependSkillEffectCfgNum=16` |
| 同上 | `:953-961` | `enum ESkillTargetCate`（`eSTC_None=0` … `eSTC_AllFriendUnit=6`） |
| 同上 | `:2382-2390` | `enum ESkillType`（`ESkillType_TransHome=5`） |
| 同上 | `:1-6` | 非 Win32 下 `BOOLEAN` 由 `ucwin32.h` 提供 |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp` | `:87-91` | `FillStrOfCfg`：`resize(sizeof(cfg))` + `memcpy` 写入 proto bytes |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSCfgMgr.h` | `:43` | `m_cNewSkillCfgMap` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSCfgMgr.cpp` | `:1109-1121` | `OnMsgFromCS_NotifyNewSkillCfgList`（回读点 `:1116`） |
| 同上 | `:131` / `:484` | `GetSkillCfg` / `GetSkillFromOriSkillAndNewLevel` |

**Java（`java_last-war`，相对路径）**

| 文件 | 位置 | 内容 |
| --- | --- | --- |
| `central-server/src/main/java/.../config/cs/CsSkillCfgCodecs.java` | `:19` / `:158-190` / `:192-220` | `NEW_SKILL_CFG_SIZE=1224` / `encodeNewSkill` / `decodeNewSkill` |
| `scene-server/src/main/java/.../config/SkillConfigManager.java` | `:333-355` / `:357-411` | `loadNewSkillCfgList` / `parseNewSkillCfg`（八处偏移修正点 `:377-399`） |
| 同上 | `:788-789` | `C_NEW_SKILL_FIXED_BYTES=72` / `C_NEW_SKILL_CFG_BYTES=1224` |

---

## 10. 【待确认】

1. **`bIsInstant` 不存在于 C++ 结构体**：`SSNewSkillCfg` 中与"瞬发"最接近的字段是
   `bIfImpact`（:2413，注释「是否是瞬发技能」）。Java `SkillConfigManager:397` 目前直接用
   `bytes[64] != 0` 当瞬发判据。**未验证 C++ 施法主链是否真的按 `bIfImpact` 走瞬发分支**
   （需回查 `SSSkill` 状态机与 `n32PrepareMilsec/n32ReleaseMilsec` 的消费点），
   因此该映射只是"可用"，不是"已确认等价"。
2. **SS 侧仍未解析的四个字段**：`bIsConsumeSkill`(9)、`eUseWay`(52)、`n32TriggerRate`(56)、
   `bIfCheckTarState`(63)。`parseNewSkillCfg` 只读不存（`SkillConfig` 无对应属性）。
   其中 `bIsConsumeSkill`（吸附技能）关系到祭坛吸附链路、`eUseWay` 关系到自动施法/被动触发方式，
   **目前 Java 侧全部按默认行为处理**，是否会造成行为差异未评估。
3. **未做端到端字节比对**：本轮是按 C++ 结构体重算偏移并修正，未拿真实线上/压测包逐字段 dump 比对。
   建议补一条 fixture 测试：固定一份 XML → CS 编码 → SS 解码，断言 20 个字段全等。
4. **`SkillModel*` 派生结构未复核**：本轮只动了 `SSNewSkillCfg`；`CsSkillCfgCodecs` 里还有
   11 个 `*_CFG_SIZE` 常量（`ACCOUNT_CFG_SIZE=1472` … `PASSIVE_SKILL_CFG_SIZE=3832`），
   **均未按 C++ 结构体逐个复算**，存在同类偏移错误的风险。

   → **2026-10-28 更新：本条已处理，见本文 §11**（`SkillModel*` 派生结构已逐个复算，Buf/Account 偏移与 sizeof 已修正）。

---

## 11. 2026-10-28 补充：`SkillModel*` 派生结构偏移复算（消掉原 §10 第 4 条）

> commit `a624023d`。本节只记录**已复算并修正**的部分，不改动 §1~§10 任何已有结论。

### 11.1 前置：两个基类尺寸（本轮复算得出，后续所有派生结构都依赖它）

| 结构 | 组成 | sizeof |
| --- | --- | --- |
| `SSkillEffectlBaseCfg`（`FBAll_Const.h:2298-2311`） | 4+4+1(+pad3)+4+1×5(+pad2)+4+4+4 = 36，再加 `asSkillModelList[16] × 72 = 1152` | **1188** |
| `SEffectInfo` | 由 `SSkillModelAccountCfg` 反推：1468 - 1188 | **280**（旧注释写 284，已订正） |

推导校验：`SSkillModelAccountCfg = SSkillEffectlBaseCfg + SEffectInfo`（`FBAll_Const.h:2365-2367`）
⇒ 1188 + 280 = **1468**（`ACCOUNT_CFG_SIZE` 旧值 1472 → **1468**，已修正）。

### 11.2 `SSkillModelBufCfg`（`FBAll_Const.h:2425-2459`）—— sizeof = **4968**

`SSNextSkillEffectCfg` 每项 72 字节、数组上限 `c_n32MaxNextSkillEffectCfgNum = 16`
（`FBAll_Const.h:127`）⇒ 每段 next 列表固定 1152 字节。

| 字段 | C++ 偏移 | 旧 Java 偏移 | 说明 |
| --- | --- | --- | --- |
| 基类 `SSkillEffectlBaseCfg` | 0 .. 1187 | — | 1188 字节 |
| `n32UseMp` / `n32UseHp` / `n32UseCP` | 1188 / 1192 / 1196 | — | 3 × INT32 |
| `eBuffType` / `n32EffectLastTick` / `n32EffectInterval` | 1200 / 1204 / 1208 | — | |
| `eReplaceType` / `n32ReplaceTimes` / `n32RejectId` / `n32ReplaceId` | 1212 / 1216 / 1220 / 1224 | — | |
| `bIfClearAtDie` | 1228 | — | **BOOLEAN（1 字节）** |
| `n32FlyEffectID` | **1229** | 1232（当 INT32 读） | **声明是 `BOOLEAN`，1 字节**；1230-1231 是 padding |
| `asSkillStartModelList` | **1232** | 1520 | 1152 字节 |
| `asSkillIntervalModelList` | **2384** | 2672 | 1152 字节 |
| `asSkillEndModelList` | **3536** | 3824 | 1152 字节 |
| `sEffectInfo` | **4688** | 1236 | 280 字节 |
| sizeof | **4968** | 4976 | `BUF_CFG_SIZE` 已修正 |

### 11.3 为什么这个错误此前没被发现

**SS 侧 `SkillConfigManager.parseSkillModelBufCfg` 用的是 C++ 正确偏移（1232/2384/3536/4688），
只有 CS 侧 `CsSkillCfgCodecs.encodeBuf/decodeBuf` 写错**。两侧一错一对，
于是 Buff 的三段效果链与 `SEffectInfo` 在 CS→SS 的链路上全是垃圾值，
但 SS 侧自测（直接构造字节）看不出问题。**跨进程二进制协议必须两侧同时断言。**

### 11.4 其余 10 个结构体的复算结论

`NewSkill / Account / Emit / Range / Leading / Summon / Move / Switch / Purification / Link`
已逐个复算：**CS 写偏移 == SS 读偏移 == C++ 偏移，无错位**（含 `ACCOUNT_CFG_SIZE` 1472→1468）。
本轮新增回归测试 `CsSkillCfgCodecsTest#bufLayoutMatchesCppStruct`，断言 Buf 的四段偏移与 sizeof=4968。

### 11.5 迁移提示

- 派生结构偏移 = 基类 1188 + 自身字段（注意 `BOOLEAN` 是 1 字节、后面按 4 字节对齐）。
  不要照抄字段名顺序想当然地算，`bIfClearAtDie` 与 `n32FlyEffectID` 两个 BOOLEAN 连排时
  中间**没有** padding（1228、1229 相邻），而下一段数组才有 2 字节对齐填充。
- 任何新增 `*_CFG_SIZE` 都必须同时改 CS 编码侧与 SS 解析侧，并在 `CsSkillCfgCodecsTest` 里加断言。


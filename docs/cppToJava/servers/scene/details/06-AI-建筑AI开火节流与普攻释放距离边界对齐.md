---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-07
---

# 06 - AI：建筑 AI 开火节流与普攻释放距离边界对齐

> 本文沉淀 openspec change `align-battle-building-ai-parity`（活动、已实施完毕、由主 agent 随后归档）
> 的 P2 逐句对抗验证收尾结论：建筑 AI 开火节流取自普攻技能冷却 CD，以及普攻释放距离计入
> 目标碰撞半径并严格小于。server token `ss`；C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读根
> `C:/lastWar/Server_2015021/unity_lastwar/`，Java 根 `C:/lastWar/Server_2015021/java_last-war/`。
> C++ 行号经 ss 专用检索脚本（`search_scene_server.py --regex`，`SCANNED FILES 26`，非空）
> 与通用脚本 `--server ss --regex --include-docs`（`SCANNED FILES 433`，非空）实测并逐段 Read 复核，
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`（`Vector3D.h` 仅作 `CanWatch` 契约核对例外）；
> Java 生产落点经 `git status --short` + 全库 grep 复核。
> 本文与 `details/06-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`（上一轮 G1/G2）互补、不覆盖；
> 上文既有【待确认】段落一律保留原文，订正以新增章节「订正 / 销项」说明。

## 背景与范围

上一轮 `fix-battle-building-ai-range` 把建筑索敌/攻击半径从 `AIConfigUtils` 默认 300/150
改为由 NPCCfg 的 1450 注入，并锁定 SNPCCfg 普攻技能配置链；其 §40.4 与
`docs/cppToJava/servers/scene/00-索引.md` 末尾留下两条 P2 待确认：
①「C++ 每秒一次 AI 心跳 vs Java 每 tick AI tick 的节拍差异」；
②「`n32AttackDist` → `attackRange` 映射等价性未逐句验证」。
本轮对这两条做逐句对抗验证并把确证的偏差对齐，范围收窄到**建筑 AI 的开火节流值与
普攻释放距离边界**这两条链，不新增功能。

本文覆盖：C++ `CSSGameUnit::OnGameUnitHeartBeat` / `IfInReleaseSkillRange` /
`CSSSkill::DoCoolDown` / `IfInCD` / `IfSkillUsableWithNowTarget` 与 `CanWatch` 契约、
`NPCCfg.xml` / `SkillCfg_manager.xml` 的数值口径、Java `UnitConfig.rawCollisionRadius` /
`BattleAiFactory.applyAttackIntervalFromSkill` / `AiBehaviorService.isInAttackRange` 三个落点、
真红 / 全量回归 / 运行实证，以及两条订正销项与残余【待确认】。

本文不覆盖：建筑索敌/攻击半径与配置下发全链
（`details/06-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`）、
建筑类 NPC 视野同步抑制（`details/07-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`）、
泉水恢复的 `CheckRecover` 全语义（`details/02-Battle主循环-泉水范围生命法力恢复与CheckRecover.md`）、
英雄技能准入与打断（`details/05-技能系统-英雄技能施放准入与打断.md`）、
技能配置二进制布局（`details/05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`）。

## 结论摘要

1. **「C++ 每秒一次 AI 心跳」是误述，已订正**：`SSGameUnit.cpp:83-105`
   `CSSGameUnit::OnGameUnitHeartBeat` 在 `:98` 调 `CheckRecover(tTickSpan)`、
   `:99-100` `if (m_pAI != NULL) m_pAI->HeartBeat(tUTCMilsec, tTickSpan)`，
   AI 心跳**每 tick** 调用，无 1 秒门禁；1 秒节拍属于 `CheckRecover`（`:107-175`）。
   Java `BattleUnitTickSystem` 每 tick → `AiBehaviorService.heartBeat` 与之同节拍。
2. **开火频率由技能 CD 决定**：C++ `CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:23`）
   每次 `m_pAttackSkill->IfSkillUsable()`；CD 由 `CSSSkill::DoCoolDown`
   （`SSSkill.cpp:240-275`）写入 `tCooldownMilsec`，`IfInCD()`（`:277-304`，`:288` 判定）
   返回 `eEC_UseSkillFailForSkillCoolDown`。1150501/1150601 的
   `n32CoolDown=1300`。Java 技能层 `SkillManager.startCastSkill` → `Skill.canCast` →
   `isInCooldown` 已有 1300ms 兜底，AI 层 `attackInterval=1000`（`AIConfigUtils:20`）
   只是多余尝试；本轮改为从普攻技能 `cooldownTime` 读取。
3. **普攻释放距离必须计入目标碰撞半径**：`SSGameUnit.cpp:1197-1219`
   `IfInReleaseSkillRange` 的 `bIfNomalAttack` 分支（`:1205-1211`，生效式在 `:1209-1210`）
   用 `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist`
   做 `CanWatch`；`n32AttackDist=1450`（`SSGUParameterMgr.cpp:68` 装入属性组），
   21004 `n32CollideRadius=150`，`GetObjCollideRadius()`（`SSGameObject.h:125`，
   `SSNPC.cpp:114` 取配置）与之同单位。
4. **比较符是严格小于**：`Vector3D.h:49-53` `CanWatch` =
   `fX*fX + fZ*fZ < fSight*fSight`（XZ 平面、忽略 Y），故有效射程为
   `distance < 1450+150=1600`；Java 此前仅 `attackRange=1450` 且 `<=` 准入、
   技能层 `SkillManager.startCastSkill` 无第二层距离校验 ⇒ 少 150 有效射程、
   比较符差一个边界点，属**边界保守**而非行为发散。
5. **原始半径与「世界半径」不可混用**：Java `UnitConfigManager.toWorldRadius:723-728`
   把 `collideRadius` 除以 100（150→1.50）用于碰撞/寻路，`GameUnitUtils.getCollisionRadius`
   返回该世界半径，**不能**直接加到 1450；故新增 `UnitConfig.rawCollisionRadius`
   保留 `SNPCCfg.collideRadius` 原始值，两份并存。
6. **本轮只在 BUILDING 分支对齐**：`isInAttackRange` 的非 BUILDING 分支逐字保持
   `distance <= config.getAttackRange()`；`canChase=true` 的 chaseRange 分支不变；
   未改协议、线程模型、`BattleSession`、C++ / Unity 只读源。
7. **两条 P2 待确认已销项、其余仍留【待确认】**：`addedDist` 按 0 处理、
   `GetPursueDist()` 的 `GetSight` 分支、真机全流程联调、G4 客户端场景资源缺口
   均照实留档，SHALL NOT 写成已通过 / 已对齐。

## 关键类与职责

| 侧 | 类 / 文件 | 本轮职责 |
| --- | --- | --- |
| C++ | `CSSGameUnit`（`SSGameUnit.cpp`） | `OnGameUnitHeartBeat` 每 tick 驱动 AI；`IfInReleaseSkillRange` 承担技能层唯一距离判定 |
| C++ | `CSSSkill`（`SSSkill.cpp`） | `IfSkillUsable` / `IfSkillUsableWithNowTarget` 串起状态、消耗、目标、CD 与距离；`DoCoolDown` / `IfInCD` 决定开火频率 |
| C++ | `CSSAI_Building`（`SSAI_Building.cpp`） | 建筑 AI 心跳只判 `IfSkillUsable()`，无独立节流 / 距离逻辑 |
| C++ | `CSSGUParameterMgr`（`SSGUParameterMgr.cpp`） | `:68` 把 `n32AttackDist` 装入 `eEffectCAte_AttackDist` 属性组 |
| C++ | `CVector3D::CanWatch`（`Vector3D.h:49-53`） | XZ 平方距离严格小于的距离契约 |
| Java | `UnitConfig` / `UnitConfigManager` | 新增 `rawCollisionRadius` 保留 CS 原始值；`collisionRadius` 仍是除 100 后的世界半径 |
| Java | `BattleAiFactory` | 建筑 AI 装配期把普攻技能 `cooldownTime` 写 `attackInterval`（承接上一轮 `applyBuildingRanges`） |
| Java | `AiBehaviorService` | 运行期 `isInAttackRange` 单点判定，BUILDING 加目标原始半径并严格小于，`resolveUnitConfig` 复用既有配置入口 |
| Java | `SkillManager` / `Skill` / `SkillConfigManager` | 既有技能层 CD 链（`startCastSkill` → `canCast` → `isInCooldown`），本轮未改 |

## 核心函数与调用链（主链）

**C++ 心跳与开火准入（每 tick）**：

```
CSSGameUnit::OnGameUnitHeartBeat                 (SSGameUnit.cpp:83-105)
  ├─ CheckRecover(tTickSpan)                   (:98；1 秒节拍在这里，非 AI 心跳)
  └─ m_pAI->HeartBeat(tUTCMilsec, tTickSpan)  (:99-100；每 tick)
       └─ CSSAI_Building::HeartBeat            (SSAI_Building.cpp:16-41)
            └─ m_pAttackSkill->IfSkillUsable() (:23；SSSkill.cpp:306)
                 ├─ CheckStatus / CheckConsume / IfInCD  (CD 门禁)
                 └─ Start() → CSSSkill::IfSkillUsableWithNowTarget (SSSkill.cpp:206-238)
                      └─ pcMasterGU->IfInReleaseSkillRange(pcTarGU, cpsCfg) (:232)
                           └─ GetCurPos().CanWatch(AttackDist + 目标碰撞半径 + addedDist, ...)
                                                     (SSGameUnit.cpp:1209-1210 → Vector3D.h:49-53)
```

**CD 落地**：`CSSSkill::DoCoolDown`（`SSSkill.cpp:240-275`）按
`bIfNomalAttack` 分叉：普攻 `:250`
`(cpsCfg->n32CoolDown + cpsCfg->n32ReleaseMilsec) * attackSpeed / 1000`、
`:252-259` 决定 `tCooldownMilsec` 累加还是从前摇结束重算；非普攻
`:264-265` 用 `n32CoolDown * (1 - CooldownReduce/1000)`。
`IfInCD()`（`:277-304`）在 `:288` 判 `GetUTCMiliSecond() < tCooldownMilsec`
返回 `eEC_UseSkillFailForSkillCoolDown`。

**Java 本轮主链（装配期 + 运行期两层）**：

```
装配期：BattleWorldLifecycleService → BattleAiFactory.createForUnit
          → applyBuildingRanges                    (BattleAiFactory.java:61-79)
             └─ applyAttackIntervalFromSkill(config, lookup, unitCfg) (:78 调用 / :85-97 方法体)
                  └─ lookup.getSkillConfig().getSkillConfig(skillId)
                       isNormalAttack() && getCooldownTime() > 0
                       → config.setAttackInterval(cooldownTime)      (1150501/1150601 = 1300)
运行期：BattleUnitTickSystem（每 tick）→ AiBehaviorService.heartBeat
          → selectTarget:297 / :307、executeCombat:718 的距离准入
             └─ isInAttackRange(target, distance)  (:1070-1081)
                  ├─ 非 BUILDING: distance <= config.getAttackRange()
                  └─ BUILDING: range = attackRange + resolveUnitConfig(target).rawCollisionRadius
                               distance < range          (对齐 CanWatch)
          → resolveUnitConfig                     (:1083-1093)
               GameUnitUtils.getConfigLookup(owner).getUnitConfig().getConfig(target)
```

配置接线：`CsCfgFanoutService` 下发 `SNPCCfg` → `UnitConfigManager.toNpcConfig`
（`:512` `cfg.rawCollisionRadius = Math.max(0, src.collideRadius)`）；
技能 `cooldownTime` 由 `SkillConfigManager.toSkillConfig` 从 `src.coolDown` 设置。

## 算法语义 / 技术细节

1. **开火节流（D1）**：`applyAttackIntervalFromSkill` 遍历 `unitCfg.npcSkillList`，
   取**第一个** `SkillConfig.isNormalAttack()` 且 `getCooldownTime() > 0` 的技能，
   把 `cooldownTime` 设为 `attackInterval`（与 `HeroAutoAttackUtils.pickNormalAttackSkillId`
   同款取法）；`lookup.getSkillConfig()` 为空、`npcSkillList` 为空、无非普攻、冷却为 0
   一律 `return` 不动，保留 `AIConfigUtils:20` 的默认 1000ms。仅 BUILDING 分支调用，
   SOLDIER / WILD / DEFAULT 不受影响。
2. **原始碰撞半径（D2）**：`UnitConfig.rawCollisionRadius`（`UnitConfig.java:15`）是
   `SNPCCfg.collideRadius` 原值（`Math.max(0, ...)` 收敛负值，0 表示无半径）；
   `collisionRadius` 仍由 `toWorldRadius:723-728` 除以 100 得到（150→1.50），
   供碰撞/寻路使用。两者单位不同，**SHALL NOT 混用**：`resolveUnitConfig` 只读前者。
   定向测试用 `codec.encode(SNPCCfg)` → `loadNpcCfgList` 解码实证 `raw=150`
   且世界半径 `1.50`。
3. **释放距离边界（D3）**：`isInAttackRange(GameUnit target, float distance)` 的
   BUILDING 分支 `range = attackRange + targetCfg.rawCollisionRadius`，
   `distance < range`；`distance` 来自 `getDistance`（XZ 平面欧氏距离），
   与 `CanWatch` 的平方距离严格小于等价。非 BUILDING 分支逐字保持
   `distance <= config.getAttackRange()`（与原 `maxLockRange` / `executeCombat` 判定等价）。
   配置取不到 / `rawCollisionRadius <= 0` 时只按 `attackRange` 严格小于。
4. **门禁接线（D4）**：`selectTarget` 的候选准入 `:297` 与当前目标复检 `:307`、
   `executeCombat` 的 `:718` 三处改经 `isInAttackRange` 单点判定；
   `canChase=true` 的 chaseRange 分支保持不变。`resolveUnitConfig` 经
   `GameUnitUtils.getConfigLookup(owner)` 复用既有进程级 `BattleConfigLookup`，
   **不引全局反查表、不新增单例**。
5. **数值口径**：`NPCCfg.xml:1246-1299` 的 21004（箭塔A，`eCamp=1`）为
   `n32AttackDist=1450`（`:1257`）/ `n32GuardDist=1450`（`:1261`）/
   `n32CollideRadius=150`（`:1282`）/ `un32SkillType1=1150501`（`:1289`）；
   `:1300-1350` 的 21005（箭塔B）同构为 1150601。
   `SkillCfg_manager.xml:950` 起 1150501 块 `bIfNormalAttack=1`（`:955`）、
   `n32CoolDown=1300`（`:971`）；`:985` 起 1150601 块 `bIfNormalAttack=1`（`:990`）、
   `n32CoolDown=1300`（`:1006`）。⇒ 有效射程 1450+150=1600、开火间隔 1300ms。

## 为什么这样设计

- **C++ 把距离判定放在技能层而非 AI 层**：`CSSAI_Building::HeartBeat` 只判技能可用，
  射程由 `IfInReleaseSkillRange` 统一承担，故普攻/普通技能可共用一套准入且天然计入
  目标体积；Java 的 AI 决策门禁是另一套承载点，本轮选择在 `AiBehaviorService.isInAttackRange`
  做等价收口（技能层 `startCastSkill` 已无第二层距离校验），而不是把 C++ 的技能层判定
  照搬一份造成双门禁。
- **节流值同源优于「技能层兜底 + AI 层必然被拒的尝试」**：Java 技能层已有 1300ms
  CD，AI 层 1000ms 只是每 1000ms 做一次必然被拒的 `attack()`；把 `attackInterval`
  取自 `cooldownTime` 让两层口径同源，配置变更时不再手工同步两个常量。
- **保留原始半径是单位对齐的必要代价**：CS 下发的 `collideRadius` 与 `n32AttackDist`
  同为配置单位，Java 既有 `toWorldRadius` 除 100 是碰撞/寻路的世界单位约定；
  新开一个字段而非改既有字段语义，可避免波及移动、Impact 等下游。
- **比较符取严格小于**：`CanWatch` 是 XZ 平方距离严格小于，边界点（距离恰等于半径）
  在 C++ 侧不可命中；此前 Java 的 `<=` 在 1450 上多放一个边界点，但与「少 150」
  叠加后整体仍偏保守，本轮按 C++ 原式收口。

## 优点 / 局限 / 坑点

- 优点：CD 与半径都从配置读取，非建筑策略与 `BattleSession` 零改动；装配期注入
  （工厂）与运行期判定（service）分层清晰；源码锁 + 真红验证把「严格小于」做成可回归契约。
- 局限：`attackInterval` 只取 `cooldownTime`，未纳入 C++ `DoCoolDown:250` 的
  `n32ReleaseMilsec` 与 `attackSpeed` 复合（见【越界发现】）；`addedDist` 按 0 处理。
- 坑点：
  - **切勿把 `getCollisionRadius()`（1.50）加到 1450**，会得到有效射程 1451.5 而非 1600。
  - **切勿把非 BUILDING 分支也改成 `<`**：会改变小兵 / 野怪 / 英雄 AI 的既有边界，
    本轮 spec D3 明确要求逐字保持 `<=`。
  - `resolveUnitConfig` 用 `owner` 取 `BattleConfigLookup` 再查 `target` 的配置，
    与 `HeroAutoAttackUtils` 同一入口；SHALL NOT 自建全局 `unitId → UnitConfig` 反查表。
  - 测试基建共享进程级 `UnitConfigManager` 单例，定向测试用专用
    typeId 91041~91046 / skillId 91505xx 隔离，避免与既有 `BattleBuildingAiRangeTest`
    的 91021/91022 互相污染。
  - 实施后 `AiBehaviorService` 新增方法导致行号漂移（`selectTarget` 接入点 284 → 297/307、
    `executeCombat` 714 → 718），回看 design.md 旧行号时需按实测口径定位。

## Java 迁移提示

- 已对齐项：`UnitConfig.rawCollisionRadius`、`UnitConfigManager.toNpcConfig:512`、
  `BattleAiFactory.applyAttackIntervalFromSkill:85-97`（`:78` 调用）、
  `AiBehaviorService.isInAttackRange:1070-1081` / `resolveUnitConfig:1083-1093`
  及 `:297` / `:307` / `:718` 三处接线；`git status --short` + 全库 grep 实证
  生产调用点齐全（4 个生产文件 + 1 个定向测试）。
- 后续若移植 `CSSSkill::DoCoolDown` 的攻速/前摇复合，SHALL 从技能配置与
  `eEffectCate_AttackSpeed` 属性组取值，SHALL NOT 在 AI 层硬编码常量。
- 后续若补技能层距离校验，SHALL 与 `isInAttackRange` 单点语义一致，避免形成
  「AI 放行了但技能层拒绝」或反之的双门禁偏差。
- 常量 / 分层约束沿用既有：`BattleAiFactory` 声明 `InBattleService` 契约（J1），
  未新增 `static final` 常量；`BattleSession` 保持线程边界 + 系统装配 + 薄 facade；
  C++ / Unity / 配置原件只读、引用一律绝对路径。

## 订正 / 销项（2026-12-07，change `align-battle-building-ai-parity`）

> 本节按「只增不改」以新章节说明销项：不改 `08-Java迁移代码对照表.md` §40.4、
> `02-C++战斗状态机与Battle生命周期.md` §21、`docs/cppToJava/servers/scene/00-索引.md`
> 上一轮条目、以及 `details/06-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`
> 的既有【待确认】段落文字与编号。

1. **订正：「C++ 每秒一次 AI 心跳 vs Java 每 tick」是误述（销项）**。
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:99-100`
   在 `OnGameUnitHeartBeat` 里每 tick 调 `m_pAI->HeartBeat`；Java
   `BattleUnitTickSystem` 也是每 tick → `AiBehaviorService.heartBeat`，两侧同节拍。
   此前归入 AI 心跳的「1 秒门禁」实为 `:98` 调的 `CheckRecover`（`:107-175`，
   由 `m_tRecoverTickCounter` 与 `m_tLastRecoverTime` 差 <1000 直接 return），
   与 AI 心跳无关。销项覆盖：`08` §40.4 第 1 条、`02` §21【待确认】第 1 条、
   `servers/scene/00-索引.md`「移植结论沉淀记录（2026-12-07）：change
   `fix-battle-building-ai-range`」【待确认】第 1 条、上一轮 details 的
   【待确认】「AI 心跳节拍差异」条目。SHALL NOT 改写这些原文，本条为新增订正说明。
2. **订正 / 销项：`n32AttackDist` → `attackRange` 映射等价性已逐句验证并对齐**。
   数值同源 1450（`NPCCfg.xml:1257` → `SSGUParameterMgr.cpp:68`
   `eEffectCAte_AttackDist` → Java `UnitConfig.getBaseAttackDist()` →
   `BattleAiFactory.applyBuildingRanges` 的 `setAttackRange`），但
   `SSGameUnit.cpp:1209-1210` 额外加 `sTarget->GetObjCollideRadius()`
   （21004=150，`NPCCfg.xml:1282`）并经 `Vector3D.h:49-53` 的 `CanWatch`
   做 XZ 平方距离**严格小于**。Java 此前仅 1450、`<=` 准入、且
   `SkillManager.startCastSkill` 无第二层技能距离校验，边界保守；本轮 BUILDING 分支
   已改为 `attackRange + target.rawCollisionRadius` 且 `distance < range`，
   非 BUILDING 逐字保持 `<=`。销项覆盖：`08` §40.4 第 6 条与 §40.1
   「攻击半径来源」行的 ⚠️ 标注（原文不动），以及 `servers/scene/00-索引.md`
   上一轮【待确认】里「`n32AttackDist` → `attackRange` 映射等价性未逐句验证」。
3. **仍待确认项照实留档（不销项）**：`addedDist` 本轮按 0 处理；
   `GetPursueDist()` 的 `GetSight` 分支属上一轮 change 的待确认项；
   真机全流程联调由用户实证给出，SHALL NOT 写成已通过；
   G4「我方箭塔未实例化」属 Unity 场景资源事实（`pvp_001.prefab` 缺 1001 图
   objIdx 8/10），Java 侧无修项。

## 本轮验证与运行实证

- 定向测试 `BattleBuildingAiParityTest`（7 例）：CD 驱动与非建筑不受影响、
  冷却为 0 / 非普攻 / 配置缺失回退 1000ms、D2 经 `codec.encode(SNPCCfg)` →
  `loadNpcCfgList` 得 `rawCollisionRadius=150` 且 `collisionRadius=1.50`、
  BUILDING 1450+150 严格小于边界与非 BUILDING `<=` 逐字保持、接线源码锁、
  C++ 配置值锁；专用 typeId 91041~91046 / skillId 91505xx 隔离进程级共享配置管理器。
- 真红：同时注释 `applyAttackIntervalFromSkill` 调用 / `range += targetCfg.rawCollisionRadius` /
  `cfg.rawCollisionRadius` 赋值并把 `distance < range` 改为 `<=`，得 **4 FAILURES**；
  单独把 `<` 改为 `<=` 得 **2 FAILURES**（精确命中「SHALL 严格小于」断言）；
  恢复后 7 例重绿。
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

## 【待确认】（规则 5，不写成确定结论）

1. **真机全流程联调**由用户实证给出；本轮以定向测试 + 生产落点 + 运行实证替代，
   SHALL NOT 写成「真机全流程联调已通过」。
2. **`addedDist`**：`IfInReleaseSkillRange` 第三参数本轮按 0 处理，
   未逐句验证全部调用点传入值（实测 `SSSkill.cpp:538` 存在传 `1000` 的调用点，
   属本轮范围外），SHALL NOT 写成「`addedDist` 恒为 0」。
3. **`GetPursueDist()` 的 `GetSight` 分支**仍属上一轮 change 的待确认项，
   本轮只对 `NpcAiKind.BUILDING` 生效，不写成全 AI 已对齐。
4. **C++ `DoCoolDown` 的攻速 / 前摇复合**（`SSSkill.cpp:250` 的
   `(n32CoolDown + n32ReleaseMilsec) * attackSpeed / 1000`）与 Java
   `attackInterval = cooldownTime` 的节拍等价性未做逐帧对抗验证；
   运行实证的 1.30~1.34s 只支持「约 1300ms」这一量级结论。
5. **G4 客户端「我方箭塔未实例化」**属 Unity 场景资源事实
   （`pvp_001.prefab` 缺 1001 图 objIdx 8/10），Java 侧无修项；
   本轮不动 Unity，SHALL NOT 写成服务端已修复。

## 越界发现（仅报告，doc-syncer 不改）

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSSkill.cpp:538`
  的 `IfInReleaseSkillRange(pcTarGU, cpsCfg, 1000)` 传 `addedDist=1000`
  （`eSkillState_Releasing >= eSkillState` 分支），说明该参数并非恒 0；
  本轮按 0 处理，登记为【待确认】第 2 条，未改任何 Java 代码。
- C++ `DoCoolDown:250` 的普攻 CD 含 `n32ReleaseMilsec` 与 `attackSpeed` 复合，
  Java `SkillConfig.cooldownTime` 只承接 `src.coolDown`；既有技能层口径差，
  本轮未动，登记为【待确认】第 4 条。
- change 产物 `design.md` 的 Java 行号为实施前快照
  （`AiBehaviorService.getDistance:1065-1073`、`selectTarget:284`、
  `executeCombat:714`、`SkillManager.startCastSkill:442` 等）；本轮新增方法后
  实测 `isInAttackRange:1070`、`resolveUnitConfig:1083`、接线 `:297` / `:307` / `:718`。
  属行号漂移、非代码缺陷；归档文字按「只增不改留档」SHALL NOT 修改，本节只记录实测口径。
- `tasks.md` 的 2.3（判定是否回写 ss 知识库）与 2.4（归档）不在 doc-syncer 职责内，
  归档与 delta spec 同步主 spec 由主 agent 单点执行。

## 源码定位

C++ / 配置 / Unity 只读，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`：

- `SceneServer/SSBattleMgr/SSGameUnit.cpp:83-105`（每 tick `OnGameUnitHeartBeat`、
  `:98` `CheckRecover`、`:99-100` AI 心跳）、`:107-175`（`CheckRecover` 1 秒门禁）、
  `:1197-1219`（`IfInReleaseSkillRange`，生效式 `:1209-1210`）。
- `SceneServer/SSBattleMgr/SSSkill.cpp:206-238`（`IfSkillUsableWithNowTarget`、
  `:232` 距离准入）、`:240-275`（`DoCoolDown`）、`:277-304`（`IfInCD`）、
  `:306`（`IfSkillUsable`）、`:538`（`addedDist=1000` 调用点）、`:710`（另一处 CD 计算）。
- `SceneServer/SSBattleMgr/SSAI_Building.cpp:16-41`（`:23` `IfSkillUsable()`）；
  `SSGUParameterMgr.cpp:68`（`n32AttackDist` → `eEffectCAte_AttackDist`）；
  `SSGameObject.h:125` / `SSNPC.cpp:114`（`GetObjCollideRadius`）。
- `CommonCPlus/CommonCPlus/WYYTools/Vector3D.h:49-57`（`CanWatch` 契约，仅作核对例外）。
- `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml:1246-1299`（21004：
  `:1257` / `:1261` / `:1282` / `:1289`）、`:1300-1350`（21005）；
  `central-server/src/main/resources/CSBattleMgr/NewSkill/SkillCfg_manager.xml:950`
  / `:985`（1150501 / 1150601，`:955` / `:971` / `:990` / `:1006`）。

Java（本轮改动，`java_last-war/` 内相对路径）：

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config/UnitConfig.java:15`、
  `.../config/UnitConfigManager.java:512`（`toWorldRadius:723-728` 未改）。
- `.../ai/factory/BattleAiFactory.java:61-79`（`applyBuildingRanges`，`:78` 调用）、
  `:85-97`（`applyAttackIntervalFromSkill`）。
- `.../ai/AiBehaviorService.java:297` / `:307` / `:718`（接线）、
  `:1070-1081`（`isInAttackRange`）、`:1083-1093`（`resolveUnitConfig`）。
- 测试：`scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/factory/BattleBuildingAiParityTest.java`。
- change 产物：`openspec/changes/align-battle-building-ai-parity/` 的
  `proposal.md` / `design.md` / `tasks.md` / `specs/battle-building-ai-parity/spec.md`。

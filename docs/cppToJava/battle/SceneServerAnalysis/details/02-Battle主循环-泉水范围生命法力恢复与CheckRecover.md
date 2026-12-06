---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-06
---

# 02 - Battle主循环：泉水范围生命法力恢复与 CheckRecover

> 本文沉淀 openspec change `fix-battle-spring-recovery`（已实施、活动待归档）的 C++ 语义与 Java 落点。
> C++ / 配置只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；C++ 行号 2026-12-06 经 ss 专用检索脚本
> `search_scene_server.py` 实测（SCANNED FILES 349 / 199 / 129，非空）并逐段 Read 复核。
> 检索排除 `CommonCPlus/` 与 `ThirdFunc/`；`Vector3D.h` 属 `CommonCPlus/` 例外，仅作
> `CanWatch` 契约核对（协议契约单独引用 `java_last-war/common/src/main/proto/GSToGC.proto`）。
> change 归档（delta spec 同步主 spec + `mv` 到 archive）由主 agent 单点执行，本文不涉。

## 背景与范围

用户反馈「我的英雄血量不满回到初始位置，也就是在泉水范围内不会恢复血量、魔法值」。
本轮只修这一项；#4 我方箭塔实例化/攻击留后续批次。

决定性实证（修复前 `logs/scene-server.log`，2026-12-06 22:11）：大量
`DEBUG BattleUnitCombatService - Unit 116 restored 1 HP, current HP 447` 一类行，
说明基础恢复**确实在跑**，但每秒仅 1 点——`GameUnit.java:327-328` 默认
`healthRecoverRate = 1.0` / `manaRecoverRate = 1.0`（每秒 1 点）；
`GameUnit.java:221-229` 另有 Java 自造的 `healthRecoverDelay = 5000` /
`manaRecoverDelay = 3000`（受伤/消耗后延迟，C++ 无此门禁），且构造时
`lastDamageTakenTimeMillis = now`。对上千 MaxHP 的英雄而言「1 点/秒 + 5 秒延迟」
肉眼不可见，且缺少 C++ 的 20%/秒泉水加成。结论不是「完全不恢复」，而是
**速率过低 + Java 自造延迟 + 无泉水加成**三者叠加。

本文聚焦「`OnHeartBeat` → `CheckRecover` → 泉水 500 半径判定 → 20% MaxHP/MaxMP 加成 →
`ChangeCurHP`/`ChangeCurMP` → `HPChange`(26)/`MPChange`(27) 下行链」这一条窄链；
不覆盖伤害结算与 `ApplyHurt`（见 `03-C++单位与伤害结算.md` §4）、
死亡后复活与 `CheckDeadState`（见 `details/03-单位与伤害结算-英雄死亡自动复活链.md`）、
`BattleMathUtils.isInCircle` 的其它调用方、以及 `ifAced`/`herostate`/`herotitle`
战绩状态字段（属上一轮 change `fix-battle-hero-info-broadcast` 的后续批次）。

## 结论摘要

1. C++ 唯一事实来源是 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:107-175`
   `CSSGameUnit::CheckRecover(TIME_TICK tTickSpan)`；声明 `SSGameUnit.h:122`，
   调用点 `SSGameUnit.cpp:98`（`OnHeartBeat`）与
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp:66`（NPC 心跳）。
   两个调用点均为活代码，符合「禁止照抄 C++ 死代码」前置确认。
2. `CheckRecover` 先 `IsDead()` 短路（`:109-112`），再用 `m_tRecoverTickCounter += tTickSpan`
   与 `m_tLastRecoverTime` 比较，**差 < 1000ms 直接 return**（`:114-119`），
   即每秒一次批量结算；收尾 `m_tLastRecoverTime = m_tRecoverTickCounter`（`:172`）。
3. HP 分支门禁 `0 < GetFPData(eEffectCate_HPRecoverRate) && GetFPData(eEffectCate_MaxHP) > GetCurHP()`
   （`:120`）；恢复量用 `n32WouldRec`（按 span/1000）+ `m_n32LastShouldRecHP` / `m_n32LastRecHP`
   小数补偿（`:122-128`），避免每秒截断损失。MP 分支同构（`:147-155`）。
4. **泉水加成在 `HPRecoverRate > 0` 分支内部**：`IfHero()` 且
   `!TryCastToHero()->GetHeroBornPos().IsZero()` 且
   `GetCurPos().CanWatch(500, GetHeroBornPos())` 时，
   `n32RealRecover += MaxHP * 20 / 100.0f`（`:129-140`，即每秒额外 20% MaxHP）；
   MP 为 `MaxMP * 20 / 100.0f`（`:156-166`）。基础恢复率为 0 时不触发加成。
5. `CanWatch(fSight, target)` 契约见
   `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/CommonCPlus/WYYTools/Vector3D.h:49-57`：
   `(dx*dx + dz*dz) < fSight*fSight`，**XZ 平面、严格小于、忽略 Y 轴**。
   500 半径即「泉水/出生点区域」由同款判定佐证：
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeCon_HeroInSpring.cpp:13`
   （条件节点 `CSSBTreeCon_HeroInSpring::Travel`，由 `SSAI_HeroRobot.cpp:229` 实例化，活代码）、
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeAct_MoveByPath.cpp:21`
   （「如果在家，则随机选择一条路」）。
6. 最终 `ChangeCurHP(this, GSToGC::HPMPChangeReason::RecoverHurt, n32RealRecover)`（`:142-145`）
   与 `ChangeCurMP(..., RecoverHurt, ...)`（`:167-170`）；Java 侧对应
   `NotifyHPChange=26` / `NotifyMPChange=27`（`GSToGC.proto:35-36`）。
7. Java 本轮落点：`BattleSystemConsts` 新增两个常量、`BattleUnitCombatService` 新增私有
   `isHeroInSpring` 并改 `recoverHealth`/`recoverMana`；既有 accumulator / `restoreHealth` /
   `restoreMana` / `UnitBroadcastListener` 下行链逐字未改。
8. 本轮为 C++ 语义移植的结论回写；未改 Java 代码、未 commit、未归档 change。

## 关键类与职责

| C++ | 职责 |
| --- | --- |
| `CSSGameUnit::OnHeartBeat`（`SSGameUnit.cpp:85-105`） | 死亡检查 / 眩晕清理后按序调 `CheckRecover(tTickSpan)`（`:98`）、AI 心跳、`CheckSyncMoveState`、被动心跳、FP 心跳；其后**不 return** |
| `CSSGameUnit::CheckRecover`（`SSGameUnit.cpp:107-175`） | 每秒结算一次 HP/MP 自动恢复，含小数补偿、泉水 20% 加成、`RecoverHurt` 回写 |
| `CVector3D::CanWatch`（`Vector3D.h:49-57`） | XZ 平面平方距离严格小于半径平方；两个重载（指针 / 引用）语义一致 |
| `CSSBTreeCon_HeroInSpring`（`SSBTreeCon_HeroInSpring.cpp:10-14`） | 行为树条件节点，用同一 `CanWatch(500, GetHeroBornPos())` 判「英雄是否在泉水」 |
| `CSSBTreeAct_MoveByPath`（`SSBTreeAct_MoveByPath.cpp:21`） | 「在家」时随机选一条进攻路点，佐证 500 即出生点区域 |

| Java（2026-12-06 实测） | 职责 |
| --- | --- |
| `scene-server/.../battle/system/BattleSystemConsts.java` | `Consts` 顶层类（J1 豁免）承载 `SPRING_RECOVER_RADIUS = 500.0` / `SPRING_RECOVER_RATIO = 0.20`；不在声明 `InBattleService` 契约的 service 里加 `static final` |
| `scene-server/.../battle/combat/BattleUnitCombatService.java` | 私有 `isHeroInSpring(GameUnit)`；`recoverHealth`(`:797`) / `recoverMana`(`:826`) 的 delay 门禁与速率加成；`heartbeatCommon`(`:967`) 接线 |
| `scene-server/.../battle/system/BattleUnitTickSystem.java` | `processUnitHeartbeat`(`:137-147`) 每 tick 调 `GameUnitUtils.getCombatAccess(unit).heartBeat(...)` |
| `scene-server/.../gameobject/unit/HeroUtils.java` | `setBornPos`(`:23-29`) 写 `bornX/bornY/bornZ/bornAngle` + `bornPosInitialized` |
| `scene-server/.../battle/service/BattleService.java` | `bootstrapBattleWorldIfNeeded`(`:900`，入场写出生点 `:1097`) |
| `scene-server/.../battle/recovery/BattleRecoveryAppUtils.java` | `:55` 复活复位已用 `isBornPosInitialized()` 字段 |
| `scene-server/.../battle/system/UnitBroadcastListener.java` | `onHealthRestored`(`:41`) / `onManaRestored`(`:51`) → `sendHpChangeViaAllWatcher` / `sendMpChangeViaAllWatcher`(`:106/:111/:117/:122`) |

## 核心函数与调用链（主链）

```text
C++：CSSGameUnit::OnHeartBeat (SSGameUnit.cpp:85-105)
       └─ :98 CheckRecover(tTickSpan)                ← 另有 SSNPC.cpp:66
            ├─ :109-112 IsDead() → return eNormal
            ├─ :114     m_tRecoverTickCounter += tTickSpan
            ├─ :116-119 与 m_tLastRecoverTime 差 < 1000 → return（1 秒节拍）
            ├─ :120-146 HP 分支
            │    ├─ :122-128 n32WouldRec + 小数补偿（m_n32LastShouldRecHP / m_n32LastRecHP）
            │    ├─ :129-140 IfHero && !bornPos.IsZero && CanWatch(500, bornPos)
            │    │           → n32RealRecover += MaxHP * 20 / 100.0f
            │    └─ :142-145 ChangeCurHP(this, RecoverHurt, n32RealRecover)
            ├─ :147-171 MP 分支（同构，MaxMP * 20 / 100.0f，ChangeCurMP）
            └─ :172     m_tLastRecoverTime = m_tRecoverTickCounter

Java 既有链（本轮未改）：
  BattleUnitTickSystem.processUnitHeartbeat:137-147
    → GameUnitUtils.getCombatAccess(unit).heartBeat(unit, nowMillis, (int) deltaMillis)
    → BattleUnitCombatService.heartbeatCommon:967-978（!isAlive → checkDeadState + return）
    → recoverHealth:797 / recoverMana:826
    → restoreHealth:533（restoreHealth(int) 默认 RecoverHurt :528-529）/ restoreMana:576
    → GameUnitUtils.notifyHealthRestored / notifyManaRestored
    → UnitBroadcastListener.onHealthRestored:41 / onManaRestored:51
    → sendHpChangeViaAllWatcher / sendMpChangeViaAllWatcher
    → GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange(26) / ...NotifyMPChange(27)，reason RecoverHurt
```

Java 生产调用点已按「回写已实施前须实证复核」用 `git status --short` 确认改动文件清单
（`BattleUnitCombatService.java` / `BattleSystemConsts.java` 修改，新增
`BattleSpringRecoveryTest.java`），并全库 grep 确认 `isHeroInSpring` / `SPRING_RECOVER_*` 有生产调用点。

## 算法语义 / 技术细节

1. **1 秒节拍 + 小数补偿**：C++ 用 `m_tRecoverTickCounter` 累加 `tTickSpan`，
   与 `m_tLastRecoverTime` 差 < 1000 直接 return；结算时
   `n32WouldRec = HPRecoverRate * dt / 1000.0f`，
   `n32ThisTimeRecove = n32WouldRec + m_n32LastShouldRecHP - m_n32LastRecHP * 1000`，
   `n32RealRecover = (INT32)(n32ThisTimeRecove / 1000.0f)`，
   再把 `m_n32LastShouldRecHP = n32ThisTimeRecove` / `m_n32LastRecHP = n32RealRecover`
   存回。MP 分支把 `* 1000` 写作 `* 1000.0f`（`:151`），语义一致。
   目的：速率小于 1 点/秒时也靠「累计应得 - 已发」补偿，避免逐秒截断为 0。
2. **泉水加成是加法而非覆盖**：`n32RealRecover`（基础速率 + 补偿）之后再
   `+= n32AddHP`，不是替换；且与 `ChangeCurHP` 前的 `if (0 < n32RealRecover)` 共用门禁。
   `MaxHP * 20 / 100.0f` 是**每秒 20% 最大生命**，与 dt 无关（节拍恒为 1 秒）。
3. **门禁顺序**：HP 分支要求 `HPRecoverRate > 0 && MaxHP > CurHP`；
   MP 分支要求 `CurMP < MaxMP && MPRecoverRate > 0`（顺序不同、语义对称）。
   泉水判定还要求 `IfHero()` 与出生点已初始化（`!IsZero()`），非英雄 NPC 永不触发。
   `SSGameUnit.cpp:131` 的 `INT32 tspan = ...` 是未被使用的局部变量（死代码），
   按「禁止照抄 C++ 死代码」不移植。
4. **`CanWatch` 严格小于**：`Vector3D.h:49-53`（指针重载）与 `:55-57`（引用重载）
   均为 `(dx*dx + dz*dz) < fSight*fSight`，XZ 平面且忽略 Y，边界点不算在圈内。
   Java 未复用 `BattleMathUtils.isInCircle:28-36`（`<=`，含边界），
   而是直接写平方距离比较逐字对齐 C++。
5. **Java 自造 delay 与 C++ 的差异**：`GameUnit.java:221-229`
   `healthRecoverDelay = 5000` / `manaRecoverDelay = 3000`，
   由 `lastDamageTakenTimeMillis` / `lastManaConsumeTimeMillis` 触发；
   C++ `CheckRecover` 全文无受伤/消耗延迟门禁。本轮把 delay 门禁改为
   **仅 `!inSpring` 时生效**（泉水中立即恢复），泉水外保持既有行为不变，
   不扩大修改范围。
6. **Java accumulator 是平滑累加**：`accumulator = getHealthRecoverAccumulator() + recoverRate * (deltaTime / 1000.0)`，
   `(int)` 取整后 `restoreHealth`，余数存回。本轮只在 `inSpring` 时把
   `recoverRate` 追加 `getMaxHealth() * SPRING_RECOVER_RATIO`（MP 对称），
   其余 accumulator / `restoreHealth` / `restoreMana` / notify 链逐字不变。
7. **常量位置约束**：`SPRING_RECOVER_RADIUS` / `SPRING_RECOVER_RATIO` 放在
   `BattleSystemConsts`（`Consts` 顶层类，J1 豁免）；
   `BattleUnitCombatService` 声明 `InBattleService` 契约，不得在其内新增 `static final`。
8. **保留 `rate <= 0` 门禁**：Java `recoverHealth` 首行
   `unit.getCurrentHealth() >= unit.getMaxHealth() || unit.getHealthRecoverRate() <= 0 || deltaTime <= 0`
   早退，对齐 C++「泉水加成在 `HPRecoverRate > 0` 分支内部」，基础恢复率为 0 时不触发加成。

## 为什么这样设计

- **每秒一次批量结算**：恢复是低频、低精度敏感的逻辑，与心跳 tick 解耦可避免每 tick
  组 `HPChange`/`MPChange` 广播；`m_tRecoverTickCounter` 累加实际 `tTickSpan`，
  配合小数补偿，既不被 tick 抖动带偏，也不丢小数应得量。
- **泉水 = 出生点 500 半径**：C++ 没有独立的「泉水实体」或区域表，而是复用英雄
  `GetHeroBornPos()` 与 `CanWatch(500, ...)`；行为树 `CSSBTreeCon_HeroInSpring`
  与 `SSBTreeAct_MoveByPath` 用同一判定，说明 500 是全服约定的「在家/泉水」口径，
  不是恢复逻辑私有魔数。
- **20% MaxHP/MaxMP 而非固定值**：英雄 MaxHP 上千，1 点/秒的基础速率无法承担
  「回泉水补状态」的职责；按最大属性百分比加成可随成长自适应。
- **加成放在 `HPRecoverRate > 0` 分支内**：把「基础恢复被禁用」状态下也一并禁用泉水加成，
  避免用另一条通道绕过属性系统的统一开关。
- **`RecoverHurt` 走 `ChangeCurHP`/`ChangeCurMP`**：与伤害共用同一入口，
  保证 HP/MP 变更的状态检查、clamp 与下行 `HPChange`/`MPChange` 广播一致，
  不另开恢复专用广播链。
- **Java 侧常量放 `Consts` 顶层类**：符合分层门禁（service 只声明契约、常量归 Consts），
  且便于定向测试用源码锁固定数值与接线。

## 优点 / 局限 / 坑点

- 优点：C++ 侧 1 秒节拍 + 小数补偿 + 严格 `<` 的 XZ 平方距离，语义集中在一个函数内，
  无独立区域表；Java 侧本轮改动面窄，只在 `recoverHealth`/`recoverMana` 加一个
  `inSpring` 布尔与速率加成，下行链零改动。
- 局限／坑点 1：`CheckRecover` 自带 `IsDead()` 短路（`:109-112`），
  Java 侧由 `heartbeatCommon:968-971` 的 `!unit.isAlive()` 分支 `return` 承担；
  两者路径不同（见 `08-Java迁移代码对照表.md` §28 的「⚠️ 部分对齐」），
  本轮未改该差异。
- 局限／坑点 2：`GameUnit.java:221-229` 的 delay 是 Java 自造规则，
  C++ 无对应语义；本轮只在泉水内绕过，泉水外仍保留，属「有意偏差」而非已对齐。
- 局限／坑点 3：`BattleMathUtils.isInCircle` 用 `<=`（含边界），
  与 `CanWatch` 的严格 `<` 差一个边界点；本轮未复用它，不修改其它调用方。
- 局限／坑点 4：C++ 每秒一次批量恢复 vs Java 每 tick accumulator 平滑累加，
  总量等价但**节拍不同**（详见【待确认】）。
- 局限／坑点 5：`SSNPC.cpp:66` 说明 NPC 也进 `CheckRecover`，但泉水加成要求 `IfHero()`，
  非英雄单位不会有加成；定向测试 `nonHeroShouldNotGetSpringBonus` 已锁该行为。

## Java 迁移提示

1. 新增语义一律落在 `BattleUnitCombatService.recoverHealth` / `recoverMana`，
   不新建「泉水系统」或全局反查表；半径与比例常量放 `BattleSystemConsts`。
2. 判定顺序必须是 `instanceof Hero` → `isBornPosInitialized()` → XZ 平方距离 `< radius²`；
   出生点由 `HeroUtils.setBornPos:23-29` 在 `BattleService.bootstrapBattleWorldIfNeeded:1097`
   入场写入，`BattleRecoveryAppUtils:55` 复活复位已用该字段，无需另造数据源。
3. delay 门禁改为仅 `!inSpring` 生效；`rate <= 0` / `CurHP >= MaxHP` / `deltaTime <= 0`
   三个既有早退条件保留，对齐 C++ 「加成在 `HPRecoverRate > 0` 分支内部」。
4. 下行链 `restoreHealth` / `restoreMana` → `UnitBroadcastListener` →
   `HPChange`(26)/`MPChange`(27) reason `RecoverHurt` 逐字不变；
   `BattleSession` 保持线程边界 + 系统装配 + 薄 facade，不承载恢复逻辑。
5. 定向测试 SHALL 覆盖：泉水内 HP/MP 20% 加成、泉水外 delay 与 1 点/秒、
   bornPos 未初始化不触发、非英雄不触发、常量与接线源码锁；
   并以「真红 → 修复 → 重绿」验证测试有效性。
6. 检索 C++ 时优先 `search_scene_server.py`（`--include-docs` 带上
   `SceneServerAnalysis/*.md`），`SCANNED FILES: 0` 视为故障；
   排除 `CommonCPlus/` 与 `ThirdFunc/`，`Vector3D.h` 仅作契约核对例外。

## 本轮验证与运行实证

- 代码（生产改动清单，经 `git status --short` + 全库 grep 复核）：
  `scene-server/.../battle/system/BattleSystemConsts.java` 新增两个常量；
  `scene-server/.../battle/combat/BattleUnitCombatService.java` 新增
  `isHeroInSpring`(`:955`) 并改 `recoverHealth`(`:797`) / `recoverMana`(`:826`)；
  既有 accumulator、`restoreHealth`/`restoreMana`、`notifyHealthRestored`/
  `notifyManaRestored` 下行链逐字不变。
- 定向测试 `scene-server/src/test/.../battle/combat/BattleSpringRecoveryTest.java`（6 例）：
  泉水内 HP 400→601、MP 100→201（20% MaxHP/MaxMP + 基础速率），
  泉水外保持 delay 与 1 点/秒、bornPos 未初始化不触发、非英雄不触发、
  常量与源码锁；真红 3 例失败后恢复重绿。
- 门禁（本轮已确认）：全量 `mvn test` 1794 例 0 失败；
  `python scripts/ci/check_all.py` 12 步全绿（hotswap-shape scanned=1296 violations=0、
  layer-hygiene 0、java-size allowlist=2 stale=0、docs 0）；
  `openspec validate --changes --specs` 165 passed 0 failed。
- 运行实证机制：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89300`，
  预期 scene 日志 `BattleUnitCombatService - Unit ... restored N HP` 的 N **不再恒为 1**、
  gate 日志 `Forwarded message 26/27` 在泉水内显著增长（对应 C++ `ChangeCurHP`/
  `ChangeCurMP` → `RecoverHurt` → `HPChange`/`MPChange`）。
  最终数值由主 agent 补进归档 `design.md`，本处以【待确认】留档，SHALL NOT 编造。

## 【待确认】（规则 5，不写成确定结论）

1. **C++ 每秒一次批量恢复 vs Java 每 tick accumulator 平滑累加**：
   C++ 由 `m_tRecoverTickCounter - m_tLastRecoverTime < 1000` 控制 1 秒节拍，
   一次 `ChangeCurHP` 下发整秒恢复量；Java 每个 tick 按 `rate * (deltaTime/1000.0)`
   累加到 accumulator，`(int)` 取整即下发。**总量等价但节拍与广播频次不同**，
   未做逐帧对抗验证，SHALL NOT 写成「节拍已对齐」。
2. **真机全流程联调未在本轮闭环**：由用户实证给出；本轮以定向测试 + 生产落点 +
   运行实证替代，SHALL NOT 写成「真机全流程联调已通过」；
   Unity 客户端收到 26/27 后血条/蓝条表现与泉水视觉范围未逐项复验。
3. **泉水加成依赖 `HPRecoverRate > 0`**：C++ 在 `0 < GetFPData(eEffectCate_HPRecoverRate)`
   分支内部加成，Java 保留 `rate <= 0` 早退；若后续属性系统把基础恢复率置 0，
   泉水加成同样不触发，该耦合是否需解耦未验收。
4. **Java 自造 delay 未删除**：泉水内绕过、`!inSpring` 时仍生效，
   与 C++「无受伤/消耗延迟」仍是有意偏差；是否整体移除留后续批次。
5. **C++ 小数补偿未逐句对齐 Java accumulator**：两者都用于消解截断误差，
   但 C++ 用 `m_n32LastShouldRecHP` / `m_n32LastRecHP` 的「应得 - 已发」对，
   Java 用余数存回 accumulator，等价性未对抗验证。
6. **`ifAced` 等战绩状态字段属上一轮 change 的后续批次**：
   `CheckIfAced` / `HeroKillState` / `GetCurTitel` 相关 proto2 可选字段保持缺省，
   SHALL NOT 记入本轮结论；#4 我方箭塔实例化/攻击亦属后续批次。

## 越界发现（仅报告，doc-syncer 不改）

- `08-Java迁移代码对照表.md` §28 记「死亡单位心跳先 `CheckDeadState`」为
  「⚠️ 部分对齐（Java 死亡分支 `return`；余下 4 个调用未核实）」，
  本轮实证 `SSNPC.cpp:66` 也是 `CheckRecover` 调用点，
  但未展开 `OnHeartBeat` 死亡分支后续 4 个调用的对齐核查，按「只增不改留档」不回改原文。
- `BattleMathUtils.isInCircle`（`:28-36`，`<=` 含边界）与 `CanWatch` 严格 `<`
  差一个边界点；本轮未复用该函数，也未修改其它调用方，仅在此登记。
- `SSGameUnit.cpp:131` 的 `INT32 tspan` 为未使用局部变量（C++ 死代码），
  按项目约束不移植、不写进 Java 落点。
- 本轮只修用户选择的泉水恢复；其余模块问题未动手改。

## 源码定位

| 类型 | 路径（绝对路径为 C++ / Unity 只读原件） |
| --- | --- |
| C++ 主语义 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:85-105`（`OnHeartBeat`）、`:107-175`（`CheckRecover`）、`SSGameUnit.h:122`（声明） |
| C++ 第二调用点 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp:66` |
| C++ 距离契约 | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/CommonCPlus/WYYTools/Vector3D.h:49-57`（`CanWatch`，`CommonCPlus/` 契约核对例外） |
| C++ 泉水口径佐证 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeCon_HeroInSpring.cpp:10-14`（`:13`）、`SSBTreeAct_MoveByPath.cpp:21`、`SSAI_HeroRobot.cpp:229`（条件节点实例化，活代码） |
| C++ 既有总览 | `docs/cppToJava/battle/SceneServerAnalysis/03-C++单位与伤害结算.md` §3「HP/MP 恢复算法：`CheckRecover`」 |
| 协议契约 | `java_last-war/common/src/main/proto/GSToGC.proto:35-36`（`NotifyHPChange=26` / `NotifyMPChange=27`）、`:1095-1107`（消息体） |
| Java 常量 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleSystemConsts.java:50-55` |
| Java 恢复主逻辑 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleUnitCombatService.java:955-965`（`isHeroInSpring`）、`:797-822`（`recoverHealth`）、`:826-851`（`recoverMana`）、`:967-978`（`heartbeatCommon`） |
| Java 心跳接线 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystem.java:137-147` |
| Java 出生点 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/HeroUtils.java:23-29`；`.../battle/service/BattleService.java:900`、`:1097`；`.../battle/recovery/BattleRecoveryAppUtils.java:55` |
| Java 下行广播 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/UnitBroadcastListener.java:41`、`:51`、`:106/:111/:117/:122` |
| Java 默认属性 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java:221-229`（delay）、`:327-328`（rate 1.0） |
| 定向测试 | `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleSpringRecoveryTest.java` |
| 交叉引用 | `08-Java迁移代码对照表.md` §39；主文档 `02-C++战斗状态机与Battle生命周期.md` §20；索引登记 `details/00-索引与写作约定.md`、`docs/cppToJava/servers/ss/00-索引.md` 的本轮章节 |

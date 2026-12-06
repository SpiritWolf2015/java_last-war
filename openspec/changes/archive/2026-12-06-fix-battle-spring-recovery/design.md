# Design（排查笔记）

## 用户现象与范围

用户选择本轮先修「泉水范围生命法力恢复」；#4 我方箭塔实例化/攻击留后续批次。

## 决定性实证（2026-12-06 22:11 运行日志）

- `logs/scene-server.log` 大量
  `DEBUG BattleUnitCombatService - Unit 116 restored 1 HP, current HP 447` 一类的行：
  基础恢复**确实在跑**，但每秒仅 1 点；`GameUnit.java:327-328` 默认
  `healthRecoverRate = 1.0` / `manaRecoverRate = 1.0`，`GameUnit.java:221-229`
  另有 `healthRecoverDelay = 5000` / `manaRecoverDelay = 3000`（受伤/消耗后延迟，
  C++ 无此门禁），构造时 `lastDamageTakenTimeMillis = now`。
- 结论：不是「完全不恢复」，而是「速率 1 点/秒 + 5 秒延迟」，对上千 MaxHP 的英雄
  肉眼不可见，且没有 C++ 的 20%/秒泉水加成。
- `NotifyHPChange=26` / `NotifyMPChange=27`（`GSToGC.proto:35-36`），
  `UnitBroadcastListener.onHealthRestored/onManaRestored` 经
  `sendHpChangeViaAllWatcher` / `sendMpChangeViaAllWatcher` 下发，下行链已通。

## C++ 语义（只读绝对路径）

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:107-174`
  `CSSGameUnit::CheckRecover(TIME_TICK tTickSpan)`：
  - 调用点 `SSGameUnit.cpp:98`（`OnHeartBeat`）与 `SSNPC.cpp:66`；
  - `m_tRecoverTickCounter += tTickSpan`，距 `m_tLastRecoverTime` 不足 1000ms 直接
    return（**每秒一次**）；
  - HP 分支 `0 < GetFPData(eEffectCate_HPRecoverRate) && GetFPData(eEffectCate_MaxHP) > GetCurHP()`
    ⇒ 基础恢复量 `n32WouldRec`（按 span/1000）+ 小数补偿 `m_n32LastShouldRecHP`
    与 `m_n32LastRecHP`；
  - 若 `IfHero()` 且 `!GetHeroBornPos().IsZero()` 且
    `GetCurPos().CanWatch(500, GetHeroBornPos())`，则
    `n32RealRecover += GetFPData(eEffectCate_MaxHP) * 20 / 100.0f`（**每秒 20% MaxHP**）；
  - `ChangeCurHP(this, RecoverHurt, n32RealRecover)`；
  - MP 分支同构：`MaxMP * 20 / 100.0f`，`ChangeCurMP(..., RecoverHurt, ...)`；
  - 收尾 `m_tLastRecoverTime = m_tRecoverTickCounter`。
- `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/CommonCPlus/WYYTools/Vector3D.h:49-55`
  `CanWatch(fSight, target)` = `(dx*dx + dz*dz) < fSight*fSight`，**XZ 平面、严格小于**。
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeCon_HeroInSpring.cpp:13`
  `pHero->GetCurPos().CanWatch(500, pHero->GetHeroBornPos())` 与
  `SSBTreeAct_MoveByPath.cpp:21` 同款判定，佐证 500 半径即「泉水/出生点区域」。
- 注意：泉水加成在 `HPRecoverRate > 0` 分支**内部**，基础恢复率为 0 时不触发。

## Java 侧现状

- `BattleUnitTickSystem.processUnitHeartbeat`（`:138-147`）每 tick 调
  `GameUnitUtils.getCombatAccess(unit).heartBeat(unit, nowMillis, (int) deltaMillis)`。
- `BattleUnitCombatService.heartbeatCommon`（`:938-948`）在 `unit.isAlive()` 时依次调
  `recoverHealth(unit, currentTime, deltaTime)` / `recoverMana(...)`。
- `recoverHealth`（`:796-813`）/ `recoverMana`（`:818-835`）：
  门禁 `CurHP >= MaxHP || rate <= 0 || deltaTime <= 0`，以及 delay 门禁；
  `accumulator = getHealthRecoverAccumulator() + rate * (deltaTime/1000.0)`，
  `(int)` 取整后 `restoreHealth(unit, recoverAmount)`，余数存回 accumulator。
- `restoreHealth`（`:532-548`）/ `restoreMana`（`:575-...`）：clamp 到 Max，
  `GameUnitUtils.notifyHealthRestored` → `UnitBroadcastListener.onHealthRestored`
  → `sendHpChangeViaAllWatcher` 下发 `HPChange`(26)，`RecoverHurt`。
- `HeroUtils.setBornPos`（`:23-29`）在 `BattleService.bootstrapBattleWorldIfNeeded`
  （`:1097`）入场时写入 `bornX/bornY/bornZ/bornAngle` 与 `bornPosInitialized`；
  `BattleRecoveryAppUtils:55` 复活复位已用该字段。
- `BattleMathUtils.isInCircle`（`:28-36`）为 `dx*dx+dz*dz <= radius*radius`（含边界），
  与 C++ 严格小于差一个边界点；本轮直接用平方距离比较逐字对齐 C++。

## 实施设计

1. `BattleSystemConsts`（`Consts` 结尾，J1 豁免）新增
   `SPRING_RECOVER_RADIUS = 500.0`、`SPRING_RECOVER_RATIO = 0.20`；
   不在 `BattleUnitCombatService`（声明 `InBattleService` 契约）里新增 static final 常量。
2. `BattleUnitCombatService` 新增私有 `isHeroInSpring(GameUnit unit)`：
   `unit instanceof Hero hero && hero.isBornPosInitialized()` 且
   `(posX-bornX)^2 + (posZ-bornZ)^2 < radius^2`（XZ 平面、严格小于、忽略 Y）。
3. `recoverHealth` / `recoverMana` 先算 `inSpring`：
   - delay 门禁仅在 `!inSpring` 时生效（C++ 无受伤延迟）；
   - `rate = getHealthRecoverRate()`（或 mana），`inSpring` 时追加
     `getMaxHealth() * SPRING_RECOVER_RATIO`（或 `getMaxMana()`）；
   - 其余 accumulator / `restoreHealth` / 下行链逐字不变。
   - 保留 `rate <= 0` 门禁，对齐 C++「HPRecoverRate > 0 分支内才加泉水」。
4. 定向测试：泉水内每秒 20% MaxHP/MaxMP、泉水外仅基础速率、泉水内绕过 delay、
   bornPos 未初始化不触发、源码锁；**真红验证**后跑门禁与运行实证。

## 实施与验证（2026-12-06 收尾）

- 1.1 常量落在 `BattleSystemConsts`（`Consts` 顶层类，J1 豁免）：
  `SPRING_RECOVER_RADIUS = 500.0`、`SPRING_RECOVER_RATIO = 0.20`；
  未在声明 `InBattleService` 契约的 `BattleUnitCombatService` 新增 static final 常量。
- 1.2 新增私有 `isHeroInSpring(GameUnit)`（`instanceof Hero` + `bornPosInitialized`
  + XZ 平面平方距离严格小于半径平方）；`recoverHealth`/`recoverMana` 的 delay 门禁
  改为仅 `!inSpring` 生效，`recoverRate` 在泉水内追加 `MaxHP*0.20` / `MaxMP*0.20`，
  其余 accumulator、`restoreHealth`/`restoreMana` 与下行链逐字不变。
  保留 `rate <= 0` 门禁，对齐 C++「泉水加成在 HPRecoverRate>0 分支内」。
- 定向测试 `BattleSpringRecoveryTest`（6 例）；真红 3 例 FAILURES 后恢复重绿
  （6 例 0 失败）。
- 全量 `mvn test` 1794 例 0 失败；`check_all.py` 12 步全绿
  （encoding scanned=3175、hotswap-shape scanned=1296 violations=0、
  layer-hygiene 0、java-size allowlist=2 stale=0、docs 0）；
  `openspec validate --changes --specs` 165 passed 0 failed。
- 运行实证：`python scripts/lastwar.py build` + `run`，注入 `CreateBattle battleId=89300`
  （gate `session=1013`）。修复后 `scene-server.log` 的 `restored` 行由
  修复前（`battleId=89100/89200`，22:1x）**872 条全部为 1 点**变为
  每 50ms tick 恢复 5~15 点（约 20% MaxHP/秒，如 `Unit 117 restored 15 HP`）；
  gate 日志 `Forwarded message 26`(HPChange) 69 次、`27`(MPChange) 42 次，
  同时 55/49/235/129/48 正常下发。
- 【待确认】：C++ 每秒一次批量恢复 vs Java 每 tick accumulator 平滑累加
  （总量等价、节拍不同）；真机全流程联调仍由用户实证给出，本轮以定向测试、
  生产落点与运行实证替代，SHALL NOT 写成「真机全流程联调已通过」。

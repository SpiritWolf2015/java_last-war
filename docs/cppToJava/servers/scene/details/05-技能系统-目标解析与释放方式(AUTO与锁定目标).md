# 05-技能系统-目标解析与释放方式（AUTO 与锁定目标）

> 沉淀日期：2026-10-28；对应 commits：`80c65b7b`（删除普攻自动索敌兜底）、`51805a4c`（AUTO 技能无锁定目标按朝向空放）。
> 本文只增不覆盖；与 `05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`、
> `06-AI-SkillOutDist候选过滤与自动普攻执行器.md` 是互补关系，不重复其内容。

---

## 1. 背景与范围

Java 侧原先有两处"为了让技能/普攻打出去"而自造的兜底，联调时发现与 C++ 原件语义不符：

1. `TargetSelectionService#resolveAttackTargetObjGuid` 在**没有锁定目标**时，会在 `DEFAULT_MAX_ACQUIRE_RANGE = 60.0`
   半径内按"仇恨 + 距离"自动选一个敌人顶上——C++ 没有这条兜底。
2. `BattleCombatAppService#canStartWithoutTarget` 用 `releaseWay == AUTO && !cfg.isCanTargetEnemy()` 判定能否空放，
   导致 `AUTO + canTargetEnemy==true` 的技能在没有锁定目标时直接 `invalid()` 放不出来——
   恰好是第 1 条删除兜底后新暴露的缺口。

本文覆盖：

- C++ `ESkillReleaseWay` 四档（`NO_TARGET / NEED_TARGET_NO_TURN / NEED_TARGET / AUTO`）对"目标"的要求差异；
- C++ 英雄普攻与技能的目标来源为什么**只有 `LockedTargetGUID` 一个**；
- `CSSSkill::CheckAndSetTarget` / `SetSkillDir` 在无目标时的真实行为；
- 两条改动的 Java 落点与回归。

本文**不覆盖**：技能配置二进制布局（`05-…SSNewSkillCfg…md`）、普攻 skillId 解析
（`06-AI-SkillOutDist…md` 第 11 节）、FlyEffect 弹道细节。

---

## 2. 结论摘要

1. **C++ 英雄的一切攻击目标都来自 `GetLockedTargetGUID()`，服务端没有"半径内自动选敌"这条兜底。**
   `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）只做 `LockedTargetGUID >= 1`、目标存在、
   目标非友军三项校验，任一不过就返回 `eEC_NotEnemy` 不打。
2. **站着不动的自动普攻（`DoStandNormalAttack`，`SSAI_Hero.cpp:649-708`）同样以 `LockedTargetGUID > 0` 为唯一入口**，
   `else` 分支只做收尾清理（`m_ifStandAttack = FALSE; TryFree()`），不做索敌。
   这一条是对第 1 条的独立佐证：C++ 里"没有锁定目标 → 不打"覆盖了主动攻击与站立攻击两条路径。
3. **释放方式分四档，对目标的要求各不相同**（`ESkillReleaseWay`，`CommonCPlus/Include/FBAll_Const.h:2376-2381`）：
   `NO_TARGET=0 / NEED_TARGET_NO_TURN=1 / NEED_TARGET=2 / AUTO=3`。
   `CSSSkill::CheckAndSetTarget()`（`SSSkill.cpp:68-95`）里只有一句豁免：
   `if (NULL == pcTarGU && cpsCfg->eReleaseWay != ESReleaseWay_AUTO) return eEC_UseSkillFailForNULLTarget;`
   ⇒ `NEED_TARGET / NEED_TARGET_NO_TURN` 无目标**直接失败**，`AUTO` **允许带 NULL 目标继续释放**，`NO_TARGET` 根本不走这段（直接把 `pcTarGU` 置 NULL）。
4. **AUTO 无目标时朝向怎么定**：`CSSSkill::SetSkillDir()`（`SSSkill.cpp:178-193`）先取 `pcMasterGU->GetCurDir()`，
   只有 `NEED_TARGET / AUTO` **且有目标且非建筑**时才改成"指向目标"。⇒ AUTO 空放 = **按施法者当前朝向放**。
5. **Java 已对齐**：`resolveAttackTargetObjGuid` 只认锁定目标（四种失败原因打 `[BATTLE_TARGET]` 日志），
   `DEFAULT_MAX_ACQUIRE_RANGE` 删除；`canStartWithoutTarget` 改为 `releaseWay == AUTO` 即允许空放，回落 `direct(null, 0L)`。
6. **AUTO 空放不等于"打不到人"**：`FlyEffect` 与 `RangeEffect` 的命中判定**都自扫全场**
   （`FlyEffect.java:702/889/924`、`RangeEffect.java:247` 遍历 `session.getAllUnits()`），**与传入 `targets` 无关**；
   真正受无目标影响的是 `RangeEffect` 的 `TARGET_CENTER` 档——AoE 中心从"目标位置"退化为"施法者位置"
   （`RangeEffect.java:92-104`），效果照样命中，只是变成以自身为中心的范围效果；
   真正被跳过的只有依赖**单个 target** 的 `Damage / Heal / Buff / Debuff`（如 `DamageEffect.java:101`）。

---

## 3. 关键类与职责

| 层 | C++ | Java | 职责 |
| --- | --- | --- | --- |
| 目标来源 | `CSSHero::GetLockedTargetGUID()` / `SetLockedTargetGUID()` | `BattleSession#getLockedTarget(playerGuid)` | 唯一权威目标；客户端 `LockTar` 或机器人行为树 `HasTarget` 写入 |
| 普攻门禁 | `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487`） | `TargetSelectionService#resolveAttackTargetObjGuid` | "有没有合法目标"这一件事 |
| 技能目标校验 | `CSSSkill::CheckAndSetTarget()`（`SSSkill.cpp:68`） | `Skill#canUse`（`Skill.java:224-236`）+ `BattleCombatAppService#resolveSkillRequest` | 按 `eReleaseWay` 决定"无目标是否失败" |
| 释放朝向 | `CSSSkill::SetSkillDir()`（`SSSkill.cpp:178`） | `RangeEffect` 构造里的 `shapeDir` 回落 `caster.getDirection()` | 无目标时用施法者朝向 |
| AI 索敌（**仅机器人**） | `SSBTreeCon_HasTarget::Travel()`（`SSBTreeCon_HasTarget.cpp:9-31`，**纯最近优先、无仇恨排序**） | `RobotHasTargetCondition`（配置树，20m） / `RobotAcquireTargetAction`（兜底树，硬编码 0.6m） | 扫描范围内最近敌人并**回写** `LockedTarget` |

---

## 4. 核心函数与调用链

### 4.1 普攻：为什么"没有锁定目标就是不打"

```
CSSAI_Hero::AskStartAutoAttack / HeartBeat
  └─ CheckAttackTarget()                       SSAI_Hero.cpp:157 / :622
       ├─ LockedTargetGUID < 1 || GetGameUnitByGUID(...) == NULL  → eEC_NotEnemy
       ├─ SetAttackGU(<locked target>)
       └─ !CFunction::IfEnemy(master.camp, tar.camp)              → eEC_NotEnemy（并清空 AttackGU）
```

```
CSSAI_Hero::HeartBeat（站立分支）
  └─ DoStandNormalAttack()                     SSAI_Hero.cpp:649
       ├─ if (LockedTargetGUID > 0)  → IfSkillUsableWithNowTarget / IfInReleaseSkillRange / Start
       └─ else                       → 仅收尾（m_ifStandAttack=FALSE; TryFree()）  ← 不索敌
```

`CheckAttackTarget` 的两个调用点语义不同但结论一致：

- `:157` 在 `AskStartAutoAttack` 前做**起手门禁**（前面还有 `m_ifMoveDir` / `m_ifAbsorb` / `eEffectCate_Restrain` 缴械三重前置）；
- `:622` 在自动攻击心跳里，当 `GetAttackGU()` 与 `LockedTargetGUID` 不一致（玩家切换锁定）时**重查**，
  失败就 `CancleAttack() + m_ifAutoAttack=FALSE + TryFree()`。

### 4.2 技能：`CheckAndSetTarget` 的三档分叉

```
CSSSkill::IfSkillUsableWithNowTarget()
  └─ CheckAndSetTarget()                       SSSkill.cpp:68
       ├─ eReleaseWay == NO_TARGET      → pcTarGU = NULL（强制清空，与锁定目标无关）
       └─ 其它档 && 施法者是 Hero
             pcTarGU = battle->GetGameUnitByGUID(hero->GetLockedTargetGUID())
             if (NULL == pcTarGU && eReleaseWay != AUTO)
                 return eEC_UseSkillFailForNULLTarget;      ← 关键豁免
       └─ GasSkill 槽位额外校验（怒气技能）
```

注意两点：

- 这段**只对 Hero 生效**（`if (pcMasterGU->IfHero())`）。NPC（含兵线小兵）不进来，
  `pcTarGU` 由各自的 AI（`CSSAI_Soldier` 仇恨表）赋值，因此**删除自动索敌不影响兵线小兵**。
- `AUTO` 的"豁免"不是"自动帮你找目标"，而是"**允许带着 NULL 目标继续走完释放流程**"。

### 4.3 AUTO 空放的朝向

```
CSSSkill::HeartBeat()                          SSSkill.cpp:505
  └─ eSkillState_Free → eSkillState_Preparing 时调用 SetSkillDir()   :530
       └─ SetSkillDir()                        SSSkill.cpp:178
            cDir = pcMasterGU->GetCurDir();                 ← 默认：施法者当前朝向
            case NEED_TARGET / AUTO:
                if (pcTarGU != NULL && !IfNPC_Building())
                    cDir = (tar.Pos - master.Pos) 单位化;  SetGOActionState_Dir(cDir);
```

即：`SetSkillDir` 在**每次进入 Preparing 时**被调用一次，AUTO 无目标 → 保持施法者朝向。
Java 侧 `RangeEffect` 构造里 `baseDir = chainDir != null ? chainDir : caster.getDirection()`、
`FIX_DIST_EX` 按 `releaseDist` 沿朝向推出中心点，语义等价。

---

## 5. 技术细节

### 5.1 四档释放方式对照（C++ 原件 vs Java 落点）

| `ESkillReleaseWay`（C++） | 值 | `CheckAndSetTarget` 行为 | 无目标时的朝向 | Java `SkillConfig.ReleaseWay` | Java 落点 |
| --- | --- | --- | --- | --- | --- |
| `NO_TARGET` | 0 | `pcTarGU = NULL` 强制清空 | 施法者朝向 | `NO_TARGET(0)` | `Skill.java:212` 清 target；`canStartWithoutTarget` → true |
| `NEED_TARGET_NO_TURN` | 1 | 无目标 → `eEC_UseSkillFailForNULLTarget` | （有目标则指向目标） | `NEED_TARGET_NO_TURN(1)` | `Skill.java:228` 返回 false |
| `NEED_TARGET` | 2 | 无目标 → `eEC_UseSkillFailForNULLTarget` | 指向目标 | `NEED_TARGET(2)` | 同上 |
| `AUTO` | 3 | **豁免**，带 NULL 继续 | 有目标指向目标，无目标保持施法者朝向 | `AUTO(3)` | `canStartWithoutTarget` → true，`direct(null, 0L)` |
| — | — | — | — | `LEGACY(-1)`（Java 自造） | 沿用旧 `isRequiresTarget()` 规则 |

`ESkillReleaseWay` 定义在 `CommonCPlus/Include/FBAll_Const.h:2376-2381`（第三方目录，仅用于取值核对，
不是移植对象）；Java `SkillConfig.ReleaseWay`（`SkillConfig.java:60-65`）取值已对齐。
注意 C++ 里的枚举名是 `ESkillReleaseWay`（不带 `ESReleaseWay` 这种简写），四档顺序为
`NO_TARGET=0 / NEED_TARGET_NO_TURN=1 / NEED_TARGET=2 / AUTO=3`。

### 5.2 改动 1：删除普攻自动索敌兜底（commit `80c65b7b`）

- **删除**：`TargetSelectionService.DEFAULT_MAX_ACQUIRE_RANGE = 60.0`（原 `TargetSelectionService.java:16`）
  及"锁定目标缺失 → 半径内按仇恨+距离自动选敌"整段分支。
- **现在**：`resolveAttackTargetObjGuid(session, attacker, playerGuid)` 只做四步，失败即返回 `0L`：

  | 失败原因 | 条件 |
  | --- | --- |
  | `no-locked-target` | `session.getLockedTarget(playerGuid)` 为 null 或 `<= 0` |
  | `locked-target-missing` | 锁定目标在单位表里已不存在 |
  | `locked-target-dead` | 锁定目标已死亡 |
  | `locked-target-not-enemy` | 锁定目标与攻击者非敌对（`GameObjectCamp.isEnemy`） |

  日志统一前缀 `[BATTLE_TARGET]`（`debug` 级，`TargetSelectionService#logNoAttackTarget`），
  字段：`battleId / userId / attacker / reason / lockedTarget`。
- **影响面**：`BattleCombatAppService:181`（普攻目标解析）与 `:262`（技能敌方目标解析）现在都只认锁定目标。
- **不受影响**：兵线小兵走 `AIController` / 仇恨表（对应 C++ `CSSAI_Soldier`），不经过 `resolveAttackTargetObjGuid`。
- **机器人索敌另开入口**：`TargetSelectionService#findNearestEnemyByHate(session, attacker, maxRange)`
  （`TargetSelectionService.java:74`；注意 `:81` 的 `maxR2 = maxRange * maxRange` 直接与世界坐标差平方比较，
  ⇒ 传进来的 `maxRange` 是**裸世界单位**，没有 `*100` 换算）
  （仇恨等级升序、同仇恨按距离升序），仅供机器人行为树使用，普攻链路不再复用。
  **2026-10-28 补充（与 C++ 的偏差）**：C++ `CSSBTreeCon_HasTarget::Travel` 是 `distMap[dist] = pGU` 后取
  `distMap.begin()`——**纯“最近优先”，没有仇恨排序**（`SSBTreeCon_HasTarget.cpp:26-31`）；
  Java 这里的“仇恨等级优先、同仇恨再比距离”是 Java 自造口径，C++ 无对应物。
  旁证：C++ 全库写 `SetLockedTargetGUID` 的只有 6 处（`SSBTreeAct_UseSkill.cpp:17/:52`、
  `SSBTreeCon_FriendHeroHurted.cpp:23`、`SSBTreeCon_HasEnemyHero.cpp:17`、`SSBTreeCon_HasSelfAltar.cpp:21`、
  `SSBTreeCon_HasTarget.cpp:26`），**没有任何一处做仇恨排序**——要么是取最近（HasTarget），要么是直接取指定单位。
  **量纲**：`parameters[0]` 的单位是**米**，`FindAroundGU(pos, parameters[0]*100, ...)` 是米 → 世界单位（厘米）；
  配置 `RobotAICfg.xml` 里 80025 的 `n32Value` 为 `20,<类型>`（C++ `conf/CSBattleMgr/RobotAICfg.xml` 与
  Java `central-server/src/main/resources/CSBattleMgr/RobotAICfg.xml` 一致，如 `un32ID=6022` 是 `20,2`）
  ⇒ `20 * 100 = 2000` 世界单位 = **20 米**，与普攻射程（`eEffectCAte_AttackDist`，230 → 2.3m）同量纲。
- **回归**：`TargetSelectionServiceTest` 新增"无锁定 / 锁定失效均返回 0"定向用例；
  `BattleCombatAppServiceTargetingTest` 的技能追击用例改为先锁定目标。

### 5.3 改动 2：AUTO 无锁定目标按朝向空放（commit `51805a4c`）

```java
// BattleCombatAppService#canStartWithoutTarget（:307-320，改后）
if (releaseWay == SkillConfig.ReleaseWay.NO_TARGET) return true;
if (releaseWay == SkillConfig.ReleaseWay.LEGACY)    return !cfg.isRequiresTarget();
// 对齐 C++ SSSkill.cpp:80-84：AUTO 档即使没有锁定目标也不判失败
return releaseWay == SkillConfig.ReleaseWay.AUTO;
```

- 改前是 `releaseWay == AUTO && !cfg.isCanTargetEnemy()`，导致 `AUTO + canTargetEnemy==true` 的技能
  在改动 1 之后（拿不到自动索敌的目标）走到 `SkillRequestResolution.invalid()` 放不出来——
  这是**删除兜底直接引入的缺口**，改动 2 是它的收口。
- 空放回落 `SkillRequestResolution.direct(null, 0L)`。
- **回归**：`BattleCombatAppServiceTargetingTest` 新增"AUTO 无锁定目标按朝向空放"与
  "AUTO 有锁定敌人时仍优先用锁定敌人"两条用例。

### 5.4 空放之后效果会打在哪（会不会哑火）

- `FlyEffect`：**不会哑火**。命中判定自己遍历 `session.getAllUnits()`（`FlyEffect.java:702 / :889 / :924`），
  按 `projectileCollideRadius + unit 碰撞半径` 做圆判定，与传入的 `targets` 无关；
  `p.target == null` 只是弹道目标点的一个可选分支（`:252`、`:788`）。
- `RangeEffect`：**仍会命中，只是中心点退化**。命中判定自扫 `session.getAllUnits()`（`RangeEffect.java:247`），
  与传入 `targets` 无关；`targets` 只参与 `TARGET_CENTER` 档的中心点计算——取 targets 里第一个未死亡单位，
  取不到就回落到施法者位置（`RangeEffect.java:92-104`）。
  ⇒ AUTO 空放时 `TARGET_CENTER` 技能退化成"以自身为中心"的范围效果，不是哑火。
- `DamageEffect` / `HealEffect` / `BuffEffect` / `DebuffEffect`：都有 `target == null` 短路
  （如 `DamageEffect.java:101`、`HealEffect.java:92`、`BuffEffect.java:46`、`DebuffEffect.java:31`），空放即跳过。

---

## 6. 为什么这样设计

- **目标选择权放在客户端/AI，服务端只做校验**：C++ 从头到尾没有"服务端替玩家选敌人"的代码路径。
  好处是所见即所得（玩家点了谁就打谁）、行为可预测、省掉每拍一次全单位扫描；
  代价是服务端**强依赖** `LockTar` 上报，锁定丢失/未上报就完全不出手。
- `AUTO` 这一档的存在意义是"不需要明确目标也能释放"的方向技/自动技：
  客户端可能在锁定目标已消失、或玩家只想朝当前朝向放一发时仍发起请求，
  服务端若一律判失败会让这类技能在边角情况下不可用，所以给了 `!= AUTO` 的豁免。
- **Java 原先的自动索敌是"为了让战斗看起来能跑起来"而加的工程性兜底**：
  在锁定目标链路（`LockTar` 处理、`BattlePlayerRuntime`、机器人行为树）被补齐之前，
  它是唯一能让英雄出手的目标源；补齐之后它与 C++ 语义冲突（会出现"玩家没锁定却在打别人"），故删除。

---

## 7. 优点 / 局限 / 坑点

- **优点**：普攻/技能的目标来源收敛到单一真相（`LockedTarget`），排查"为什么打了他/为什么没打"
  只需看 `[BATTLE_TARGET]` 的四个 reason，不再有隐式选敌带来的不可预测行为。
- **坑点 1**：对齐后，玩家英雄在没有锁定目标时**不会自动出手**，表现是"站着不动"。
  这是 C++ 的正确行为，但要求客户端 `LockTar`（MsgId 16406 一路）与机器人 `HasTarget` 回写都健康；
  任一侧断流都会被误读成"普攻坏了"。排查顺序：先 `grep [BATTLE_TARGET]` 看 reason，再看锁定上报链路。
- **坑点 2**：AUTO 空放不等于"打在目标身上"。`FlyEffect` / `RangeEffect` 的命中判定都自扫全场、与 `targets` 无关，
  空放**照样能命中**；真正受影响的是两处：`RangeEffect` 的 `TARGET_CENTER` 中心点退化为施法者自身，
  以及依赖单个 `target` 的 `Damage / Heal / Buff / Debuff` 被 `target == null` 短路跳过。
- **坑点 3**：`CheckAndSetTarget` 只对 Hero 生效，NPC 分支不在其中。
  改 Java 时不要把“只认锁定目标”外推到 NPC / 兵线小兵，它们的目标是 AI 仇恨表给的。
- **坑点 4**：“60.0”是一个**同源魔法数字**，现存量 6 处 + 已删除 1 处 + 已对齐改值 1 处，排查时极易混
  （**2026-10-28 现状**：B 类已由 60.0 改为 2000.0，见下）：
  - **A. 6 个行为树条件类的同一行兜底**（都是 `radiusFactor > 0 ? radiusFactor * 100.0 : 60.0`，世界单位 = 0.6 米，
    只在配置 `parameters[0] <= 0`（配置缺失 / 下发失败）时才走到，属**休眠兜底**）：
    `RobotHasTargetCondition.java:44`、`RobotNoEnemyCondition.java:29`、`RobotHasEnemyHeroCondition.java:44`、
    `RobotNoEnemyHeroCondition.java:29`、`RobotHasSelfAltarCondition.java:41`、`RobotHeroNumLowerCondition.java:29`。
    **C++ 侧没有这条回落**：参数缺失就是 0 半径，不会悄悄给 60。
  - **B. `RobotAcquireTargetAction.ACQUIRE_SCAN_RANGE`**（`RobotAcquireTargetAction.java:25`）——
    同样是**世界单位**，且是兜底树里**活跃**的扫描半径。
    **2026-10-28 已定稿：60.0（0.6 米）→ `2000.0`（20 米），commit `88037038`**，对齐行为树 `parameters[0]*100`。
  - **C. 已删除**：`TargetSelectionService.DEFAULT_MAX_ACQUIRE_RANGE = 60.0`（commit `80c65b7b`），
    就是本轮删掉的普攻自动索敌兜底。三处数值相同，多半是同一批抄出来的。
  - 三类**量纲相同**（都与坐标差平方 `dist2` 直接比较，单位是世界单位 / 厘米），差别在“是否活跃 / 是否存在 / 是否已改值”；
    而主链路配置树用的是 `parameters[0] = 20` ⇒ 2000 世界单位 = 20 米。
  ⇒ 见到 60.0 先分清是 A / B / C 哪一类：**现在还在生效的 60.0 只剩 A 类的 6 处休眠兜底**，
    B 类已随 commit `88037038` 变成 2000.0，C 类已删除；别再拿 0.6 米去解释 20 米口径下的现象。

---

## 8. Java 迁移提示

1. `resolveAttackTargetObjGuid` 保持"只认锁定目标"；任何"自动选敌"需求都只能走
   `findNearestEnemyByHate` **并显式回写锁定目标**（对齐 `SSBTreeCon_HasTarget` 的 `SetLockedTargetGUID`），
   不要在攻击链路里做隐式选取。
2. `canStartWithoutTarget` 不要再引入 `isCanTargetEnemy()` 之类的配置条件——C++ 的豁免条件
   **只看 `eReleaseWay`**，多一个条件就会重新踩回 `51805a4c` 修的那个坑。
3. `SkillConfig.ReleaseWay` 的四个取值必须严格对应 `ESkillReleaseWay`（0/1/2/3），
   `LEGACY(-1)` 是 Java 过渡态，后续应随配置全量解析下线。
4. 目标解析失败要有可诊断性：保留 `[BATTLE_TARGET]` 四 reason 的输出，不要降级为静默返回 0。
5. 新增技能效果时先分两类：自扫全场的（`Fly` / `Range`，空放照样命中）与依赖单个 `target` 的
   （`Damage` / `Heal` / `Buff` / `Debuff`，空放被短路）。后者空放没伤害是预期行为，
   不要据此判定"空放功能坏了"。

---

## 9. 源码定位

**C++（只读原件，`C:/lastWar/Server_2015021/cpp_lastwar`）**

- `SceneServer/SSBattleMgr/SSAI_Hero.cpp:487-498` — `CSSAI_Hero::CheckAttackTarget()`（锁定目标唯一来源）
- `SceneServer/SSBattleMgr/SSAI_Hero.cpp:157` / `:622` — 两个调用点（起手门禁 / 心跳重查）
- `SceneServer/SSBattleMgr/SSAI_Hero.cpp:649-708` — `DoStandNormalAttack()`（站立普攻同样只认锁定目标）
- `SceneServer/SSBattleMgr/SSSkill.cpp:68-95` — `CheckAndSetTarget()`（`!= AUTO` 豁免的关键三行）
- `SceneServer/SSBattleMgr/SSSkill.cpp:178-193` — `SetSkillDir()`（AUTO 无目标保持施法者朝向）
- `SceneServer/SSBattleMgr/SSSkill.cpp:530` — `SetSkillDir()` 的唯一调用点（Free → Preparing）
- `SceneServer/SSBattleMgr/SSBTreeCon_HasTarget.cpp:9-31` — 机器人侧唯一的"扫描并回写锁定目标"
- `CommonCPlus/Include/FBAll_Const.h:2376-2381` — `ESkillReleaseWay` 枚举取值（仅核对用，非移植对象）

**Java（`java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver`）**

- `battle/target/TargetSelectionService.java` — `resolveAttackTargetObjGuid` / `findNearestEnemyByHate` / `[BATTLE_TARGET]`
- `battle/combat/BattleCombatAppService.java:181` — 普攻目标解析
- `battle/combat/BattleCombatAppService.java:262` — 技能敌方目标解析
- `battle/combat/BattleCombatAppService.java:307-320` — `canStartWithoutTarget`
- `skill/Skill.java:209-236` — `CheckAndSetTarget` 的 Java 对应（`NO_TARGET` 清空 / `NEED_TARGET*` 失败）
- `config/SkillConfig.java:60-65` — `ReleaseWay` 枚举
- `effect/FlyEffect.java:702 / :889 / :924` — 自扫 `getAllUnits()` 的命中判定
- `effect/RangeEffect.java:70-104` — `shapeDir` 回落与 `TARGET_CENTER` 中心回落
- `ai/robot/RobotAcquireTargetAction.java:25` — 兜底树索敌（`ACQUIRE_SCAN_RANGE = 2000.0`，原 60.0，commit `88037038`）
- `ai/robot/RobotHeroBehaviorTreeFactory.java:20/:39/:60/:124/:135/:161/:169/:191-196` —
  `DEFAULT_SCAN_RADIUS_FACTOR`、配置树优先返回、`AcquireTarget` 兜底分支与 `HasTarget` guard
- `central-server/src/main/resources/CSBattleMgr/RobotAICfg.xml`（`80025` 的 `n32Value = 20,<类型>`）
  — 与 C++ `conf/CSBattleMgr/RobotAICfg.xml` 同值，是“20 米”这个口径的配置来源

---

## 10. 【待确认】

1. **`RobotAcquireTargetAction` 是 Java 自造节点，C++ 无对应物，当前决定保留，是否摘除待评估。**
   - 位置：机器人行为树 `AcquireTarget` 兜底分支（`RobotHeroBehaviorTreeFactory.java:191-196`，挂在 :60），
     节点实现 `ai/robot/RobotAcquireTargetAction.java`。
   - C++ 侧对应能力是 `SSBTreeCon_HasTarget(80025)`：`FindAroundGU(pos, parameters[0]*100)` → 按
     `parameters[1]` 过滤目标类型（1=建筑 / 2=英雄 / 3=小兵 / 4=野怪）→ 取最近 → `SetLockedTargetGUID(...)`
     （`SSBTreeCon_HasTarget.cpp:9-31`）。Java 已有对齐实现 `RobotHasTargetCondition`
     （`RobotAiConfigManager.java:349`），且在兜底树里 `HasTarget` 作为 guard 出现在
     useSkill / chase / attack 各分支（`RobotHeroBehaviorTreeFactory.java:124/135/161/169`），
     实际优先级高于 `AcquireTarget`。
   - **半径口径（2026-10-28 现状，与 probe-npc-hp-move 核对后修订）**：
     ① 主链路（AI 玩家且有可用配置树）走 `RobotHeroBehaviorTreeFactory.createForHero:39` 的
     `tryBuildBehaviorTreeForHero(heroUnit, aiType)`，半径来自下发配置 `parameters[0] = 20` ⇒ **20 米，正常**；
     ② 兜底树常量 `DEFAULT_SCAN_RADIUS_FACTOR`（`RobotHeroBehaviorTreeFactory.java:20`）原先是 `1`
     （⇒ 1 米，与配置口径差 20 倍），已由 commit `1c3db908` 修正为 `20`。
     ⇒ 两条路径现在都是 20 米，**不要写成“机器人索敌整体失效”**。
   - 因此 `AcquireTarget` 是冗余的第二条索敌路径。它的扫描半径**原为硬编码 60.0（0.6 米）**，
     与主链路 20 米（2000 世界单位）差两个数量级；**已于 commit `88037038` 对齐为 2000.0**。
     注意：**改值不等于接上配置**——它仍是常量、不读行为树 `parameters[0]`，
     若配置侧把 80025 的 `n32Value` 改成 15 米，主链路会跟着变而这里不会，属遗留风险。
   - 若将来要摘除：需先验证 `HasTarget` 覆盖全部索敌入口（机器人能否在无锁定时起手），目前未验证。
   - **已裁决（2026-10-28）**：`AcquireTarget` 节点**保留不删**（无联调证据前不改变机器人行为），
     扫描半径统一到 20 米——`ACQUIRE_SCAN_RANGE` 由 60.0 改为 **2000.0**（commit `88037038`）。
     遗留【待确认】：**排序语义差**——Java `findNearestEnemyByHate` 是「仇恨优先、同仇恨按距离」，
     C++ `SSBTreeCon_HasTarget` 是纯最近优先（`distMap.begin()` + `GetWatchDistSqr`）；改半径不等于语义对齐。

2. **AUTO 空放的实际效果面尚未跑通实证**：第 5.4 节是按 Java 代码静态读出来的
   没有真实战斗日志佐证"某个 AUTO 技能在无锁定目标时按朝向放出且命中"。需补一条 `[SKILL_EFFECT]` 级别的运行日志实证。
   **历史修正（2026-10-28）**：初稿写成"`RangeEffect` 只遍历传入 targets、空放不命中"，经 impl-drop-auto-acquire
   核对代码后更正——`RangeEffect.java:247` 自扫全场，targets 只影响 `TARGET_CENTER` 中心点。
   **C++ 侧 Range 类效果在无目标时的行为未核验**，本条只对 Java 现状负责。

3. **`SkillConfig.isCanTargetEnemy()` 与 C++ `eSkillTargetCate / eSTC_*` 的映射未逐字段核验**。
   `canStartWithoutTarget` 已不再依赖它，但 `isSelfPreferredTarget`（`BattleCombatAppService:290`）
   与 `shouldAutoResolveEnemyTarget`（`:301`）仍在使用；若它与 `eSTC_Enemy` 语义不等价，
   自目标/敌方目标的归属仍可能偏。

4. **`NEED_TARGET_NO_TURN` 的 "NO_TURN" 语义未落地**：C++ 的 `SetSkillDir` 把 `NEED_TARGET` 与
   `NEED_TARGET_NO_TURN` 放在**同一个 case 分支**（`SSSkill.cpp:183-184`），即两者都会转向目标。
   从源码反推，`NO_TURN` 的差异应在别处（可能是客户端表现层或 `SetGOActionState_Dir` 之外的调用点），
   **本文未找到该差异的服务端落点**；Java 侧目前把两者同等对待（`Skill.java:228-229`）。

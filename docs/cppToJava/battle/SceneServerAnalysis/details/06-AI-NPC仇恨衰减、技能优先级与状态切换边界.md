## 1. 本轮范围与结论

本轮聚焦 `NPC AI` 三个容易污染线上决策链的长尾点：

- **仇恨衰减**：Java 旧实现把 `threatTable` 当成长期累积表，且对所有条目每拍统一乘法衰减；这会导致“仍在视野内的目标被衰减到不可选”与“离场旧目标长期挂表”两类错误。
- **特殊技能优先级**：Java 旧实现按 `SkillManager.getAllSkills()` 的枚举顺序尝试施法，本质上依赖 `HashMap` 顺序；同时 `self/no-target` 技能被直接跳过，导致特殊技能被普通对敌技能抢跑。
- **状态切换边界**：`AIState` 虽然声明了 `CASTING/STUNNED`，但旧状态机并未真正进入这些运行态，恢复后也没有按目标/归位锚点稳定回收。

当前结论：Java 已完成这一轮收口，`NPC AI` 的基础长尾从“语义不稳”推进到“可回归、可解释、可继续承接下一轮 battle 节拍问题”。

---

## 2. 关键 C++ 对照点

### 2.1 轻量仇恨模型，不是完整连续 threat table

核心文件：

- `SceneServer/SSBattleMgr/SSNPC.cpp`
- `SceneServer/SSBattleMgr/SSGameUnit.cpp`

关键调用链：

- `CSSNPC::LookForEnemy(oldEnemy, maxDist, ifChooseWildMonster)`
- `CSSGameUnit::GetHateLevel(sGO)`

语义要点：

1. `LookForEnemy(...)` 会先从 battle 内单位集合取周围敌人。
2. 再通过 `GetHateLevel(...)` 得到一个**离散优先级**。
3. 只有在“旧目标为空”时，才在同优先级下按距离选最近目标。
4. 因此它更像“优先级枚举 + 距离二次排序 + 少量业务特判”，而不是 MMORPG 风格的完整 threat accumulator。

这也是 Java 本轮要把 `threatTable` 收缩成“短时辅助记忆”的原因，而不是继续强化为长期累积系统。

### 2.2 Wild 的状态边界

核心文件：

- `SceneServer/SSBattleMgr/SSAI_Wild.cpp`

语义要点：

- `Sleep` 只接受 `CurEnemyGUID` 唤醒，且目标必须仍是可攻击的 `Hero`。
- 追击超出出生点半径后进入 `WalkBack`。
- `WalkBack` 回到出生块后：
  - 切回 `Sleep`
  - 清 `CurEnemyGUID`
  - 清野怪组当前敌人
- 回家过程不是“看到目标又立刻扑回去”的松散状态，而是一个明确的收敛态。

### 2.3 技能优先级的工程含义

C++ 的 `NPC` 普遍不会走一套复杂的技能打分器，但决策顺序有两个稳定前提：

- **不能依赖容器枚举顺序做语义**。
- **特殊技能/特殊目标语义必须在进入通用攻击链之前被识别出来**。

Java 旧实现违背了第一点，且在 `self/no-target` 上违背了第二点。

---

## 3. Java 旧偏差

核心文件：`java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/AIController.java`

### 3.1 旧 `updateThreatTable()` 的问题

旧实现逻辑：

1. 新敌人加入时写一次初始 threat。
2. 每一拍对所有表项统一乘 `threatDecayRate`。
3. 不区分“仍在检测圈内”还是“已经离场”。
4. 不在阈值以下清表。

直接后果：

- 可见目标也会被衰减到接近 `0`，`NPC` 会莫名掉目标。
- 离场目标会残留在表中，形成“旧 threat 黏住”。
- 整体行为与 C++ `LookForEnemy + GetHateLevel` 的短时、轻量、局部比较模型不一致。

### 3.2 旧 `tryUseSkill()` 的问题

旧实现逻辑：

- 遍历 `sm.getAllSkills()`
- 跳过普攻
- 只接受 `canTargetEnemy`
- 成功起手第一个就返回

直接后果：

- `self/no-target` 技能永远进不了 NPC 候选链。
- 实际释放哪个技能，取决于 `HashMap` 当前的枚举顺序。
- 特殊技能无法稳定压过普通对敌技能。

### 3.3 旧 `processStateMachine()` 的问题

旧 `AIState` 里虽然有：

- `CASTING`
- `STUNNED`

但状态机大多数时间仍停留在：

- `IDLE`
- `PATROL`
- `COMBAT`
- `RETURN`

导致两个问题：

- 外部观察到的 AI 状态与运行态不一致。
- 施法/眩晕恢复后没有一个稳定的“回到战斗还是回到归位”的收口口径。

---

## 4. 本轮 Java 收口方案

### 4.1 threat 收口：在场保基线，离场再衰减

改动点：`AIController.updateThreatTable()`

现在的规则：

1. 先清掉 `dead / null / 策略上不允许锁定` 的条目。
2. 对仍在 `enemiesInRange` 里的目标，写入 `max(currentThreat, baselineThreat)`。
3. 对仍在场的目标，不做“继续衰减到 0”的处理，至少保留一个基线。
4. 只有离开 `enemiesInRange` 的旧目标，才乘 `threatDecayRate`。
5. 当衰减到 `MIN_THREAT_EPSILON` 以下时，从表里移除。

这让 Java 的 `threatTable` 不再是长期主系统，而是“带衰减的短时辅助记忆”。

### 4.2 技能优先级：稳定排序 + 允许特殊技能进入候选

改动点：

- `isNpcSkillCandidate(...)`
- `resolveNpcSkillPriority(...)`
- `buildSkillCastRequest(...)`
- `tryUseSkill()`

当前策略：

1. 候选不再只接受 `enemy-target`，也允许：
   - `SELF`
   - `NO_TARGET`
   - `canTargetSelf`
2. 候选先按**优先级桶**排序：
   - `self/no-target` 的 `ULTIMATE/CONTROL/BUFF/DEBUFF/UTILITY/HEAL`
   - `ULTIMATE/CONTROL`
   - `BUFF/DEBUFF/UTILITY/HEAL`
   - `AOE`
   - 其余 `self/no-target`
   - 普通对敌技能
3. 同桶内再按：
   - 更短 CD
   - 更远施法距离
   - 更小 `skillId`
4. 最终起手时再根据当前上下文解析目标：
   - 当前敌方目标可命中 -> 对敌释放
   - `SELF` / `canTargetSelf` -> 以自己为目标
   - `NO_TARGET` -> 空目标起手

这个版本的重点不是“做一个复杂 AI 打分器”，而是先把**不稳定顺序**和**特殊技能完全进不了链路**这两个实质错误去掉。

### 4.3 状态边界：真正进入 CASTING/STUNNED，并稳定恢复

改动点：`AIController.processStateMachine()`

当前策略：

1. `owner.isDead()` -> 直接进入 `DEAD`
2. `owner.isStunned()` -> 直接进入 `STUNNED`
3. `owner.isCasting()` -> 直接进入 `CASTING`
4. 当这些运行态结束时：
   - 有当前目标 -> 回 `COMBAT`
   - 无目标但 Soldier/Wild 仍未回锚点 -> 回 `RETURN`
   - 否则 -> 回 `IDLE`

这个恢复逻辑的意义是：

- 不把 `CASTING/STUNNED` 当成“只存在于枚举定义里的装饰状态”。
- 不让恢复路径直接丢失原来的“是否需要归位”语义。

---

## 5. 本轮回归用例

测试文件：`AIControllerNpcStrategyTest.java`

新增/补强用例：

- **`threatDecayShouldKeepVisibleTargetAndClearStaleEntry`**
  - 验证可见目标保留正向 threat 基线
  - 验证离场旧目标会衰减并最终清表

- **`npcShouldPrioritizeSpecialSelfSkillOverPlainEnemySkill`**
  - 验证 `self/no-target` 特殊技能会先于普通对敌技能起手
  - 验证不再依赖 `SkillManager` 内部容器顺序

- **`castingAndStunnedShouldTemporarilyOverrideCombatState`**
  - 验证 `COMBAT -> CASTING -> COMBAT`
  - 验证 `COMBAT -> STUNNED -> COMBAT`

联动回归：

- `AIControllerChaseBoundaryTest`
- `SwitchEffectTest`
- `SkillEffectCooldownTimingTest`

本轮定向测试结果：**14/14 通过**。

---

## 6. 设计取舍与迁移提示

### 6.1 为什么不把 Java 继续做成“更强的 threat table”

因为 C++ 的 `NPC` 目标选择主语义本来就不是“长期 threat accumulator”，而是：

- `GetHateLevel(...)` 离散优先级
- `LookForEnemy(...)` 当前范围内比较
- 旧目标在特定前提下保留

所以 Java 正确方向不是“把 threat 表做得更像 MMO”，而是把它收口成一个**不破坏 C++ 主干语义的短时记忆层**。

### 6.2 为什么技能优先级只做稳定桶，不做大而全打分器

因为当前目标只是补齐：

- 特殊技能不能被容器顺序随机覆盖
- `self/no-target` 不能永远进不了 NPC 技能链

如果此时直接上复杂打分器，会引入新的推断语义，反而难以证明与 C++ 一致。

### 6.3 下一轮更适合继续看的点

本轮完成后，AI 模块更值得继续深挖的不是基础 NPC 选敌，而是：

- `effect/passive` 相序对 AI 行为链的反作用
- summon / building / absorb 等更细的脚本化技能门禁
- battle 时间源、冷却落点与状态恢复之间的节拍噪声

---

## 7. 直接落点速记

- **C++ 对照**：
  - `SSNPC.cpp::LookForEnemy`
  - `SSGameUnit.cpp::GetHateLevel`
  - `SSAI_Wild.cpp::HeartBeat`

- **Java 承载**：
  - `AIController.updateThreatTable`
  - `AIController.tryUseSkill`
  - `AIController.processStateMachine`
  - `AIControllerNpcStrategyTest`

这几个位置已经足够构成下一轮继续推进 `NPC AI` 的稳定上下文。
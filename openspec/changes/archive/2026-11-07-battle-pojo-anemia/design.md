## Context

四层契约已落地 controller（router / outbound / 23 handler）、service（36 个类）、dao（2 个类）、
pojo（`BattleSeed`）的层次声明，`battle-layer-contract` 与 `battle-layer-dao-service-declaration`
两个主 spec 均已归档。但 pojo 层的核心继承体系仍是充血模型，与用户最初的架构目标不符：

| 类 | 行数 | public 方法 | 业务方法（非访问器） |
|---|---|---|---|
| `gameobject/unit/GameUnit` | 3746 | 245 | 67 |
| `gameobject/unit/Hero` | 1031 | 80 | 30 |
| `gameobject/unit/NPC` | 549 | 46 | 10 |
| `gameobject/base/GameObject` | 308 | 48 | 5 |
| `battle/model/BattleInfo` | 361 | 51 | 4 |
| `battle/model/BattleUserInfo` | 385 | 71 | 5 |

合计 **121 个业务方法**（含重载）。`GameUnit` 还持有 `BattleUnitContext` 聚合契约字段，
其业务方法经该上下文访问战斗状态与广播能力——这是贫血化必须处理的依赖迁移问题。
`refine-battle-context-contracts` 已把聚合契约拆成 9 个能力域窄接口，迁移时由 service 注入
实际用到的窄接口，不在 POJO 里保留跨层依赖。

用户最初的原始诉求（会话 `01a1aec7`）与四点决策第 3 点：「GameObject 类的继承体系类都改成
纯贫血 POJO 类」，业务方法（举例 `takeFinalDamageWithPassive`、`updateMove`）应迁到对应模块
的 service；第 4 点明确「按 openspec 流程一步步来重构吧」。本 change 承接该路线并分批实施。

## Goals / Non-Goals

**Goals**

- 建立并固化可复制的贫血化范式：剥离 → 并入/新建 service → 改调用点 → 定向回归
- 第 1 批（已完成）：`BattleUserInfo` 完全贫血并真实声明 `InBattlePojo`
- 批次 3c（已完成）：定稿注入范式 D7，完成 `beginReliving` / `endReliving` 迁移，
  验证「调用方经本场对象图取得 service」在 `GameUnit` 继承体系上可行
- 批次 3a（已完成）：把 `GameUnit` 伤害 / 治疗计算链 8 个方法的**全部逻辑**外移到
  `BattleUnitCombatService`，见 D9
- 批次 3b + 5.2d（已完成）：完成死亡复活多态链迁移，并**闭合全部委托缝**——`GameUnit`
  不再有任何业务方法，见 D10
- 批次 4（已完成）：把生命 / 法力 / 护盾组 6 个方法迁入同一 service，见 D11
- 批次 5a（已完成）：移动组拆为 5a / 5b，完成 4 个独立入口迁移，见 D12
- 批次 5b（已完成）：`UnitMovementState` 值对象抽出 21 个字段，起步链 8 方法 + `updateMove`
  + 11 个 helper 整体迁入 `BattleUnitMovementService`，移动状态机完全迁出，见 D13
- 批次 6（已完成）：13 个活属性修正方法迁入 `BattleUnitCombatService`，9 个零调用死方法
  与 `DebuffEffect.java` 一并清理，见 D14
- 批次 7a（已完成）：`GameUnit` 侧 9 个业务方法迁入 `BattleUnitCombatService`；
  经用户确认把批次 7 拆为 7a / 7b，见 D15
- 批次 7b-1（已完成）：把 `initialize` / `destroy` / `onHeartBeat` 生命周期 override 链
  从 `GameObject` 继承体系整体迁入 `BattleUnitCombatService` 按类型分发，删除 12 个方法定义，
  见 D16；经用户确认把 7b 再拆为 7b-1 / 7b-2 / 7b-3
- 批次 7b-2a（已完成）：把 `BattleLayerContractTest.isAccessorOrValueQuery` 判定口径对齐 D1
  （显式登记 18 个原语 / 只读值查询 / 纯值计算 helper），删除 3 个零调用死代码；
  经用户确认把 7b-2 再拆为 7b-2a / 7b-2b，见 D17
- 批次 7b-2b（已完成）：把 4 个类剩余 35 个业务方法整体迁入 `BattleUnitBehaviorService`
  并新增第 12 个能力域窄接口，10 个仅测试调用方法的测试改走 service 保持覆盖，见 D18
- 批次 7b-3（已完成）：5 个类补 `InBattlePojo` 声明、契约测试扩充、全部 tasks 勾选、
  同步主 spec 并归档 change，见 D18
- 在 design 中固化全量方法清单与分批路线，作为后续 change 的路线

**Non-Goals**

- 全部批次已完成并按 openspec 流程归档 change，无剩余子批
- 不改任何战斗语义、协议、数值、C++ 对齐结论、线程模型与 Dagger 装配拓扑
- 不迁移零调用死代码；不新建进程级单例或全局反查表
- 不给未贫血完成的类提前声明 `InBattlePojo`

## Decisions

### D1 · 贫血化判定准则

pojo 层实现类只保留：字段、构造器、`get` / `set` / `is` / `has` 访问器、
`equals` / `hashCode` / `toString` 与纯值计算（如 `Position.distanceTo`）。
凡会修改状态、跨对象协作、触达时间/随机/IO/日志、或调用其它业务方法的方法，均判为业务
方法，SHALL 迁出。简单计数器自增（`addKill()` 等）也判为业务方法——本轮以此验证「零逻辑
残留」的判定边界，避免后续批次对「什么算业务逻辑」反复争论。

**只读值查询的边界**：基于自身字段、不修改状态、不跨对象协作、不触达外部依赖的只读查询
（如 `Position.distanceTo`、`BattleUserInfo.canUseHero(int)`）视为 pojo 允许的值查询，不算
业务方法。判据是「是否只读」，不是「是否含分支」——`canUseHero` 的 `isEmpty() || contains`
虽含短路判断，但完全基于自身列表、无副作用，故保留。实测 `canUseHero` 全库零调用点，
按 D6 不迁移、不删除（其 Javadoc 标注对齐 C++ `CSSBattle::IfCanSelectHero`，属 C++ 对齐
占位），登记到批次 2 核实调用点后再定处置。

### D2 · 第 1 批试点定稿：`BattleUserInfo` 战绩组

迁移 `addKill` / `addDeath` / `addAssist` / `addDestroyBuilding` / `addLastHit` 5 个方法。
选它的理由是实测的装配契合度，而非工作量最小：

- 生产调用点仅 5 处：`BattleUnitEventBridgeService`（4 处）与 `BattleSession:1474`（1 处）
- 承接 service **已存在且职责匹配**：`BattleUnitEventBridgeService` 的类级 Javadoc 明确写着
  「`BattleUserInfo` 的血量/存活/击杀/死亡统计回写」，且已 `implements InBattleService`
- `BattleSession` 已持有 `unitEventBridgeService` 字段，无需新增注入或改构造链，A1 只做
  facade 单行委托
- 迁完后 `BattleUserInfo` 只剩 getter/setter，可**完全贫血**并真实 `implements InBattlePojo`，
  本轮能闭环到四层契约
- 风险最低：5 个方法均为计数器自增，无 BUC 依赖、无消息广播、无时间逻辑

**排除控制效果组的实证**：`applyStun` / `applySilence` / `applySlow` / `applyRoot` /
`applyBlind` / `applyDisarm` 看似更内聚，但全库 `new DebuffEffect` **零命中**——唯一调用方
`effect/DebuffEffect.java` 从未被实例化，`applyDisarm` 更是零调用。按项目「不照抄 / 不留
零调用点代码」原则，该组不迁移，登记到批次 7 与死代码一并处理。见 D6。

### D3 · 承载 service 选择：优先并入，避免碎片化

贫血化不是「给每组方法建一个 service」。优先并入**已有且职责已覆盖**的 service；
确实无合适者才新建，并按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节落到
`battle/system/*Service` / `*AppService` / `battle/world/*Service`。
第 1 批并入 `BattleUnitEventBridgeService`，不新建类——它已在 Change 2 声明 service 层，
其 Javadoc 已把战绩统计列为自身职责。这样也避免引入新的注入点。

### D4 · 调用点改造范式

`BattleUserInfo` 保留 `getKills` / `setKills` 等访问器；service 新增
`recordKill(BattleUserInfo stats)` / `recordDeath` / `recordAssist` / `recordDestroyBuilding` /
`recordLastHit`，内部做 `stats.setKills(stats.getKills() + 1)` 等等价变更。调用方改调 service：
- `BattleUnitEventBridgeService` 内部 4 处改调自身新方法
- `BattleSession:1474` 改用已有 `unitEventBridgeService` 字段委托，保持 `hero.setAssistCount(...)`
  联动与其它分支不变

**同名方法陷阱**：`addKill(GameUnit)` 属 `GameUnit`、`addAssist()` 亦属 `Hero`，与
`BattleUserInfo` 的同名方法无关。改调用点时按变量静态类型精确匹配，`GameUnitTest` /
`HeroTest` 中的 `addAssist()` / `addKill(...)` 不动。

### D5 · 契约声明时机

只有**完全贫血**的类才 `implements InBattlePojo`；`GameUnit` / `Hero` / `NPC` 在批次 3-7
迁完前不得声明，否则与 `InBattlePojo` 的「SHALL 不承载业务逻辑」语义冲突。
`BattleUserInfo` 在本批完成后即补声明，并纳入 `BattleLayerContractTest` 的
`POJO_CLASSES` 清单，由依赖单向断言校验它不引用 controller / service 层类型。

### D6 · 死代码处理

迁移前先全库核实调用点。零调用项（`applyDisarm`、`DebuffEffect` 整体）登记到批次 7，
按「不留零调用代码」处理；本轮不迁移、不改写、不假装覆盖。

### D7 · 注入范式：调用方经本场战斗对象图取得 service

批次 3 的实测前置障碍是**调用方如何拿到承载 service**：19 个方法的生产调用点分散在
15 个类（`DamageEffect` / `HealEffect` / `PassiveEffectRelive` / `RobotXxxCondition` /
`BuffInstance` 等），多数由工厂 `new` 出来、不在 Dagger / Spring 图里，无法直接构造注入。

定稿范式（不新建进程级单例、不引入 static 反查、不改 `BattleUnitContext` 的 extends 列表）：

- `GameUnit.getSession()` 返回 `BattleUnitContext`（聚合契约，`BattleSession` 唯一实现），
  它已 `extends BattleLifecycleAccess`——**复用这个既有窄接口**，不新增第 10 个窄接口
- `BattleLifecycleAccess` 按能力域新增方法（如 `beginReliving(GameUnit, long)`），
  `BattleSession` 实现为**单行委托**到本场持有的 `BattleUnitCombatService`，符合 A1
- 承载 service 无状态时由 `BattleSession` 直接持有（每场一份，非全局单例，符合 A2）；
  实测 3a 的伤害链所需依赖（`notifyXxx` / `getSession()` / `die`）都能从 `unit` 自身取得，
  service 仍无状态、无需 `BattleAssembler` 装配（见 D9）；确实出现有状态依赖时再启用
  `BattleAssembler` 装配路径
- 调用方统一走 `unit.getSession().<能力方法>(unit, ...)`，依赖由**本场战斗对象图**提供

**为什么不新建窄接口**：`BattleUnitContextContractTest` 用反射比对 9 个能力域窄接口与
3 个父契约的方法签名；往既有 `BattleLifecycleAccess` 加方法，聚合契约经 `extends`
自动覆盖，9 接口清单与三条结构断言均无需改动，改动面最小且符合 ISP（复活计时本就是
生命周期能力）。

### D8 · 批次 3 实测约束与子批拆分

开启批次 3 时实测（`grep` 全库、未切片）发现 design 初稿低估了耦合度：

| 约束 | 实测 |
|---|---|
| 调用点 | 19 方法共 **103 处**（生产 20 处分散 15 类、测试 80+ 处），非初稿估计的少量 |
| 多态 | `Hero.die(GameUnit)` override 且调 `super.die(killer)` + `resetKillStreak()`；`checkDeadState()` 是 `protected abstract`，`Hero` / `NPC` 各自实现 |
| 依赖 | `takeFinalDamageWithPassive`（138 行）用 `getSession()`；5 个 `notifyXxx` 是 `GameUnit` 私有监听器转发 |
| 内部耦合 | `Hero.checkDeadState()` 直接调 `beginReliving(...)`；`takeFinalDamage` → `die` → `notifyDead` 形成内部链 |
| 运行态 | `sumDamageTakenForRobotAi` / `clearRecentDamageTakenRecords` 触及 4 个私有数组 + `hurtRecordLock` + `hurtRecordPos`，单独迁移会破坏封装 |
| 空 session | `GameUnit` 明确允许 `getSession()` 为 null（测试直接 `new` 单位），`BattleSessions.create()` 才注入真实 session |

据此把批次 3 拆成 3 个子批，**3c 先做不触碰 BUC / 多态 / 内部数组、且被 POJO 内部
调用链牵连最小的一组**，用来验证 D7 注入范式：

| 子批 | 范围 | 承接 | 本轮 |
|---|---|---|---|
| 3a | 伤害计算链：`takeDamage`×2、`takeFinalDamage`×2、`takeFinalDamageWithPassive`×3、`heal`（8） | `BattleUnitCombatService`，经 `BattleCombatAccess` 暴露（渐进委托缝，见 D9） | 已完成 |
| 3b | 死亡复活多态链：`die`×2、`revive`、`reviveTo`、`checkDeadState` 及 `Hero` / `NPC` 实现（6） | 同 service，`instanceof` 复现多态（见 D10） | **是（本轮）** |
| 3c | 复活状态计时：`beginReliving`、`endReliving`（2） | 同 service（无状态），经 `BattleLifecycleAccess` 暴露 | 已完成 |

`sumDamageTakenForRobotAi` 按 D1 判为基于自身字段的**只读值查询**，与
`getRecentHeroAttackerObjGuidsForRobotAi` 一并保留在 pojo，不计入迁移；
`clearRecentDamageTakenRecords` 因触及内部数组，与伤害记录写入链一并归 3a 处理。
design 初稿「伤害 / 死亡组 19 个」的计数按此修正为**待迁 16 个**。

### D9 · 批次 3a：渐进委托缝与 getter 副作用核查

**范围**：`takeDamage`×2、`takeFinalDamage`×2、`takeFinalDamageWithPassive`×3、`heal`
共 8 个方法，约 270 行逻辑；调用点 50 处、分布 17 个文件（生产 8 / 测试 42）。

**决策：渐进委托缝（逻辑全外移，调用点零改动）**。一次删除 8 个方法并改写 50 个调用点
会同时触及多个 standalone 单测（单位无 `getSession()`），改动面与回归风险不可控。因此：

- 新建 `battle/world/BattleCombatAccess`（第 10 个能力域窄接口），`BattleUnitContext`
  增加 extends；`BattleSession` 实现 8 个**单行委托**到 `BattleUnitCombatService`（A1）
- `BattleUnitCombatService implements BattleCombatAccess`，承接 8 个方法的完整实现；
  方法体与迁移前 GameUnit 逐句对齐，仅把隐式 `this` 换成显式 `unit`
- `GameUnit` 保留 8 个同名方法，但**只做一行参数转发**（`combatAccess().xxx(this, ...)`），
  不含任何计算、分支或状态变更；至此 GameUnit 已无伤害计算逻辑
- **委托缝是过渡态**：8 个转发方法与 50 个调用点的直接改造留到 3b（死亡复活链）完成后
  统一收口删除，见 tasks 新增的收口任务
- 依赖侧按 D7 走本场对象图；实测本组所需依赖（`notifyXxx` / `getSession()` / `die`）
  均可从 `unit` 自身取得，service **仍无状态**，无需 `BattleAssembler` 装配，D7 中
  「有状态 service 由 assembler 注入」的预留留到确实需要时再启用

**standalone 兼容缝**：`GameUnit` 明确允许 `getSession()` 为 null（仅单测直接 `new` 单位）。
为不改动 5 个依赖此形态的测试文件，`GameUnit` 增加 `combatAccess()`：有 session 时返回
`BattleUnitContext`，否则回退到本场持有的无状态 `standaloneCombat` 实例
（`BattleUnitCombatService`）。该字段是过渡兼容，与委托缝在 3b 收口时一并移除。

**实现中发现的语义陷阱（必须记录）**：`GameUnit.getShieldValue()` 并非纯访问器，它会调用
`updateShieldState(System.currentTimeMillis())` 按**真实系统时间**刷新护盾过期。原实现直接
读私有字段 `shieldValue`、只按传入的战斗时间调用 `updateShieldState(now)`；若 service 直接
替换为 `getShieldValue()`，用历史时间戳（如 `1000`）设置的护盾会被立即判过期，导致
`LifeStealEffectTest` 护盾全吸收场景错误地产生吸血。修法：新增纯访问器
`getShieldValueRaw()`，service 全程只用它。**后续批次迁移前 SHALL 先核查每个 getter 是否
带副作用**，不能假定 `getXxx()` 等价于字段读取。

### D10 · 批次 3b 与 5.2d：多态复现与委托缝收口

**3b 迁移**：`die`×2、`revive`、`reviveTo`、`checkDeadState` 及 Hero / NPC 的差异化实现
全部外移到 `BattleUnitCombatService`（约 200 行），`BattleCombatAccess` 新增 5 个能力方法。
多态按 D8 预留的 `instanceof` 方案复现，不再依赖继承模板方法：

- `Hero.die(GameUnit)` override 删除；service 的 `die(unit, killer)` 在末尾
  `if (unit instanceof Hero hero) hero.resetKillStreak()`，与 `super.die(killer) + resetKillStreak()`
  行为一致（含无参 `die()` 经虚方法命中 override 的旧路径）
- `GameUnit.checkDeadState()` 从 `protected abstract` 改为 service 内按类型分发：
  `Hero` 走死亡计时 / `beginReliving` / `rebornHero`，`NPC` 走 `die() + onDeath()`，
  其余 `GameUnit`（仅单测桩类）走通用「HP<=0 → die」分支
- `Hero` / `NPC` 的 `checkDeadState()` override 删除；41 个测试内部类的空 override 桩
  批量移除（39 个纯空实现 + 2 个含 `die()` 逻辑，由上面的通用分支承接）
- `NPC.onDeath()` 由 protected 改 public 供 service 调用；对应测试 override 同步改 public
- `GameUnit` 补 `setLastMpChangeReason`，`notifyDead` / `notifyRevived` 转 public；
  其余所需访问器经复用既有 `setStunned(boolean, long)` 等 setter 满足

**5.2d 收口（D9 过渡缝已闭合）**：

- 删除 `GameUnit` 的全部 **13 个**业务 / 委托方法（3a 的 8 个 + 3b 的 4 个 +
  `checkDeadState`），并删除 `standaloneCombat` 字段与私有 `combatAccess()` helper
- **92 个调用点**统一改为 `unit.getCombatAccess().<能力方法>(unit, ...)`；service 内部
  2 处 `unit.die(attacker)` 改为调用自身 `die(unit, attacker)`
- `getCombatAccess()` 是 **public 纯访问器**（不含任何计算 / 分支逻辑）：有 session 时返回
  本场 `BattleUnitContext`（即 `BattleCombatAccess`），standalone 单位返回新建的无状态
  `BattleUnitCombatService` 实例。无字段缓存、无全局单例、无 static 反查
- 至此 `GameUnit` 只剩字段、构造器、访问器与只读值查询，**不含任何业务方法**；
  D9 的委托缝与兼容缝均已闭合
- 改写后 8 条测试行超过 120 字符，按「断在 `, ` 之后、续行 +4」折行修复，
  checkstyle 回到 12 条存量违规、零新增

**与 D9 的关系**：D9 的"过渡态"承诺已兑现——转发方法与 `standaloneCombat` 字段均已删除；
保留的 `getCombatAccess()` 是访问器而非委托方法，不承载业务逻辑。

### D11 · 批次 4：生命 / 法力 / 护盾组迁移

**范围**：`clearShield`、`applyShield`、`restoreHealth`×2、`consumeHealth`、`restoreMana`
共 6 个方法，约 110 行逻辑；调用点 24 处（生产 9 / 测试 15）。

- 6 个方法实现整体迁入 `BattleUnitCombatService`，`BattleCombatAccess` 新增 6 个能力方法，
  `BattleSession` 增加 6 个单行委托（A1）；方法体与迁移前逐句对齐，隐式 `this` 换显式 `unit`
- `GameUnit` 删除 6 个方法，补 3 个纯访问器（`getShieldExpireTimeMillis`、
  `setLastManaConsumeTimeMillis`、`setManaRecoverAccumulator`）并把
  `notifyManaRestored` 转 public
- **`updateShieldState` 保留为 public 状态刷新原语**：它被 `getShieldValue()` /
  `hasShield()` 两个只读查询与 service 的伤害链共用，迁移会迫使 getter 反向调用 service。
  它是「按传入时间刷新自身两个字段」的状态原语、无跨对象协作，按 D1 归入访问器一类，
  登记为本组边界个案
- `onHeartBeat` 的自然恢复逻辑有 2 处 bare 调用（`restoreHealth` / `restoreMana`），
  改走 `getCombatAccess()`；service 内部 3 处 `unit.clearShield()` 改为调用自身
  `clearShield(unit)`，`consumeHealth` 的 `getCombatAccess().die(this)` 改为 `die(unit)`
- 24 个调用点统一改走 `unit.getCombatAccess()`；`SkillManagerTest` 原先
  `verify(mockOwner).restoreMana(-50)` 因方法已从 `GameUnit` 删除，改为 stub
  `getCombatAccess()` 返回 `BattleCombatAccess` mock 并 verify 该 mock 的
  `restoreMana(mockOwner, -50)`（同时 stub `consumeHealth` 返回 true 保持施法路径）
- **护盾 getter 副作用仍按 D9 处理**：service 全程只用 `getShieldValueRaw()`，
  不碰 `getShieldValue()` 的系统时间刷新

### D12 · 批次 5 拆分与 5a 实施

**实测规模**：移动组 12 个 public 方法约 380 行 + private `updateMove`（222 行）+
7 个 private helper（`tryTurnDirForBlocked` / `repathToMoveTarget` /
`adjustMoveByStaticCollision` / `isDynamicBlockedAt` / `findNearestFreeCell` /
`isStaticBlockedAt` / `notifyMoved`，约 300 行），共享约 20 个私有字段（14 个连访问器都
没有），调用点 100+ 处，且方法之间互相紧耦。整体约 900 行逻辑，规模是前几批的 3-4 倍。

**决策：拆 5a / 5b**（经用户确认）：

| 子批 | 范围 | 本轮 |
|---|---|---|
| 5a | `stopMove`×2、`teleportTo`、`markPathFindFailed`（4 个独立入口） | 已完成 |
| 5b | 起步链 8 个（`startMove` / `moveToPosition` / `moveToPositionWithPath` / `startForceMove`×3 / `tryStartForceMove`）+ `updateMove` + 11 个 helper + `UnitMovementState` 值对象 | **是（本轮）** |

**实施调整（相对拆分方案）**：原计划 5a 先抽 `UnitMovementState` 值对象承接 20 个字段，
实测后**调整到 5b 与整体迁移一次完成**，理由：

- 抽值对象需把 GameUnit 里约 900 行移动代码的字段引用全改一遍，其中 `speed` 既是字段
  又是 `startMove(...)` 的方法参数，机械替换易误改
- 这些代码在 5b 要整体搬进 service，5a 先改一遍、5b 再搬一遍等于两次改动，不经济且
  放大回归风险
- 5a 改为补 **16 个纯访问器**（`getMoveMode` / `setMovePath` 等）+ 迁 4 个独立入口，
  保持 GameUnit 其余移动代码零改动

**5a 落地**：

- 新建 `battle/move/BattleUnitMovementService`（`implements InBattleService,
  BattleMovementAccess`）与 `battle/world/BattleMovementAccess`（第 11 个能力域窄接口），
  `BattleUnitContext` 增加 extends，`BattleUnitContextContractTest` 的
  `CAPABILITY_INTERFACES` 10 → 11
- `BattleSession` 增加 4 个单行委托与 `movementService` 字段（A1）
- `GameUnit` 删除 4 个方法，补 16 个纯访问器；`MoveMode` 由 private 枚举转 public
  （service 需按类型判断 FORCE 语义），`notifyMoved()` 转 public；
  新增 `getMovementAccess()` 纯访问器（与 `getCombatAccess()` 同构）
- 调用点：GameUnit 内部 15 处 bare `stopMove(...)`、`BattleUnitCombatService` 内 3 处、
  外部 18 处统一改走 `unit.getMovementAccess()`
- **Mockito 适配**：11 处 `verify(unit).stopMove(...)` / `markPathFindFailed(...)` 改为
  stub `getMovementAccess()` 返回 `BattleMovementAccess` mock 并 verify 该 mock；
  其中 `markPathFindFailed(eq(unit), anyLong())` 需全用 matcher 避免
  `InvalidUseOfMatchers`
- 5b 开工时 SHALL 一并抽出 `UnitMovementState` 值对象，把 20 个字段从 GameUnit 下沉，
  并把 16 个临时访问器收敛为 `getMovement()` 上的状态访问

### D13 · 批次 5b：移动状态机整体迁出

**范围**：`UnitMovementState` 值对象（21 个字段）+ 起步链 8 个方法 +
private `updateMove`（222 行）+ 11 个 private helper
（7 个寻路 / 碰撞 helper + 4 个 map 边界 helper），约 800 行逻辑；23 处调用点、
8 处 Mockito verify、1 处反射测试。

**值对象**：`battle/model/UnitMovementState.java` 承接 21 个移动字段（含
`lastRepathAttemptTimeMillis`，生成时发现的漏网字段）与 3 个常量
（`PATHFIND_FAIL_THROTTLE_MS` / `PATH_WAYPOINT_REACH_DIST2`），字段为 public 且无行为，
便于 service 逐句对齐迁移前的字段读写语义。`GameUnit` 持有
`private final UnitMovementState movement` 并暴露 `getMovement()` 纯访问器；
5a 的 16 个临时访问器**保留签名、后端收敛**为 `movement.<F>` 读写，调用方零改动。

**生成式迁移**：移动方法体由脚本从 GameUnit 提取后转换，规则：

- 逐方法收集参数名，bare 字段引用跳过与参数同名的 `speed` / `navMap`
- 字符串字面量与注释行不参与替换，避免误改日志模板
- `this.<F>` / bare `<F>` → `state.<F>`（`state = unit.getMovement()`）
- `alive` / `dead` → `unit.isAlive()` / `unit.isDead()`；`this` → `unit`
- GameUnit 方法 → `unit.xxx()`；helper 自调用 → `helper(unit, ...)`；
  5a 遗留的 `getMovementAccess().stopMove(this, ...)` 折叠为 `stopMove(unit, ...)`
- 漏改的 bare 引用会直接编译失败，不会静默产生语义偏差，故以编译 + 1085 用例兜底

**静态设施一并迁出**：`A_STAR` / `A_STAR_OPTIONS` / `createAStarOptions()` /
`REPATH_THROTTLE_MS` / `DYNAMIC_BLOCK_NEAR_RANGE` 从 GameUnit 移入 service，
`ImpactType` / `DEFAULT_UNIT_RADIUS` 以 `GameUnit.` 限定引用。

**接线**：`BattleMovementAccess` 补齐 8 个起步方法与 `updateMove`；`BattleSession`
增加 9 个单行委托；`GameUnit.onHeartBeat` 改走 `getMovementAccess().updateMove(this, ...)`；
`NPC` 的 bare `moveToPositionWithPath` 与 23 处调用点改走窄接口；8 处 Mockito verify
迁到 `BattleMovementAccess` mock，`GameUnitMoveBoundaryTest` 的反射调用改为直接走窄接口。

**格式收口**：删字段后残留的孤立 Javadoc 与连续空行清理、12 条改写后超长行折行，
checkstyle 从 37 条（25 条本轮新增）回到 12 条存量，零新增 WARN。

**结果**：`GameUnit` 不再有任何移动业务方法，只剩字段、构造器、访问器与只读值查询；
`BattleUnitMovementService` 承载完整移动状态机（951 行）。

### D14 · 批次 6：属性修正迁移与死代码清理

**实测分流**（迁移前全库核实，未切片）：

| 组 | 方法 | 调用点 | 处置 |
|---|---|---|---|
| 属性修正 | `modifyAttribute` + 12 个 `add/multiplyXxx` | `modifyAttribute` 29 处、其余各 2–4 处（BuffEffect / GoodsUseSystem / BattleSpecialActionAppService / BattleGoodsRuleService） | 迁移 |
| 属性修正 | `addCooldownReducePermille` | 0 | 删除 |
| 控制效果 | `applyStun` / `applySilence` / `applySlow` / `applyRoot` / `applyBlind` / `applyDisarm` | 各 1 处，且**唯一调用方** `effect/DebuffEffect.java` 类本身零引用 | 删除方法与该类 |
| 视野计数器 | `addSightInvisibleCounter` / `addSightRevealCounter` | 0 | 删除方法，字段 / setter / 只读查询保留 |

**用户确认**：本轮把 D6 登记到批次 7 的死代码清理提前到批次 6 一并完成（AskUserQuestion 选项「本轮一并清理」）。删除 `DebuffEffect.java` 前二次核实：类名只在自身文件出现，
`BuffInstance` 里的 `isDebuffEffect()` / `applyDebuffEffect()` 是 `EffectConfig` 方法与
`BuffInstance` 私有方法，与该类无关；`BattleEffectFactory` 委托 `SkillEffectFactory`，
不创建 `DebuffEffect`。控制效果字段仍被 `isStunned()` 等只读查询与 `updateControlStates()`
使用，故**只删方法不删字段**；视野计数器字段仍被 `isSightInvisible()` / `isSightReveal()`
使用，同样只删方法。

**迁移落点**：13 个活方法并入既有 `BattleUnitCombatService` 与 `BattleCombatAccess`
（不新增窄接口），`BattleSession` 增加 13 个单行委托。所有 20 个属性字段在 GameUnit
均已有 getter / setter，service 逐句对齐原实现（含 `modifyAttribute` 的 19 个 case、
`case SPEED` 改走 `getSpeed/setSpeed`、`MAX_HEALTH` / `MAX_MANA` 的钳位与
`currentHealth` 联动，`GOLD` 占位 warn 保留）；`addAttackSpeed` / `multiplyAttackSpeed`
仍经 `unit.setAttackSpeed(...)`，其内部的 `notifyAttackSpeedChanged` 通知链不变。

**实施陷阱（记录）**：`attribute/HeroAttribute` 是 `attribute` 包下的独立测试辅助类，
不是 `GameUnit` 子类，批量调用点脚本误把 `HeroAttributeTest` 的 7 处
`heroAttribute.modifyAttribute(...)` 改成 `getCombatAccess()` 形式导致编译失败，已回退。
后续批次改写前 SHALL 先核对 receiver 的静态类型，避免同名方法误伤。

**结果**：57 处调用点改走 `getCombatAccess()`；13 条改写后超长行折行，checkstyle 从
25 条（13 条新增）回到 12 条存量。`GameUnit` 的属性修正 / 控制效果 / 视野计数器业务方法
清零，只剩字段、访问器、只读查询与 `heartBeat` / 生命周期方法（留批次 7）。

### D15 · 批次 7 拆分与 7a 实施（`GameUnit` 剩余业务逻辑清零）

**实测与拆分**：开启批次 7 时实测剩余约 48 个业务方法、518 个同名调用点，且
`initialize` / `destroy` / `onHeartBeat` 在 `GameObject` / `GameUnit` / `Hero` / `NPC`
四级类上形成生命周期 override 链；一次迁移回归风险不可控。经用户确认把批次 7 拆为
7a / 7b，本轮只做 7a：

| 子批 | 范围 | 本轮 |
|---|---|---|
| 7a | `GameUnit` 侧剩余 9 个业务方法（CP / 击杀 / 通知 / 自然恢复 / `heartBeat` / `updateControlStates`）+ 8 个纯访问器 | **是（本轮）** |
| 7b | `Hero`（30）+ `NPC`（10）+ `GameObject`（5）差异化方法、生命周期 override 链按类型分发、批次 2 `BattleInfo`、4 个继承体系类补 `InBattlePojo` 声明与契约测试扩充 | 否 |

**7a 范围（9 个方法）**：`changePersonalCp` / `changeTeamCp`（CP 变更）、
`addKill` / `recordKillIfNeeded`（击杀链）、`notifyAttackSpeedChanged`（攻速通知）、
`recoverHealth` / `recoverMana`（`onHeartBeat` 内自然恢复）、`heartBeat`（buff 心跳 +
护盾刷新 + 控制状态刷新）、`updateControlStates`（私有 helper，随 `heartBeat` 迁入）。

**落点**：全部并入既有 `BattleUnitCombatService`（已声明 `InBattleService` 与
`BattleCombatAccess`），不新建类、不新增窄接口；`BattleCombatAccess` 新增 8 个能力方法
（9 个删除方法里 `updateControlStates` 是 service 私有 helper，不需暴露），`BattleSession`
增 8 个单行委托（A1）。`BattleUnitContext` 的 extends 与 `BattleUnitContextContractTest`
的 **11 接口清单不变**——7a 只往既有 `BattleCombatAccess` 加方法，符合 D7「复用既有窄接口」。

**`GameUnit` 侧**：删除 9 个业务方法；`notifyKillAchieved` 由 private 转 public 供 service
调用；补 8 个纯访问器（`getStunEndTime` / `getSilenceEndTime` / `getRootEndTime` /
`getBlindEndTime` / `getHealthRecoverAccumulator` / `getLastDamageTakenTimeMillis` /
`getManaRecoverAccumulator` / `getLastManaConsumeTimeMillis`），供 service 逐句对齐原字段
读写。沿用 D9 教训：service 只经这些纯访问器取值，不触碰带系统时间副作用的
`getShieldValue()`；`heartBeat` 里的 `unit.updateShieldState(currentTime)` 仍是 D11 登记的
状态刷新原语，由 service 直接调用。

**调用点**：

- `BattleUnitTickSystem` 的 `unit.heartBeat(now, delta)` 改走
  `unit.getCombatAccess().heartBeat(unit, now, (int) delta)`
- `GameUnit.onHeartBeat` 内 2 处 bare `recoverHealth` / `recoverMana`、`setAttackSpeed` 内
  1 处 `notifyAttackSpeedChanged` 改走 `getCombatAccess()`
- 生产调用点：`Skill:1308`、`PassiveSkillInstance:225`（CP 消耗）、
  `BattleSpecialActionAppService:60`、`BattleGoodsRuleService:192/193/207/208`（CP 判定与返还）
  与 `GameUnitTest:355`（`addKill`）改走 `getCombatAccess()`
- **同名方法边界**：全库 grep 核实 `SkillManager` / `Skill` / `AIController` /
  `BuffManager` 各自的 `heartBeat` 属其它对象，与 `GameUnit.heartBeat` 无关，不在改写范围
  （D14 的「核对 receiver 静态类型」教训同样适用）

**结果**：`GameUnit` 至此只剩字段、构造器、访问器、只读值查询与生命周期钩子
（`onHeartBeat` / `initialize` / `destroy`，留 7b 处理）；`BattleUnitCombatService` 承载全部
combat 侧逻辑。按 D5，7a 不触及继承体系差异化方法、也**不提前声明 `InBattlePojo`**——
未贫血完成的 4 个类留到 7b 完成后统一补声明并纳入 `BattleLayerContractTest`。

### D16 · 批次 7b-1：生命周期 override 链迁移

**实测（全库 grep，未切片）**：

| 项 | 实测 |
|---|---|
| 方法定义 | **12 个**：`GameObject` 3 个 abstract（:215/:220/:228）+ `GameUnit` / `Hero` / `NPC` 各 3 个 override |
| 生产调用点 | 3 处：`BattleUnitTickSystem:115`（`onHeartBeat`）、`UnitRegistry:134`（`initialize`，try/catch 内）、`BattleWorldLifecycleService:135`（`destroy`，try/catch 内） |
| 测试调用点 | 真实单位 `initialize()` / `onHeartBeat()` **232 处**（45 个文件）；`doNothing().when(x).initialize()` 冗余 Mockito stub **44 行**（11 个文件） |
| 同名不误改 | `BehaviorTree` / `NPCBehavior` / `SelectorNode` / `SequenceNode` / `RobotAiConfigManager` / `RobotHeroBehaviorTreeFactory` / `PerformanceConfig` 的 `initialize()` / `destroy()`、`PassiveSkillInstance` / `PassiveSkillManager` 的 `onHeartBeat`、`SightSystem.destroy()`、`GameObjectTest.TestGameObject` 测试桩 |
| 测试内部类 override | `GameUnitMovementStabilityTest.DummyUnit` 的 `initialize` / `destroy` 空壳、`NPCTest.TestNPC` 的 `onHeartBeat`（标记 `aiProcessed`） |
| 只读访问器 | `Hero` 用 Lombok `@Data`，`getUserId()` / `getNickname()` / `isOffline()` 等由注解生成，service 无需补 getter |

**用户确认与再拆分**：批次 7 拆 7a / 7b 后，7b 实测仍过大（约 45 个非白名单方法、生命周期链
跨 4 类且测试调用点 200+），经 AskUserQuestion 拆为 **7b-1 / 7b-2 / 7b-3**，本轮做 7b-1。

**落点决策（相对选项措辞的调整，需记录）**：3 个能力方法加到 **`BattleCombatAccess`**
而非 `BattleLifecycleAccess`：

- `BattleLifecycleAccess` 的 7 个 battle 级方法（`rebornHero` / `getFinishRules` /
  `requestBattleFinish` / `addHeroAssist` / `setBattleRushDelayMillis` /
  `registerCommonWildMonsterSpawnPoint` / `setCommonWildMonsterLevelDelay`）只有
  `BattleSession` 能实现，**无 standalone fallback**；而 100+ 测试直接 `new` 单位调生命周期
  方法，`getSession()` 为 null
- `BattleCombatAccess` 已由无状态 `BattleUnitCombatService implements`，
  `GameUnit.getCombatAccess()` 已有「无 session 时 `new BattleUnitCombatService()`」fallback
  （7a 定稿），**零新增窄接口 / 访问器 / service 类**，`BattleUnitContext` extends 与
  `BattleUnitContextContractTest` 的 11 接口清单不变
- 生命周期逻辑（恢复 / 移动 / 死亡检查 / buff 心跳 / AI）本就大量经 `getCombatAccess()` /
  `getMovementAccess()` 访问，与 combat service 内聚
- 核心约束全部满足：不新增第 12 个窄接口、service 按类型分发、删 override、改调用点

**service 按类型分发（D10 instanceof 模式）**：

- `initialize(GameUnit)`：GameUnit 基础（日志 + `setAlive` / `setDead` / `setCurrentHealth` /
  `setCurrentMana` + `activate()`）+ `Hero` / `NPC` 差异化日志；原 `super.initialize()` 顺序由
  service 内基础逻辑在前复现
- `destroy(GameUnit)`：`Hero` / `NPC` 日志在前 + GameUnit 基础（日志 + 状态 +
  `getListeners().clear()` + `deactivate()`），复现原「子类日志 → super.destroy()」顺序
- `onHeartBeat(GameUnit, long, long)`：`Hero` 分支 `!isAlive() || isOffline()` →
  `checkDeadState` + return，否则通用；`NPC` 分支 `!isAlive()` → return，否则通用 +
  `AIController.heartBeat`（含 try/catch 与 `tickSpan` 钳位）；`heartbeatCommon` 复现
  GameUnit 的恢复 / 移动 / 死亡检查
- 原 `!isAlive() || !alive` 中 `GameUnit.isAlive()` 即 `return alive`，两者等价，
  简化为 `!unit.isAlive()`

**调用点收口（不留委托缝）**：生产 3 处与测试 232 处改走 `unit.getCombatAccess().xxx(unit, ...)`；
批量脚本跳过注释 / `@DisplayName` / 方法定义行，排除 11 个非单位 receiver，事后补改误排除的
`child`（`SightChildUnitFollowParentTest` 的 `TestGameUnit`）与 `ai`（`GameUnitTest` 的
`TestGameUnit`）。删除 44 行冗余 Mockito stub 与 10 个文件不再使用的 `doNothing` 静态 import；
删除 3 个测试内部类 override，`NPCTest.testAIProcessing` 改为
`verify(mockAIController, times(1)).heartBeat(anyLong(), anyInt())`（service 的 NPC 分支直接
触发 AI 心跳，语义等价）。`GameObjectTest.TestGameObject` 的 3 个方法保留为测试桩
（去掉 `@Override`），`gameObject` 静态类型是 `TestGameObject`，调用点零改动。

**`UnitRegistry.registerUnit` 判空（已知取舍）**：本轮把 `unit.initialize()` 改为
`unit.getCombatAccess().initialize(unit)` 后，Mockito mock 单位的 `getCombatAccess()` 返回
null → NPE 被既有 try/catch 吞掉并打 `registerUnit initialize failed` error 日志（测试仍全绿）。
为恢复「原 `initialize()` 对占位单位 no-op」的等价行为，注册入口对 `getCombatAccess()` 判空后
跳过初始化；真实单位该值恒非 null（standalone 也回退无状态 service），生产零影响，
改动后该 error 日志 0 条。

**结果**：`GameObject` 不再有 abstract 生命周期方法，`GameUnit` / `Hero` / `NPC` 无生命周期
override；4 个类距 `InBattlePojo` 声明仅剩 7b-2 / 7b-3 的差异化方法与 `activate` / `deactivate` /
`ifCanImpact` / `updateShieldState` / `notifyXxx` 等非白名单方法。按 D5，本轮**不提前声明**
`InBattlePojo`。

### D17 · 批次 7b-2a：契约判定口径对齐与死代码清理

**实测（全库 grep，未切片）**：7b-1 后 `GameObject` / `GameUnit` / `Hero` / `NPC` / `BattleInfo`
共 **58 个非白名单方法**。`BattleLayerContractTest.pojoClassesHaveNoBusinessMethods()` 用
`getDeclaredMethods()`，**private helper 也命中**，故 `sanitizeOffset` / `normalizeXxx` 等同样计入：

| 分类 | 数量 | 说明 |
|---|---|---|
| LIVE（生产有调用） | 45 | 含约 18 个 D1 允许保留的原语 / 只读值查询 / 纯值计算 helper，约 27 个真业务方法 |
| TEST-ONLY（仅测试调用） | 11 | 见下 |
| DEAD（全库零调用） | 2 | `Hero.snapshotGoodsPassiveUniqueIds`、`BattleInfo.removeBattleUser` |

补充核实：`GameUnit.removeListener` 的 3 处 `.removeListener(` 全属 `MoveManagerTest` 的
`MoveManager.removeListener`（同名误计），`GameUnit` 版本**全库零调用** → 与上述 2 项合计
**3 个真死代码**。TEST-ONLY 修正后为 **10 个**（8 个 Hero + 2 个 NPC）。

**用户确认**：7b-2 实测规模仍大（约 30 个生产活业务方法、调用点数百处），经 AskUserQuestion
拆为 **7b-2a / 7b-2b**，本轮做 7b-2a，不触碰生产活业务方法。

**判定口径冲突与对齐**：`isAccessorOrValueQuery` 原本只认 `get` / `set` / `is` / `has` /
`can` / `equals` / `hashCode` / `toString` 前缀，与 D1（允许状态刷新原语、事件通知原语、
只读值查询、纯值计算）不一致——4 个类若纳入 `POJO_CLASSES` 会被误判。定稿：

- 新增 `D1_ALLOWED_METHODS`（`Map<Class<?>, Set<String>>`），**按类显式登记 18 个** D1 允许的
  原语，每项附 D1 / D8 / D11 依据注释：
  - `GameUnit` 15 个：4 个 private static 纯值计算（`sanitizeOffset` / `applyPositionOffset` /
    `classifyHurtSourceType` / `normalizePermille`）、2 个只读值查询（`ifCanImpact` /
    `sumDamageTakenForRobotAi`，D1/D8）、`updateShieldState`（D11 状态刷新原语）、
    `addListener`（监听器集合 add 原语）、7 个 `notifyXxx`（事件通知原语，单行监听器转发）
  - `Hero` 3 个：`normalizeGoodsSpecialFlag` / `normalizeGoodsCount` / `normalizeFuryState`
    （private 纯值计算）
- `isAccessorOrValueQuery` 改为「显式登记 OR 前缀白名单」；**未登记方法仍按前缀判定**，
  故新增业务方法若未先迁移依旧被拦下，名单 SHALL NOT 用于放行控制流 / 跨对象协作 /
  时间 / IO / 状态变更方法
- 新增第 12 个用例 `d1AllowedMethodsAreDeclaredAndNonRedundant()`：断言每个登记项在对应类
  确有声明（防拼写失效）、且不被前缀白名单覆盖（防登记冗余）

**死代码清理**：删除 `Hero.snapshotGoodsPassiveUniqueIds`、`BattleInfo.removeBattleUser`、
`GameUnit.removeListener` 3 个零调用方法；顺手清理 `GameUnit` 中 3b 删除 `checkDeadState()`
后遗留的孤立 Javadoc「检查死亡状态」与 `// 内部方法` 分节标题（规则 29）。

**10 个仅测试调用方法按 D6 登记、本轮不删不迁**：`Hero` 的 `gainExperience` / `gainGold` /
`spendGold` / `addKillNPC` / `addKillStreak` / `completeLoading` / `calculateBattlePower` /
`reviveHero`（8 个）、`NPC` 的 `enableAI` / `disableAI`（2 个）。实证理由：

- 生产零调用，但分布在 6 个测试文件（`HeroTest` / `NPCTest` / `BattleNotifyServiceTest` /
  `GuideBattleEventRuleTest` / `BattleServiceFinishBattleReportTest`），既有专门验证其行为
  （经验升级、金币消费、连杀、战斗力）的用例，也有构造场景的关键调用（引导战复活、
  击杀数通知、战报金币）
- 属 C++ 对齐的成长 / 经济 / 战绩 / AI 开关实现，`gainExperience` → `levelUp` 还有内部连锁；
  本轮删除会损失测试覆盖或需改写无关测试，超出「口径对齐 + 死代码清理」范围
- 按 D6「零调用项登记后按不留零调用代码处理；本轮不迁移、不改写、不假装覆盖」，登记到
  **7b-2b** 与真业务方法一并迁移到 service（届时测试改走 service 保持覆盖），
  **不提前登记进 `D1_ALLOWED_METHODS`**（它们不是 D1 原语）

**`BattleInfo.java` 行尾**：该文件在仓库中是少见的纯 LF（git 已警告 `LF will be replaced by
CRLF`）；一旦产生变更，spotless 的 `ratchetFrom` 会要求整文件转 CRLF。本轮 `spotless:apply`
将其统一为 CRLF（与其余 Java 文件一致），`git diff --numstat` 仍为 `0 7`（仅删除 7 行，
无行尾噪音）。

**结果**：契约测试 11 → **12 用例**；4 个类尚未纳入 `POJO_CLASSES`（按 D5，7b-3 贫血完成后
才声明）；change 保持活动不归档。（该状态已在 7b-3 解除，见 D18。）

### D18 · 批次 7b-2b + 7b-3：剩余业务方法迁移与变更归档

**实测与用户确认**：7b-2a 后 4 个类 + `BattleInfo` 剩 **35 个真业务方法**（LIVE 27 +
TEST-ONLY 10，扣除已登记 18 个 D1 原语与已删 3 个死代码）及 2 个 private helper。
用户明确要求「继续迁移业务方法并归档变更」，本轮一次完成 7b-2b + 7b-3。
D17 中「4 个类尚未纳入 `POJO_CLASSES`」「change 保持活动」的状态在本批解除。

**新增窄接口与 service**（不复用 `BattleCombatAccess`，避免其膨胀到 80+ 方法、违背 ISP）：

- 新建 `battle/world/BattleUnitBehaviorAccess`（第 12 个能力域窄接口，35 个方法，
  首参统一 `GameUnit unit`，Hero / NPC 专属逻辑在 service 内强转）
- 新建 `battle/system/BattleUnitBehaviorService`（`implements InBattleService,
  BattleUnitBehaviorAccess`，无状态，35 个方法 + 2 个 private helper）
- `BattleUnitContext` extends 新接口，`BattleUnitContextContractTest` 的
  `CAPABILITY_INTERFACES` 11 → 12；`BattleSession` 增 35 个单行委托（A1）
- `GameUnit` 加 `getBehaviorAccess()` 纯访问器（standalone 回退 `new BattleUnitBehaviorService()`），
  与 `getCombatAccess()` / `getMovementAccess()` 同构

**方法迁移**：GameObject 2（activate / deactivate）、GameUnit 3（受击记录读写 /
clearSkillSyncState）、Hero 24、NPC 6。`BattleInfo.addBattleUser` 按「容器 add 原语」
登记进 `D1_ALLOWED_METHODS`（与 `GameUnit.addListener` 同类），不迁移。

- 私有数组访问：`GameUnit` 补 6 组受击记录 getter、`classifyHurtSourceType` 改 public static；
  `Hero` 道具槽数组经 Lombok `@Data` 的 `getGoodsXxx()[pos]` 访问；`NPC` 加 `setHasAI`
  与只读查询 `getNpcTypeConfig()`（替代原 private `resolveNpcTypeConfig`）
- 静态常量经 `Hero.GOODS_XXX` / `Hero.FURY_XXX` 限定引用
- **避免递归**：`setHoldNpcState(false, ...)` 内联清空字段（原调 `clearHoldNpcState()`，
  若走 service 会反向调 setter 成环）；`setGoodsSlot` 的空槽清理改走
  `getBehaviorAccess().clearGoodsSlot(this, pos)`

**调用点改写**：生产 + 测试共 **132 行**改走 `unit.getBehaviorAccess().xxx(unit, ...)`；
脚本跳过注释 / `@DisplayName` / 方法定义行，排除 4 个同名 receiver
（`battleService.selectHero`、`moveManager.removeListener`、`super.onDeath`、
`GameObjectTest` 测试桩）。逐项修正：

- 4 处「receiver 为方法调用链」误改：`newHero().ensureRobotAi()` 引局部变量；
  `verify(victim).clearRecentDamageTakenRecords()` 改 stub `getBehaviorAccess()` 返回 mock 后 verify
- `BattleSession` 委托被批量脚本误改的 35 处、无参方法多逗号的 51 行全部修复
- 10 个仅测试调用方法按 D17 承诺**迁移而非删除**，测试改走 service 保持覆盖
  （含 `gainExperience` → `levelUp` 连锁、引导战复活、击杀数通知等场景）
- Mockito mock 单位的 `getBehaviorAccess()` 返回 null：4 个测试文件用
  `lenient().when(x.getBehaviorAccess()).thenReturn(mock(BattleUnitBehaviorAccess.class))` 兜底
- `GameObjectTest` 的 activate / deactivate 改用 `setActive` + `setLastUpdateTime` 访问器组合；
  `NPCTest.TestNPC.onDeath()` 去掉失效的 `@Override` / `super`

**7b-3 补声明与契约扩充**：

- `GameObject` / `GameUnit` / `Hero` / `NPC` / `BattleInfo` 补 `implements InBattlePojo`
- `POJO_CLASSES` 2 → 7 类；`SERVICE_CLASSES` 纳入 `BattleUnitBehaviorService`；
  `D1_ALLOWED_METHODS` 加 `BattleInfo.addBattleUser`
- `pojoClassesHaveNoBusinessMethods()` 对 7 个类全通过；
  `BattleUnitContextContractTest` 的 12 接口断言通过；契约测试 12 用例 + BUC 5 用例全绿
- **修正全量清单偏差**：`fromProto` / `fromCode` 是嵌套枚举 `BattleType` 的静态方法
  （非 `BattleInfo` 实例方法，`getDeclaredMethods()` 不含）；`removeBattleUser` 已在 7b-2a 删除；
  `addBattleUser` 按容器原语登记。下方清单为**初始快照**，最终状态以 D14–D18 为准

**归档**：全部 tasks 勾选；`openspec archive battle-pojo-anemia` 生成主 spec 并移入 archive；
主 spec Purpose 由 TBD 补成真实描述。本 change 为纯 Java 重构，无 C++ 语义变更，按
`移植文档沉淀规则.md` 第 4 节**不适用** `SceneServerAnalysis` 回写（A6 已注明）。

**结果**：4 个继承体系类 + `BattleInfo` 完全贫血并真实声明 `InBattlePojo`；
模块 1086 用例全绿、全模块 9 模块 SUCCESS；change 归档。

## 全量业务方法清单（121 个，含重载）

**`battle/model`（9）**

| 类 | 方法 |
|---|---|
| `BattleInfo` | `fromProto`、`fromCode`、`addBattleUser`、`removeBattleUser` |
| `BattleUserInfo` | `addKill`、`addDeath`、`addAssist`、`addDestroyBuilding`、`addLastHit` |

**`gameobject/base/GameObject`（5）**

`initialize`、`destroy`、`onHeartBeat`、`activate`、`deactivate`

**`gameobject/unit/GameUnit`（67，按组）**

| 组 | 方法 | 数量 |
|---|---|---|
| 通用 / CP | `ifCanImpact`、`changePersonalCp`、`changeTeamCp` | 3 |
| 生命周期 | `initialize`、`destroy`、`onHeartBeat` | 3 |
| 伤害 / 死亡 | `takeDamage`×2、`takeFinalDamage`×2、`takeFinalDamageWithPassive`×3、`sumDamageTakenForRobotAi`、`clearRecentDamageTakenRecords`、`die`×2、`revive`、`reviveTo`、`beginReliving`、`endReliving`、`checkDeadState`、`heal` | 19 |
| 护盾 | `clearShield`、`applyShield`（含私有 `updateShieldState`） | 2 |
| 生命 / 法力 | `restoreHealth`×2、`consumeHealth`、`restoreMana` | 4 |
| 移动 | `startMove`、`moveToPosition`、`moveToPositionWithPath`、`startForceMove`×3、`tryStartForceMove`、`stopMove`×2、`teleportTo`、`markPathFindFailed` | 12 |
| 技能 / 监听 | `clearSkillSyncState`、`addKill`、`addListener`、`removeListener` | 4 |
| 属性修正 | `modifyAttribute`、`addPhysicalAttack`、`multiplyPhysicalAttack`、`addMagicAttack`、`multiplyMagicAttack`、`addPhysicalDefense`、`multiplyPhysicalDefense`、`addMagicDefense`、`multiplyMagicDefense`、`addMoveSpeed`、`multiplyMoveSpeed`、`addAttackSpeed`、`multiplyAttackSpeed`、`addCooldownReducePermille` | 14 |
| 控制效果 | `applyStun`、`applySilence`、`applySlow`、`applyRoot`、`applyBlind`、`applyDisarm` | 6 |
| 视野 / 心跳 | `addSightInvisibleCounter`、`addSightRevealCounter`、`heartBeat` | 3 |

**`gameobject/unit/Hero`（30，按组）**

| 组 | 方法 |
|---|---|
| 生命周期 | `initialize`、`destroy`、`onHeartBeat`、`checkDeadState` |
| 成长 / 经济 | `gainExperience`、`levelUp`、`gainGold`、`spendGold`、`calculateBattlePower` |
| 战绩 | `applyBuyRebornSuccess`、`addKillNPC`、`addKillStreak`、`resetKillStreak`、`addAssist` |
| 道具槽 | `clearGoodsSlot`、`bindGoodsPassiveUniqueId`、`unbindGoodsPassiveUniqueId`、`snapshotGoodsPassiveUniqueIds`、`resetGoodsStateAt`、`swapGoodsSlots` |
| 狂暴 | `resetFuryOnEnterBattle`、`tryEnterFuryRunState`×2、`checkFuryRunTimeout` |
| 其它 | `selectHero`、`completeLoading`、`die`、`reviveHero`、`demoteRobotAi`、`ensureRobotAi` |

**`gameobject/unit/NPC`（10）**

`clearHoldNpcState`、`applyOccupyPathMoveIfNeeded`、`initialize`、`destroy`、`onHeartBeat`、
`checkDeadState`、`onDeath`、`resolveAiKind`、`enableAI`、`disableAI`

## 分批方案（7 批，批次 7 拆 7a / 7b，7b 再拆 7b-1 / 7b-2 / 7b-3，7b-2 再拆 7b-2a / 7b-2b）

| 批次 | 范围 | 承接落点 | 本轮 |
|---|---|---|---|
| 1 | `BattleUserInfo` 战绩组（5） | 并入既有 `BattleUnitEventBridgeService` | **是（试点）** |
| 2 | `BattleInfo`（4）+ 纯数据 model / 值对象补 `InBattlePojo` 声明 | `battle/entry` / 新建解析 service | 否 |
| 3a | `GameUnit` 伤害计算链（8，见 D8 / D9） | `BattleUnitCombatService`，经 `BattleCombatAccess` 暴露 | 已完成 |
| 3b | `GameUnit` 死亡复活多态链（6，见 D8 / D10） | 同 service，`instanceof` 复现多态 | **是（本轮）** |
| 3c | `GameUnit` 复活状态计时（2） | 同 service（无状态），经 `BattleLifecycleAccess` 暴露 | 已完成 |
| 4 | `GameUnit` 生命 / 法力 / 护盾组（6，见 D11） | 并入 `BattleUnitCombatService` | **是（本轮）** |
| 5a | `GameUnit` 移动组 4 个独立入口（见 D12） | 新建 `BattleUnitMovementService`，经 `BattleMovementAccess` 暴露 | 已完成 |
| 5b | 起步链 8 个 + `updateMove` + 11 helper + `UnitMovementState`（见 D13） | 同 service，值对象与状态机一次抽出 | **是（本轮）** |
| 6 | `GameUnit` 属性修正 13 个 + 死代码清理 9 个（见 D14）；`heartBeat` 留 7a / 生命周期留 7b | 并入 `BattleUnitCombatService` / `BattleCombatAccess` | **是（本轮）** |
| 7a | `GameUnit` 侧剩余 9 个业务方法 + 8 个访问器（见 D15） | 并入 `BattleUnitCombatService` / `BattleCombatAccess` | 已完成 |
| 7b-1 | 生命周期 override 链 12 个方法定义（见 D16） | 并入 `BattleUnitCombatService` / `BattleCombatAccess`，service 内按类型分发 | 已完成 |
| 7b-2a | 契约判定口径对齐 D1（显式登记 18 个原语）+ 3 个零调用死代码清理（见 D17） | `BattleLayerContractTest` / `GameUnit` / `Hero` / `BattleInfo` | 已完成 |
| 7b-2b | 35 个业务方法迁移 + 10 个仅测试调用方法处置 + `BattleUnitBehaviorAccess` / `BattleUnitBehaviorService`（见 D18） | `battle/world` / `battle/system` | 已完成 |
| 7b-3 | 5 个类补 `InBattlePojo` 声明 + 契约测试扩充 + 全部勾选 / 主 spec / 归档（见 D18） | `battle/layer` / `battle/model/` | 已完成 |

每批独立跑定向回归；全部批次完成后统一给继承体系补 `InBattlePojo` 声明并扩充契约测试，
随后归档本 change 并同步主 spec（已执行）。

## Architecture Principles Compliance

| # | 检查项 | 触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 是（改善） | 战绩统计从数据载体移到职责已声明的 service；`BattleUserInfo` 只留数据与访问器 |
| 2 | 扩展而非修改（OCP） | 是 | 通过并入既有 service 扩展，不修改四层契约接口 |
| 3 | 子类可安全替换（LSP） | 否 | 无继承体系改动 |
| 4 | 依赖抽象（DIP） | 是 | service 经 `BattleUserInfo` 访问器操作状态，POJO 不反向依赖 service |
| 5 | 接口精简（ISP） | 是 | `InBattlePojo` 保持空标记，不强迫实现用不到的方法 |
| 6 | 不跨层访问（LoD） | 是 | 契约测试新增 pojo 不引用上层的静态断言 |
| 7 | 组合优于继承（CARP） | 否 | 无新增继承关系 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 是 | `BattleSession:1474` 改用已有 `unitEventBridgeService` 字段单行委托，不加业务逻辑 |
| 9 | 无 `getInstance()` / 手写单例（A2） | 否 | 不新增单例、不新增桥接入口 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 否 | 不新建虚拟线程 |
| 11 | 无 Nacos 静态兜底（A4） | 否 | 服务发现不涉及 |
| 12 | 路由唯一归属（A5） | 否 | 消息路由不涉及 |
| 13 | 完整复刻 C++ 语义（A6） | 是（按例外） | 纯 Java 重构，无 C++ 语义变更；按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写 |
| 14 | battle 内 ID 对齐 C++（A7） | 否 | objguid / 效果 ID 不涉及 |
| 15 | 线格式一致（A8） | 否 | 协议与序列化不涉及 |
| 16 | 外部源码只读（A9） | 否 | 本轮不读取 `cpp_lastwar` / `unity_lastwar` |

## Risks

- **同名方法误改**：`addKill` / `addAssist` 在 `GameUnit` / `Hero` / `BattleUserInfo` 三处同名；
  按变量静态类型精确匹配，改前逐个核对调用点，改后全库 grep 复核零残留。
- **行为等价**：计数自增须保持原顺序与联动（`BattleSession:1474` 的
  `hero.setAssistCount(assistCount)` 与 `hero.addAssist()` 分支不变）。
- **测试调用点**：`GameUnitTest` / `HeroTest` 中的 `addAssist()` 属 `Hero`，本轮不动；
  仅 `BattleUserInfo` 类型调用点改写。
- **getter 副作用**：`getXxx()` 不等于字段读取（实测 `getShieldValue()` 会按系统时间刷新
  护盾过期）。迁移前 SHALL 逐个核查，带副作用的必须提供纯访问器（见 D9）。
- **委托缝已闭合**：D9 的 13 个转发方法与 `standaloneCombat` 字段已在 5.2d 删除（见 D10）；
  `getCombatAccess()` 仅为 public 纯访问器，SHALL NOT 再被塞回业务逻辑。
- **多态改为类型分发**：`Hero` / `NPC` 的差异化逻辑现由 service 内 `instanceof` 分支复现，
  后续修改死亡 / 复活语义时 SHALL 同步维护 `checkDeadState` 的类型分支。
- **5b 的状态抽取一次到位**：16 个临时移动访问器已在 5b 收敛为 `getMovement()` 后端委托，
  未保留两套状态入口；批量生成的 service 方法体 SHALL 以编译 + 全量测试验证字段读写等价。
- **同名方法误伤**：批量改写调用点前 SHALL 核对 receiver 静态类型（D14 记录
  `HeroAttribute` 误改并回退），避免重演。
- **分期 change 已归档**：全部批次（第 1 批 … 7b-3）已勾选完成；主 spec 已同步，
  change 已移入 `openspec/changes/archive/`。
- **D1 登记名单不得放宽**：`D1_ALLOWED_METHODS` 只登记 D1 原语 / 只读值查询 / 纯值计算
  helper；7b-2b 迁移业务方法时 SHALL NOT 把待迁方法塞进登记名单绕过断言（D17）。
- **10 个仅测试调用方法**：已登记到 7b-2b，迁移时 SHALL 同步把 6 个测试文件的调用点改走
  service，保持覆盖不静默删除（D17）。
- **同名方法误计**：7b-2a 实测 `GameUnit.removeListener` 的 3 处点调用全属
  `MoveManager.removeListener`；统计调用点 SHALL 按 receiver 静态类型复核，不能只按方法名计数。
- **BattleInfo 清单偏差**：`fromProto` / `fromCode` 实际是嵌套枚举 `BattleType` 的静态方法
  （非 `BattleInfo` 实例方法，`getDeclaredMethods()` 不含），7b-3 处理 BattleInfo 时 SHALL
  按此修正全量清单，不把枚举方法计入待迁项。
- **同名 `heartBeat` 边界**：7a 只迁 `GameUnit.heartBeat`；`SkillManager` / `Skill` /
  `AIController` / `BuffManager` 各自的 `heartBeat` 是别的对象的方法，全库 grep 已核实，
  7b-2 / 7b-3 处理剩余方法时 SHALL 继续按 receiver 静态类型区分（D14 教训）。
- **生命周期链同名调用**：7b-1 已核实并排除 `BehaviorTree` / `SightSystem` / `PassiveSkill*`
  等同名 `initialize()` / `destroy()` / `onHeartBeat()`；批量脚本 SHALL 继续跳过注释 /
  `@DisplayName` / 方法定义行，改后全库复核残余零（本轮已实证）。
- **UnitRegistry 判空取舍**：`registerUnit` 对 `getCombatAccess()` 判空仅为恢复 mock 占位单位
  的 no-op 等价行为（真实单位恒非 null），7b-3 补声明收口时 SHALL 复核该取舍是否仍必要。
- **大文件行尾**：`GameUnit` 等为纯 CRLF，后续批次逐文件改，提交前 `git diff --check` 复核。

## Migration

无需迁移。全 change 为行为等价的内部重构：pojo 层业务方法分批迁入 `battle/combat` /
`battle/move` / `battle/system` 下的 service，调用方由 `unit.xxx()` 改调
`unit.getCombatAccess()` / `getMovementAccess()` / `getBehaviorAccess().xxx(unit, ...)`，
对外协议、数值、线程模型、C++ 对齐结论与运行期行为均不变。

## Open Questions

全部定稿：D1 贫血化判定、D2 试点选择与死代码排除、D3 承接 service 策略、D4 调用点范式、
D5 声明时机、D6 死代码处理、D7 注入范式、D8 批次 3 子批拆分、D9 渐进委托缝、
D10 多态复现与委托缝收口、D11 批次 4 迁移、D12 批次 5 拆分、D13 批次 5b 状态机迁移、
D14 批次 6 属性迁移与死代码清理、D15 批次 7 拆分与 7a 实施、D16 批次 7b-1 生命周期链
迁移、D17 批次 7b-2a 契约判定口径对齐与死代码清理、D18 批次 7b-2b 业务方法迁移与
7b-3 补声明归档均已给出结论，无待确认项。3b 的多态复现已按 D10 定稿为 service 内
`instanceof` 分支；委托缝已随 5.2d 闭合；批次 4 的 `updateShieldState` 边界个案按 D11
保留为状态刷新原语；批次 5 的 `UnitMovementState` 值对象已按 D13 与完整移动状态机一次抽出；
批次 6 的死代码清理已按用户确认提前到本轮完成（D14）；批次 7 按用户确认拆为 7a / 7b，
7a 已完成 `GameUnit` 侧剩余业务逻辑清零，7b 再拆 7b-1 / 7b-2 / 7b-3，7b-1 已完成生命周期
override 链迁移（见 D15 / D16）；7b-2 再拆 7b-2a / 7b-2b，7b-2a 完成判定口径对齐与 3 个
死代码清理（D17），7b-2b 完成 35 个业务方法迁移与第 12 个窄接口（D18）；7b-3 完成 5 个类
补 `InBattlePojo` 声明、契约测试扩充与归档（D18）。全部批次完成，change 已归档。

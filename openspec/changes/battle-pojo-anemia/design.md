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
- 本轮完成第 1 批试点，使一个 pojo 类完全贫血并真实声明 `InBattlePojo`
- 在 design 中固化 121 个方法的全量清单与 7 个批次，作为后续 change 的路线

**Non-Goals**

- 本轮不触及 `GameUnit` / `Hero` / `NPC` 的方法迁移（留批次 3-7）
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

## 分批方案（7 批）

| 批次 | 范围 | 承接落点 | 本轮 |
|---|---|---|---|
| 1 | `BattleUserInfo` 战绩组（5） | 并入既有 `BattleUnitEventBridgeService` | **是（试点）** |
| 2 | `BattleInfo`（4）+ 纯数据 model / 值对象补 `InBattlePojo` 声明 | `battle/entry` / 新建解析 service | 否 |
| 3 | `GameUnit` 伤害 / 死亡组（19） | 新建 `BattleUnitCombatService` | 否 |
| 4 | `GameUnit` 生命 / 法力 / 护盾组（6） | 并入批次 3 的 service | 否 |
| 5 | `GameUnit` 移动组（12） | 新建 `BattleUnitMovementService` | 否 |
| 6 | `GameUnit` 属性 / 控制效果 / 视野 / 生命周期 / 其它（28） | 按模块拆到既有 service | 否 |
| 7 | `Hero`（30）+ `NPC`（10）+ `GameObject`（5）+ 死代码清理 + 继承体系补声明 | 按模块拆分 | 否 |

每批独立跑定向回归；批次 7 完成后统一给继承体系补 `InBattlePojo` 声明并扩充契约测试，
随后才归档本 change 并同步主 spec。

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
- **分期 change 不归档**：tasks 只勾第 1 批，change 保持活动；主 spec 同步与归档留到批次 7。
- **大文件行尾**：`GameUnit` 等为纯 CRLF，后续批次逐文件改，提交前 `git diff --check` 复核。

## Migration

无需迁移。第 1 批为行为等价的内部重构：调用方由 `stats.addXxx()` 改调
`unitEventBridgeService.recordXxx(stats)`，对外协议、数值与运行期行为不变。

## Open Questions

全部定稿：D1 贫血化判定、D2 试点选择与死代码排除、D3 承接 service 策略、D4 调用点范式、
D5 声明时机、D6 死代码处理、7 批划分均已给出结论，无待确认项。

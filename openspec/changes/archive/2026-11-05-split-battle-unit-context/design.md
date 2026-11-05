## Context

现状（`align-battle-service-player-lookup` 归档后，2026-11-05 实测）：

- `battle/world/BattleUnitContext.java` 共 227 行、**87 个自有方法**，并继承
  `BattleUnitLookup` / `BattlePlayerLookup` / `BattleOutboundGateway` 三个契约。
- **8 处重复声明**：`getUnit` / `getAllUnits` / `getSkillManager`（与 `BattleUnitLookup`）、
  `isPlayerObserver` / `resolvePlayerGuidByHeroObjGuid`（与 `BattlePlayerLookup`）、
  `notifyCurCp` / `notifyPassitiveSkillRelease` / `sendMsgToAllWatcher`（与 `BattleOutboundGateway`）。
- 75 个源码文件引用该契约：`battle` 28、`ai` 23、`effect` 8、`gameobject` 4、`skill` 4、
  `buff` 2、`passive` 2、`sight` 2、`config` 1、`damage` 1。
- 前置依赖已稳定：Dagger `BattleComponent` 每场组件、`BattleAssembler` 集中装配、4 个运行时工厂
  （单位 / AI / 技能 / 效果）均已落地；两个 registry 句柄方法已删除。

方法按能力域初分（8 组，定稿见 1.1）：配置查询、出站通知、单位与空间、玩家意图、
效果链、身份与 ID、引导专属、生命周期与结束。

## Goals / Non-Goals

**Goals:**

- 把 87 个方法按能力域分组为窄接口，由 `BattleSession` 统一实现
- 消除 8 处重复声明，聚合契约改为纯继承组合
- 运行时对象与战斗级 service 按实际用到的方法组收窄字段 / 构造参数
- 保持战斗语义、协议、数值与 C++ 对齐结论完全不变

**Non-Goals:**

- 不改 `BattleSession` 的职责边界（A1：只保留门禁与单行委托）
- 不改 Dagger 装配拓扑、不动 `BattleAssembler` 的创建顺序
- 不引入新的进程级单例、全局反查表或裸虚拟线程
- 不做全库一次性重写（按引用目录分批，每批跑定向测试）

## Decisions

### D1 · 按能力域分组而非按调用方数量分组

按「方法语义归属」分 8 组，而不是按「哪个目录用得多」分。理由：同一能力可能被多个目录复用，
按语义分组才能让接口稳定；替代方案（按调用方分组）会随调用点增减反复调整，违背 OCP。

### D2 · 保留聚合契约作为过渡，不立即删除

`BattleUnitContext` 退化为「继承全部窄接口的空聚合契约」，让尚未收窄的调用方继续编译；
调用方逐个切换到窄接口后，再在 4.1 评估是否删除。替代方案（先删聚合、一次性改完 75 文件）
风险过高，且与「分批验证」约束冲突。

### D3 · 重复声明直接删除，由继承契约提供

8 个重复方法在聚合契约里删除后，`BattleSession` 仍实现继承契约的同名方法，二进制与源码调用
均不受影响。这一步零风险，放在第 2 章先做，作为后续收窄的基线。

### D4 · 分批顺序按引用密度从高到低

`ai`(23) → `battle`(28) → `effect`/`skill`/`buff`/`passive`/`gameobject`(20) → 其余(4)。
每批只改字段 / 构造参数类型，不改方法体；每批跑定向测试后再进下一批。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。宽契约按能力域拆分，每个接口只承载一组职责。 |
| 2 | OCP | 触及并改善。新增能力只需新增窄接口与实现，不改已有调用方。 |
| 3 | LSP | 不涉及。`BattleSession` 仍是唯一实现，替换语义不变。 |
| 4 | DIP | 触及并改善。调用方依赖抽象窄接口而非聚合宽契约。 |
| 5 | ISP | 触及并改善。这是本 change 的核心目标：调用方不再看到 87 个方法。 |
| 6 | LoD | 触及并改善。窄接口减少跨层可达面。 |
| 7 | CARP | 不涉及。接口继承组合，无组合/继承语义变化。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。不改 `BattleSession` 的职责边界。 |
| 9 | A2 禁止 getInstance / 手写单例 | 满足。不引入静态入口，单例仍由 Spring 持有。 |
| 10 | A3 VirtualExecutors | 不涉及。线程模型不变。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯重构）。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。不读写 `cpp_lastwar` / `unity_lastwar`。 |

## 落点（按 `BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 能力域窄接口 | `battle/world/` | 属「运行态与数据模型」的对外契约 |
| 聚合契约收敛 | `battle/world/BattleUnitContext.java` | 同上 |
| 调用方收窄 | `ai/`、`battle/system/`、`effect/`、`skill/`、`gameobject/` 等 | 跟随被改类的领域归属 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 契约测试 | `scene-server/src/test/.../battle/world/` | 跟随被测契约 |

## Risks / Trade-offs

- [75 个引用文件分批改动，接口类型替换可能漏掉同包 / 跨模块引用] → 每批前全量 grep
  `BattleUnitContext` 并核对全部匹配（含 import、全限定名、反射），改完复核残留数。
- [部分方法跨能力域（如 `resetPos` 既属空间又属单位生命周期）] → 1.1 定稿时按主用途归类，
  边界方法允许被两个窄接口同时声明，评审时记录理由。
- [聚合契约保留期间仍有调用方依赖宽接口] → 过渡态显式登记，4.1 评估是否继续拆分，
  不把「已分组」误记为「已全部收窄」。
- [Mockito 测试按具体接口 mock，收窄后 stub 失效] → 每批跑定向测试，逐个补 stub。

## Migration Plan

1. 考古定稿（1.1-1.2）→ 2. 定义窄接口与删重复声明（2.1-2.3）→ 3. 分批收窄调用方
   （3.1-3.5）→ 4. 聚合契约收敛（4.1-4.2）→ 5. 验证 → 6. 归档。
2. 每批独立提交，回滚成本限于单批文件；不改动 Dagger 装配时序，无运行时迁移。
3. 纯 Java 重构，无数据 / 协议迁移，无需回滚脚本。

## Open Questions

- 聚合契约在全部调用方收窄后是删除，还是保留为「纯组合标记」？（4.1 依据残留调用点数决定）
- 8 组能力域划分已由 1.1 定稿：保持 8 组、81 / 81 全覆盖；`submitMessage` 是否独立成第 9 组仍为遗留项
  （见 1.1 结论）
- `getSkillFactory` 生产零调用，测试侧是否引用？（2.x 定义窄接口时复核）

## 1.1 能力域分组定稿（实施记录，2026-11-05）

### 统计口径

- 2.1 实施时按「完整声明（含多行与重载）」复核，修正了 1.1 单行 grep 的偏差：
  2.2 删除 11 个重复声明后，当前文件为 **89 个声明 / 78 个唯一方法名**；
  1.1 报的「81 个方法名 / 87 个声明」含多行声明第二行的噪声，并漏了 5 个多行声明方法。
- 遗漏的 5 个方法已在 2.1 补入分组（归属见「2.1 实施记录」）。
- 重载 7 组：`submitMessage`×2、`resetPos`×2、`notifySkillModelRangeEnd`×2、
  `notifySkillModelStartLink`×2、`addEffect`×2、`addEffectsFromCfg`×4、`addEffectsFromNextCfgs`×4。
- 「使用点」= `scene-server/src/main/java` 下排除接口声明行与注释行后 `.方法名(` 的出现次数；
  全库 75 个文件引用该契约（分布见 Context）。
- 2.1 生成脚本 `target/ch2_1_gen_v2.py` 校验：`DECLS 89 / UNIQUE 78 / COVERED 78`、`UNASSIGNED []`；
  下方表格为复核后的权威数字，组清单标题数字为 1.1 初分值（含 2.2 已删的 8 个重复方法名）。

### 8 组定稿

| 组 | 能力域 | 方法数 | 声明数 | 调用次数 |
|---|---|---|---|---|
| 1 | 配置查询 | 10 | 10 | 52 |
| 2 | 出站通知 | 16 | 18 | 39 |
| 3 | 单位与空间 | 11 | 12 | 69 |
| 4 | 玩家意图 | 8 | 8 | 32 |
| 5 | 效果链与工厂 | 9 | 16 | 78 |
| 6 | 身份与 ID / 消息边界 | 10 | 11 | 208 |
| 7 | 引导专属 | 7 | 7 | 22 |
| 8 | 生命周期与结束 | 7 | 7 | 16 |

（调用次数只计新接口声明的方法；组 2 / 3 / 4 由父接口提供的 8 个方法不计入，
如 `sendMsgToAllWatcher` 40 次、`getUnit` 64 次。方法数合计 78，声明数合计 89。）

- **组 1 配置查询（10）**：`getUnitConfig`、`getSkillConfig`、`getRobotAiConfig`、
  `getPassiveSkillConfig`、`getMapObjConfig`、`getAltarBornNpcConfig`、
  `getCommonWildMonsterConfig`、`getGuideHurtBuildConfig`、`getGuideBornNpcConfig`、`getMapBaseConfig`
- **组 2 出站通知（18）**：`sendMsgToAllWatcher`、`notifySkillInfoChanged`、`notifyCurCp`、
  `notifySkillModelStartForceMove`、`notifySkillModelStartForceMoveStop`、`notifySkillModelRange`、
  `notifySkillModelRangeEnd`、`notifySkillModelLeading`、`notifySummonLifeTime`、
  `notifySkillModelStartLink`、`notifySkillModelPurification`、`notifyPassitiveSkillRelease`、
  `notifyBlastHurt`、`notifySkillModelStopLink`、`notifySkillModelHitTarget`、
  `notifyFuryStateChanged`、`getNotifyService`、`createUnitBroadcastListener`
- **组 3 单位与空间（12）**：`getUnit`、`getAllUnits`、`getSkillManager`、`registerUnit`、
  `resetPos`、`getNavMap`、`setNavMap`、`checkObjCanBeHurt`、
  `resolveMasterAsHeroForEffects`、`updateHeroPos`、`getMapNpcManager`、`nextStaticNpcObjGuid`
- **组 4 玩家意图（10）**：`resolvePlayerGuidByHeroObjGuid`、`isPlayerObserver`、
  `getHeroRuntime`、`clearWantUseSkill`、`setMoveByPath`、`clearMoveByPath`、`setAutoAttack`、
  `isAutoAttacking`、`clearAutoAttack`、`getLockedTarget`
- **组 5 效果链与工厂（8）**：`addEffect`、`addEffectsFromCfg`、`getPassiveSkillManager`、
  `getSightSystem`、`getUnitFactory`、`getAiFactory`、`getSkillFactory`、`getEffectFactory`
- **组 6 身份与 ID / 消息边界（10）**：`getBattleId`、`getBattleInfo`、`getMapId`、
  `getCreationTime`、`getCurrentBattleTimeMillis`、`getRandom`、`nextRandomInt`、
  `nextSummonObjGuid`、`nextUniqueEffectId`、`submitMessage`
- **组 7 引导专属（7）**：`supportsGuideBattleSpecialization`、
  `enableGuideBattleEventRule`、`setGuideHeroInvincible`、`allowGuideBuildingTypeBeHurt`、
  `enableGuideBornSoldierByStep`、`disableGuideBornSoldierByCloseStep`、`onGuideHeroDead`
- **组 8 生命周期与结束（6）**：`getFinishRules`、`requestBattleFinish`、`rebornHero`、
  `addHeroAssist`、`setBattleRushDelayMillis`、`setCommonWildMonsterLevelDelay`

### 8 处重复声明在分组中的位置

| 重复方法 | 由哪个继承契约提供 | 所在组 |
|---|---|---|
| `getUnit` / `getAllUnits` / `getSkillManager` | `BattleUnitLookup` | 3 |
| `resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` | `BattlePlayerLookup` | 4 |
| `sendMsgToAllWatcher` / `notifyCurCp` / `notifyPassitiveSkillRelease` | `BattleOutboundGateway` | 2 |

这 8 个方法在 2.2 直接从聚合契约删除，由继承契约提供；组 2 / 3 / 4 定义窄接口时不必再声明它们。

### 零调用方法

`getSkillFactory`：生产 `main` 中 0 次调用（仅接口声明）。2.x 定义窄接口时复核测试侧引用；
按项目「不照抄无调用点死代码」原则，若测试亦无引用，则随 2.2 一并从聚合契约移除。

### 跨边界方法的归属理由

| 方法 | 归属组 | 理由 |
|---|---|---|
| `getGuideHurtBuildConfig` / `getGuideBornNpcConfig` | 1 配置查询 | 返回进程级配置单例，读取语义与引导规则无关；引导接口只保留行为开关 |
| `notifySummonLifeTime` | 2 出站通知 | 主用途是下行协议构包，虽由召唤效果触发，能力仍属出站 |
| `getNotifyService` / `createUnitBroadcastListener` | 2 出站通知 | 出站/广播能力的取用入口 |
| `resetPos` | 3 单位与空间 | 对齐 C++ `ResetPos` 的空间落点计算，虽在复活/移动流程被调用 |
| `getSightSystem` | 5 效果链与工厂 | 调用点集中在 effect / buff / passive 做视野查询，按主用途归效果链 |
| `nextStaticNpcObjGuid` / `nextSummonObjGuid` / `nextUniqueEffectId` | 6 身份与 ID | ID 分配统一归身份，虽被出兵/效果流程调用 |
| `setCommonWildMonsterLevelDelay` / `setBattleRushDelayMillis` | 8 生命周期与结束 | 属战斗运行态参数写入，不是配置读取 |
| `addHeroAssist` / `rebornHero` | 8 生命周期与结束 | 英雄复活/助攻属战斗生命周期，不是玩家意图 |
| `submitMessage` | 6 身份与 ID / 消息边界 | 入站消息提交是线程边界能力；为控制接口数量并入本组，独立成第 9 组留作遗留项 |

### 结论

- 8 组定稿，78 个唯一方法名全部有归属（2.1 复核更正）；窄接口数量 8 个，其中组 2 / 3 / 4 的 8 个重复方法由既有契约提供。
- 组 6（身份与 ID）调用量最大（208 次）但只有 10 个方法，是最适合第一批收窄的高频窄接口。
- 分组边界遵循「主用途优先」；跨边界方法已逐条登记理由，避免后续 2.x 定义接口时反复争论。
- `submitMessage` 是否独立成第 9 组、`getSkillFactory` 是否为死代码，两项留到 2.x 复核，不在 1.1 拍板。

## 1.2 重复声明复核（实施记录，2026-11-05）

### 复核方法

逐一比对三处签名：聚合契约 `BattleUnitContext` 的声明、对应继承契约的声明、
`BattleSession` 的 public 实现；按「方法名 + 参数类型列表 + 返回类型」三项比对。

### 结果：8 个方法名 / 11 个声明行，全部一一对应

| 方法名 | 声明数 | 继承契约 | `BattleSession` 实现 | 结论 |
|---|---|---|---|---|
| `sendMsgToAllWatcher` | 4 | `BattleOutboundGateway` 4 个同参重载 | 4 个 public 重载 | 一致 |
| `notifyCurCp` | 1 | `BattleOutboundGateway` | 1 个 public | 一致 |
| `notifyPassitiveSkillRelease` | 1 | `BattleOutboundGateway` | 1 个 public | 一致 |
| `getUnit` | 1 | `BattleUnitLookup` | 1 个 public | 一致 |
| `getAllUnits` | 1 | `BattleUnitLookup`（`Collection<GameUnit>`） | 1 个 public
  （`java.util.Collection<GameUnit>`，同一类型） | 一致 |
| `getSkillManager` | 1 | `BattleUnitLookup` | 1 个 public | 一致 |
| `resolvePlayerGuidByHeroObjGuid` | 1 | `BattlePlayerLookup` | 1 个 public | 一致 |
| `isPlayerObserver` | 1 | `BattlePlayerLookup` | 1 个 public | 一致 |

### 关键风险点已排除

- **重载不丢失**：最担心 `sendMsgToAllWatcher` 的 4 个重载只被继承契约覆盖 1 个；
  实测 `BattleOutboundGateway` 完整声明了 4 个同参重载，删除聚合契约声明不丢失任何重载。
- **类型写法等价**：`getAllUnits()` 在 `BattleUnitLookup` 用简写 `Collection<GameUnit>`，
  在聚合契约与 `BattleSession` 用全限定 `java.util.Collection<GameUnit>`，是同一类型，
  不构成签名冲突，也不影响聚合契约的 import 段。
- **实现来源**：`BattleSession` 直接 `implements BattleUnitLookup, BattlePlayerLookup,
  BattleOutboundGateway, BattleUnitContext`；删除聚合契约的重复声明后，这 11 个 public 方法
  仍满足三个继承契约，聚合契约经继承继续暴露这些方法。
- **调用方零改动**：通过 `BattleUnitContext` 类型调用这些方法的代码，编译期解析到父接口方法，
  源码与二进制调用点都不需要改。

### 结论

2.2 可安全从 `battle/world/BattleUnitContext.java` 删除这 **11 个声明行（8 个方法名）**，
无需补实现、无需改调用点、无需新增接口；删除后聚合契约变为纯继承组合的过渡基线。
据此把 tasks 2.2 的「8 处」修正为「8 个方法名 / 11 个声明行」。


## 2.1 实施记录（2026-11-05）

- 新增 8 个能力域窄接口（落点 `battle/world/`）：`BattleConfigLookup`、`BattleNotifyGateway`、
  `BattleUnitSpaceLookup`、`BattlePlayerIntentLookup`、`BattleEffectChainAccess`、
  `BattleIdentityAccess`、`BattleGuideAccess`、`BattleLifecycleAccess`。
- 组 2 / 3 / 4 的新接口分别 `extends BattleOutboundGateway` / `BattleUnitLookup` / `BattlePlayerLookup`，
  不重复声明父接口已有的 8 个方法；其余 5 个接口独立。
- `BattleSession` 增加 8 个 implements（只加声明，不改方法体）：编译通过，
  证明 8 个接口的签名与现有 public 方法完全匹配，**零新增实现**。
- 修正 1.1 遗漏的 5 个多行声明方法及归属：`resetPosByPath` / `getFirstFreePosByPath`（组 3）、
  `notifySkillModelStartForceMoveTeleport`（组 2）、`addEffectsFromNextCfgs`（组 5）、
  `registerCommonWildMonsterSpawnPoint`（组 8，与 `setCommonWildMonsterLevelDelay` 同属野怪刷新运行态）。
- 生成脚本 `target/ch2_1_gen_v2.py` 从 `BattleUnitContext.java` 提取完整声明文本按组生成，
  保证 7 组重载（含 `addEffectsFromCfg`×4、`addEffectsFromNextCfgs`×4）不丢失。

## 3.1 实施记录（2026-11-05）

### 前置：聚合契约提前退化为纯继承组合

`ai/` 下的 `BattleUnitContext` 值来自 `GameUnit.getSession()` / `RobotBtUtil.sessionOf(unit)`；
要让收窄后的窄接口变量能从该赋值链取值，聚合契约必须先成为 8 个窄接口的父类型。
因此 3.1 把 `BattleUnitContext.java` 改为 `extends` 8 个能力域窄接口、**零自有声明**
（原 89 个声明全部由窄接口提供），并修正类级 Javadoc 的笔误
（原文「由 BattleUnitContext 实现」应为 `BattleSession`）。
这一步提前完成了 4.1 的核心；4.1 相应调整为「复核残留调用点」。
编译与 2.3 契约测试均通过，证明方法未丢失、无重复声明。

### 调研与收窄范围

按「完整声明」调研 23 个引用文件：10 个单组、13 个跨组（identity 17 / space 10 /
intent 7 / cfg 5）。Java 的字段 / 构造参数无法表达「同时是 A 与 B」的交集类型，
且 D1 已决定不按调用方新建组合接口，故 **13 个跨组文件本批保留 `BattleUnitContext`**，
登记为后续批次（4.x）处理，不记为已收窄。

10 个单组文件的收窄映射：

- `BattleIdentityAccess`（6）：`RobotBuyItemAction`、`RobotFuryExpersionAction`、
  `RobotGameInStartTimeCondition`、`RobotPutAltarMonsterAction`、`RobotRandomCondition`、
  `RobotStopMoveAction`
- `BattleUnitSpaceLookup`（3）：`RobotEnemyHeroAttackFriendHeroCondition`、
  `RobotFriendHeroHurtedCondition`、`RobotSkillNotCdCondition`
- `BattlePlayerIntentLookup`（1）：`RobotHeroInSpringCondition`

### 工具方法参数收窄

`RobotBtUtil.nowMillis(BattleUnitContext, GameUnit)` 的 `unit` 参数原本未使用，
且只调用 `session.getCurrentBattleTimeMillis()`（identity 组）；参数改为 `BattleIdentityAccess`。
3 个 space 文件改用 `RobotBtUtil.sessionOf(unit)` 单独传参（返回 `BattleUnitContext`，
是 `BattleIdentityAccess` 的子类型），其余调用点天然兼容。
这也说明「单组」判定需考虑工具方法的间接依赖，后续批次调研时应一并计入。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS
- 定向：`mvn -pl scene-server "-Dtest=AIControllerChaseBoundaryTest,AIControllerNpcStrategyTest,
  AIManagerTest,BattleUnitContextContractTest" test` 17/17
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- checkstyle 本次文件无新增 WARN；spotless 通过；`openspec validate --strict` valid

## 3.2 实施记录（2026-11-05）

### 调研与收窄范围

`battle/` 下 28 个引用文件，按能力域统计后收窄 **9 个单组文件**：

- `BattleIdentityAccess`（4）：`BattleFinishRulesService`、`BattleEffectTickSystem`、
  `BattleHurtRuleService`、`BattleRobotAiTickSystem`
- `BattleUnitSpaceLookup`（3）：`BattleSpaceService`、`DefaultHatePolicy`、`HatePolicy`
  （接口与实现同步改，保证 `@Override` 签名一致）
- `BattleNotifyGateway`（1）：`ActionStateSyncSystem`
- `BattleConfigLookup`（1）：`GuideBattleEventRule`

### 回退与保留（如实登记）

- **回退 1 个**：`BattleEffectManager` 只直接调用 identity 组方法，但
  `effect.bindBattleSession(session)` 的参数仍是 `BattleUnitContext`；`SkillEffect` 持有该引用
  并在多处使用（属 3.3 范围），构成对聚合契约的间接依赖，故本批回退、不记为已收窄。
  这印证了 3.1 记录的「单组判定需计入间接依赖」。
- **跳过 3 个**：`BattleSession`（实现类，必须实现聚合契约）、`BattleUnitContext`（契约本身）、
  `UnitRegistry`（仅 Javadoc 引用）。
- **其余 15 个跨组文件**保留 `BattleUnitContext`，与 3.1 同样因 Java 无交集类型，
  留待 4.x 评估是否进一步拆分。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS
- 定向：`mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,
  SightSystemTest,BattleUnitContextContractTest" test` 34/34
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- checkstyle 本次文件无新增 WARN；spotless 通过；`openspec validate --strict` valid


## 3.3 实施记录（2026-11-05）

### 调研与收窄范围

`effect/` `skill/` `buff/` `passive/` `gameobject/` 共 20 个引用文件，
收窄 **3 个单组文件**（`BattleUnitContext` 均为从 `getSession()` 赋值的局部变量，
聚合契约是窄接口的子类型，赋值成立）：

- `HealEffect` → `BattleUnitSpaceLookup`（`checkObjCanBeHurt`）
- `SwitchEffect` / `BuffInstance` → `BattleEffectChainAccess`
  （`addEffectsFromCfg` / `addEffectsFromNextCfgs` / `getPassiveSkillManager`）

### 跳过的 17 个文件（分类登记）

- **契约提供方 / 继承基类（4）**：`GameUnit`（`getSession()` 返回类型，被全库调用）、
  `BattleUnitFactory`（注入给 GameUnit 构造）、`SkillEffect`
  （`resolveBattleSession()` 返回类型必须覆盖 `FlyEffect` 等子类的多组需求）、
  `BattleEffectFactory`（把 session 传给跨组的 `PassiveSkillInstance`）。
  这些不是「消费方」，收窄会反向破坏调用链。
- **跨组运行时对象（13）**：`DamageEffect`、`FlyEffect`、`LeadingEffect`、`LinkEffect`、
  `RangeEffect`、`Hero`、`NPC`、`PassiveSkillInstance`、`PassiveSkillManager`、`Skill`、
  `SkillEffectFactory`、`SkillManager`、`BuffManager`，同 3.1/3.2 因 Java 无交集类型保留。
- `gameobject/factory/BattleUnitFactory.java` 与 `effect/factory/BattleEffectFactory.java`
  调研为 0 次方法调用，但分别是 GameUnit / PassiveSkillInstance 的依赖提供方，按第一类跳过。

3.2 回退的 `BattleEffectManager` 本批仍保持回退：它依赖 `SkillEffect.bindBattleSession`
的聚合契约参数，而 `SkillEffect` 本批按基类跳过；待 4.x 统一处理继承体系后再回补。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS
- 定向：`mvn -pl scene-server "-Dtest=SkillManagerTest,RangeEffectTest,PassiveSkillSystemTest,
  GameUnitTest,BattleUnitContextContractTest" test` 102/102
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- checkstyle 本次文件无新增 WARN；spotless 通过；`openspec validate --strict` valid


## 3.4 / 3.5 实施记录（2026-11-05，第 3 章收尾）

### 3.4 收窄范围

`sight/` `config/` `damage/` 共 4 个引用文件，收窄 **1 个**：

- `CommonWildMonsterConfigManager.applyToSession(int, BattleUnitContext)` →
  `BattleLifecycleAccess`（只用 `registerCommonWildMonsterSpawnPoint` /
  `setBattleRushDelayMillis` / `setCommonWildMonsterLevelDelay` 三个 lifecycle 方法）；
  调用方 `BattleSessionRuntimeFactory` 传 `BattleSession`，是该接口的子类型，赋值成立。

3 个登记保留：

- `SightContext`：**契约提供方**（`getSession()` 返回类型，被 `sight/object/*` 消费），
  且自身用 effect + intent 两组，不可收窄。
- `DamageCalculator`（identity + space）、`RangeSightObject`（cfg + intent）：跨组，
  同 3.1/3.2/3.3 因 Java 无交集类型保留。

### 3.5 装配参数复核

- `battle/di/BattleAssembler.java`：**0 处** `BattleUnitContext`——它持有并传递
  `BattleSession` 具体类来装配各 service，无需收窄。
- `battle/manager/BattleSession.java`：仅 `implements` 声明与 4 处工厂 getter 的 Javadoc
  引用 `BattleUnitContext`，**无字段 / 构造参数遗漏**。
- 全库剩余 **52 个文件**引用 `BattleUnitContext`，分布：
  `battle` 19 / `ai` 13 / `effect` 6 / `gameobject` 4 / `skill` 4 / `passive` 2 /
  `sight` 2 / `buff` 1 / `damage` 1；均为 3.1–3.4 已登记的跨组调用方、契约提供方
  或继承基类，无「漏改」项。

### 第 3 章累计

四批共收窄 **23 个文件**：3.1 的 10 个（ai）+ 3.2 的 9 个（battle）+
3.3 的 3 个（运行时对象）+ 3.4 的 1 个（config）。
聚合契约已是 8 个窄接口的空组合；跨组调用方与继承体系留待 4.x 评估。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS
- 定向：`mvn -pl scene-server "-Dtest=Sight*Test,CommonWildMonsterConfigApplyTest,
  BattleUnitContextContractTest" test` 77/77
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- checkstyle 本次文件无新增 WARN；spotless 通过；`openspec validate --strict` valid


## 4.x 复核结论（2026-11-05）

### 4.1 残留调用点

全库 `BattleUnitContext` 残留引用 **52 个文件**：
`battle` 19 / `ai` 13 / `effect` 6 / `gameobject` 4 / `skill` 4 / `passive` 2 /
`sight` 2 / `buff` 1 / `damage` 1。与 3.5 复核一致，无漏改。

分三类，本 change 均不再进一步拆分：

- **契约提供方 / 继承基类**（`GameUnit.getSession()`、`SkillEffect.resolveBattleSession()`、
  `BattleUnitFactory`、`BattleEffectFactory`、`SightContext` 等）：它们本就对外提供
  全部能力视图，收窄会反向破坏调用链，永久保留。
- **跨组消费方**（ai 13 + battle 15 + 3.3 的 13 等）：Java 字段 / 构造参数无法表达
  「同时是 A 与 B」的交集类型；按调用方新建组合接口违背 D1，泛型交集改动过大，
  故保留聚合契约，登记为后续候选 change。
- **3.2 回退的 `BattleEffectManager`**：依赖 `SkillEffect.bindBattleSession` 的聚合契约
  参数，需与继承体系一起处理（后续候选）。

结论：本 change 的收窄边界到此为止；聚合契约已是 8 个窄接口的空组合，
跨组消费方看到的不再是「87 个方法的宽接口」，而是「8 个能力域接口的组合」。

### 4.2 合规性

- 接口 `extends` 关系无环：5 个独立窄接口 + 3 个分别 `extends` 父契约
  （`BattleNotifyGateway` / `BattleUnitSpaceLookup` / `BattlePlayerIntentLookup`）
  + 聚合契约 `extends` 8 个窄接口；`BattleSession` 实现全部，编译期 DAG 完整
  （由 `BattleUnitContextContractTest` 锁定）。
- `getInstance(` **0 处**、`static final X INSTANCE = new` **0 处**。
- 裸虚拟线程仅 `BattleActorRuntime.java:51` 一处，属「虚拟线程使用规则」第 6 节
  明确例外（每战斗长期线程、已显式命名），本 change 未新增。

## 5.x 验证汇总（2026-11-05）

- 5.1 每批命令前置 JDK 21 覆盖（全部批次均执行）。
- 5.2 全模块 `mvn test` `BUILD SUCCESS`：scene-server 1058、common 70、gate 2、
  login 3、central 130、balance 2，全部 0 失败 0 错误、`[ERROR]=0`。
- 5.3 `spotless:apply` / `check` 通过；`mvn checkstyle:check` 本次改动文件无新增 WARN
  （`WARN_TOTAL=12` 为存量）。
- 5.4 `openspec validate split-battle-unit-context --strict` valid；
  `openspec validate --changes` 13/13（归档前）、12/12（归档后）。

## 6.x 归档（2026-11-05）

- 主规格：`openspec/specs/battle-unit-context-segregation/spec.md`
  （1 Requirement / 3 Scenario，`ADDED` → `Requirements`，除首行外与 delta 逐字一致）。
- 归档位置：`openspec/changes/archive/2026-11-05-split-battle-unit-context/`。
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节
  **不同步 SceneServerAnalysis**（归档说明已注明）。

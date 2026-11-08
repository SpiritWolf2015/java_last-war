## Context

现状（`refine-battle-context-contracts` 归档后，2026-11-06 实测）：

- 全库 `scene-server/src/main/java` 仍有 **28 个文件**含 `BattleUnitContext` 字样；
  test 侧 1 个（`BattleUnitContextContractTest` 反射引用契约类，合理保留）。
- 按 5.4 复核结论分两类：

  | 类别 | 文件数 | 说明 |
  |---|---|---|
  | (a) 永久保留 | 10 | 契约本身 / 唯一实现类 / `getSession()` 提供者 / session 来源 / 基类绑定契约 / Javadoc 引用 |
  | (b)–(f) 可收窄 | 18 | 继承体系 5 / 跨组字段类 5 / 运行时对象 3 / 局部变量跨组 4 / 1·2 组残留 3（去重后 18） |

- 18 个可收窄文件按能力域调用量降序（脚本 `target/finish_survey.py` 可重跑）：

  | 文件 | BUC 字样 | 能力域调用 |
  |---|---|---|
  | `battle/system/BattleSpawnSystem.java` | 3 | 40 |
  | `battle/system/SightSystem.java` | 3 | 39 |
  | `skill/SkillEffectFactory.java` | 16 | 26 |
  | `battle/system/BattleUnitTickSystem.java` | 3 | 18 |
  | `battle/manager/BattleMapNpcManager.java` | 3 | 11 |
  | `effect/FlyEffect.java` | 3 | 10 |
  | `skill/Skill.java` | 7 | 10 |
  | `battle/combat/HeroAutoAttackSupport.java` | 4 | 7 |
  | `effect/RangeEffect.java` | 2 | 7 |
  | `ai/robot/RobotUseSkillAction.java` | 2 | 6 |
  | `effect/LinkEffect.java` | 3 | 6 |
  | `ai/robot/RobotMoveByPathAction.java` | 2 | 5 |
  | `ai/robot/RobotPathRuntimeSupport.java` | 8 | 4 |
  | `buff/BuffManager.java` | 3 | 4 |
  | `effect/LeadingEffect.java` | 2 | 4 |
  | `damage/DamageCalculator.java` | 3 | 3 |
  | `skill/SkillManager.java` | 3 | 3 |
  | `effect/DamageEffect.java` | 2 | 2 |

- 前置依赖已稳定：9 个能力域窄接口（`BattleConfigLookup` / `BattleNotifyGateway` /
  `BattleUnitSpaceLookup` / `BattlePlayerIntentLookup` / `BattleEffectChainAccess` /
  `BattleIdentityAccess` / `BattleMessageGateway` / `BattleGuideAccess` /
  `BattleLifecycleAccess`）、聚合契约空组合、9 接口版契约测试、Dagger `BattleComponent`。
- 聚合契约是 9 个窄接口的子类型，因此 `BattleUnitContext` 值可赋给任一窄接口变量；
  反向（窄接口 → 聚合契约）不成立，这是所有改法的类型基础。
  （注：以上「9 个」为 2026-11-06 快照；`battle-pojo-anemia` 新增 3 个能力域接口后，
  当前 `BattleUnitContext` extends **12 个能力域窄接口** + 3 个父契约，
  `BattleUnitContextContractTest` 断言数同步为 12，见 tasks 7.4 与本 change 各批验证记录。）

## Goals / Non-Goals

**Goals:**

- 让 18 个残留消费方只依赖窄接口，聚合契约只被 10 个永久保留文件引用
  （6.1 实测修正：`SightSystem` 因 `SightContext` 构造硬约束仍保留 1 处 BUC 构造参数，
  重分类为「BUC 提供方边界」；最终 15 个引用文件 = 10 永久保留 + 该来源 +
  4 个 `battle-pojo-anemia` 新增的 service / 窄接口，见 D11 与第 1 批 D6）
- 保持 `SkillEffect` 基类绑定契约不变，只收窄 4 个 Effect 子类字段
- 两个大文件逐段替换、逐批跑回归，避免一次性全量改写
- 保持战斗语义、协议、数值与 C++ 对齐结论完全不变
- 每批独立提交、逐批跑定向 + 全模块测试

**Non-Goals:**

- 不改 (a) 类 10 个永久保留文件（收窄会反向破坏 `getSession()` 赋值链）
- 不改 `BattleSession` 的职责边界（A1）
- 不按调用方新建组合接口（`split-battle-unit-context` D1 已否决）
- 不改 Dagger 装配拓扑、不动 `BattleAssembler` 的创建顺序
- 不引入进程级单例 / 全局反查表 / 裸虚拟线程
- 不做全库一次性重写（分批验证）

## Decisions

### D1 · 按「文件形态 + 调用量」分批，小文件先行，大文件单独成批

顺序：调研定稿 → 1·2 组残留与局部变量（≤7 调用）→ 继承体系 → 运行时对象 →
跨组字段类 → 两个大文件 → 验证 → 归档。理由：先在小文件上验证改法与测试基线，
再把成熟模式应用到 `SightSystem`(39) / `BattleSpawnSystem`(40) 这类高风险文件；
替代方案（按目录或按字母序分批）会让大文件过早进入，回归成本高。

### D2 · 继承体系保持基类契约，只收窄子类字段

`SkillEffect.boundSession` / `bindBattleSession(BattleUnitContext)` /
`resolveBattleSession(): BattleUnitContext` 是 8 个子类共享的全能力视图入口，
收窄会连锁改基类与所有子类。`FlyEffect` 等 4 个子类的
`private transient BattleUnitContext session` 字段改为多个窄接口字段
（各自由 `resolveBattleSession()` 赋值，聚合契约是窄接口子类型，赋值成立）。
替代方案（连基类一起收窄）改动 8 个子类 + 基类，风险高，登记为后续候选。

### D3 · 跨组消费方继续用「多字段 / 多构造参数」，局部变量用「多窄接口局部变量」

沿用 `refine-battle-context-contracts` D1 与 5.1 子批 3 的既有模式：同一 `BattleSession`
实例按需注入到多个窄接口字段；方法内局部变量拆成多个窄接口变量指向同一来源。
工具方法参数按实际用到的能力域收窄；若收窄后变量被传给仍需聚合契约的工具方法，
按 3.1/3.x/5.x 既有做法改传 `getSession()` / `sessionOf(unit)` 原始来源，零签名改动。

### D4 · 两个大文件逐段替换、逐批回归

`SightSystem` 2700+ 行 39 处调用、20+ 处测试构造；`BattleSpawnSystem` 40 处调用、
7+ 处测试构造。按方法组（而非整文件）分段替换，每段替换后跑对应 sight / spawn
定向测试，禁止一次性全量改写后统一验证。替代方案（一次改完）违反 design R4。

### D5 · 契约提供方明确排除，不做「为收窄而收窄」

10 个永久保留文件（`BattleUnitContext` 本身、`BattleSession`、`GameUnit.getSession()`、
`BattleUnitFactory`、`Hero`/`NPC` 构造参数、`SightContext.getSession()`、
`RobotBtUtil.sessionOf`、`SkillEffect` 基类契约、`UnitRegistry` Javadoc）
在架构上必须提供全能力视图，列入 Non-Goals 并在 1.1 清单中显式标注，不静默放过。

### D6 · 第 1 批（tasks 2.x）7 个文件收窄映射

实测这 7 个文件的 `BattleUnitContext` 引用均为**局部变量 / 方法参数**，无字段、无构造参数
（字段类留第 5 批），按 D3「多窄接口局部变量 / 工具方法参数按能力域收窄」处理：

| 文件 | 引用形态 | 调用的能力 | 收窄目标 |
|---|---|---|---|
| `effect/DamageEffect.java` | 局部变量 1 处 | `getPassiveSkillManager` / `checkObjCanBeHurt` | `BattleEffectChainAccess` + `BattleUnitSpaceLookup` |
| `buff/BuffManager.java` | 局部变量 2 处 | `getSightSystem` ×3 / `nextUniqueEffectId` | `BattleEffectChainAccess` + `BattleIdentityAccess` |
| `damage/DamageCalculator.java` | 局部变量 2 处 | `getRandom` ×2 / `checkObjCanBeHurt` | `BattleIdentityAccess` + `BattleUnitSpaceLookup` |
| `ai/robot/RobotMoveByPathAction.java` | 局部变量 1 处 | `clearMoveByPath` / `clearWantUseSkill` / `setMoveByPath`、`nowMillis`、`submitMove` | `BattlePlayerIntentLookup` + `BattleIdentityAccess` + `BattleMessageGateway` |
| `skill/SkillManager.java` | 局部变量 1 处 | `getCurrentBattleTimeMillis` | `BattleIdentityAccess` |
| `ai/robot/RobotUseSkillAction.java` | 局部变量 1 处 | `getUnit` ×3 / `submitMessage` ×2 | `BattleUnitLookup` + `BattleMessageGateway` |
| `battle/combat/HeroAutoAttackSupport.java` | 方法参数 3 处 | `getUnitConfig` / `getSkillConfig`、`getSkillManager`、`getUnit` | `BattleConfigLookup`、`BattleUnitLookup`、`BattleUnitLookup` + `BattleConfigLookup`（双参数） |

补充约束：

- `RobotPathRuntimeSupport.selectInitialPathTarget(BattleUnitContext, ...)` 属第 5 批（tasks 5.2），
  本轮按 D3 改传 `RobotBtUtil.sessionOf(unit)` 原始来源，零签名改动
- `processAutoAttack` 双窄接口参数需同步 2 个调用点（`BattleCombatAppService:269`、
  `BattleUnitTickSystem:207`）各多传一次同一 session；两处 `session` 为 `BattleUnitContext` /
  `BattleSession`，隐式转型成立，不改调用方字段（其字段收窄留第 5 批）
- `getUnit` / `getSkillManager` 归父契约 `BattleUnitLookup`（只读单位查询），不是 9 个能力域
  接口之一；按 `BattleUnitContextContractTest` 的 `PARENT_CONTRACTS` 口径同样属于窄接口
- 收窄后 7 个文件 SHALL NOT 再 import / 声明 `BattleUnitContext`；全库引用文件数 32 → 25

**结果（第 1 批已完成）**：7 个文件零 BUC 类型引用，2 个调用点同步；定向 166 用例、
模块全量 1086 用例、全模块 9 模块全绿；change 保持活动，3–6 节批次留后续（见 tasks 验证记录）。

### D7 · 第 2 批（tasks 3.x）继承体系 4 个子类字段收窄

按 D2 保持 `SkillEffect` 基类契约不变，只收窄 4 个子类的
`private transient BattleUnitContext session` 字段。实测能力域映射：

| 文件 | 字段数 | 调用映射 |
|---|---|---|
| `FlyEffect` | 4 | `identity`（nextRandomInt / nextUniqueEffectId）、`outbound`（sendMsgToAllWatcher）、`unitLookup`（getAllUnits）、`notifyGateway`（notifySkillModelHitTarget） |
| `LeadingEffect` | 4 | `notifyGateway`（notifySkillModelLeading）、`playerLookup`（resolvePlayerGuidByHeroObjGuid）、`intent`（getLockedTarget）、`outbound`（sendMsgToAllWatcher） |
| `LinkEffect` | 2 | `notifyGateway`（notifySkillModelStartLink / StopLink）、`effectChain`（addEffectsFromNextCfgs / addEffectsFromCfg） |
| `RangeEffect` | 4 | `notifyGateway`（notifySkillModelRange / RangeEnd）、`unitLookup`（getAllUnits）、`identity`（nextRandomInt / getBattleId）、`effectChain`（addEffects*） |

补充约束：

- `sendMsgToAllWatcher` 属父契约 `BattleOutboundGateway`、`getAllUnits` 属 `BattleUnitLookup`、
  `resolvePlayerGuidByHeroObjGuid` 属 `BattlePlayerLookup`；按 `PARENT_CONTRACTS` 口径同属窄接口
- 赋值来源保持原样：`FlyEffect` 用 `resolveBattleSession()`，其余 3 个用 `caster.getSession()`；
  懒加载块（`FlyEffect:270`、`LeadingEffect:99`）同步刷新所有字段，多次调用返回同一实例、无副作用
- 判空统一用一个主字段（FlyEffect / RangeEffect 用 `identity`、LeadingEffect 用 `notifyGateway`、
  LinkEffect 用 `effectChain` / `notifyGateway`）；所有字段同时赋值、同时为 null，语义等价
- 两处 BUC 局部变量（`FlyEffect` 与 `LinkEffect` 的 `s`）按实际能力域收窄为
  `BattleNotifyGateway notifier`，回退分支仍传 `resolveBattleSession()` / `caster.getSession()` 原始来源
- `SkillEffect` 基类 `boundSession` / `bindBattleSession` / `resolveBattleSession` 未改，
  8 个子类编译与行为不变

**结果（第 2 批已完成）**：4 个文件零 BUC 类型引用，全库引用文件数 25 → 21；定向 56 用例、
模块全量 1086 用例、全模块 9 模块全绿；change 保持活动，4–6 节批次留后续。

### D8 · 第 3 批（tasks 4.x）运行时对象收窄

实测 `Skill.java` 6 处 BUC 局部变量、`SkillEffectFactory.java` 16 处 BUC 字样
（含 3 个方法参数、多处跨长代码块的局部变量），按 D3/D4 逐个收窄，禁止整文件替换：

| 文件 | 位置 | 收窄目标 |
|---|---|---|
| `Skill.java` | 6 处局部变量 | `BattleConfigLookup`（getUnitConfig）/ `BattleUnitSpaceLookup`（resolveMasterAsHeroForEffects）+ `BattleEffectChainAccess`（getPassiveSkillManager / addEffect）/ `BattleNotifyGateway`（notifySkillInfoChanged ×2）/ `BattleOutboundGateway`（notifyCurCp） |
| `SkillEffectFactory.java` | 45–145 局部变量 ×3 | `BattleIdentityAccess`（getRandom）/ `BattleEffectChainAccess`（addEffects*）/ `BattleNotifyGateway`（notifySkillModelPurification） |
| | 261–390 SUMMON | 5 个窄接口变量：`identity`（nextSummonObjGuid / getRandom）、`effectChain`（getUnitFactory）、`space`（resetPos / registerUnit）、`outbound`（sendMsgToAllWatcher）、`notifyGateway`（notifySummonLifeTime） |
| | 469–610 ForceMove onBegin | 3 个：`intent`（getHeroRuntime）、`space`（resetPos）、`notifyGateway`（notifySkillModelStartForceMove*） |
| | 651 onUpdate / 704 方法参数 | `BattleUnitSpaceLookup`（resetPos / getFirstFreePosByPath） |
| | 854 / 881 / 935 / 951 局部变量 `s` | `BattleNotifyGateway` ×3 / `BattleUnitSpaceLookup` ×1 |
| | 761 / 809 方法参数 | **删除未使用参数**，同步 3 个调用点 |

补充约束：

- `computeOppositeDir(BattleUnitContext session)` 与
  `triggerMoveEndChainInBegin(BattleUnitContext session, long)` 的 session 参数在方法体内
  **零引用**（实证 grep），按 D6「不留零调用代码」直接删除参数而非改窄接口；
  调用点 `computeOppositeDir()` / `triggerMoveEndChainInBegin(startTime)` 同步
- `resolveInstantMoveLanding` 参数收窄为 `BattleUnitSpaceLookup`，调用点改传同段的 `space` 变量
- 大作用域局部变量（SUMMON 261–390、ForceMove 469–610）按「多窄接口变量指向同一来源」拆分，
  判空统一用一个主字段（SUMMON 用 `identity`、ForceMove 用 `space` / `notifyGateway`），
  所有变量同时赋值、同时为 null
- 4 个 `BattleUnitContext s` 局部变量按各自能力域改类型；`notifySkillModelStartForceMove*`
  归 `BattleNotifyGateway`、`resetPos` 归 `BattleUnitSpaceLookup`
- 2 处注释文本中的 `BattleUnitContext` 字样改写为中性描述；日志字符串 `"no session"` 保留

**结果（第 3 批已完成）**：2 个文件零 BUC 类型引用，全库引用文件数 21 → 19；
6 处改写后超长行折行、checkstyle 回到 12 条存量；定向 150 用例、模块全量 1086 用例、
全模块 9 模块全绿；change 保持活动，5–6 节批次留后续。

### D9 · 第 4 批（tasks 5.x）跨组字段类与静态方法链收窄

本批对齐项目既有「多窄接口构造参数 + `BattleAssembler` 多传 session」模式
（`SkillStateSyncSystem(BattleNotifyGateway, BattleIdentityAccess, ...)`、
`MovementSyncSystem(BattleNotifyGateway, BattleUnitSpaceLookup, ...)`），按 D3 收窄 3 个目标文件：

| 文件 | BUC 形态 | 收窄目标 |
|---|---|---|
| `BattleUnitTickSystem` | 字段 + 构造参数 | 6 字段 / 6 构造参数：`identity`（getBattleId）、`space`（getNavMap / processAutoAttack 首参）、`effectChain`（getPassiveSkillManager）、`config`（resolveNormalAttackSkillId / processAutoAttack 次参）、`messageGateway`（submitMessage / submitMove）、`notifyGateway`（notifyFuryStateChanged / notifySkillInfoChanged） |
| `BattleMapNpcManager` | 字段 + 构造参数 | 6 字段 / 6 构造参数：`space`（setNavMap / resetPos / registerUnit / nextStaticNpcObjGuid）、`config`（getMapObjConfig / getAltarBornNpcConfig / getCommonWildMonsterConfig）、`effectChain`（getUnitFactory）、`notifyGateway`（getNotifyService）、`identity`（getMapId）、`lifecycle`（applyToSession 第二参） |
| `RobotPathRuntimeSupport` | 7 个静态方法参数 | 按各方法实际能力域拆 `identity`（getMapId / getRandom）+ `config`（getRobotAiConfig）+ `intent`（getHeroRuntime）三个窄接口参数；`resolvePath(List, int)` 重载无 session，保持不变 |

补充约束：

- `getUnit` / `getSkillManager` 归父契约 `BattleUnitLookup`，而 `BattleUnitSpaceLookup extends
  BattleUnitLookup`；`processAutoAttack` 首参传 `space` 即可，无需额外 `unitLookup` 字段
- `CommonWildMonsterConfigManager.applyToSession(int, BattleLifecycleAccess)` 第二参是窄接口，
  收窄后传 `lifecycle` 字段（原传 BUC）
- `RobotPathRuntimeSupport` 7 个方法里 `selectInitialPathTarget` 需 identity + config + intent，
  `getPathVec` / `resolvePath` / `resolveNodePosition` / `resolveNextNodeIndex` 需 identity + config，
  `selectForwardTarget` 需 identity + intent，`isAtHome` 只需 intent；按「实际用到」逐个声明，
  调用链层层传递，判空统一用首个参数
- 调用点同步：`BattleAssembler` 两处构造多传 6 次 `session`；`RobotMoveByPathAction` 补
  `BattleConfigLookup config` 局部变量并改传 `(identity, config, intent, unit, mode)`；
  8 处测试构造调用点（含 `RecordingBattleUnitTickSystem` 的 `super(...)`）同步多传 6 次 session
- 1 处 `resolveNextNodeIndex` 调用点（12 空格缩进）与 1 处 `super(...)` 旧签名在首轮脚本中
  漏改，由 test-compile 暴露后补齐（编译兜底有效）

**结果（第 4 批已完成）**：3 个目标文件零 BUC 类型引用，全库引用文件数 19 → 16；
1 处改写后超长行折行、checkstyle 回到 12 条存量；定向 67 用例、模块全量 1086 用例、
全模块 9 模块全绿；change 保持活动，第 6 节两个大文件与 7/8 节收尾留后续。

### D10 · 第 5 批（tasks 6.2）BattleSpawnSystem 逐段收窄

`BattleSpawnSystem`（1021 行、41 处 session 调用、9 处构造调用点）按 D4 逐段替换、
每段跑 spawn 定向回归。字段为 `private final BattleUnitContext session`，构造参数同类型。
实测 16 个 `session.xxx()` 方法按能力域归 6 个窄接口：

| 窄接口 | 方法（调用次数） |
|---|---|
| `BattleConfigLookup config` | getAltarBornNpcConfig(5) / getMapBaseConfig(1) / getGuideBornNpcConfig(1) / getUnitConfig(1) |
| `BattleIdentityAccess identity` | getBattleId(5) / nextSummonObjGuid(4) / getMapId(2) / getRandom(1) |
| `BattleUnitSpaceLookup space` | resetPos(4) / registerUnit(4) / nextStaticNpcObjGuid(1) |
| `BattleEffectChainAccess effectChain` | getUnitFactory(4) |
| `BattleOutboundGateway outbound` | notifyHeroInfoChanged(1) / notifyAltarBSIco(1) / notifyBornSoler(1) |
| `BattleGuideAccess guide` | supportsGuideBattleSpecialization(1) |

**分段（保持每段可编译）**：因 Java 编译原子性，先加 6 个窄接口字段并从构造的
`session` 赋值（**保留** BUC 字段与构造参数），再按能力域组逐段替换 `session.xxx` 调用，
每段后跑 spawn 定向测试；最后一段替换完才删除 BUC 字段、把构造参数改为 6 个窄接口，
并同步 `BattleAssembler` 与 9 处测试构造调用点。

- 段 1：字段/构造骨架 + `config` / `identity` 组（配置读取、祭坛/兵线/野怪配置、battleId/随机数）
- 段 2：`space` / `effectChain` 组（出兵/野怪生成的点位修正、注册、NPC 工厂）
- 段 3：`outbound` / `guide` 组（下行通知、引导特化判定）+ 收口删 BUC

补充约束：

- 每段替换按**方法名机械映射**，无语义变化；`session.getBattleId()` 多出现在日志参数里，
  一并替换到 `identity`
- 收口后 `BattleAssembler:159` 与各测试构造各多传 6 次 `session`（`BattleSession` 实现全部窄接口）
- `SightSystem`（6.1，2872 行 / 22 处构造调用点）仍是本 change 最后一块，留后续批次

**结果（第 5 批已完成）**：`BattleSpawnSystem` 零 BUC 类型引用，全库引用文件数
16 → 15；3 段各自 spawn 定向回归全绿（15 / 15 / 17 用例），模块全量 1086 用例、
全模块 9 模块全绿；`BattleAssembler` 与 9 处测试构造调用点同步完成；
`SightSystem`（6.1）仍留后续，change 保持活动。

### D11 · 第 6 批（tasks 6.1）SightSystem 逐段收窄与 SightContext 硬约束

**实测**：`SightSystem` 2872 行、22 处构造调用点（1 装配 + 21 测试）。字段与构造参数中
`BattlePlayerLookup playerLookup` 已在前期批次收窄完毕（其值来自 `session.getPlayerRegistry()`，
是 `PlayerRegistry` 类型，供 7 处 `getPlayerToHeroObjGuidMap()` 使用），本批保留不动。
36 处 `session.xxx` 调用的能力域映射：

| 新增窄接口字段 | 方法 | 处数 | 赋值来源 |
|---|---|---|---|
| `outbound`（`BattleOutboundGateway`） | `getBattleUnicastOutboundInternal` / `getBattleOutboundInternal` | 18 | `session` |
| `playerView`（`BattlePlayerLookup`） | `isPlayerObserver` / `resolvePlayerGuidByHeroObjGuid` | 9 | `session` |
| `identity`（`BattleIdentityAccess`） | `getBattleId` / `getCurrentBattleTimeMillis` | 4 | `session` |

三个新增字段均直接由构造参数 `session` 转型赋值（BUC 是全部窄接口的父类型），与旧
`session.xxx` 调用**指向同一对象**、行为严格等价；SHALL NOT 复用既有 `playerLookup`
字段顶替（见下方段 2 语义坑）。

另有 2 处 `session == null` 判空（`getObWatchers` 与 campGroup 分支）与 1 处
`new SightNotifyService(session, this)`（`SightNotifyService` 构造首参已是
`BattleOutboundGateway`）。

**硬约束（本批新发现）**：`SightSystem:216` 必须 `new SightContext(session,
() -> lastTickNowMillis, unitRegistry)`——`SightContext` 是 D5 的 10 个永久保留文件之一，
构造首参必须是 `BattleUnitContext`；其 `session` 被 `BuffSightObject` /
`GameUnitSightAdapter` / `RangeSightObject` / `VirtualSightObject` 4 个 sight 实现类真实调用
（`getSightNotifyService()` 依赖 `session.getSightSystem()`，`getPlayerLookup()` 直接返回
session），且 lambda `() -> lastTickNowMillis` 捕获本类实例字段、无法把 SightContext 构造
外移到装配层。故 `SightSystem` **无法做到零 BUC 引用**。

**决策（用户确认，务实收口）**：构造签名保持不变（`BattleUnitContext session,
BattlePlayerLookup playerLookup, UnitRegistry unitRegistry`，22 处调用点零改动），删除
`session` 字段，构造内局部 BUC 参数仅供 `new SightContext`；`SightNotifyService` 改传
`outbound` 窄接口；36 处调用收窄到 `outbound` / `playerView` / `identity` 三个新增字段，
既有 `playerLookup` 字段保留供 `getPlayerToHeroObjGuidMap()` 使用；2 处判空改用 `identity`。
结果：SightSystem 仅构造签名保留 1 处 BUC 引用，字段级与调用级零 BUC，符合「消费方只依赖
窄接口」精神；不触碰 D5 永久保留文件、不改装配拓扑、不动 22 处调用点。

**段 2 语义坑（实测教训）**：首版把 9 处 `session.isPlayerObserver` /
`resolvePlayerGuidByHeroObjGuid` 直接改走既有 `playerLookup` 字段，定向回归出现
2 failures + 1 error（`SendMsgToAllWatcherCallTest` NPE、`SightSystemTest.getObWatchers`
expected 2 but was 0）——测试构造传入的 `playerLookup`（`session.getPlayerRegistry()`）为
null 或未 stub，与 `BattleSession.isPlayerObserver` 的 mock stub 不等价。修正为新增
`playerView = session`（BUC 转型视图），9 处改走它后回归全绿。**结论**：D3「同一来源指向
多个窄接口变量」必须严格同源，SHALL NOT 用「虽实现同接口但来源不同」的既有字段顶替。

**对 6.3 目标的修正**：全库 BUC 引用文件数仍为 **15**，构成经逐文件实测为
10 个 D5 永久保留文件 + `SightSystem`（SightContext 构造来源，由「可收窄消费方」重分类为
「BUC 提供方边界」，与 `GameUnit.getSession()` 同类）+ 4 个 `battle-pojo-anemia` 新增的
service / 窄接口（`BattleUnitCombatService` / `BattleUnitMovementService` /
`BattleCombatAccess` / `BattleMovementAccess`，后两者仅 Javadoc 文本，第 1 批 D6 已登记）。
design 开头 Goals 与 tasks 6.3 的「仅 10 个永久保留文件」按实测修正，不静默把 6.1
记为「零残留」。

**分段（D4，逐段跑 sight 定向回归，中间保持可编译：先加窄接口字段并保留 BUC 字段）**：
- 段 1：加 `outbound` / `identity` 字段与构造赋值（保留 `session` 字段）、
  `SightNotifyService` 改传 `outbound`，替换广播组 18 处 → sight 定向 109 / 0 / 0
- 段 2：替换 `playerView` 组 9 处 + `identity` 组 4 处 + 2 处判空；暴露并修正 playerLookup
  语义坑（补 `playerView = session` 字段）→ sight 定向 109 / 0 / 0
- 段 3：删 `session` 字段与 `this.session = session;` 赋值，确认零 `session.` 调用残留，
  跑模块全量 / 全模块 / 静态校验 → sight 定向 109 / 0 / 0

**结果**：SightSystem 零 `session` 字段、零 `session.<call>` 调用，仅构造参数保留 1 处
BUC（供 `new SightContext`）；22 处构造调用点与 `BattleAssembler` 装配零改动；全库引用
文件数 15（构成见上）；模块全量 1086 / 0 / 0、全模块 9 模块 SUCCESS、checkstyle
12 + 2 条存量零新增、spotless / diff check / openspec 全通过。详见 tasks 第 6 批验证记录。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。大文件按能力拆分依赖，不再兼作全能力视图持有者。 |
| 2 | OCP | 触及并改善。新增能力只加窄接口绑定，不改已有调用方。 |
| 3 | LSP | 不涉及。`BattleSession` 仍是唯一实现，替换语义不变。 |
| 4 | DIP | 触及并改善。调用方依赖抽象窄接口而非聚合宽契约。 |
| 5 | ISP | 触及并改善。这是本 change 的核心：18 个消费方不再看到全部能力。 |
| 6 | LoD | 触及并改善。消除「经聚合契约取用」的间接链。 |
| 7 | CARP | 不涉及。接口继承组合，无组合 / 继承语义变化。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。不改 `BattleSession` 职责边界。 |
| 9 | A2 禁止 getInstance / 手写单例 | 满足。不引入静态入口。 |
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
| 继承体系字段收窄 | `effect/`、`skill/SkillEffect.java`（基类不动） | 运行时对象与适配层 |
| 运行时对象收窄 | `skill/`、`effect/` | 跟随被改类的领域归属 |
| 跨组字段类收窄 | `battle/system/`、`battle/manager/`、`ai/robot/` | 非 tick 的业务服务 |
| 局部变量收窄 | `buff/`、`damage/`、`gameobject/` | 跟随被改类 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 契约测试 | `scene-server/src/test/.../battle/world/` | 跟随被测契约 |

## Risks / Trade-offs

- [`SightSystem` / `BattleSpawnSystem` 逐段替换可能漏掉同包 / 反射引用] → 每批前全量 grep
  `BattleUnitContext` 并核对全部匹配，改完复核残留数；逐段跑 sight / spawn 定向测试。
- [收窄后变量被传给仍需聚合契约的工具方法] → 按 3.1/3.x/5.x 既有做法改传原始 session
  来源，或按实际能力域收窄工具方法参数；每批编译验证暴露漏改。
- [`SkillEffectFactory` 有 16 处 BUC 字样、含多个方法参数] → 单列一批，按方法签名逐个
  收窄，禁止整文件替换。
- [多窄接口字段让构造参数膨胀、行宽超 120] → 及时折行（断在 `, ` 之后 / `.` 之前），
  每批 `spotless:apply` + `checkstyle:check` 确认无新增 WARN。
- [Mockito 测试按具体接口 mock，收窄后 stub 失效] → 每批跑定向测试，逐个补 stub。

## Migration Plan

1. 调研定稿（第 1 章）→ 2. 小文件（第 2–3 章）→ 3. 运行时对象（第 4 章）→
   4. 跨组字段类（第 5 章）→ 5. 两个大文件（第 6 章）→ 6. 验证 → 7. 归档。
2. 每批独立提交、逐批跑定向测试；不改 Dagger 装配时序，无运行时迁移。
3. 纯 Java 重构，无数据 / 协议迁移，无需回滚脚本。

## Open Questions

- `SightSystem` / `BattleSpawnSystem` 逐段划分的粒度（按方法组还是按能力域）在 6.1 定稿。
- `SkillEffectFactory` 的多个 `BattleUnitContext` 方法参数是否全部收窄，还是保留部分
  作为「来源」参数？在 4.x 调研后按实际调用点决定。
- 全部收窄完成后，(a) 类 10 个永久保留文件是否仍有必要保留 `BattleUnitContext` 名字，
  还是可改名为 `BattleContextView` 之类？属命名层，登记为更后续候选，不在本 change 实施。

## Context

现状（`split-battle-unit-context` 归档后，2026-11-05 实测）：

- `BattleUnitContext` 已是 `extends` 8 个能力域窄接口的空组合，自身零方法声明；
  `BattleSession` 实现全部，`BattleUnitContextContractTest` 锁住 5 条结构不变量。
- 全库仍有 **52 个文件**引用 `BattleUnitContext`：4 个 0 组（契约提供方 / 纯声明）、
  2 个 1 组、24 个 2 组、10 个 3 组、4 个 4 组、5 个 5 组、1 个 6 组、2 个 7 组；
  **46 个跨 ≥2 组**，Java 字段 / 构造参数无法表达交集类型是上一轮未收窄的根因。
- `getSkillFactory` 全库仅 3 处字样：`BattleEffectChainAccess`（声明）、`BattleSession`（实现）、
  `BattleConcurrentLifecycleTest`（断言），**生产调用 0 处**。
- `submitMessage` 共 20 处调用：`ai` 13 / `battle` 7，当前归在 `BattleIdentityAccess`
  （组 6「身份与 ID / 消息边界」）。
- `SkillEffect` 有 8 个子类（`BuffEffect` / `DamageEffect` / `FlyEffect` / `HealEffect` /
  `LeadingEffect` / `LinkEffect` / `RangeEffect` / `SwitchEffect`）；`FlyEffect` 调用
  `resolveBattleSession()`。`BattleEffectManager` 因 `bindBattleSession(BattleUnitContext)`
  在 3.2 被回退。

## Goals / Non-Goals

**Goals:**

- 让跨组消费方按所需窄接口收窄（不再依赖聚合契约），且保持编译期类型安全
- 回补 `BattleEffectManager`，解除 3.2 的登记项
- 清理零调用的 `getSkillFactory`，或给出保留的显式理由
- 对 `submitMessage` 的分组归属做出定稿决策并落地
- 保持战斗语义、协议、数值与 C++ 对齐结论完全不变

**Non-Goals:**

- 不改 `BattleSession` 的职责边界（A1）
- 不按调用方新建「组合接口」——`split-battle-unit-context` 的 D1 已否决该做法
- 不改 Dagger 装配拓扑、不动 `BattleAssembler` 的创建顺序
- 不引入进程级单例 / 全局反查表 / 裸虚拟线程
- 不做全库一次性重写（分批验证）

## Decisions

### D1 · 跨组消费方用「多字段 / 多构造参数」而非交集类型

同一 `BattleSession` 实例可按需要同时注入到多个窄接口字段（或构造参数）。
替代方案：泛型交集 `<T extends A & B>`（每处方法签名都要改、可读性差）、
按调用方建组合接口（违背 D1、随调用点增减反复调整）、保持聚合契约（无收窄收益）。
选择多字段：类型安全、无需新接口、与既有 `BattleAssembler` 传参方式一致。
分批顺序按跨组数从少到多（2 组 24 个 → 3 组 10 个 → …），每批跑定向测试。

### D2 · `SkillEffect` 继承体系按「最宽子类需求」定基类返回类型

`FlyEffect` 等子类需要 identity / notify / space 多组能力，`resolveBattleSession()`
的返回类型必须覆盖全部子类；因此基类保留一个「全能力视图」字段，
但 `bindBattleSession` 的参数可收窄为调用方实际持有的窄接口
（`BattleEffectManager` 持有 `BattleIdentityAccess`，经装配传入后再在基类内部向上转）。
替代方案：把 8 个子类逐个改成多字段（改动 8 个文件 + 基类，风险高）；
本 change 先只回补 `BattleEffectManager`，子类体系的彻底拆分登记为后续候选。

### D3 · `getSkillFactory` 以「是否有真实调用点」为唯一判据

按项目「移植前先查 C++ 调用点 / 不照抄死代码」原则：先全库（含测试、全限定名、反射）
确认零调用，再从 `BattleEffectChainAccess` 与 `BattleSession` 移除，
并同步 `BattleConcurrentLifecycleTest` 的断言（改为断言其余 3 个工厂）。
若发现测试或反射依赖，则保留并在文档写明理由，不静默删除。

### D4 · `submitMessage` 独立成第 9 组的判据

入站消息提交是线程边界能力，与身份 / ID 不同域；20 处调用集中在 ai 与 battle。
决策：新增 `BattleMessageGateway`（第 9 个窄接口），把 `submitMessage` 从
`BattleIdentityAccess` 移出，聚合契约 `extends` 9 个窄接口；
由 `BattleUnitContextContractTest` 扩充断言锁住 9 个接口。
替代方案（保持在组 6）会导致「身份」接口混入消息边界能力，违背 ISP。
若调研显示拆分导致大量跨组文件反而变多，则在 1.x 记录理由并回退到保持现状。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。消息边界独立成组、跨组依赖按能力拆分。 |
| 2 | OCP | 触及并改善。新增能力只加窄接口绑定，不改已有调用方。 |
| 3 | LSP | 不涉及。`BattleSession` 仍是唯一实现。 |
| 4 | DIP | 触及并改善。调用方依赖多个抽象窄接口而非聚合契约。 |
| 5 | ISP | 触及并改善。这是本 change 的核心：跨组调用方不再看到全部能力。 |
| 6 | LoD | 触及并改善。消除「经聚合契约取用」的间接链。 |
| 7 | CARP | 不涉及。无组合 / 继承语义变化。 |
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
| 第 9 个窄接口 | `battle/world/BattleMessageGateway.java` | 运行态与数据模型的对外契约 |
| 零调用方法清理 | `battle/world/BattleEffectChainAccess.java`、`battle/manager/BattleSession.java` | 契约与实现 |
| 继承体系回补 | `battle/effect/BattleEffectManager.java`、`skill/SkillEffect.java` | 非 tick 的业务服务 / 运行时对象 |
| 跨组调用方收窄 | `ai/`、`battle/system/`、`effect/`、`skill/` 等 | 跟随被改类的领域归属 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 契约测试 | `scene-server/src/test/.../battle/world/` | 跟随被测契约 |

## Risks / Trade-offs

- [46 个跨组文件分批改动，多字段注入可能漏掉同包 / 反射引用] → 每批前全量 grep
  `BattleUnitContext` 并核对全部匹配，改完复核残留数。
- [`SkillEffect` 基类返回类型收窄会牵连 8 个子类] → 按 D2 只回补 `BattleEffectManager`，
  子类体系登记为后续候选，不在本 change 一次性重写。
- [`getSkillFactory` 可能被反射或配置间接引用] → D3 先做全库四维核查再决定删 / 留。
- [新增第 9 组会让部分跨组文件的组数变多] → 1.x 调研后用数据决策，必要时回退到保持现状。

## Migration Plan

1. 调研定稿（第 1 章）→ 2. 零调用清理与第 9 组落地（第 2/3 章）→
   3. 继承体系回补（第 4 章）→ 4. 跨组消费方分批收窄（第 5 章）→ 5. 验证 → 6. 归档。
2. 每批独立提交、逐批跑定向测试；不改 Dagger 装配时序，无运行时迁移。

## Open Questions

- `submitMessage` 独立成组后，46 个跨组文件的组数分布是否明显恶化？（1.x 用数据回答）
- `SkillEffect` 8 个子类的彻底拆分是否值得单开后续 change？（4.x 结束时评估）
- `getSkillFactory` 若测试侧有依赖，是改测试还是保留方法？（2.x 结论）

## 1.1 调研定稿（实施记录，2026-11-05）

### 统计口径

- 范围：`scene-server/src/main/java` 下含 `BattleUnitContext` 字样的全部源码文件。
- 能力域：按 8 组方法名映射统计 `.方法名(` 调用（排除注释行、接口声明行）；
  `notify` 组含 `BattleOutboundGateway` 的只读/出站方法，`space` 组含
  `BattleUnitLookup` 的 4 个方法，`intent` 组含 `BattlePlayerLookup` 方法。
- 「跨组数」= 该文件实际调用到的能力域组个数；0 组表示只声明/提供契约、不调用方法。
- 脚本 `target/refine_1_1_full.py` 可重跑，输出与本节一致。

### 按跨组数分组（共 52 文件）

| 跨组数 | 文件数 |
|---|---|
| 0 | 4 |
| 1 | 2 |
| 2 | 24 |
| 3 | 10 |
| 4 | 4 |
| 5 | 5 |
| 6 | 1 |
| 7 | 2 |

#### 跨 0 组（4 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/world/BattleUnitContext.java` | - | 0 |
| `battle/world/UnitRegistry.java` | - | 0 |
| `effect/factory/BattleEffectFactory.java` | - | 0 |
| `gameobject/factory/BattleUnitFactory.java` | - | 0 |

#### 跨 1 组（2 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/effect/BattleEffectManager.java` | identity | 2 |
| `skill/SkillEffect.java` | effect | 3 |

#### 跨 2 组（24 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `ai/AIController.java` | identity,space | 4 |
| `ai/robot/RobotAbsorbAction.java` | identity,space | 2 |
| `ai/robot/RobotAcquireTargetAction.java` | identity,space | 2 |
| `ai/robot/RobotAutoAttackAction.java` | identity,intent | 2 |
| `ai/robot/RobotAutoAttackingCondition.java` | intent,space | 3 |
| `ai/robot/RobotHeroBehaviorTreeFactory.java` | cfg,identity | 2 |
| `ai/robot/RobotMoveByPathAction.java` | identity,intent | 4 |
| `ai/robot/RobotMoveToLockedTargetAction.java` | identity,space | 2 |
| `ai/robot/RobotPrepareSkillCondition.java` | cfg,space | 3 |
| `ai/robot/RobotTransHomeAction.java` | identity,intent | 3 |
| `battle/system/BattlePassiveTickSystem.java` | identity,space | 2 |
| `battle/system/BattleSightTickSystem.java` | identity,intent | 2 |
| `battle/system/MovementSyncSystem.java` | notify,space | 4 |
| `battle/system/SkillStateSyncSystem.java` | identity,notify | 3 |
| `buff/BuffManager.java` | effect,identity | 2 |
| `damage/DamageCalculator.java` | identity,space | 2 |
| `effect/DamageEffect.java` | effect,space | 2 |
| `effect/LeadingEffect.java` | intent,notify | 4 |
| `effect/LinkEffect.java` | effect,notify | 4 |
| `gameobject/unit/Hero.java` | lifecycle,space | 2 |
| `gameobject/unit/NPC.java` | cfg,identity | 2 |
| `passive/PassiveSkillInstance.java` | effect,notify | 4 |
| `sight/api/SightContext.java` | effect,intent | 3 |
| `sight/object/RangeSightObject.java` | cfg,intent | 2 |

#### 跨 3 组（10 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `ai/robot/RobotBtUtil.java` | cfg,identity,intent | 4 |
| `ai/robot/RobotPathRuntimeSupport.java` | cfg,identity,intent | 4 |
| `ai/robot/RobotUseSkillAction.java` | cfg,identity,space | 3 |
| `battle/combat/HeroAutoAttackSupport.java` | cfg,intent,space | 5 |
| `battle/effect/BattleEffectChainService.java` | cfg,effect,space | 4 |
| `battle/goods/BattleGoodsRuleService.java` | cfg,effect,space | 3 |
| `battle/target/TargetSelectionService.java` | identity,intent,space | 4 |
| `effect/FlyEffect.java` | identity,notify,space | 5 |
| `passive/PassiveSkillManager.java` | cfg,effect,identity | 5 |
| `skill/SkillManager.java` | cfg,identity,space | 3 |

#### 跨 4 组（4 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/system/BattleGuideEventService.java` | cfg,guide,identity,intent | 8 |
| `battle/system/SightSystem.java` | identity,intent,notify,space | 8 |
| `effect/RangeEffect.java` | effect,identity,notify,space | 7 |
| `gameobject/unit/GameUnit.java` | effect,identity,notify,space | 9 |

#### 跨 5 组（5 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/manager/BattleMapNpcManager.java` | cfg,effect,identity,notify,space | 11 |
| `battle/system/BattleUnitEventBridgeService.java` | guide,intent,lifecycle,notify,space | 8 |
| `battle/system/BattleUnitTickSystem.java` | effect,identity,intent,notify,space | 12 |
| `skill/Skill.java` | cfg,effect,identity,notify,space | 7 |
| `skill/SkillEffectFactory.java` | effect,identity,intent,notify,space | 15 |

#### 跨 6 组（1 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/world/BattleWorldLifecycleService.java` | cfg,effect,identity,intent,notify,space | 7 |

#### 跨 7 组（2 文件）

| 文件 | 能力域 | 方法数 |
|---|---|---|
| `battle/manager/BattleSession.java` | effect,guide,identity,intent,lifecycle,notify,space | 66 |
| `battle/system/BattleSpawnSystem.java` | cfg,effect,guide,identity,intent,notify,space | 18 |

### 分类结论

- **契约提供方 / 实现类 / 纯声明（7 个，不可收窄）**：`BattleUnitContext`（契约本身）、
  `UnitRegistry`（仅 Javadoc 引用）、`BattleEffectFactory`（传参给跨组 `PassiveSkillInstance`）、
  `BattleUnitFactory`（注入给 `GameUnit` 构造）、`GameUnit`（`getSession()` 返回类型）、
  `SightContext`（`getSession()` 返回类型）、`BattleSession`（唯一实现类，66 处方法）。
- **单组文件（2 个）**：`BattleEffectManager`（identity）与 `SkillEffect`（effect）——
  正是 D2 / D3 的目标。二者确实只调用一个能力域，卡在间接依赖：
  `BattleEffectManager` 经 `SkillEffect.bindBattleSession(BattleUnitContext)` 传参，
  `SkillEffect` 的 `resolveBattleSession()` 返回类型须覆盖 8 个子类的多组需求。
- **跨 ≥2 组消费方（43 个 = 46 - 3 个跨组提供方）**：D1 的分批收窄对象，
  按跨组数从少到多推进（2 组 24 → 3 组 10 → 4 组 4 → 5 组 5 → 6 组 1 → 7 组 1）。
- 高频组组合：`identity,space` 与 `identity,intent` 在 ai 行为树节点最常见，
  说明 D1 的「两个字段分别注入」在 ai 目录收益最大。
- 与归档 change 的登记一致：52 个残留引用无漏改、无新增，
  `submitMessage` 独立成第 9 组的组数影响由 1.3 单独评估。


## 1.2 四维引用复核结论（实施记录，2026-11-05）

### 复核范围与结果

| 维度 | 范围 | 结果 |
|---|---|---|
| 生产调用 | `scene-server/src/main/java` 下 `.getSkillFactory(` | **0 处** |
| 测试引用 | `scene-server/src/test` 下 `getSkillFactory` | **1 处**：
  `BattleConcurrentLifecycleTest:78` 的隔离性断言方法引用 |
| 全限定名 / 字符串 | `"getSkillFactory"` 字面量，以及 xml / yml / proto / md 配置 | **0 处** |
| 反射 | `getMethod` / `getDeclaredMethod` / `findVirtual` / `lookup` 含 skillFactory | **0 处** |

全库 `getSkillFactory` 字样共 3 处（排除 openspec 文档）：
`BattleEffectChainAccess.java:58`（接口声明）、`BattleSession.java:2223`（getter，
方法体仅 `return skillFactory;`）、`BattleConcurrentLifecycleTest.java:78`（方法引用）。

### 工厂本身不是死代码

`BattleSkillFactory` 被真实使用：`BattleAssembler` 创建并传给 `UnitRegistry`，
`UnitRegistry` 注入 `SkillManager`，`SkillManager.ensureSkill` 调
`skillFactory.createSkill(cfg, owner)`。
因此**只清理 getter，不删除工厂类、不动 `UnitRegistry` / `SkillManager` 的注入链**。

### 结论：删除 getter

按 D3「以是否有真实调用点为唯一判据」，`getSkillFactory()` 是零调用 getter，
SHALL 从 `BattleEffectChainAccess`（接口声明）与 `BattleSession`
（getter、`skillFactory` 字段及其 `attachServices` 赋值）移除；
`BattleAssembler.skillFactory` 保留——它仍需传给 `UnitRegistry`。
复核 `BattleSession.java` 中 `skillFactory` 字样仅 4 处
（import / 字段 / 赋值 / getter），移除后无残留读取点。

测试侧 `BattleConcurrentLifecycleTest` 的 `"SkillFactory"` 隔离断言改为移除该行，
其余 `EffectFactory` / `AiFactory` / `UnitFactory` 三条保留，
仍能覆盖 per-battle 工厂隔离语义。

### 移交 2.x

- 2.1 删除接口声明、`BattleSession` getter / 字段 / 赋值；保留 `BattleAssembler` 字段
  与 `UnitRegistry` / `SkillManager` 注入链
- 2.2 调整 `BattleConcurrentLifecycleTest` 断言（移除 SkillFactory 一行）
- 2.3 跑 `BattleUnitContextContractTest` + `BattleConcurrentLifecycleTest` 定向测试


## 1.3 / 1.4 调研定稿（实施记录，2026-11-05）

### 1.3 `submitMessage` 独立成第 9 组的量化评估

口径：`scene-server/src/main/java` 下 `.submitMessage(` **16 次**，加测试 4 次共 20 次，
与 Context 一致；脚本 `target/refine_1_3_survey.py` 按「文件实际用到的方法名」计算
拆分前后的能力域组集合（`submitMessage` 从 identity 移出、新增 message 组）。

含 `submitMessage` 的文件共 14 个，组数变化：

| 变化 | 文件数 | 说明 |
|---|---|---|
| delta=0 | 54 | identity 组完全由 `submitMessage` 贡献，独立后等额替换为 message 组 |
| delta=+1 | 3 | `BattleSession`（实现类本身）、`EnhancedBattleSessionManager`、
  `BattleUnitTickSystem`——这三个同时用到其它 identity 方法 |

总组数 147 → 150（+3）。**11 个 ai 行为树节点**（`RobotAbsorbAction` /
`RobotBuyItemAction` / `RobotFuryExpersionAction` 等）的 identity 组仅由
`submitMessage` 贡献：独立后依赖从 10 方法的 `BattleIdentityAccess` 变成
2 个 `submitMessage` 重载的 `BattleMessageGateway`，ISP 明显改善。

**结论：独立成第 9 组，不触发 D4 的回退条件**——仅 3/57 个文件 +1 组，
且其中 1 个是实现类本身；收益（消息边界与身份解耦、11 个节点精确收窄）大于成本。
3.x 按此落地，并由扩充后的 `BattleUnitContextContractTest` 锁定 9 个接口。

### 1.4 `SkillEffect` 继承体系与 `BattleEffectManager` 最小改法

复核结果：

- `SkillEffect`：`boundSession` 字段、`bindBattleSession(BattleUnitContext)`、
  `resolveBattleSession(): BattleUnitContext` 均为聚合契约；`resolveBattleSession()`
  优先返回显式绑定，否则回退 `caster.getSession()`。
- 8 个子类中仅 `FlyEffect` 调用 `resolveBattleSession()`（3 处），并持有
  `private transient BattleUnitContext session` 字段；`LeadingEffect` / `LinkEffect` /
  `RangeEffect` 各自持有同类型字段；`DamageEffect` 用局部变量 `caster.getSession()`。
- `bindBattleSession` 调用点：`BattleEffectManager:69`（生产）与
  `FlyEffectTest:67,77`（测试）。测试的 `RecordingSession extends BattleSession`，
  传入的是真实实现类实例。
- 生产链路：`BattleEffectChainService` → `BattleSession.addEffect` →
  `BattleEffectManager.addEffect` → `bindBattleSession(session)`。

**推荐最小改法（能真正回补，4.x 实施）**：

1. `BattleEffectManager` 的字段与构造参数由 `BattleUnitContext` 收窄为
   `BattleIdentityAccess`（它只调 `getBattleId` / `nextUniqueEffectId` 两个 identity 方法）；
   `BattleAssembler` 无需改——传入的 `BattleSession` 是该接口子类型。
2. 删除 `addEffect` 中的 `effect.bindBattleSession(session)` 一行，生产效果改走
   `SkillEffect.resolveBattleSession()` 已有的 `caster.getSession()` 回退路径。
3. `SkillEffect.bindBattleSession(BattleUnitContext)` **保留**（测试仍要注入
   `RecordingSession`），`boundSession` / `resolveBattleSession()` 类型不变，
   从而不牵动 8 个子类。

**待验证点（4.2）**：跑 effect / skill 定向测试，确认所有生产效果的 `caster` 均能
经 `getSession()` 拿到 session；若存在 `caster` 为 null 或无 session 的效果，
则回退为妥协方案——`BattleEffectManager` 保留一个 `BattleUnitContext` 字段专供
`bindBattleSession`，另加 `BattleIdentityAccess` 字段供 identity 调用（双字段、
构造参数仍为聚合契约），并在文档中登记为部分收窄。

子类体系（`FlyEffect` 等 4 个持有 `BattleUnitContext` 字段）的彻底拆分按 D2
登记为后续候选 change，不在本 change 一次性重写。


## 2.x 实施记录（2026-11-05）

- 2.1 按 1.2 结论删除 `getSkillFactory`：`BattleEffectChainAccess.java` 移除接口声明；
  `BattleSession.java` 移除 getter、`skillFactory` 字段、`attachServices` 赋值与两处孤立
  Javadoc，未用 import 由 spotless 清理。`BattleAssembler.skillFactory` **保留**
  （仍传给 `UnitRegistry`），`UnitRegistry` / `SkillManager` 注入链未动。
  全库 `getSkillFactory` 字样归零。
- 2.2 `BattleConcurrentLifecycleTest` 移除 `"SkillFactory"` 隔离断言行，其余
  `EffectFactory` / `AiFactory` / `UnitFactory` 三条保留，per-battle 工厂隔离语义仍被覆盖。
- 删除后压缩 `BattleSession.java` 两处连续空行（`RegexpMultiline` WARN）。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS
- 定向：`mvn -pl scene-server -Dtest=BattleUnitContextContractTest,BattleConcurrentLifecycleTest test`
  8/8（契约测试 5 + 生命周期测试 3）
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:check` 通过；`checkstyle` 本次文件无新增 WARN（`WARN_TOTAL=12` 为存量）；
  `openspec validate --strict` valid


## 3.x 实施记录（2026-11-05，消息网关拆分）

### 改动清单

- 3.1 新增 `battle/world/BattleMessageGateway.java`：声明 2 个 `submitMessage` 重载
  （含 `ChannelHandlerContext` 参数），类级 Javadoc 说明「消息入站边界」职责。
  从 `BattleIdentityAccess.java` 删除这两个重载、`io.netty.channel.ChannelHandlerContext`
  import，并把类级 Javadoc 改为「身份与 ID 能力：战斗标识、时间与随机、ID 分配」。
- 3.2 `BattleUnitContext` 增加 `extends BattleMessageGateway`（9 个窄接口），类级 Javadoc
  「8 个」改「9 个」；`BattleSession` 增加 `implements BattleMessageGateway` 与对应 import。
- 3.3 `BattleUnitContextContractTest` 的 `CAPABILITY_INTERFACES` 加入第 9 个接口，
  3 处 DisplayName / 类级 Javadoc 的「8 个」改「9 个」。
  「9 个窄接口之间不重复声明」用例正好锁住 `submitMessage` 从 identity 移出——
  若两处都声明会立刻报错。

### 必要连带改动（拆分能编译的前提）

按 1.1 全量清单复核 `BattleIdentityAccess` 的 15 个引用文件：

- **4 个只调 `submitMessage`** 的 ai 行为树节点收窄为 `BattleMessageGateway`：
  `RobotBuyItemAction` / `RobotFuryExpersionAction` / `RobotPutAltarMonsterAction` /
  `RobotStopMoveAction`。它们的依赖从 10 方法的 `BattleIdentityAccess` 精确收窄到
  2 个重载的 `BattleMessageGateway`，正是 1.3 定稿预期的 ISP 收益。
- **`RobotBuyItemAction` 的 `RobotBtUtil.nowMillis(session, unit)`**：该工具方法参数仍是
  `BattleIdentityAccess`（3.1 收窄，只调 `getCurrentBattleTimeMillis`）；
  改用 `RobotBtUtil.nowMillis(RobotBtUtil.sessionOf(unit), unit)` 单独传参，
  `sessionOf` 返回 `BattleUnitContext`，是 `BattleIdentityAccess` 子类型，赋值成立。
  这与 3.1 对 3 个 space 文件的处理一致，再次印证「单组判定需计入间接依赖」。
- **其余保持 `BattleIdentityAccess`**：`RobotBtUtil`（`getCurrentBattleTimeMillis`）、
  `RobotGameInStartTimeCondition` / `RobotRandomCondition`（`nextRandomInt` / `getCreationTime`）、
  `BattleFinishRulesService` / `BattleEffectTickSystem` / `BattleHurtRuleService` /
  `BattleRobotAiTickSystem`（`getBattleId` / `getMapId`），均不调 `submitMessage`。
- `BattleSession` 作为实现类保留 `submitMessage` 的 2 个 public 实现（672 / 676 行），不变。

### 与 1.3 定稿的对照

1.3 预测「3 个文件 +1 组」（`BattleSession` / `EnhancedBattleSessionManager` /
`BattleUnitTickSystem`）：实测这 3 个分别用具体类 / `BattleUnitContext`（聚合契约 extends
9 个接口后仍可调用 `submitMessage`），**类型无需改动**。真正受影响的只有 4 个声明
`BattleIdentityAccess` 的 ai 节点，已按上表收窄。总组数 147→150 的预测与实测一致，
「不触发 D4 回退」的结论成立。

仍有 7 个 ai 节点（`RobotAbsorbAction` / `RobotAcquireTargetAction` /
`RobotAutoAttackAction` / `RobotMoveByPathAction` / `RobotMoveToLockedTargetAction` /
`RobotTransHomeAction` / `RobotUseSkillAction`）以 `BattleUnitContext` 调用 `submitMessage`，
它们是跨组消费方，收窄归 5.x 处理，本批不动。

### 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS（首次因 `nowMillis` 参数类型
  不匹配失败，改用 `sessionOf(unit)` 传参后通过）
- 定向：`mvn -pl scene-server "-Dtest=BattleUnitContextContractTest,
  AIControllerNpcStrategyTest,RobotHighFreqNodesSemanticTest" test` 53/53
  （契约 5 + ai 48）
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:check` 通过；删除 import / 方法留下的连续空行已压缩，
  `checkstyle` 本次文件无新增 WARN（`[WARN]` 总数 12，为存量）；
  `openspec validate --strict` valid + `--changes` 13/13


## 4.x 实施记录（2026-11-05，继承体系回补）

### 4.1 改法：绑定职责上移，而非删除（对 1.4 定稿的偏离说明）

1.4 的推荐最小改法是「删除 `BattleEffectManager.addEffect` 里的 `bindBattleSession(session)`，
生产效果改走 `SkillEffect.resolveBattleSession()` 的 `caster.getSession()` 回退」。
实证调研后改为**绑定职责上移**，理由：

- 「不改任何战斗语义」是本 change 的硬约束；删除绑定是行为改动，会让效果是否拿到全能力视图
  依赖「caster 一定有 session」这一未经验证的假设（`resolveBattleSession()` 在 caster 为 null
  或 caster.getSession() 为 null 时返回 null，`FlyEffect` 会直接放弃更新）。
- `effect.bindBattleSession(this)` 上移到 `BattleSession.addEffect` 后，绑定目标仍是同一个
  `BattleSession` 实例（原 `BattleEffectManager.session` 也就是它），行为严格等价；
  `BattleSession` 天然实现 `BattleUnitContext`，是全能力视图的合法提供方。
- 该位置在门禁 `guardVoid` 之后、`effectManager.addEffect(...)` 之前，且以 `effect != null`
  兜底，不改变非 battle 线程入队重放时的语义。

具体改动（2 个文件，8 增 / 6 删）：

- `BattleEffectManager.java`：import / 字段 / 构造参数由 `BattleUnitContext` 收窄为
  `BattleIdentityAccess`；删除 `addEffect` 里的 `bindBattleSession` 三行。
  复核该类对 `session` 的调用只有 `getBattleId()`（4 处日志）与 `nextUniqueEffectId()`（1 处），
  均属 identity 组，收窄后编译通过、零新增实现。
- `BattleSession.addEffect(SkillEffect, long, int)`：在委托 `effectManager.addEffect` 前增加
  `effect.bindBattleSession(this)`（含中文注释说明上移原因）。属「对外 API facade 的参数准备」，
  不是业务算法，符合 `BattleSession拆分开发规则` 的职责白名单。
- `BattleAssembler` **无需改**：`effectManager = new BattleEffectManager(session)` 传入的
  `BattleSession` 是 `BattleIdentityAccess` 子类型。
- `SkillEffect.bindBattleSession(BattleUnitContext)` / `boundSession` / `resolveBattleSession()`
  **保持不变**，`FlyEffectTest` 的 `bindBattleSession(this)` 与 8 个子类均不受影响。

**3.2 回退解除**：`BattleEffectManager` 不再是 `BattleUnitContext` 残留引用；
它从「因间接依赖聚合契约而回退」变为「只依赖 identity 窄接口」。

### 4.2 验证

- 编译：`mvn -pl scene-server test-compile` BUILD SUCCESS（首次因残留的 `bindBattleSession(session)`
  把 `BattleIdentityAccess` 传给 `BattleUnitContext` 参数失败，精确删除后通过）。
- 定向：`mvn -pl scene-server "-Dtest=BattleEffectManagerTest,FlyEffectTest,SkillManagerTest,
  RangeEffectTest,PassiveSkillSystemTest,BattleEffectChainServiceTest,
  BattleUnitContextContractTest" test` **80/80**，其中 `FlyEffectTest` 13/13 证明
  `resolveBattleSession()` 回退链与继承体系行为不变。
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）。
- `spotless:check` 通过；`checkstyle` 本次文件无新增 WARN（`[WARN]` 总数 12 为存量）；
  `openspec validate --strict` valid + `--changes` 13/13。
- 测试 `BattleEffectManagerTest` 用 `new BattleEffectManager(null)` 直接调度，
  收窄后 null 仍兼容（日志用 0、跳过 `nextUniqueEffectId`）。

### 4.3 后续候选登记（不静默放过）

`SkillEffect` 基类的 `resolveBattleSession()` 返回类型仍是 `BattleUnitContext`，
`FlyEffect` / `LeadingEffect` / `LinkEffect` / `RangeEffect` 各自持有该类型字段，
共 5 处全能力视图依赖。按 D2，本 change 只回补 `BattleEffectManager`，
**子类继承体系的彻底拆分登记为后续候选 change**，不在本 change 一次性重写 8 个子类 + 基类。


## 5.1 实施记录（2026-11-05，2 组消费方收窄）

### 口径修正（两处，实施前必须先纠正）

1. **分组从 8 组变 9 组**：3.x 已把 `submitMessage` 独立为 `BattleMessageGateway`，
   1.1 定稿的 8 组口径不再适用。本批按 9 组重新统计 `scene-server/src/main/java`，
   仍是 24 个「跨 2 组」文件，但组合分布变化（`message,space` / `intent,message` 等出现）。
2. **「跨组数」统计口径过宽**：1.1 的脚本统计「整个文件里所有 `.方法名(`」，
   未区分调用对象是不是持有 `BattleUnitContext` 的变量。本批改为「只统计 `session.`
   前缀的能力域方法」，用 `target/refine_5_1_calls.py` 输出每个文件的实际调用行，
   纠正了若干误判：`RobotPrepareSkillCondition` 的 `cfgMgr.getSkillConfig`、
   `BattlePassiveTickSystem` 的 `unitRegistry.getAllUnits`、
   `BattleSightTickSystem` 的 `playerRuntimeService.getPlayerToHeroObjGuidMap` 等
   调用对象是别的对象，不构成 session 的第二组依赖。

### 分 3 个子批（每批编译验证）

**子批 1 · 单组收窄（9 文件，零扩散）**：把误判为 2 组、实际 session 只用一组的
局部变量 / 字段 / 参数收窄为单个窄接口。

- `AIController`：5 处局部变量按各自方法分别收窄为 `BattleUnitSpaceLookup`(4) /
  `BattleIdentityAccess`(1)
- `RobotPrepareSkillCondition` → `BattleUnitSpaceLookup`；`RangeSightObject` →
  `BattleConfigLookup`
- `BattlePassiveTickSystem` / `BattleSightTickSystem` 字段 + 构造 → `BattleIdentityAccess`
- `RobotHeroBehaviorTreeFactory.resolveAiTypeFromBattle` 参数 → `BattleIdentityAccess`
- `RobotMoveByPathAction.submitMove` 参数 → `BattleMessageGateway`
- `Hero`(2 处) / `NPC`(3 处) 局部变量分别收窄（构造参数 `battleSession` 属 GameUnit
  注入链，保持不变）

**子批 2 · D1 多字段 / 多构造参数（3 文件）**：字段持有者真跨组，按 D1 拆为两个
窄接口字段 + 两个构造参数，装配层传同一个 `BattleSession` 两次。

- `MovementSyncSystem`：`BattleNotifyGateway` + `BattleUnitSpaceLookup`
- `SkillStateSyncSystem`：`BattleNotifyGateway` + `BattleIdentityAccess`
- `PassiveSkillInstance`：`BattleEffectChainAccess` + `BattleNotifyGateway`
- 同步 `BattleAssembler`(2 处) / `BattleEffectFactory.createPassiveSkillInstance` /
  `BattleUnitTickSystemTickTest`(8 处构造)

**子批 3 · 多局部变量（6 文件）**：ai/robot 里局部变量真跨组，按「多个窄接口局部
变量指向同一 session」收窄（D1 多字段思路在方法内的延伸）。

- `RobotAbsorbAction` / `RobotAcquireTargetAction` / `RobotMoveToLockedTargetAction`：
  `spaceSession` + `messageSession`
- `RobotAutoAttackAction` / `RobotTransHomeAction`：`intentSession` + `messageSession`
- `RobotAutoAttackingCondition`：`intentSession` + `spaceSession`

### 间接依赖处理（3.1 / 3.x 教训的延续）

下列工具方法参数仍是聚合契约或 identity 窄接口，收窄后的局部变量不能直接传：

- `AIController` 的 `HeroAutoAttackSupport.resolveNormalAttackSkillId(session, owner)`
  → 改传 `owner.getSession()`
- `RobotPrepareSkillCondition` / `RobotAutoAttackAction` 的 `RobotBtUtil.nowMillis(session, unit)`
  → 改传 `RobotBtUtil.sessionOf(unit)`
- `RobotAcquireTargetAction` 的 `findNearestEnemyByHate(session, unit, ...)`
  → 改传 `RobotBtUtil.sessionOf(unit)`

均不改工具方法签名、不改行为（`sessionOf` / `getSession` 是同一实例的幂等 getter）。
首次编译因前两处失败，修复后 3 个子批全部 BUILD SUCCESS。

### 登记保留（6 个，不静默放过）

- `SightContext`：**契约提供方**（`getSession()` 返回类型，被 `sight/object/*` 消费），
  1.1 已登记不可收窄。
- `LeadingEffect` / `LinkEffect`：**继承体系**（`SkillEffect` 子类持有全能力视图字段），
  4.3 已登记为后续候选 change。
- `BuffManager` / `DamageCalculator` / `DamageEffect`：**局部变量跨组且有多作用域 /
  多行声明**（如 `DamageCalculator` 两个方法各有一个同名 `session` 局部变量，
  其中一个同时用 space + identity）；D1 只覆盖字段 / 构造参数，此形态硬拆会显著降低
  可读性，登记为后续候选。
- `RobotMoveByPathAction` 的 23 行局部变量：牵连 `RobotPathRuntimeSupport.
  selectInitialPathTarget` / `nowMillis` / `submitMove` 三处工具方法参数，本批只收窄了
  `submitMove` 参数，局部变量保留并登记。

以上 6 个连同 4.3 的子类体系，**登记为后续候选 change**，在 5.4 复核清单中一并列出。

### 折行修复

窄接口变量名（`messageSession` / `notifyGateway` 等）比 `session` 长，导致 13 行
超过 120 字符（LineLength WARN）。按项目规则断在 `, ` 之后 / 运算符之前折行，
`checkstyle` WARN 总数回到存量 12，本次改动文件无新增 WARN。

### 验证

- 3 个子批各自 `mvn -pl scene-server test-compile` BUILD SUCCESS；折行后复编译通过
- 定向 201/201（13 个测试类，含 `BattleUnitTickSystemTickTest` / `RobotHighFreqNodesSemanticTest` /
  `SkillManagerTest` / `SightSystemTest` / 契约测试等）
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:check` 通过；`checkstyle` 本次文件无新增 WARN（`[WARN]` 12 为存量）
- `openspec validate --strict` valid + `--changes` 13/13
- 全库 `BattleUnitContext` 残留文件 **51 → 36**（本批消解 15 个）


## 5.2 实施记录（2026-11-05，3 组消费方收窄）

### 口径与清单变化

沿用 5.1 修正后的口径（9 组 + 只统计 BUC 变量自身的调用），对**当前代码状态**重新调研：
全库 BUC 残留 35 个文件，其中「跨 3 组」**8 个**（1.1 定稿按旧 8 组口径为 10 个；
5.1 消解了 15 个残留文件，且口径修正后部分文件的组数下降）。
调研脚本 `target/refine_5_2_survey.py` 可重跑。

### 分 3 个子批（每批编译验证）

**子批 A · `RobotBtUtil`（3 处局部变量单组收窄，零扩散）**：
`unitConfigOf` / `skillConfigOf` 的局部变量 → `BattleConfigLookup`，
`playerGuidOf` 的局部变量 → `BattlePlayerIntentLookup`。
`sessionOf(GameUnit)` 的返回类型**保持 `BattleUnitContext`**——它是全库的 session 来源，
调用方按需赋值到不同窄接口，收窄返回类型会反向破坏赋值链。
`nowMillis(BattleIdentityAccess, ...)` 参数在 3.1 已收窄，本批不动。

**子批 B · D1 多字段（3 个类 + 1 个工厂）**：

- `BattleEffectChainService`：`BattleConfigLookup` / `BattleEffectChainAccess` /
  `BattleUnitSpaceLookup` 三字段 + 三构造参数
- `BattleGoodsRuleService`：同上三组
- `PassiveSkillManager`：四字段——`BattleIdentityAccess` / `BattleConfigLookup` /
  `BattleEffectChainAccess` 自用，另加 `BattleNotifyGateway` **仅供工厂注入**
  （`PassiveSkillInstance` 构造在 5.1 子批 2 已拆为 effect + notify 两参数）
- 连带把 `BattleEffectFactory.createPassiveSkillInstance` 的参数由 `BattleUnitContext`
  收窄为 `(cfg, BattleEffectChainAccess, BattleNotifyGateway)`，调用点只有 `PassiveSkillManager`
- 同步 `BattleAssembler`(3 处装配) 与测试构造：`VirtualThreadBattleMessageHandlerGoodsAbsorbTest`
  (1 处)、`GameUnitTest` 内部类 `RecordingPassiveSkillManager` 的 `super(...)` (1 处)

**子批 C · `TargetSelectionService`（按方法参数收窄）**：

- `resolveAttackTargetObjGuid`：拆为 `BattlePlayerIntentLookup` + `BattleUnitSpaceLookup` +
  `BattleIdentityAccess` 三参数（intent 取锁定目标、space 取单位、identity 供
  `logNoAttackTarget` 打日志）
- `findNearestEnemyByHate` 参数 → `BattleUnitSpaceLookup`（`getAllUnits` 与
  `hatePolicy.getHateLevel` 传参均属 space 组）
- `logNoAttackTarget` 参数 → `BattleIdentityAccess`（只用 `getBattleId`）
- 同步 `BattleCombatAppService`(2 处) 与 `TargetSelectionServiceTest`(5 处) 调用，
  均传同一个 session 三次

### 编译迭代（两处漏改，编译暴露后修复）

- `BattleEffectFactory` 新增两个窄接口参数后缺 import → 补 `BattleEffectChainAccess` /
  `BattleNotifyGateway`
- `GameUnitTest` 的 `RecordingPassiveSkillManager extends PassiveSkillManager` 用
  `super(session)`（构造调用点脚本按 `new` 匹配会漏）→ 改为 `super(session, session, session, session)`

### 登记保留（3 个，不静默放过）

- `SightSystem`：**2700+ 行、30+ 处 session 调用、20+ 处测试构造**，design 已明确
  「分批替换并逐批跑 sight 回归，禁止一次性全量改写」，单独成批更稳妥。
- `RobotPathRuntimeSupport`：7 个静态方法参数连锁（方法间互相调用），且牵连 5.1 已
  登记的 `RobotMoveByPathAction` 局部变量与 3 处工具方法参数，留作后续候选。
- `FlyEffect`：`SkillEffect` 继承体系，4.3 已登记为后续候选 change。

以上 3 个连同 5.1 的 6 个、`split-battle-unit-context` 4.x 的子类体系，
统一作为**跨组消费方彻底收窄的后续候选**，在 5.4 复核清单中列出。

### 折行修复

调用点多传 session 导致 8 行超过 120 字符（LineLength WARN）：
`BattleCombatAppService`(2)、`VirtualThreadBattleMessageHandlerGoodsAbsorbTest`(1)、
`TargetSelectionServiceTest`(5)。按规则断在 `, ` 之后 / `.` 之前折行，
`checkstyle` WARN 回到存量 12。

### 验证

- 3 个子批各自 `mvn -pl scene-server test-compile` BUILD SUCCESS；折行后复编译通过
- 定向 218/218（14 个测试类，含 `TargetSelectionServiceTest` / `GameUnitTest` /
  `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` / `BattleCombatAppServiceTargetingTest`）
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:check` 通过；`checkstyle` 本次文件无新增 WARN（`[WARN]` 12 为存量）
- `openspec validate --strict` valid + `--changes` 13/13
- 全库 `BattleUnitContext` 残留文件 **36 → 32**（本批消解 4 个）


## 5.3 实施记录（2026-11-05，4 组及以上收窄）

### 口径与清单变化

沿用 5.1/5.2 修正后的口径（9 组 + 只统计 BUC 变量自身的调用，脚本
`target/refine_5_3_survey.py` 可重跑），对当前代码状态重新调研：全库 BUC 残留
31 个文件，其中「跨 4 组及以上」**9 个**（4 组 4 / 5 组 4 / 6 组 1）。
1.1 定稿按旧 8 组口径为 12 个；5.1/5.2 消解了 19 个残留文件，且口径修正后
部分文件组数下降。

### 收益递减评估（本批的关键决策）

4+ 组文件按 D1 拆成 4~6 个窄接口字段 + 同等数量的构造参数，`BattleAssembler`
需把同一个 session 重复传 4~6 次，测试构造亦同步膨胀。相比 2/3 组文件，
ISP 收益递减而可读性与装配噪音明显上升。因此按 tasks 5.3 的允许条款
「若某文件拆分收益过低，登记理由并保留」，本批**优先收窄调用点集中、
构造参数少的 3 个字段类**，其余 6 个登记为后续候选。

### 收窄的 3 个文件

- `BattleGuideEventService`（4 组）：`BattleGuideAccess` / `BattleIdentityAccess` /
  `BattlePlayerIntentLookup` / `BattleConfigLookup` 四字段 + 四构造参数
- `BattleWorldLifecycleService`（4 组）：`BattleConfigLookup` / `BattleNotifyGateway` /
  `BattleEffectChainAccess` / `BattleIdentityAccess`（该类与窄接口同在 `battle.world`
  包，无需 import）
- `BattleUnitEventBridgeService`（5 组）：`BattleUnitSpaceLookup` / `BattleGuideAccess` /
  `BattleNotifyGateway` / `BattleLifecycleAccess` / `BattlePlayerIntentLookup`，
  另加 `BattleIdentityAccess identity` **仅供 `BattleFinishRulesService.checkBaseDestroyed`
  注入**（该方法参数已是 `BattleIdentityAccess`，与 5.2 `PassiveSkillManager` 加
  `notifyGateway` 字段同理）
- 同步 `BattleAssembler`(3 处装配) 与测试构造：`BattleGuideEventServiceTest`(1)、
  `BattleUnitEventBridgeServiceTest`(1)、`BattleUnitTickSystemTickTest` 里
  `BattleWorldLifecycleService` 的 4 处多行构造

### 编译迭代（内部类残留）

`BattleUnitEventBridgeService.UnitBroadcastListener`（非 static 内部类）里有 3 处
`session == null` 检查与 1 处 `checkBaseDestroyed(session, ...)` 传参，字段拆分后
编译报「找不到符号 session」。修为 `unitSpace == null`（所有字段同源）与
`checkBaseDestroyed(identity, ...)`；因该类原本不含 identity 组，补第 6 个字段
`BattleIdentityAccess` 并同步装配/测试构造后编译通过。

### 登记保留（6 个，不静默放过）

- `BattleSpawnSystem`：**6 组、40+ 处 session 调用、7+ 处测试构造**，design 已明确
  「分批替换并逐批跑回归，禁止一次性全量改写」，单独成批更稳妥。
- `BattleMapNpcManager`（5 组 / 11 处 / 3 处测试构造）、`BattleUnitTickSystem`
  （5 组 / 9 处 / 构造已多参）：拆分收益过低，按 tasks 允许条款保留。
- `GameUnit`：**契约提供方**（`getSession()` 返回类型与 `battleSession` 字段），
  1.1 已登记不可收窄。
- `Skill` / `SkillEffectFactory`：跨组运行时对象，3.3 已登记为跨组消费方；
  `SkillEffectFactory` 还含多个 `BattleUnitContext` 方法参数，属继承/工厂体系。

以上 6 个连同 5.1 的 6 个、5.2 的 3 个、4.3 的子类体系，统一作为
**跨组消费方彻底收窄的后续候选**，在 5.4 复核清单中列出。

### 折行修复

构造调用点多传 session 导致 3 行超过 120 字符（`BattleAssembler:173`、
`BattleGuideEventService:82`、`BattleUnitEventBridgeServiceTest:55`），
按规则断在 `, ` 之后 / `.` 之前折行，`checkstyle` WARN 回到存量 12。

### 验证

- `mvn -pl scene-server test-compile` BUILD SUCCESS（内部类残留修复后）；折行后复编译通过
- 定向 60/60（11 个测试类，含 `BattleGuideEventServiceTest` /
  `BattleUnitEventBridgeServiceTest` / `BattleUnitTickSystemTickTest` /
  `BattleSessionRuntimeFactoryTest` / 契约测试）
- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:check` 通过；`checkstyle` 本次文件无新增 WARN（`[WARN]` 12 为存量）
- `openspec validate --strict` valid + `--changes` 13/13
- 全库 `BattleUnitContext` 残留文件 **32 → 29**（本批消解 3 个）


## 5.4 复核结论（2026-11-05，第 5 章收尾）

### 1. `BattleAssembler` 装配参数复核

- 全类 **46 个 public 字段**：36 个由 `= new ...` 装配，10 个进程级配置 manager
  （`skillConfig` / `unitConfig` / `robotAiConfig` / `passiveSkillConfig` /
  `guideHurtBuildConfig` / `mapObjConfig` / `altarBornNpcConfig` /
  `commonWildMonsterConfig` / `guideBornNpcConfig` / `mapBaseConfig`）
  由构造参数直接赋值（`SpringBridgeModule` 注入，或 `forStandalone` 默认实例），
  **不是装配遗漏**。
- 8 个收窄 service 的多 session 传参逐一核对「窄接口字段数 = 装配 session 参数数」：

  | service | 窄接口字段 | 装配 session 参数 |
  |---|---|---|
  | `PassiveSkillManager` | 4 | 4 |
  | `SkillStateSyncSystem` | 2 | 2 |
  | `MovementSyncSystem` | 2 | 2 |
  | `BattleGoodsRuleService` | 3 | 3 |
  | `BattleWorldLifecycleService` | 4 | 4 |
  | `BattleUnitEventBridgeService` | 6 | 6 |
  | `BattleGuideEventService` | 4 | 4 |
  | `BattleEffectChainService` | 3 | 3 |

  脚本首次把 `BattleUnitEventBridgeService` 的 9 个 `Battle*` 字段全部计入而报
  MISMATCH；精确核对后为 6 个窄接口字段 + 3 个 service 字段，与 6 次传参一致。
  全部传入同一个 `BattleSession session`，编译期签名匹配（全模块 `mvn test` 通过），
  无装配遗漏、无重复装配、无参数顺序错位。

### 2. 全库 `BattleUnitContext` 残留清单

- **main 侧 28 个文件**（5.3 提交时为 29，本批清理 1 处过时注释后减 1）；
  **test 侧 1 个文件** `BattleUnitContextContractTest`（反射引用 `BattleUnitContext.class`
  做契约断言，属合理保留）。
- main 侧按顶层目录：`battle` 8 / `effect` 5 / `ai` 4 / `gameobject` 4 /
  `skill` 4 / `buff` 1 / `damage` 1 / `passive` 0 / `sight` 1。
- 按 9 组口径统计 BUC 变量自身调用的组数：0 组 9 / 1 组 4 / 2 组 7 /
  3 组 2 / 4 组 2 / 5 组 3 / 6 组 1（共 28 个，排除契约本身）。
  注意：组数脚本对字段声明 `private transient BattleUnitContext session;`
  （结尾 `;` 而非 `[=,)]`）捕获不完整，部分 0 组文件实际持有并调用能力方法；
  分类以 5.1–5.3 各批 design 的人工核对清单为准，不以组数脚本单独下结论。

### 3. 统一后续候选清单（汇总 4.3 / 5.1 / 5.2 / 5.3，去重分组）

**（a）契约提供方 / 实现类 / 全库来源（永久保留，不可收窄）**

- `BattleUnitContext`（契约本身，已是 9 个窄接口的空组合）、`BattleSession`（唯一实现类）
- `GameUnit.getSession()` / `SightContext.getSession()` 返回类型、`BattleUnitFactory`
  注入给 GameUnit 的构造参数、`Hero` / `NPC` 的 `battleSession` 构造参数
- `RobotBtUtil.sessionOf(GameUnit)` 返回类型（全库 session 来源，收窄会反向破坏赋值链）
- `SkillEffect.boundSession` / `bindBattleSession` / `resolveBattleSession`（效果基类契约）

**（b）继承体系彻底拆分（4.3 登记）**：`SkillEffect` 基类 + `FlyEffect` /
`LeadingEffect` / `LinkEffect` / `RangeEffect` 4 个持有全能力视图字段的子类。

**（c）跨组消费方字段类（5.2 / 5.3 登记）**：`SightSystem`（2700+ 行）、
`BattleSpawnSystem`（6 组）、`BattleUnitTickSystem`、`BattleMapNpcManager`、
`RobotPathRuntimeSupport`（7 个静态方法参数连锁）。

**（d）局部变量跨组 / 多作用域（5.1 登记）**：`BuffManager` / `DamageCalculator` /
`DamageEffect` / `RobotMoveByPathAction` 第 23 行局部变量。

**（e）跨组运行时对象（3.3 登记）**：`Skill` / `SkillEffectFactory` / `SkillManager`。

**（f）5.4 复核新发现的 1 组 / 2 组范围外残留**（5.1–5.3 各批只处理 2+ 组，
下列文件未纳入批次，如实登记不静默放过）：`SkillManager`(identity 单组局部变量)、
`RobotUseSkillAction`（局部变量）、`HeroAutoAttackSupport`（`BattleUnitContext` 方法参数）。

以上 (b)–(f) 建议合并为一个后续 change「跨组消费方与运行时对象彻底收窄」处理；
(a) 属架构上必须保留的全能力视图，不列入收窄范围。

### 4. 顺带修复

`PassiveSkillManager:65` 的注释在 5.2 把 `session` 拆成 4 个窄接口字段后已过时
（仍写「由 BattleUnitContextRuntimeFactory 注入到 session」），按「改代码必须同步改注释」
改为描述 `BattleConfigLookup` 注入与无容器场景兜底。这是文案修正，**不是接口收窄**，
但使该文件的 `BattleUnitContext` 字样归零，故 main 侧残留 29 → 28。

### 5. 验证

- 全模块 `mvn test` BUILD SUCCESS（scene-server 1058、0 error）
- `spotless:apply` / `spotless:check` 通过；`checkstyle` `[WARN]` 12 为存量，
  本次改动文件无新增 WARN
- `openspec validate --strict` valid + `--changes` 13/13
- 第 5 章（5.1–5.4）全部勾选；本 change 累计把 `BattleUnitContext` 残留文件
  从 51 收敛到 28，并把 9 个窄接口的契约测试扩充到 9 接口断言


## 6.x 验证汇总（2026-11-06）

- **6.1** 每个批次的命令均前置 JDK 21 覆盖
  （`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`）；
  归档复核实测 `openjdk version "21.0.12"`。
- **6.2** 全模块 `mvn test` `BUILD SUCCESS`、`[ERROR]=0`：common 70 /
  scene-server 1058 / gate 2 / login 3 / central 130 / balance 2，全部 0 失败 0 错误。
  各批次（1.x–5.x）另按 design R4 跑了 53/53、80/80、102/102、77/77、8/8、13/13、
  17/17、34/34、102/102、201/201、218/218、60/60 等定向测试。
- **6.3** `mvn -pl scene-server spotless:apply` → `spotless:check` 通过；
  `mvn checkstyle:check` 本次改动文件无新增 WARN（`[WARN]` 总数 12 为存量
  `RegexpMultiline` / `LineLength`，与 change 起始基线一致）；
  各批次累计折行修复 13 + 8 + 3 = 24 处 `LineLength`。
- **6.4** `openspec validate refine-battle-context-contracts --strict` valid；
  `openspec validate --changes` 13/13（归档前）、12/12（归档后）。

### 合规性复核（对照架构原则 A1–A9）

- 接口 `extends` 无环：5 个独立窄接口 + 3 个分别 `extends` 父契约
  （`BattleNotifyGateway` → `BattleOutboundGateway`、`BattleUnitSpaceLookup` →
  `BattleUnitLookup`、`BattlePlayerIntentLookup` → `BattlePlayerLookup`）
  + 聚合契约 `BattleUnitContext` `extends` 9 个窄接口；`BattleSession` 实现全部，
  编译期 DAG 完整（由 9 接口版 `BattleUnitContextContractTest` 锁定）。
- `getInstance(` **0 处**、`static final X INSTANCE = new` **0 处**（A2）。
- 裸虚拟线程仅 `BattleActorRuntime.java:51` 一处，属「虚拟线程使用规则」第 6 节
  明确例外（每战斗长期线程、已显式命名），本 change 未新增（A3）。
- 不改 Dagger 装配拓扑、不引入全局反查表或进程级单例、不改战斗语义 / 协议 /
  数值 / C++ 对齐结论（A1、A4–A9）。

## 7.x 归档（2026-11-06）

- 主规格：`openspec/specs/battle-context-residual-refinement/spec.md`
  （3 Requirement / 6 Scenario，delta 的 `## ADDED Requirements` → `## Requirements`，
  除首行外与 delta spec 逐字一致，已 `diff` 验证）。
- 归档位置：`openspec/changes/archive/2026-11-06-refine-battle-context-contracts/`。
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节
  **不同步 SceneServerAnalysis**（归档说明已注明）。
- tasks 全部勾选（24/24），`openspec status` 4/4 artifacts complete。

### 整条线回顾

本 change 承接 `split-battle-unit-context` 3.2 与
`align-battle-service-player-lookup` 登记的遗留候选，共 12 个本地提交：
提案 → 1.1 调研定稿 → 1.2 四维复核 → 1.3/1.4 决策 → 2.x 零调用清理 →
3.x 第 9 组消息网关 → 4.x 继承体系回补 → 5.1/5.2/5.3 分批收窄 →
5.4 装配复核 → 归档。

累计成果：全库 `BattleUnitContext` 残留文件 **51 → 28**；
收窄 26 个文件（2 组 18 + 3 组 5 + 4 组及以上 3）；
消除零调用 `getSkillFactory`；消息入站边界独立为 `BattleMessageGateway`
（第 9 个窄接口）；`BattleEffectManager` 解除 3.2 回退；
契约测试从 8 接口扩到 9 接口断言。

未静默放过的遗留统一登记在 5.4「统一后续候选清单」（6 类），
建议合并为一个后续 change 继续推进（契约提供方永久保留类除外）。

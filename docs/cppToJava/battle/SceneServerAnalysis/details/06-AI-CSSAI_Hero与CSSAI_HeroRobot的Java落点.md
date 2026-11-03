## 背景与范围

这篇文档沉淀 **C++ `CSSAI_Hero` / `CSSAI_HeroRobot` 这两层在 Java 侧长期缺失、以及 2026-11-03 补齐后的状态归属**。

起因是一次对「玩家英雄意图状态」的归属核查：Java 此前把锁定目标、自动普攻、站立普攻、追击施法、按路径移动这五类状态
全部放在 battle 级 service 里，以玩家 guid 为 key 建 `Map`。核查 C++ 原件后发现：**这五类状态一个都不在 `CSSBattle` 里**，
它们分别挂在 `CSSGameUnit`、`CSSAI`（基类）、`CSSAI_Hero`、`CSSAI_HeroRobot` 上。也就是说 Java 的那些 Map 不是为了
工程便利而选择的组织方式，而是**因为 Java 缺了 `CSSAI_Hero` / `CSSAI_HeroRobot` 这两层，被迫用「Map + 自带 key 的运行态类」去模拟对象字段**。

本文覆盖：

- C++ 四层（单位基类 / AI 基类 / 英雄 AI / 机器人英雄 AI）各自持有哪些意图状态，行号均为 `grep -n` 实测
- 为什么 `CSSHero::m_bAutoAttack` 不能作为「自动普攻击在 Hero 上」的依据（死代码判定）
- Java 补齐后的落点：`GameUnit` + `HeroAiController` + `HeroRobotAiController`
- 行为树与心跳节流如何从 `RobotAiSystem` 的两个 battle 级 Map 归位到机器人 AI 组件

本文不展开：

- 行为树组合节点 `Selector/Sequence` 的私有语义（见 `06-AI-机器人行为树组合节点语义（AddChild、Selector、Sequence）.md`）
- `SkillOutDist(80022)` 的候选过滤语义（见 `06-AI-SkillOutDist候选过滤与自动普攻执行器.md`）
- 追击施法的 500ms 刷新节奏本身（见 `06-AI-Hero锁定目标与持续追击施法链.md`）

对应 openspec change：`align-cpp-hero-intent-state-ownership`（已实施，未归档）；
commits `f0e2ceee` → `f4c8b440`（2026-11-03，58 个文件，+1820 / -738）。

---

## 结论摘要

- **C++ 的玩家英雄意图状态全部挂在对象上，没有一个在 `CSSBattle` 里。** 锁定目标在 `CSSGameUnit`，
  自动普攻 / 站立普攻 / 追击施法在 `CSSAI_Hero`，按路径移动与行为树根节点在 `CSSAI_HeroRobot`。
- **Java 此前用「battle 级 service + `Map<playerGuid, ...>` + 自带 `playerGuid` 字段的 Runtime 类」模拟这些对象字段，属自造结构（A6）。**
  典型形态就是 `HeroAutoAttackRuntime` / `HeroStandAttackRuntime` / `HeroSkillChaseRuntime` / `HeroMoveByPathRuntime`
  四个类都自带一个 `playerGuid` 字段——对象本该挂在单位或 AI 上，被放进 Map 后不得不自带 key。
- **根因不是「Java 选择集中管理」，而是 Java 没有 `CSSAI_Hero` 这一层。** 两条硬证据：
  `AIController` 只给 NPC 创建（`BattleWorldLifecycleService.java:90` 的 `if (unit.isNPC() && unit.getAiController() == null)`），
  且全库 `main` 下**没有任何 `extends AIController`**。所以本轮新建 `HeroAiController` 是补层级，不是自造结构。
- **`CSSHero::m_bAutoAttack` 是死代码，不得作为「自动普攻击在 Hero 上」的依据。**
  实测全库（排除 `CommonCPlus/` 与 `ThirdFunc/`）`m_bAutoAttack` / `GetAutoAttack()` / `SetAutoAttack()` 共 6 处命中，
  全部是声明、定义与构造函数初始化，**零读写调用点**；真身在 `CSSAI_Hero::m_ifAutoAttack`。
- **补齐后 Java 的五类状态落点：`GameUnit#lockedTargetObjGuid` + `HeroAiController` 扁平字段 + `HeroRobotAiController` 扁平字段。**
  四个 Runtime 壳类已删除，字段并入 AI 组件本体。
- **`RobotAiSystem` 的 `playerRobotBehaviorTrees` / `playerRobotLastTickMillis` 两个 battle 级 Map，同样是因为缺 `CSSAI_HeroRobot` 层而产生的自造结构，本轮一并归位。**
  `RobotAiSystem` 只保留 `playerIsAiRobot` 一个玩家级标记（对应 C++ `IfAI()`）。
- **`BattleSession` 上相关入口没有下沉门禁**：按 A1，门禁属 `BattleSession` 的线程边界职责，改造后形态是「`gateHelper.guardVoid(...)` + 解析英雄 + 单行委托」。

---

## 关键类与职责

### 1. C++ `CSSGameUnit`：锁定目标

- 声明 / 定义在**单位基类**上，因此所有单位类型都能调用，不只是 Hero
- 实测读取点：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp:326`
  （`m_pcHeroGU->GetCurBattle()->GetGameUnitByGUID(m_pcHeroGU->GetLockedTargetGUID())`，吸附前的目标合法性校验）
- 实测清除点：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp:199`
  （`AskLockTar` 中 `crsTarGUID < 1` 时 `pcHero->ClearLockedTargetGUID()`）

### 2. C++ `CSSAI`（AI 基类）：追击与攻击态的公共字段

`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI.h`

- `:41` `EAttackState m_eAttackState;`
- `:44` `CVector3D m_pcMoveTarPos;`（当前前进的目标地址）
- `:45` `TIME_TICK m_tLastCheckMoveTarTime;`（上一次检查目标坐标的时间）

注意这三项**不在 `SSAI_Hero.h` 里，而在基类 `SSAI.h`**：追击目标点与刷新时间戳是所有 AI 共用的能力，
Hero 只是其中用得最重的一个。迁移时若只在「英雄 AI」里找这几个字段，会找不到。

### 3. C++ `CSSAI_Hero`：自动普攻 / 站立普攻 / 追击施法

`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.h`

- `:32` `bool m_ifAutoAttack;`
- `:35` `CSSSkill *m_pWantUseSkill;`（希望使用的技能）
- `:43` `bool m_ifStandAttack;`（是否在站立自动攻击中）

实测使用密度（`grep -n` 全量，含声明）：

- `m_ifAutoAttack`：`SSAI_Hero.cpp` 14 处 + `SSAI_Hero.h` 2 处（声明 `:32`、取值 `:78`）
- `m_ifStandAttack`：`SSAI_Hero.cpp` 16 处 + `SSAI_Hero.h` 1 处（声明 `:43`）
- `m_pWantUseSkill`：`SSAI_Hero.cpp` `:15`（构造初始化）/ `:274`（进入追击时赋值）/ `:275`（同时初始化 `m_pcMoveTarPos`）/
  `:587`（`WantUseSkillHeartBeat` 定义）/ `:596` `:600` `:605` `:612` `:614` `:624` `:626` `:722`

### 4. C++ `CSSAI_HeroRobot`：行为树 + 按路径移动

`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_HeroRobot.h`

- `:26` `class CSSAI_HeroRobot : public CSSAI_Hero`
- `:30` `CSSBTreeNode *m_pBTreeRoot;`
- `:31` `bool m_bIfMoveByPath;`（是否正在按路径移动）
- `:33` `UINT8 m_un8ChoosedPath;`（已选路径编号）
- `:34` `UINT16 m_un16PathIndex;`（当前路径节点）
- `:35` `bool m_bIfPathForward;`（路径是否是向前的）
- `:40` `TIME_MILSEC m_tActionTime;`（最后一次做操作的时间）

关键点：**「行为树根节点」与「按路径移动状态」是同一个类的成员，不是两个分开的组件。**
这直接决定了 Java 侧 `HeroRobotAiController` 必须同时承接这两组状态，而不是再做一次拆分。

### 5. Java `GameUnit`（补齐后）

`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java`

- `:45` `private long lockedTargetObjGuid;`
- `getLockedTargetObjGuid()` / `setLockedTargetObjGuid(long)`：仅 `> 0` 才生效，否则归 0，对齐 C++ `ClearLockedTargetGUID`

落在 `GameUnit` 而不是 `Hero`，是因为 C++ 的 `GetLockedTargetGUID()` 声明在 `CSSGameUnit`，
而 Java 的 `GameUnit` 是 `Hero` 与其它单位类型的共同基类。改造后 `main` 下 `getLockedTargetObjGuid()` 有 28 个调用点。

### 6. Java `HeroAiController`（新增，对齐 `CSSAI_Hero`）

`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/HeroAiController.java`

扁平字段，不再套一层 Runtime 对象：

- 自动普攻：`autoAttacking`（`m_ifAutoAttack`）/ `attackState`（`m_eAttackState`，枚举 `AttackState.PURSUE|USE_SKILL`）/
  `autoAttackTargetObjGuid` / `autoAttackStartedAtMillis` / `autoAttackTargetX|Z` / `autoAttackMoveIssueMillis`（`m_tLastCheckMoveTarTime`）
- 站立普攻尾窗：`standAttacking`（`m_ifStandAttack`）/ `standAttackStartedAtMillis`
- 追击施法：`chasingSkill`（`m_pWantUseSkill != NULL`）/ `chaseSkillId` / `chaseTargetObjGuid` /
  `chaseTargetX|Z`（`m_pcMoveTarPos`）/ `chaseMoveIssueMillis`

主要方法：`startAutoAttack` / `retargetAutoAttack` / `enterPursue` / `markAutoAttackMoveIssued` / `enterUseSkill` / `stopAutoAttack` /
`enterStandAttack` / `stopStandAttack` / `startSkillChase` / `refreshSkillChaseMoveTarget` / `stopSkillChase`。

### 7. Java `HeroRobotAiController`（新增，对齐 `CSSAI_HeroRobot`）

`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/HeroRobotAiController.java`

`extends HeroAiController`，同时承接两组状态：

- 行为树：`behaviorTree`（`m_pBTreeRoot`）/ `lastTickMillis`（`m_tActionTime`）/ `AI_TICK_INTERVAL_MS = 100L` 节流 / `tickBehaviorTree(nowMillis)`
- 按路径移动：`movingByPath`（`m_bIfMoveByPath`）/ `pathIndex`（`m_un8ChoosedPath`）/ `nodeIndex`（`m_un16PathIndex`）/
  `pathForward`（`m_bIfPathForward`）/ `pathMoveIssueMillis`

### 8. Java `Hero` 与 `RobotAiSystem`

- `Hero.java:48` `private transient HeroAiController heroAi = new HeroAiController(this);`（**非 final**）
- `Hero.java:993` `ensureRobotAi()`：当前不是机器人 AI 组件时升级为 `HeroRobotAiController`——对齐 C++
  「`CSSAI_HeroRobot` 是 `CSSAI_Hero` 的子类」这一升级语义（C++ 在构造期定型；Java 因为 AI 标记晚于单位创建到达，用升级方法表达）
- `RobotAiSystem#ensureRobotBehaviorTreeForHeroIfNeeded`：玩家被标记 AI 时升级组件并挂行为树
- `RobotAiSystem#tick`：遍历 `UnitRegistry` 存活单位，对每个 `Hero` 的 `HeroRobotAiController` 驱动 `tickBehaviorTree`

---
## 核心函数与调用链

### 1. C++ 侧的状态归属链（读法：从单位往下钻）

```
CSSBattle                       ← 只有单位表 / 玩家表 / 地图状态，没有玩家意图
  └─ CSSGameUnit                ← GetLockedTargetGUID / ClearLockedTargetGUID
       └─ m_pAI : CSSAI         ← m_eAttackState / m_pcMoveTarPos / m_tLastCheckMoveTarTime
            └─ CSSAI_Hero       ← m_ifAutoAttack / m_ifStandAttack / m_pWantUseSkill
                 └─ CSSAI_HeroRobot  ← m_pBTreeRoot / m_bIfMoveByPath / m_un8ChoosedPath
                                        / m_un16PathIndex / m_bIfPathForward / m_tActionTime
```

这条链说明：**C++ 不需要任何「按玩家索引的意图表」**，因为意图随对象走，对象随单位表走，单位表随 `CSSBattle` 析构释放。

### 2. Java 改造前的形态（被本轮删除）

```
BattleSession（约 100 处委托方法）
  └─ BattlePlayerRuntimeService
       ├─ Map<playerGuid, HeroAutoAttackRuntime>       ← 自带 playerGuid 字段
       ├─ Map<playerGuid, HeroStandAttackRuntime>      ← 自带 playerGuid 字段
       ├─ Map<playerGuid, HeroSkillChaseRuntime>       ← 自带 playerGuid 字段
       └─ Map<playerGuid, HeroMoveByPathRuntime>       ← 自带 playerGuid 字段
  └─ PlayerRegistry
       └─ Map<playerGuid, Long> playerLockedTargetObjGuid
  └─ RobotAiSystem
       ├─ Map<playerGuid, BehaviorTree> playerRobotBehaviorTrees
       └─ Map<playerGuid, Long> playerRobotLastTickMillis
```

三处 Map 各自都要在单位离场时手工清理，还额外催生了 `PlayerRegistry.clearLockedTargetsReferencing` 这个 O(n) 反查。

### 3. Java 改造后的形态

```
BattleSession（门禁 + 单行委托：resolveHero / resolveHeroAi / resolveRobotAi）
  └─ GameUnit#lockedTargetObjGuid
  └─ Hero#heroAi : HeroAiController
       └─ HeroRobotAiController（ensureRobotAi 升级）
            ├─ behaviorTree + lastTickMillis
            └─ movingByPath / pathIndex / nodeIndex / pathForward
```

`BattlePlayerRuntimeService` 只剩两类「按 guid 索引、且不由单位自身持有」的运行态：`PlayerRegistry` 与 `heroRuntimes`；
`RobotAiSystem` 只剩 `playerIsAiRobot` 一个玩家级标记。

### 4. 单位移除时的锁定清理（行为不变，查找方式变化）

`BattleWorldLifecycleService.java:119` 仍在同一时机调用 `clearLockedTargetsReferencing(objGuid)`，
实现由「遍历 `playerLockedTargetObjGuid` 反查」改为「在 `UnitRegistry` 存活单位范围内清理指向该 objGuid 的锁定」
（`:145-151`：`if (unit != null && unit.getLockedTargetObjGuid() == objGuid) unit.setLockedTargetObjGuid(0L)`）。
调用点数量与清理时机不变，仅查找方式变化——这是本轮唯一带行为风险的改动（change R1）。

---

## 算法语义 / 技术细节

### 1. 「自带 key 的运行态类」是自造结构的指纹

判定一个 Java 结构是不是在模拟 C++ 对象字段，最稳的信号不是「用了 Map」，而是：

- 这个运行态类自己带一个 `playerGuid` / `battleId` 字段（对象本该知道自己的 owner）
- 这个字段在本类内部**除了回写 Map 之外没有业务用途**
- 状态生命周期要依赖外部 service 手工 clear，而不是随对象不可达

本轮四个 Runtime 类全部命中这三条，因此判定为自造结构，删除后字段并入 AI 组件本体。

### 2. 为什么 `m_bAutoAttack` 必须判死代码，而不是「Hero 上也有一份」

实测（排除 `CommonCPlus/` 与 `ThirdFunc/`）`grep -rn -E "GetAutoAttack|SetAutoAttack|m_bAutoAttack"` 全库共 6 处：

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.cpp:33`：构造函数初始化列表 `m_bAutoAttack(FALSE)`
- `SSHero.h:245`：成员声明
- `SSHero.h:460` / `:462`：`GetAutoAttack()` 定义
- `SSHero.h:496` / `:498`：`SetAutoAttack(bool)` 定义

**没有任何读写调用点。** 按 A6（禁止照抄 C++ 死代码），它不能作为「Java 把自动普攻挂回 `Hero` 字段」的依据；
真依据是 `CSSAI_Hero::m_ifAutoAttack`（`SSAI_Hero.h:32`，14 处使用）。这也顺带解释了为什么本轮把状态放进 AI 组件而不是 `Hero`。

> 注：`search_scene_server.py` 的 `ai` 模块（按 `SSAI` / `SSBTree` 前缀过滤）扫不到 `SSHero.h`，
> 且该脚本的 `--regex` 交替（`A|B`）在部分环境下静默零命中。核实「全库是否有调用点」这类**存在性判断**时，
> 必须用 `grep -rn` 全库扫并看全部匹配，不能只信模块过滤结果。

### 3. 「Java 缺这一层」的证据链（不是主观判断）

1. `BattleWorldLifecycleService.java:90`：`if (unit.isNPC() && unit.getAiController() == null)` —— 英雄永远拿不到 `AIController`；
2. 全库 `main` 下 `grep -rn "extends AIController"` 零命中 —— Java 没有任何 AI 子类，即缺的不只是「英雄那一层」，而是整个继承体系；
3. C++ 侧 `CSSAI_Hero` / `CSSAI_HeroRobot` 各有十几个使用点 —— 这一层在原件里是活的。

三条合起来才构成「新建 `HeroAiController` 是补层级而非自造」的论证。

### 4. 字段数量与 C++ 的差异（保留下来的工程化差异）

- 自动普攻：C++ 是 `m_ifAutoAttack` + `m_eAttackState` + `m_tLastCheckMoveTarTime` + `m_pAttackSkill`；
  Java `HeroAiController` 另保留 `autoAttackTargetObjGuid` / `autoAttackStartedAtMillis` / `autoAttackTargetX|Z`。
  目标 objguid 与坐标在 C++ 由技能对象与目标单位指针承载，Java 没有指针语义，保留显式字段是必要的，属等价表达。
- 站立普攻：C++ 的清理条件是 `tUTCMilsec + 100 > m_pAttackSkill->tCooldownMilsec`（`SSAI_Hero.cpp:822` / `:831`），
  判的是普攻技能 CD 尾窗；Java 用 `standAttackStartedAtMillis` 记时间再比窗口长度。语义等价，但**判定基准不同**，
  后续若要严格对齐，应改为按普攻技能 CD 判定而不是按自己记的时间戳。
- 追击施法：C++ 用 `m_pWantUseSkill`（技能对象指针）承载「技能 + 目标」两件事；Java 用 `chasingSkill` + `chaseSkillId` + `chaseTargetObjGuid` 三字段。

---

## 为什么这样设计

### 1. C++ 把意图挂在对象上，是为了让生命周期自动收口

单位销毁 → AI 组件销毁 → 意图状态销毁，三者同生命周期，C++ 因此**不需要任何反查清理**。
Java 用 Map 集中托管之后，就必须在单位离场、玩家离线、战斗结束等多处记得 clear，漏一处就跨战斗残留。
这是本轮搬移最直接的收益，而不是「表面方法变少」这种美观收益。

### 2. `CSSAI_HeroRobot` 同时持有行为树与路径状态，是因为机器人只有一个「自我」

机器人英雄既要沿路径推进（宏观），又要用行为树选动作（微观），两者共享同一份「我正在往哪走」的事实。
C++ 把它们放在同一个类里，配套 `m_tActionTime` 做统一节流。Java 若拆成两个组件，就需要再引入一次互相可见的引用，
反而回到「跨对象取状态」的老问题。

### 3. `BattleSession` 保留门禁与委托，是线程边界而不是偷懒

按 A1 与 `.codebuddy/rules/BattleSession拆分开发规则.md`，`BattleSession` 的职责白名单就是「线程边界 + 系统装配 + facade」。
门禁（`gateHelper.guardVoid(...)`）表达的是「这条入口必须由 battle owner 线程执行」，下沉到哪里都会丢这层语义。
因此本轮只把**状态存储**搬走，入口形态保持「门禁 + 解析英雄 + 单行委托」。

---

## 优点 / 局限 / 坑点

### 优点

- **生命周期自动收口**：状态随单位，单位随战斗，删掉三处手工清理与一个 O(n) 反查。
- **与 C++ 层级一一对应**：`GameUnit` / `HeroAiController` / `HeroRobotAiController` 三个落点可以直接回指 C++ 类，后续差异分析不用再猜。
- **自造结构消失**：四个带 `playerGuid` 的 Runtime 壳类删除，字段扁平化后更容易逐字段与 C++ 对表。

### 局限 / 坑点

- **`ensureRobotAi()` 的升级语义与 C++ 不完全同形**：C++ 在构造期就决定是 `CSSAI_Hero` 还是 `CSSAI_HeroRobot`，
  Java 因为 AI 标记晚到而用升级方法。任何在升级前读取英雄 AI 组件的代码都只能拿到基类能力，需要调用方先 `ensureRobotAi()`。
- **`BattleSession` 上仍有约 100 处入口**：本轮只搬状态不动入口签名，方法数量没有下降（change 的附带收益留待后续评估）。
- **行为树节点仍持有 `unit`**：24 个 `ai/robot/` 节点改为直读单位锁定目标，前提是 `RobotAiSystem.tick` 只在 battle 线程驱动；
  若将来有人在别的线程触发节点，会破坏 battle 线程归属。

### 迁移时最容易踩的坑

- 看到 `CSSHero::m_bAutoAttack` 就把自动普攻挂回 `Hero`：那是死代码，真身在 `CSSAI_Hero`。
- 认为「Java 已有 `AIController`，把英雄状态塞进去即可」：`AIController` 只服务 NPC，英雄根本拿不到。
- 把 `m_eAttackState` / `m_pcMoveTarPos` / `m_tLastCheckMoveTarTime` 当成 `CSSAI_Hero` 的成员：它们在基类 `SSAI.h:41/44/45`。
- 把行为树与按路径移动拆成两个组件：C++ 里它们同属 `CSSAI_HeroRobot`。
- 搬完状态就认为「清理链可以删」：单位移除时清理他人锁定这一行为必须保留，只是查找方式变了。

---

## Java 迁移提示

1. **必须保住的语义**
   - 意图状态随单位 / AI 组件生命周期，不由 battle 级 service 以 guid 为 key 集中持有；
   - 单位移除时清理「他人指向该单位的锁定」，时机与范围不变；
   - `BattleSession` 入口保留门禁，形态是「门禁 + 解析英雄 + 单行委托」。
2. **允许保留的工程化差异**
   - C++ 用指针 / 技能对象承载的「目标」在 Java 用显式 objguid + 坐标字段表达；
   - 站立普攻尾窗用时间戳而非普攻技能 CD 判定（已知差异，未收敛）。
3. **后续值得继续做的**（本 change 明确未做）
   - `BattleCombatAppService` 的攻击处理分支（`handleAttackInBattle` 等）仍走 session 委托（tasks `1.5b`）；
   - `BattleMovementAppService` 的 clear 类调用点仍走 session（tasks `2.3b`）；
   - 站立普攻尾窗的判定基准向 C++ `tCooldownMilsec` 收敛。

---

## 源码定位

### C++（只读原件，绝对路径）

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.h` / `SSGameUnit.cpp`：`GetLockedTargetGUID` / `ClearLockedTargetGUID`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI.h`：`m_eAttackState:41` / `m_pcMoveTarPos:44` / `m_tLastCheckMoveTarTime:45`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.h`：`m_ifAutoAttack:32` / `m_pWantUseSkill:35` / `m_ifStandAttack:43`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp`：`:326` 读锁定目标 / `:587` `WantUseSkillHeartBeat` / `:822` `:831` 站立普攻尾窗
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_HeroRobot.h`：`:26` 类 / `:30` `:31` `:33` `:34` `:35` `:40` 成员
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp`：`AskLockTar` 内 `:199` 清锁定
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.h`：`m_bAutoAttack:245`（死代码）/ `GetAutoAttack:460` / `SetAutoAttack:496`

### Java

新增：

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/HeroAiController.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/HeroRobotAiController.java`

删除：

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroAutoAttackRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroStandAttackRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroSkillChaseRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroMoveByPathRuntime.java`

修改：

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java`（锁定目标字段与读写）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/Hero.java`（`heroAi` 非 final + `ensureRobotAi`）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`（`resolveHero` / `resolveHeroAi` / `resolveRobotAi` + 门禁保留）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattlePlayerRuntimeService.java`（瘦身 + 类注释写明已迁出的三类状态）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/PlayerRegistry.java`（删 `playerLockedTargetObjGuid`）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleWorldLifecycleService.java`（锁定清理改遍历存活单位）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/HeroAutoAttackSupport.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleCombatAppService.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystem.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/RobotAiSystem.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/` 下 24 个行为树节点

新增 / 更新测试：

- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/HeroAiControllerTest.java`（新增）
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/HeroRobotAiControllerTest.java`（新增）
- `gameobject/unit/GameUnitTest.java`、`battle/system/RobotAiSystemTest.java`、`battle/combat/BattleCombatAppServiceTargetingTest.java`、
  `battle/manager/HeroWantUseSkillChaseTest.java`、`battle/system/BattleUnitTickSystemTickTest.java`、
  `ai/robot/RobotHighFreqNodesSemanticTest.java`、`ai/robot/RobotSkillSelectionTest.java`、`battle/target/TargetSelectionServiceTest.java`、
  `battle/world/BattlePlayerRuntimeServiceTest.java`（删掉已迁出状态的用例）

---

## 【待确认】

1. **全量测试结果由实施方提供，本文档未重跑**：`mvn -pl scene-server test` 1044 通过为本轮实施方的验收口径；
   tasks.md 的 `6.2`~`6.6`（test-compile / 定向测试 / spotless / 全量 / openspec validate）在文档同步时点仍未勾选。
2. **tasks `1.5b` / `2.3b` 未实施**：`BattleCombatAppService` 的攻击处理分支与 `BattleMovementAppService` 的 clear 类调用点仍走 session 委托。
   这两条是「英雄可能缺席或已死时解析不到即 no-op」的语义问题，未落地前不算完成对齐。
3. **站立普攻尾窗的判定基准差异**（见「字段数量与 C++ 的差异」）：Java 记时间戳，C++ 比普攻技能 CD，二者在技能被刷新 / 换普攻技能时可能不等价，无联调证据。
4. **`BattleSession` 表面方法数未下降**：本轮只搬状态，入口签名未合并，proposal 里「减少约 100 处委托方法」的收益尚未兑现。

---

## 13. 2026-11-03 补充（change `align-cpp-hero-ifai-ownership`）：`CSSHero::IfAI` 的归属回迁

> 本节只增不改，不覆盖第 1~12 节与本文档原有结论。
> 对应 openspec change `align-cpp-hero-ifai-ownership`（已实施、`mvn -pl scene-server test` 全量通过，未归档）。
> 上一轮 `align-cpp-hero-intent-state-ownership` 把六类意图状态归位后，`RobotAiSystem` 里还剩一个
> `Map<playerGuid, Boolean> playerIsAiRobot`；本轮要回答的是「是否由 AI 驱动」这份真值到底属于谁。

### 13.1 背景与范围

Java 此前由 `RobotAiSystem` 用 `Map<playerGuid, Boolean> playerIsAiRobot` 持有「是否由 AI 驱动」，
相当于把**英雄级属性**错放在一个**驱动行为树的 system** 里：system 的职责是驱动，不是替玩家/英雄保管属性。

C++ 侧的真值分布（`grep -n` 实测）：

- **英雄级**：`CSSHero::m_bIfAI`（`SSHero.h:636`）、`bool IfAI()`（`:639`）、`void SetIfAI(bool)`（`:643`），
  且是**构造时传入**的——`CSSHero::CSSHero(..., bool IfAI)`（`SSHero.cpp:29`，初始化列表 `:31` 的 `m_bIfAI(IfAI)`）。
- **玩家级**：`SSBattleUserInfo.ifAI`（`SSBattle.h:88`，`:96` 构造初始化为 `FALSE`，`:103` 参与空座位判定）。

本文覆盖：C++ 两份真值怎么传递、Java 归位后的落点与两条硬约束、以及被推翻的初版设想。
本文不展开：行为树节点语义（见 `06-AI-机器人行为树组合节点语义（AddChild、Selector、Sequence）.md`）、
上一轮六类意图状态的归位过程（见本文档第 1~12 节）。

### 13.2 结论摘要

1. **`IfAI` 在 C++ 是英雄字段，不是 battle 级索引。** 声明/读写点集中在 `SSHero.h:636/639/641/643/645`，
   构造形参 `SSHero.cpp:29`、初始化 `:31`。
2. **它不是死代码（A6 前提成立）。** 全库排除 `CommonCPlus/` 与 `ThirdFunc/` 后 `grep -rn "IfAI"` 共 **49 处**命中，
   分布在 `SSHero.h`、`SSHero.cpp`、`SSAI_Hero.cpp`、`SSBattle.cpp`、`SSBattle_MsgPoster.cpp`、`SSBattleMgr_GCMsg.cpp`、
   `SSBattle_Log.cpp`、`SSGameUnit.cpp`、`SSGuideBattle.cpp`、`SSNPC.cpp`、`SSBattleMgr_GCGuideMsg.cpp` 共 11 个文件。
3. **C++ 同时存在「玩家级来源」与「英雄级字段」，二者由建战流程串起来**：
   `SSBattle.cpp:356` 读 `m_asBattleUserInfo[i].ifAI` → `AddHero(..., TRUE)`（`:358-359`）→ `AddHero` 形参 `bool ifAI`（`:1487`）
   → `new CSSHero(..., ifAI)`（`:1500`）→ `m_bIfAI(IfAI)`（`SSHero.cpp:31`）。
   **这一点是本轮的关键定性依据：Java 保留「玩家级标记 + 英雄级判定」与 C++ 同构，不是自造结构。**
4. **`IfAI` 在 C++ 的核心语义是「AI 英雄吞掉外部操作指令」**：`SSHero.h:589/595/601/607/613/619/628` 七处 ask handler
   （`AskMoveDir` / `AskStopMove` / `AskUseSkill` / `AskMoveTar` / `AskStartAutoAttack` / `AskAbsorbMonster` / `AskGasExpersion`）
   一律 `if (IfAI()) return eNormal;`——由 AI 驱动的英雄不接受来自上层的操作命令。
5. **C++ 的 `IfAI` 在运行期可切换**（不是构造后只读）：掉线超 30 秒且未加载完成 → `ResetAIAtOnUserOffline`
   （`SSBattle.cpp:481-489` → `:702-708`）执行 `SetIfAI(TRUE)` + `ResetAI()`；进入 Playing（重连）时
   `SSBattle_MsgPoster.cpp:311-314` 若 `IfAI()` 则 `SetIfAI(FALSE)` + `ResetAI()` 交还给玩家。
   这与 Java 的 `ensureRobotAi()`（升级）/ `demoteRobotAi()`（降级）是同一组动作。
6. **Java 归位后**：英雄级 `Hero#isAiControlled()`（`Hero.java:1000`）；玩家级 `PlayerRegistry#playerIsAiRobot`
   （`PlayerRegistry.java:32`，存取 `:96` / `:113`）；`RobotAiSystem` **零 Map**，只驱动行为树。
7. **两条必须遵守的设计约束**（见 13.5）：升级触发条件读**玩家级**，对外判定用**英雄级 OR 玩家级**。
8. **初版设想已被实测推翻**：原本打算彻底不要 Map、直接读 `BattleUserInfo.isAI`，
   实测单测里 `BattleSession` 未把用户放进 `BattleInfo`，`getUserBattleInfo` 返回 `null`（详见 13.5）。

### 13.3 关键类与职责（Java 归位后）

| 落点 | 位置 | 职责 | 对应 C++ |
|---|---|---|---|
| `Hero#isAiControlled()` | `gameobject/unit/Hero.java:1000` | 英雄级判定：`heroAi instanceof HeroRobotAiController` | `CSSHero::IfAI()`（`SSHero.h:639`） |
| `Hero#ensureRobotAi()` | `Hero.java:1015` | 升级为机器人 AI 组件（已有，本轮复用） | `SetIfAI(TRUE)` + `ResetAI()` |
| `Hero#demoteRobotAi()` | `Hero.java:1009` | 降级回基类 `HeroAiController`，丢弃行为树 / 按路径移动运行态 | `SetIfAI(FALSE)` + `ResetAI()` |
| `PlayerRegistry#playerIsAiRobot` | `battle/world/PlayerRegistry.java:32` | 玩家级标记，与 `playerIsObserver`（`:22`）同类 | `SSBattleUserInfo.ifAI`（`SSBattle.h:88`） |
| `PlayerRegistry#setAiRobot` / `isAiRobot` | `PlayerRegistry.java:96` / `:113` | 玩家级读写 | —— |
| `RobotAiSystem#setPlayerIsAi` | `battle/system/RobotAiSystem.java:62` | 写玩家级标记 + 升级/降级 + 补触发 | —— |
| `RobotAiSystem#isPlayerAi` | `RobotAiSystem.java:86` | 对外判定：英雄级 OR 玩家级 | `pHero->IfAI()` 的各读取点 |
| `RobotAiSystem#ensureRobotBehaviorTreeForHeroIfNeeded` | `RobotAiSystem.java:108` | 英雄注册阶段按**玩家级**标记补触发升级 | `AddHero(..., ifAI)`（`SSBattle.cpp:1500`） |
| `BattleUnitTickSystem` 站立普攻判定 | `battle/system/BattleUnitTickSystem.java:215` | 改读 `hero.isAiControlled()` | `SSAI_Hero.cpp:36` / `:47` |
| `RobotHeroBehaviorTreeFactory` 配置驱动树 | `ai/robot/RobotHeroBehaviorTreeFactory.java:38` | `heroUnit instanceof Hero hero && hero.isAiControlled()` | `CSSAI_HeroRobot` 只给 AI 英雄建树 |

### 13.4 主链（读法：从「标记」到「驱动」）

**1）标记链（玩家加入战斗时）**

```
EnhancedBattleSessionManager.java:176  session.setPlayerIsAi(userId, userInfo.getIsAI())
  └─ BattleSession.java:807-808        gateHelper.guardVoid(...) 门禁 + 单行委托（A1）
       └─ BattlePlayerMembershipService.java:76-77
            └─ RobotAiSystem.java:62  setPlayerIsAi
                 ├─ :66  PlayerRegistry.setAiRobot(playerGuid, isAi)   ← 先写玩家级真值
                 ├─ :67-69  isAi=false → demoteRobotAiForPlayer → Hero#demoteRobotAi()
                 └─ :71-74  英雄已注册（heroObjGuid>0）→ ensureRobotBehaviorTreeForHeroIfNeeded(unit)
```

**2）补触发链（英雄注册阶段，覆盖「玩家已标记但英雄尚未创建」的窗口期）**

```
RobotAiSystem.java:108  ensureRobotBehaviorTreeForHeroIfNeeded(unit)
  ├─ :109-115  必须是 Hero 且 objGuid>0
  ├─ :116-119  session.resolvePlayerGuidByHeroObjGuid(...)
  ├─ :120      if (!PlayerRegistry.isAiRobot(playerGuid)) return;   ← 触发条件：玩家级
  └─ :123-125  Hero#ensureRobotAi() → RobotHeroBehaviorTreeFactory.createForHero(hero)
```

**3）判定链（对外）**

```
BattleSession.java:815-816  isPlayerAi（门禁 + 单行委托）
  └─ BattlePlayerMembershipService.java:80-81
       └─ RobotAiSystem.java:86  isPlayerAi
            ├─ :90-95  英雄已注册且 unit instanceof Hero → hero.isAiControlled()   ← 英雄级
            └─ :97     否则 / 不成立 → PlayerRegistry.isAiRobot(playerGuid)        ← 玩家级回退
```

### 13.5 技术细节

**约束 1：升级触发条件 SHALL 用玩家级，SHALL NOT 用英雄级。**

`ensureRobotBehaviorTreeForHeroIfNeeded`（`RobotAiSystem.java:120`）读 `PlayerRegistry.isAiRobot(playerGuid)`，
不能用 `Hero#isAiControlled()`。原因是死锁：

```
英雄级判定 == (AI 组件是 HeroRobotAiController)
AI 组件升级 == 只有本函数触发
→ 若触发条件也用英雄级：没有触发 → 不升级 → 判定永远 false → 永远不触发
```

这与 C++ 的顺序一致：C++ 是先有玩家级 `ifAI`（建战时写入 `SSBattleUserInfo`），再由 `AddHero` 把它
**作为参数**传给英雄构造（`SSBattle.cpp:1500`）——升级动作的输入来自玩家级，不来自英雄自身。

**约束 2：对外判定是「英雄级 OR 玩家级」，不能只取英雄级。**

`RobotAiSystem.java:93`（英雄级）与 `:97`（玩家级回退）构成 OR。只取英雄级会让
`RobotBuyItemAbsorbPrepareSkillTest` 等用例失败：这些测试在 `registerUnit` **之前**就调用 `setPlayerIsAi`，
此时英雄尚未注册、AI 组件未升级，英雄级判定为 false，机器人会拿不到行为树。
语义上这也是正确的：玩家级标记在英雄创建之前就应该生效（C++ 的 `ifAI` 同样先于英雄存在）。

**被推翻的初版设想：直接读 `BattleUserInfo.isAI`，完全不要 Map。**

初版打算让玩家级真值直接取 `BattleInfo#getUserBattleInfo(userId).getIsAI()`
（`battle/model/BattleInfo.java:318`），这样就不需要任何 Map。实测不可行：
**单测里 `BattleSession` 并未把用户放进 `BattleInfo`，`getUserBattleInfo` 返回 `null`**，
导致已标记 AI 的机器人拿不到行为树。

修正后的落点是 `PlayerRegistry`——理由不是「还需要一个 Map」，而是归位错误：
`isAI` 与既有的 `playerIsObserver`（`PlayerRegistry.java:22`）**同属玩家级属性**，
在英雄创建之前就要有值，且 OB 玩家根本没有英雄，无法挂在单位上；而留在 `RobotAiSystem` 里
等于让「驱动行为树的 system」替玩家保管属性。移入 `PlayerRegistry` 后既不新增真值源，也消除了错位。

### 13.6 为什么这样设计

- **C++ 本身就有两份真值，Java 的双真值与它同构。** 决定性证据是 `SSBattle.cpp:356 → :1500 → SSHero.cpp:31`
  这条传递链：玩家级 `ifAI` 是**输入**，英雄级 `m_bIfAI` 是**结果**。所以「玩家级标记 + 英雄级判定」不是 Java 的妥协，
  而是把 C++ 的构造期传参在运行期拆成了两段（因为 Java 的英雄创建晚于玩家加入，见下条）。
- **为什么 Java 不能像 C++ 一样「构造时一次传入」：** C++ 建战时玩家与英雄几乎同时创建
  （`SSBattle.cpp:354-366` 同一次循环里创建英雄并传 `ifAI`）；Java 的玩家先加入
  （`EnhancedBattleSessionManager:176`），英雄要等战斗开始后由 `BattleService` 创建。
  于是必然出现「玩家已标记、英雄未创建」的窗口期，补触发（`RobotAiSystem.java:108`）就是为了覆盖它。
- **英雄级判定用 `instanceof` 而不是新增布尔字段，是为了不引入第二份可变状态。**
  「是否由 AI 驱动」与「AI 组件是不是机器人那一种」是同一件事的两面；
  这也与 C++ `CSSAI_HeroRobot : public CSSAI_Hero` 的继承表达一致（CARP/LSP）。
- **玩家级属性放在 `PlayerRegistry` 而不是单位，是因为 OB 玩家没有英雄。**
  强行挂在单位上会逼出一个「英雄不存在时的退化分支」，比一个 Map 更难维护。

### 13.7 优点 / 局限 / 坑点

**优点**

- `RobotAiSystem` 零 Map：从「保管属性 + 驱动」收敛为纯驱动，职责与名字一致。
- 英雄级判定无新增可变状态，降级路径（`demoteRobotAi`）同时回收行为树与按路径移动运行态，
  不会出现「标记为非 AI 但机器人运行态残留」的中间态。
- 玩家级标记与 `playerIsObserver` 同类同处，读代码时「玩家级属性在哪」只有一个答案。

**局限 / 坑点**

- **触发条件与判定条件必须分离**（13.5 约束 1），这是本轮最容易在后续重构中被「顺手合并」而踩的坑：
  一旦有人把 `:120` 改成 `hero.isAiControlled()`，行为树会静默不再创建，且只有在机器人用例里才暴露。
- **`isAiControlled()` 读的是组件类型，不是意图**：任何一处提前调用了 `ensureRobotAi()` 都会让它变成 true。
  它表达的是「当前由 AI 驱动」，不是「玩家被标记为 AI」，两者在窗口期内不等价——这正是 OR 判定存在的原因。
- **降级会丢弃机器人专属运行态**（行为树 / 按路径移动），与旧行为（移除 Map 条目即丢弃）一致，
  但调用方若依赖降级后的残留状态会出问题。
- **C++ 的 `IfAI` 还有一层 Java 未见对等的语义**：ask handler 七处「AI 英雄吞掉外部指令」
  （`SSHero.h:589` 等），见 13.10【待确认】。

### 13.8 Java 迁移提示

- 后续若要继续对齐 C++ `IfAI`，优先级最高的三处是（均未在本 change 内实施）：
  1. `SSHero.h:589` 等七处 ask handler 的「`IfAI()` 直接返回 `eNormal`」门禁；
  2. `SSBattle.cpp:481-489` 掉线超 30 秒的 AI 托管（`SetIfAI(TRUE)` + `ResetAI()`）；
  3. `SSBattle_MsgPoster.cpp:311-314` 重连时把英雄交还玩家（`SetIfAI(FALSE)` + `ResetAI()`）。
  这三项的共同点是「`IfAI` 改变时必须 `ResetAI()`」——Java 的 `ensureRobotAi()` / `demoteRobotAi()`
  目前只换组件，是否需要等价的 AI 复位动作，需先确认 `ResetAI()` 的语义再决定。
- 不要把 `isAiControlled()` 当成「玩家是不是机器人」的唯一答案对外用；对外一律走
  `RobotAiSystem#isPlayerAi`（英雄级 OR 玩家级）。
- 迁移时若要引用 C++ 行号，注意 `search_scene_server.py` 的 `ai` 模块按 `SSAI` / `SSBTree` 前缀过滤，
  **扫不到 `SSHero.h` / `SSBattle.cpp` / `SSBattle_MsgPoster.cpp`**；做存在性判断必须 `grep -rn` 全库并看完所有匹配。

### 13.9 源码定位

**C++（只读原件，绝对路径）**

- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.h`：`m_bIfAI:636` / `IfAI():639` / `SetIfAI:643`；
  ask handler 七处吞指令 `:589` `:595` `:601` `:607` `:613` `:619` `:628`；`:668` 一处 `pHero->IfAI()`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.cpp`：构造形参 `:29`、初始化 `:31`；
  读取点 `:439` `:884` `:1996` `:2295`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h`：`ifAI:88`（玩家级）/ `:96` / `:103` / `AddHero:339`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp`：`:356` 读玩家级 → `:358-359` `AddHero(..., TRUE)`；
  `AddHero` 定义 `:1486-1487`、`new CSSHero` `:1500`；掉线托管 `:481-489`、`:702-708`；其它读取 `:485` `:678` `:937`
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`：`:311` `:313` 重连交还
- `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp`：`:36` `:47` `:416` `:551`
- 其余读取点：`SSBattleMgr_GCMsg.cpp:150/177/230/238/272/365`、`SSBattleMgr_GCGuideMsg.cpp:58`、
  `SSBattle_Log.cpp:19/45`、`SSGameUnit.cpp:546/1124/1145/1164/1179`、`SSGuideBattle.cpp:57/119/498`、`SSNPC.cpp:411`

**Java**

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/Hero.java`：`isAiControlled():1000` / `demoteRobotAi():1009` / `ensureRobotAi():1015`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/PlayerRegistry.java`：`playerIsObserver:22` / `playerIsAiRobot:32` / `setAiRobot:96` / `isAiRobot:113`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/RobotAiSystem.java`：`setPlayerIsAi:62` / `isPlayerAi:86` / `ensureRobotBehaviorTreeForHeroIfNeeded:108`（触发条件 `:120`）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystem.java`：`:215` 站立普攻 AI 判定
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotHeroBehaviorTreeFactory.java`：`:38` 配置驱动树判定
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`：`:807-808` / `:815-816` 门禁 + 单行委托
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattlePlayerMembershipService.java`：`:76-81` 转发
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/EnhancedBattleSessionManager.java`：`:176` 标记入口

### 13.10 【待确认】

1. **全量测试结果由实施方提供，本文档未重跑**（与第 12 节同一口径）：tasks `4.3`（test-compile）/ `4.5`（spotless）/
   `4.6`（`mvn -pl scene-server test` 全量）已勾选，`4.1`（本文档同步）/ `4.2`（JDK 切换）/ `4.4`（定向测试）/ `4.7`（openspec validate）
   在同步时点仍未勾选。
2. **C++「AI 英雄吞掉外部操作指令」语义在 Java 是否已有落点，未核实。** `SSHero.h:589/595/601/607/613/619/628` 七处
   `if (IfAI()) return eNormal;`，意味着 AI 英雄应忽略 `AskMoveDir` / `AskUseSkill` 等外部命令。
   本 change 未涉及这一语义，`Hero#isAiControlled()` 当前只在 AI 驱动判定与行为树工厂用到，
   **两者是否有等价门禁需另行考古**，不得据此认为已对齐。
3. **C++ 的掉线托管 / 重连回收在 Java 是否有对应入口，未核实。** `SSBattle.cpp:481-489` 的 30 秒阈值与
   `SSBattle_MsgPoster.cpp:311-314` 的 `SetIfAI(FALSE)`，语义上是「离线把英雄交给 AI、重连收回」。
   另外 C++ 改变 `IfAI` 后必调 `ResetAI()`，而 Java 的 `ensureRobotAi()` / `demoteRobotAi()` 只换组件，
   **是否需要等价复位动作未做比对**。
4. **`git status` 未见测试文件改动，而 tasks `3.3` 已勾选**（勾选项为「同步更新受影响的单元测试」）。
   可能因为最终实现保持了既有装配语义、无需改测试，也可能该条实际未做；未交叉核对。

---
## 一句话记忆法

> **C++ 的玩家英雄意图从来不在 `CSSBattle` 里，而在 `CSSGameUnit`（锁定目标）→ `CSSAI`（追击态）→ `CSSAI_Hero`（自动/站立/追击施法）→ `CSSAI_HeroRobot`（行为树 + 按路径移动）这条对象链上；Java 此前用带 `playerGuid` 的 Runtime 类加 Map 去模拟它们，本轮补上缺失的两层后，状态回到单位与 AI 组件本体。**

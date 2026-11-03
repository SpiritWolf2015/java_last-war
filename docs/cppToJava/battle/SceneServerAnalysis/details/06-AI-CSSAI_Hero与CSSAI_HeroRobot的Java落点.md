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

## 一句话记忆法

> **C++ 的玩家英雄意图从来不在 `CSSBattle` 里，而在 `CSSGameUnit`（锁定目标）→ `CSSAI`（追击态）→ `CSSAI_Hero`（自动/站立/追击施法）→ `CSSAI_HeroRobot`（行为树 + 按路径移动）这条对象链上；Java 此前用带 `playerGuid` 的 Runtime 类加 Map 去模拟它们，本轮补上缺失的两层后，状态回到单位与 AI 组件本体。**

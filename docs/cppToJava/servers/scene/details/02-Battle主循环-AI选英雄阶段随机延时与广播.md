---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-06
---

# 02-Battle主循环-AI选英雄阶段随机延时与广播

> 沉淀时间：2026-12-06。关联 openspec change `fix-battle-hero-phase-and-movement`
> 批次 B（#1，**已完成 A/B/C 三批、活动待归档**）；server token `ss`。
> C++ 外部源码只读原件绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`（GBK+CRLF）；
> 本轮行号经 ss 专用检索脚本 `search_scene_server.py` 实测（SCANNED FILES 290 / 20，非空），
> 排除 `CommonCPlus/` 与 `ThirdFunc/`。
> 本文遵守 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1「只增不覆盖」：既有 73 篇事实来源
> 一律不改写、不重编号；归档（`mv` 到 archive）与 delta spec 同步主 spec 由主 agent 单点执行，
> doc-syncer 不改 Java 代码、不 commit、不归档。

---

## 1. 背景与范围

**要回答的问题**：用户联调现象 #1「选择英雄 UI 未看到 AI 玩家选英雄」——C++ 里 AI 座位是怎样
在选英雄阶段逐个「试选 / 最终选定」并广播给客户端的？Java 侧为什么整段阶段被跳过，
补齐后落在哪个 tick 挂点、状态放哪里、随机参数如何对齐？

**起因**（`proposal.md` / `design.md` 立项实测）：`BattleMessageService.handleCreateBattle`
对 AI/OB 座位直接 `setHeroChoosed(true); setLoadComplete(true)`，跳过整个选英雄阶段；
客户端只收到真人 `16505/16506` 的广播，没有任何 AI 的 `TrySelectHero`/`SelectHero`。
C++ 原件 `CSSBattle::CheckSelectHeroTimeout`
（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:206-285`）
则由 `OnHeartBeat`（`:172`）每 tick 驱动：给每个 AI 生成随机选英雄时间点、
到点 `RandomPickHero` 并 `BroadMsgToGC_TrySelectHero`、次数到或超时后
`BroadMsgToGC_SelectHero` 并强制指派、推进 `eSSBS_SelectRune`。

**本文覆盖**：

- C++ 选英雄阶段三段语义（随机延时初始化 / 到点试选 / 全选或超时强制收敛）与广播分层；
- Java 侧 `AiHeroSelectTickSystem` / `AiHeroSelectState` / `AiHeroSelectConsts` 的挂点、状态归属、
  随机参数逐项对照、消息 28/21 的落点；
- 与既有 `selectHeroDeadline` / 阶段广播的协调，以及「6 座最终互异」由谁保证。

**本文不覆盖**：

- `BattleHeroTypeAssigner` 的分配算法与地图默认英雄配置
  （见 `02-Battle主循环-地图默认英雄按mapId配置.md`，本轮装配接线补充见其 §12）；
- 分配结果回写座位字段与重连一致性
  （见 `02-Battle主循环-AI座位英雄类型回写与重连一致性.md`、`08-Java迁移代码对照表.md` §32）；
- `CheckSelectRuneTimeout` / `CheckLoadingTimeOut` 与进场快照（见 `02-C++战斗状态机与Battle生命周期.md` §5）；
- 英雄能力域注入与配置驱动行为树（本 change 批次 C，见
  `06-AI-英雄能力域注入与配置驱动行为树进攻分支.md`）。

---

## 2. 结论摘要

1. **C++ 的 AI 选英雄是 `OnHeartBeat` 内的阶段驱动，不是建战时的一次性指派**。
   `CheckSelectHeroTimeout`（`SSBattle.cpp:206-285`）只在 `eSSBS_SelectHero`（`:208`）生效，
   首轮为 `ifAI` 座位生成 `un32AIChooseRandomNum`（`dis(10001,99999)`，`:219`）与
   `tAiNextSelectHeroTime = now + randomNum % 9000`（`:221-222`），**本轮 `continue` 不选英雄**。
2. **到点才试选**：`bIfHeroChoosed == FALSE && tAiNextSelectHeroTime <= now`（`:226-227`）时
   先写 `un32HeroTypeID = RandomPickHero(NULL, grpID, 0)`（`:229`）；
   `un8AIChooseTimes >= tAiNextSelectHeroTime % 5`（`:230`）则置 TRUE 并
   `BroadMsgToGC_SelectHero`（`:233`）；否则次数 ++、`dis(1000,5000)` 延时（`:238-239`）、
   `BroadMsgToGC_TrySelectHero`（`:240`）。即「试选可多次、最终广播只一次」。
3. **收敛条件是「全选 OR 阶段超时」**（`:260`，`GetSelectHeroTimeMs()`，主文档 §2.2 记
   `c_tSelectHeroTime = 60000`）：对仍 `bIfHeroChoosed == FALSE` 且 `un32HeroTypeID == 0` 的座位
   强制 `RandomPickHero(...)`（`:274-276`）、置 TRUE、`BroadMsgToGC_SelectHero`（`:280`），
   最后 `SetBattleState(eSSBS_SelectRune)`（`:284`）。**没有第二个阶段时钟**。
4. **Java 补齐落在既有 100ms 心跳挂点**：`BattleService.advanceBattlePhase`（`:402`）在
   `:483-484` 调 `aiHeroSelectSystem.tick(battle, now)`，由 `BattleService` 构造器
   （`:106`，`new AiHeroSelectTickSystem(this, unitConfig)`）装配；SHALL NOT 另起定时器 / 线程。
5. **状态随 `BattleInfo` 走**：`aiHeroSelectStates`（`BattleInfo.java:57`）与
   `aiHeroSelectRandom`（`:60`）是战斗内字段，`AiHeroSelectState` 承载
   `nextSelectTimeMillis` / `chooseTimes`；SHALL NOT 放 `BattleSession` 字段或进程级全局表。
6. **AI 不再建战即已选**：`BattleMessageService.handleCreateBattle` 中 AI 只
   `setLoadComplete(true)`（`:141-142`），OB 仍 `heroChoosed + loadComplete`（`:145-147`）；
   广播复用既有 `NotifyTryToChooseHero`(28) / `NotifyBattleHeroInfo`(21)，proto 未改。
7. **随机参数逐项对齐**：`RANDOM_MIN=10001`、`RANDOM_RANGE=89999`、`FIRST_DELAY_BOUND=9000`、
   `CHOOSE_TIMES_DIVISOR=5`、`RETRY_MIN_DELAY=1000`、`RETRY_RANGE=4001`；
   `pickHero` 只排除「已最终锁定」的英雄（试选临时值不占坑），6 座最终互异由
   `BattleHeroTypeAssigner` 在出场 bootstrap 保证。
8. **运行实证**：6 人 `CreateBattle`（`battleId=7777`，1 真人 + 5 AI）日志出现
   `[BATTLE_FLOW] broadcastToBattle ... otherMsgId=21`（AI 最终选定）×2 与 `otherMsgId=28`
   （AI 试选）×1，即 C++ 两条广播的等价下发；`battleId=12345` 局出现英雄移动与伤害效果。
   **Unity 真机 UI 未验证**，见第 10 节【待确认】。

---

## 3. 关键类与职责

### C++ 侧（只读原件）

| 类 / 结构 | 职责 | 关键定位 |
| --- | --- | --- |
| `CSSBattle::OnHeartBeat` | 战斗主循环，顺序调用四个 Check + `DoPlayHeartBeat` | `SSBattle.cpp:162-176`，`CheckSelectHeroTimeout` 调用点 `:172` |
| `CSSBattle::CheckSelectHeroTimeout` | 选英雄阶段唯一驱动：随机延时、试选、最终选定、超时强制收敛、推进状态 | `SSBattle.cpp:206-285`（声明 `SSBattle.h:279`） |
| `CSSBattle::RandomPickHero` | 从机器人英雄池（或玩家 `GetCanUseHeroList`）按同阵营已用英雄 / `exceptID` 过滤后均匀随机 | `SSBattle.cpp:179-204`（声明 `SSBattle.h:284`）；池来自 `CSSCfgMgr::...GetRobotUseHeroVec()`（`:184`） |
| `CSSBattle::BroadMsgToGC_SelectHero` / `BroadMsgToGC_TrySelectHero` | 最终选定 / 试选的两条广播组包（含 OB 分层） | `SSBattle_MsgPoster.cpp:43` / `:34`（声明 `SSBattle.h:471/470`）；真人入口 `SSBattle_AskHandler.cpp:88` / `:75` |
| `SBattleUserInfo` | 座位级状态：`un32AIChooseRandomNum`、`tAiNextSelectHeroTime`、`un8AIChooseTimes`、`bIfHeroChoosed`、`un32HeroTypeID`、`ifAI` | `SSBattle.h:74/94` |

**非死代码佐证**：`CheckSelectHeroTimeout` 全库有 `OnHeartBeat:172` 生产调用点；
`BroadMsgToGC_TrySelectHero` / `BroadMsgToGC_SelectHero` 除 `CheckSelectHeroTimeout` 外
还由真人请求 `SSBattle_AskHandler.cpp:75/88` 调用；`RandomPickHero` 有 `:229` / `:274` 两处调用点。

### Java 侧

| 类 / 方法 | 职责 |
| --- | --- |
| `AiHeroSelectTickSystem`（`battle/system/`） | `implements InBattleService`；`tick(BattleInfo, long)` 仅在 `SELECTING_HERO` 驱动 AI 座位；持 `BattleService` + `UnitConfigManager`，无跨战斗状态 |
| `AiHeroSelectState`（`battle/model/`） | `InBattlePojo`；`nextSelectTimeMillis` / `chooseTimes`，按 guid 存于 `BattleInfo.aiHeroSelectStates` |
| `AiHeroSelectConsts`（`battle/system/`） | 六个随机参数常量，一一对应 C++ 的 `dis` 区间与取模除数 |
| `BattleService.advanceBattlePhase`（`:402`） | 既有 100ms 心跳阶段推进；`:483-484` 挂 `aiHeroSelectSystem.tick`，`:487-494` 复用 `selectHeroDeadline` / `allChosen` 推进 |
| `BattleService.trySelectHero`（`:241`）/ `selectHero`（`:294`） | 试选写 `characterTypeId`（`:262`）并广播 28（`:279`）；最终选定写 `characterTypeId` + `setHeroChoosed(true)`（`:315-316`）并广播 21（`:332`），`allChosen` 时推进 `SELECTING_RUNE`（`:343-349`） |
| `BattleMessageService.handleCreateBattle` | 建战座位初始化；AI 只 `loadComplete=true`（`:141-142`），OB 仍已选 + 已加载（`:145-147`） |
| `BattleInfo`（`:57`/`:60`） | 战斗内 `Map<Long, AiHeroSelectState>` 与 `Random`，随 battle 生灭 |
| `UnitConfigManager.getRobotChooseHeroList()` | 机器人英雄池（对应 C++ `GetRobotUseHeroVec()`），池空 / 不足回退 `BattleEntryConsts.DEFAULT_HERO_TYPE_ID=10001` |
| `BattleHeroTypeAssigner` | 出场 bootstrap 的差异化分配，保证 6 座最终互异（见文末不覆盖声明） |

---

## 4. 核心函数与调用链

**C++ 主链（入口 → 中间节点 → 出口效果）**：

```
CSSBattleMgr::OnBattleHeartBeat → CSSBattle::OnHeartBeat (SSBattle.cpp:162)
  └─ :172 CheckSelectHeroTimeout(tUTCMilsec)          [仅 eSSBS_SelectHero，:208]
       ├─ :213-224  首轮：ifAI 且 un32AIChooseRandomNum==0
       │             → dis(10001,99999) / tAiNextSelectHeroTime = now + num % 9000 / continue
       ├─ :226-242  到点且未选定 → un32HeroTypeID = RandomPickHero(NULL, grpID, 0)  [:229]
       │             ├─ un8AIChooseTimes >= tAiNextSelectHeroTime % 5  [:230]
       │             │    → bIfHeroChoosed = TRUE [:232]
       │             │    → BroadMsgToGC_SelectHero(pos, heroType) [:233] → MsgPoster.cpp:43
       │             └─ else
       │                  → un8AIChooseTimes++ [:237] / dis(1000,5000) 延时 [:238-239]
       │                  → BroadMsgToGC_TrySelectHero(pos, heroType) [:240] → MsgPoster.cpp:34
       └─ :245-285  收敛：ifAllUserSelect || now - m_tBattleStateTime > GetSelectHeroTimeMs()  [:260]
                     → 未选且 un32HeroTypeID==0 者 RandomPickHero(...) [:274-276]
                     → bIfHeroChoosed = TRUE [:278] + BroadMsgToGC_SelectHero [:280]
                     → SetBattleState(eSSBS_SelectRune) [:284]
```

**Java 主链（本轮补齐后）**：

```
BattleHeartbeatTickSystem → BattleService.advanceBattlePhase (BattleService.java:402)
  ├─ :483-484  aiHeroSelectSystem.tick(battle, now)
  │     └─ AiHeroSelectTickSystem.tick (:46)
  │          ├─ 门禁：status != SELECTING_HERO 直接 return (:47-49)
  │          ├─ deadline = battle.getSelectHeroDeadline()；pool = unitConfig.getRobotChooseHeroList()
  │          ├─ state == null → 首轮只写 nextSelectTimeMillis (:65-72)
  │          ├─ 到点 / timeout → heroId = pickHero(battle, pool, random) (:76)
  │          │    └─ pickHero (:90-114) 只排除 heroChoosed && characterTypeId>0 的座位
  │          ├─ timeout || chooseTimes >= nextTime % 5 → battleService.selectHero(guid, heroId) (:79)
  │          │    → setCharacterTypeId + setHeroChoosed(true) (:315-316)
  │          │    → broadcastToBattle(... NotifyBattleHeroInfo_VALUE=21) (:331-332)
  │          │    → allChosen 时推进 SELECTING_RUNE (:343-349)
  │          └─ else → chooseTimes++ / battleService.trySelectHero(guid, heroId) (:81-84)
  │               → setCharacterTypeId (:262)
  │               → broadcastToBattle(... NotifyTryToChooseHero_VALUE=28) (:278-279)
  │               → session.getCapabilityBundle().sendMsgToOB(...) (:282-286)
  └─ :487-494  既有 allChosen / selectHeroDeadline 推进（SHALL NOT 另起阶段时钟）
```

---

## 5. 算法语义 / 技术细节

### 5.1 六个随机参数与 C++ 原式逐项对照

| Java 常量（`AiHeroSelectConsts`） | 值 | C++ 原式 | 说明 |
| --- | --- | --- | --- |
| `RANDOM_MIN` | 10001 | `uniform_int_distribution<int> dis(10001, 99999)`（`SSBattle.cpp:219`） | 随机种子下界 |
| `RANDOM_RANGE` | 89999 | 闭区间长度 `99999-10001+1` | `RANDOM_MIN + random.nextInt(RANDOM_RANGE)` = 10001..99999 |
| `FIRST_DELAY_BOUND` | 9000 | `randomNum % 9000`（`:222`） | 首次选英雄延时上界 0..8999ms |
| `CHOOSE_TIMES_DIVISOR` | 5 | `tAiNextSelectHeroTime % 5`（`:230`） | 试选次数阈值；注意 C++ 用的是**绝对 UTC 毫秒**取模 |
| `RETRY_MIN_DELAY` | 1000 | `uniform_int_distribution<int> dis(1000, 5000)`（`:238`） | 试选后下一次延时下界 |
| `RETRY_RANGE` | 4001 | 闭区间长度 `5000-1000+1` | `1000 + nextInt(4001)` = 1000..5000ms |

`AiHeroSelectTickSystem.tick` 的 `state.getChooseTimes() >= state.getNextSelectTimeMillis() % CHOOSE_TIMES_DIVISOR`
（`:78`）与 C++ `un8AIChooseTimes >= tAiNextSelectHeroTime % 5` 同形；首轮只写时间点、立即
`continue`（`:66-72`）对齐 C++ `:217-224`。

### 5.2 `pickHero` 的去重口径（容易误判）

- Java `pickHero`（`AiHeroSelectTickSystem.java:90-114`）只把
  `getHeroChoosed(u) == true && characterTypeId > 0` 的座位加入 `used`；
  **试选 `trySelectHero` 写入的临时 `characterTypeId` 不占坑**（`AiHeroSelectTickSystem.java:91-92`
  代码注释明确）。池内可用项均匀随机，池空 / 不足 warn 后回退
  `BattleEntryConsts.DEFAULT_HERO_TYPE_ID`（10001）。
- **6 座最终互异由 `BattleHeroTypeAssigner` 在出场 bootstrap 保证**（真人 `characterTypeId>0`
  占坑、机器人从 `UnitConfigManager.getRobotChooseHeroList()` 池随机不重复取），
  阶段级 `pickHero` 不负责最终唯一性。
- C++ `RandomPickHero`（`:179-204`）的排除判据是
  `exceptID == *iter || (grpID == m_asBattleUserInfo[j].un16GrpID && un32HeroTypeID == *iter)`
  （`:192-193`），**按座位 `un32HeroTypeID` 排除（试选临时值也写进该字段，`:229`）且限同 `grpID`**；
  Java 判据为「已最终锁定」且不分阵营。两者**不完全等价**，见第 10 节【待确认】，
  SHALL NOT 写成「逐句等价复刻 `RandomPickHero`」。

### 5.3 建战座位初始化：AI 与 OB 的分叉

`BattleMessageService.handleCreateBattle` 中：

- AI 座位：`if (getIsAI(bu)) bu.setLoadComplete(true);`（`:141-142`）——
  **不再 `setHeroChoosed(true)`**，因此进入 `SELECTING_HERO` 时 `getHeroChoosed` 为 false，
  `AiHeroSelectTickSystem` 才会为它生成随机时间点；AI 仍 `loadComplete=true` 是其不走客户端
  加载流程的既有语义，本轮不改。
- OB 座位：`setHeroChoosed(true); setLoadComplete(true);`（`:145-147`）——
  OB 不参与选英雄与加载，避免 `allChosen` / `allLoaded` 被阻塞。

`BattleService.trySelectHero` / `selectHero` 的广播同时覆盖 OB：
`trySelectHero` 额外走 `session.getCapabilityBundle().sendMsgToOB(...)`（`:282-286`），
对齐 C++ `BroadMsgToGC_TrySelectHero` 的 `SendMsgToOB` 分层；`selectHero` 走
`broadcastToBattle(...)`（`:331-332`）。proto 契约 `common/src/main/proto/GSToGC.proto`：
`eMsgToGCFromGS_NotifyBattleHeroInfo = 21`（`:30`）、`eMsgToGCFromGS_NotifyTryToChooseHero = 28`（`:37`），
本轮未改 line format / proto。

### 5.4 超时收敛与阶段时钟

`AiHeroSelectTickSystem.tick` 读 `battle.getSelectHeroDeadline()` 算 `timeout`（`:50-51`），
`timeout` 时对每个未选 AI 直接走 `battleService.selectHero(...)`（`:78-79`），
并由 `BattleService.advanceBattlePhase`（`:487-494`）的 `deadline || allChosen` 推进阶段、
`BattleService.selectHero`（`:343-349`）的 `allChosen` 推进 `SELECTING_RUNE`。
即 **Java 复用既有 deadline 与全选推进、SHALL NOT 另起一套阶段时钟**（design B/Risks
「阶段时钟」条）；C++ 对应 `:260` 的 `ifAllUserSelect || 超时` 与 `:284` `SetBattleState`。

---

## 6. 为什么这样设计

1. **阶段驱动而非建战指派**：C++ 把 AI 选英雄做成「每个座位有随机时间点、多次试选」，
   是为了让客户端选英雄 UI 能观察到 AI 的操作（`BroadMsgToGC_TrySelectHero` 逐次广播），
   而非一次性把 6 座填满。Java 建战时直接 `heroChoosed=true` 属跳过阶段语义，不是优化。
2. **挂既有 100ms 心跳**：`advanceBattlePhase` 已是 owner 线程 100ms 阶段推进挂点
   （与 `BattleHeartbeatTickSystem` 同链）；新驱动若另起定时器会破坏
   「战斗状态线程归属 / 零额外加锁」口径（见 `01-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md`）。
3. **状态随 `BattleInfo` 走**：`AiHeroSelectState` 是战斗内状态，与 C++
   `m_asBattleUserInfo[]` 座位数组同属 battle 级；放 `BattleSession` 字段违反
   `BattleSession` 只做线程边界 + 系统装配 + facade 的红线，放进程级 Map 则跨战斗串味。
4. **常量归 `XxxConsts`、单文件单主体**：`AiHeroSelectConsts` / `AiHeroSelectState` /
   `AiHeroSelectTickSystem` 三份各一个顶层类型，满足一文件一主体 / `InBattleService` /
   `InBattlePojo` 层次契约；随机参数集中也让与 C++ 原式的复核可在本表完成。
5. **不改 proto / 线格式**：`NotifyTryToChooseHero` / `NotifyBattleHeroInfo` 既有广播
   已具备与 C++ 等价的荷载（`pos` / `heroid`），补齐阶段驱动即可让客户端看到 AI 操作。

---

## 7. 优点 / 局限 / 坑点

- **优点**：一处挂点补齐整段 C++ 阶段语义；复用既有 deadline / 广播 / 状态推进；
  常量与 C++ 原式可逐项复核；状态随 battle 生灭，无锁、无全局表。
- **坑点 1（`RANDOM_RANGE` 不是 99999）**：C++ `dis(10001,99999)` 是**闭区间**，Java
  `nextInt(89999)` + 10001 才能覆盖 10001..99999；写成 99999 会越界到 199999。
  `RETRY_RANGE=4001` 同理对应 `dis(1000,5000)` 的闭区间长度。
- **坑点 2（除数基准是绝对时间）**：`tAiNextSelectHeroTime % 5` 与 Java
  `nextSelectTimeMillis % CHOOSE_TIMES_DIVISOR` 都以绝对 UTC 毫秒取模，不是「已试选次数」或
  相对延时；换基准会改变每个 AI 的试选次数上限（0..4）。
- **坑点 3（试选与最终广播的 msgId）**：`NotifyTryToChooseHero`=28 是试选（可多次、
  `setCharacterTypeId` 但不置 `heroChoosed`），`NotifyBattleHeroInfo`=21 是最终选定（一次性、
  置 `heroChoosed` 并可能推进阶段）；`BattleService.java:1420-1421` 对两者还有一条既有判定，
  改动广播时 SHALL 同时复核。
- **坑点 4（同名类导包）**：`BattleUserInfoUtils.getHeroChoosed(info)` / `getIsAI(info)` 是静态
  工具方法（同 `02-Battle主循环-AI座位英雄类型回写与重连一致性.md` §7 坑点 2）；
  `BattleMessageService`、`BattleService`、`BattleInfo` 全限定名导包前先确认。
- **局限**：Java 的超时收敛由「tick 内逐个 `selectHero` + `advanceBattlePhase` 的 deadline 推进」
  两段协作完成，而 C++ 是 `CheckSelectHeroTimeout` 尾部 `:263-285` 一个强制指派循环；
  代码组织不同、对外效果一致（未选者强制指派并广播 21、推进 `SELECTING_RUNE`），属可接受的
  工程化差异，SHALL NOT 记为「逐句等价」。

---

## 8. Java 迁移提示

- **对齐语义**：AI 座位 SHALL NOT 在建战时直接标记 `heroChoosed=true`；SHALL 在
  `SELECTING_HERO` 阶段按各自随机时间点广播 `NotifyTryToChooseHero`(28)，
  达到次数阈值或阶段超时后广播 `NotifyBattleHeroInfo`(21) 并回写 `characterTypeId`。
- **SHALL NOT** 新增阶段时钟 / 定时器 / 线程；SHALL 复用 `BattleService.advanceBattlePhase`
  的 100ms 挂点、`selectHeroDeadline` 与 `allChosen` 推进。
- **SHALL NOT** 把 `AiHeroSelectState` 放进 `BattleSession` 字段或进程级全局表；
  状态 SHALL 随 `BattleInfo` 走。
- **`pickHero` 只排除已最终锁定的英雄**（试选临时值不占坑）；最终 6 座互异 SHALL 由
  `BattleHeroTypeAssigner` 在出场 bootstrap 保证，SHALL NOT 在阶段级重复实现一套全局去重。
- **刻意差异**：池空 / 不足回退 10001（不照抄 C++ `RandomPickHero` 空池 `dis(0,-1)` UB，
  同 `02-Battle主循环-地图默认英雄按mapId配置.md` §11 越界发现 2）；OB 仍建战即已选 + 已加载。
- **回归锚点**：`AiHeroSelectPhaseTest`（3 例，连续 3 次稳定全绿）覆盖 AI 试选 / 最终选定 /
  超时推进；真红验证为「恢复 AI 建战即已选 → `Failures: 1`」。门禁 `scanned=1296
  violations=0 stale=0`；全量 `mvn test`（8 模块 1770 例 0 失败）。

---

## 9. 源码定位

### C++（只读原件，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 环节 | 绝对路径:行 | 事实 |
| --- | --- | --- |
| 阶段驱动调用点 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:172` | `OnHeartBeat` 内 `CheckSelectHeroTimeout(tUTCMilsec)` |
| 阶段驱动主体 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:206-285` | 本轮 #1 的 C++ 语义源 |
| 随机种子 / 首延时 | 同上 `:217-224` | `dis(10001,99999)`；`now + randomNum % 9000` |
| 到点试选 / 最终选定 | 同上 `:226-242` | `RandomPickHero` `:229`、`SelectHero` `:233`、`TrySelectHero` `:240`、`dis(1000,5000)` `:238` |
| 全选 / 超时收敛 | 同上 `:245-285` | `:260` 判据、`:274-280` 强制指派 + 广播、`:284` `SetBattleState(eSSBS_SelectRune)` |
| 池与去重 | 同上 `:179-204` | `RandomPickHero`，`GetRobotUseHeroVec()` `:184`、排除判据 `:192-193` |
| 广播组包 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp:34`/`:43` | `BroadMsgToGC_TrySelectHero` / `BroadMsgToGC_SelectHero` |
| 函数声明 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:279`/`:284`/`:470`/`:471` | `CheckSelectHeroTimeout` / `RandomPickHero` / 两条广播 |
| 真人请求对照 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp:75`/`:88` | 同名广播的真人入口（非死代码佐证） |
| 阶段超时常量 | `02-C++战斗状态机与Battle生命周期.md` §2.2 | `c_tSelectHeroTime = 60000` |

### Java（路径相对 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`）

| 环节 | 路径:行 | 事实 |
| --- | --- | --- |
| 阶段驱动 | `battle/system/AiHeroSelectTickSystem.java:46-87` | `tick(BattleInfo, long)`；`pickHero` `:90-114` |
| 状态 / 常量 | `battle/model/AiHeroSelectState.java`、`battle/system/AiHeroSelectConsts.java` | 两个字段 / 六个常量 |
| 状态宿主 | `battle/model/BattleInfo.java:57`/`:60` | `aiHeroSelectStates` / `aiHeroSelectRandom` |
| 装配 | `battle/service/BattleService.java:106` | `new AiHeroSelectTickSystem(this, unitConfig)` |
| 100ms 挂点 | `battle/service/BattleService.java:402`/`:483-484`/`:487-494` | `advanceBattlePhase` → `tick`；`allChosen`/`deadline` 推进 |
| 试选 / 最终选定 | `battle/service/BattleService.java:241`/`:294` | `trySelectHero` / `selectHero`；广播 28(`:279`) / 21(`:332`) |
| 建战座位初始化 | `service/BattleMessageService.java:141-147` | AI 只 `loadComplete`；OB 已选 + 已加载 |
| 机器人英雄池 | `config/UnitConfigManager.java`（`getRobotChooseHeroList()`） | 对应 C++ `GetRobotUseHeroVec()` |
| 分配器 | `battle/entry/BattleHeroTypeAssigner.java`、`battle/service/BattleService.java:959-960` | 出场 bootstrap 保证 6 座互异 |
| proto 契约 | `common/src/main/proto/GSToGC.proto:30`/`:37` | `NotifyBattleHeroInfo=21` / `NotifyTryToChooseHero=28`（未改） |
| 测试 | `scene-server/src/test/java/.../battle/system/AiHeroSelectPhaseTest.java` | 3 例 + 真红 |

---

## 10. 【待确认】与越界发现（规则 5 / 越界只报告不改）

### 10.1 【待确认】（不得写成确定结论）

1. **Unity 真机选英雄 UI 未验证**：本轮只有服务端广播日志实证（`battleId=7777` 的
   `otherMsgId=21` ×2 / `otherMsgId=28` ×1，见 `design.md`「实施复核 · 批次 B 收尾」）。
   「客户端 UI 能看到 AI 选英雄」是由广播等价性**推断**，SHALL NOT 写成「真机 UI 已验证 / 联调已通过」。
2. **`pickHero` 与 C++ `RandomPickHero` 排除判据未做对抗验证**：C++ 按座位
   `un32HeroTypeID`（含试选临时值）且限同 `grpID` 排除，Java 只排除「已最终锁定」且不分阵营；
   两者对「同一英雄可否被不同 AI 试选」等组合的等价性无实证，按规则 5 留【待确认】，
   SHALL NOT 写成「逐句等价复刻 `RandomPickHero`」。最终互异由 `BattleHeroTypeAssigner` 保证，
   该差异当前不影响出场结果。
3. **`timeout` 分支的广播时序未做真机对抗验证**：Java 在 `tick` 内逐个
   `selectHero` 并广播 21，C++ 在 `:263-285` 尾部循环强制指派；两个实现在多 AI 同时超时时
   的广播顺序 / 阶段推进时刻未逐帧核对，登记为工程化差异 +【待确认】。

### 10.2 越界发现（本轮仅报告，未动手改）

- **change 行文 `AskMovePos(16410)` 与 proto 实测不符**：`common/src/main/proto/GCToSS.proto:35`
  为 `eMsgToGSToSSFromGC_AskMovePos = 16409`，`:36` 的 16410 是 `AskAlwaysAutoAtk`；
  `CSToSS.proto:34/35` 的 16409/16410 则是 `NotifySkillModel*CfgList`（CS→SS 配置下发）。
  `design.md` / `tasks.md` 的「gate 已注册 16387/16409 转发器」指
  `gate-server/.../SceneMessageForwarder.java:34,56` 的 `GCToSS.MsgNum` 两项，属 GC 语义 ID，
  与 `CSToSS.MsgId` 同名数值不同命名空间。本文只登记口径，**不改 change 原文、不改代码**。
- `git status --short` 为干净工作树（Java 改动已由主 agent 本地提交），本轮只做文档回写；
  Java 生产调用点由全库 `grep -rln` 实证存在（`AiHeroSelectTickSystem` 2 处、
  `AiHeroSelectState` 3 处、`advanceBattlePhase` 3 处、四个测试文件齐全）。

---

> 同步登记：`details/00-索引与写作约定.md`「移植结论沉淀（2026-12-06）」、
> `08-Java迁移代码对照表.md` §35、`02-C++战斗状态机与Battle生命周期.md` §16、
> `docs/cppToJava/servers/scene/00-索引.md`「移植结论沉淀记录（2026-12-06）」。

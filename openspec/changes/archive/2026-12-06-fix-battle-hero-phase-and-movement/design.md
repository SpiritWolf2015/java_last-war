# Design（2026-12-06 · 修复选英雄阶段与战斗移动）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 战斗规模 | `Created battle 1 (mapId=1001, type=MATCH, players=6)`：真人 guid=1 + AI 900000002..900000006 |
| #3 证据 | `[BATTLE_BOOTSTRAP] hero: ... heroTypeId=10001` ×5（AI），真人 10002；`Initialized Hero: userId=90000000X, heroId=10001` |
| #3 根因 | `SceneRuntimeConfiguration.battleHeroTypeAssigner(...)` 存在，但 `SceneRuntimeBootstrap` 无调用；`SceneServiceConfiguration.battleService(...)` 4 参工厂不含该参数；`BattleService.heroTypeAssigner` 恒 null |
| 分配器现状 | `BattleHeroTypeAssigner.assign(seed, users, mapId)`：真人 `characterTypeId>0` 占坑、机器人从 `UnitConfigManager.getRobotChooseHeroList()` 池随机不重复取、池空/不足 warn 回退 10001 |
| 池来源 | `UnitConfigManager.loadHeroCfgList`（`NotifyHeroCfgList` 下发）按 `ROBOT_HERO_EOT_MIN/MAX` 区间填充；本次日志 `Load HeroCfg: ok=22 bad=0 total=22` |
| #1 证据 | 服务端建战即 `bu.setHeroChoosed(true); bu.setLoadComplete(true)`（AI/OB），客户端只在 11:46:41/43 收到真人 16505/16506 的广播（msgId 28/21），无 AI 的 TrySelectHero/SelectHero |
| #1 C++ 原件 | `SSBattle.cpp:206-285`：AI 随机 10001..99999 → `tAiNextSelectHeroTime = now + num % 9000`；到点 `RandomPickHero(NULL, grpID, 0)`；`un8AIChooseTimes >= tAiNextSelectHeroTime % 5` 则 `BroadMsgToGC_SelectHero`，否则次数++、延时 1000..5000 并 `BroadMsgToGC_TrySelectHero`；全选/超时强制指派并 `eSSBS_SelectRune` |
| Java 阶段现状 | `BattleMessageService.handleCreateBattle` 预写 `selectHeroDeadline/selectRuneDeadline`；`Broadcast battle state change: state=1/2/3` 由 `BattleService` 阶段推进驱动；`BattleLifecycleCoordinator.updateBattleState` 每 tick 调 `processRobotAiTick/processUnitTick/...` |
| #2 证据 | gate 注册 `SceneMessageForwarder` 的 `AskMoveDir`(16387)/`AskMovePos`(16409)，但本次战斗无 `Gate->Scene forwarded: otherMsgId=16387/16409`；SS 侧 `ReportGCMsgHandler.handleMoveDir/handleMovePos` 与 `AskMoveDir/AskMovePosMessageHandler` 已接线；`AiBehaviorService MoveTar` 仅 objguid 145..160（小兵/野怪） |
| #2 客户端 | Unity `CGLCtrl_GameLogic_MsgHandler.cs:3114` 的 `OnNetMsg_NotifyGameObjectAppearCoroutine` 要求 `GS_Play` 才处理 GOAppear，靠 `GameUserModel.IsLocalPlayer(masterguid)` 建 `LocalPlayer`（`:3178`）；`VirtualStickUI.cs:187` 用 `LocalPlayer.EntityFSMMoveSpeed` 后才 `EmsgToss_AskMoveDir` |
| guid 一致性 | `UserStatusService.sendUserBaseInfo` 的 `guid=user.getUserId()` 与 CS `CreateBattle` 的 `guid=player.getPlayerId()`（`CsMatchPlayer.getUserId()`）同源；日志 `Player guid 1 (gsid=1, nsid=1014)` |
| AI 英雄行为树 | `RobotAiSystem.tick` 每 tick 由 `BattleRobotAiTickAction` 驱动；`BattleWorldLifecycleService.registerUnit` 会 `ensureRobotBehaviorTreeForHeroIfNeeded`；`setPlayerIsAi` 经 `BattleCapabilityBundle → BattleCommandAccessImpl → BattlePlayerMembershipService → RobotAiSystem` |
| 既有约束 | 日志英文、注释中文；`src/main/java` 一文件一主体、无 lambda / 匿名类 / switch；装配期零额外加锁；`BattleSession` 只做薄转发 |

## 决策

### A · 补齐英雄差异化分配接线（#3）

`SceneRuntimeBootstrap` 增加 `runtimeConfig.battleHeroTypeAssigner(unitConfigManager, userHeroConfigManager)`
并把实例传给 `SceneServiceConfiguration.battleService(...)`（新增参数），
`BattleService` 5 参构造器赋值 `heroTypeAssigner`。不改 `BattleHeroTypeAssigner` 本身，
不改 `resolveAssignedHeroTypeId` 的兜底语义。

理由：池与去重逻辑都已实现且有单测，缺的只是显式装配这一环；按 A2 目标态由启动壳
显式构造注入，SHALL NOT 用 setter 桥接或容器反查。真红验证：去掉注入后
`bootstrap` 的 AI 英雄全回退 10001。

### B · 移植 AI 选英雄阶段（#1）

在 battle actor 的 tick 阶段新增一个选英雄阶段驱动（落 `battle/system/*TickSystem` 或
`battle/phase` 的 service，遵守四层契约与一文件一主体），按 C++ 语义：

- AI 座位不再在建战时 `heroChoosed=true`；改为每个 AI 有随机 `aiNextSelectHeroTime`
  与 `aiChooseTimes`（状态放 battle 内 model/registry，不放 `BattleSession` 字段）；
- 仅在 `SELECTING_HERO` 阶段驱动；到点用 `UnitConfigManager.getRobotChooseHeroList()`
  池按队伍/已用英雄去重挑一个（对齐 `RandomPickHero`），广播
  `NotifyTryToChooseHero`（28）/ `NotifyBattleHeroInfo`（21），并回写
  `BattleUserInfo.characterTypeId` 供 bootstrap 复用；
- 全选或 `selectHeroDeadline` 超时 → 未选者强制指派、广播最终英雄、推进到 SELECT_RUNE；
- 与 `BattleService` 既有 deadline/状态广播协调，SHALL NOT 另起一套阶段时钟。

### C · 战斗移动链路（#2）

以「服务端可观测 + Unity 交叉验证」双向排查：确认 AI 英雄行为树是否真的产出
`AskMovePos`，以及客户端 `LocalPlayer` 建立所需下发是否齐全/时序正确；
修复落在服务端可修的一侧，并以真红测试与运行日志实证。
SHALL NOT 通过改 Unity（只读）或放宽移动消息路由唯一归属绕过。

## Risks / Trade-offs

- **[阶段时钟]** B 新增驱动 SHALL 复用既有 `selectHeroDeadline`，避免双时钟打架。
- **[范围]** 三批独立验证、独立本地 commit；不改 proto / 线格式 / `ServerConfig.xml`。
- **[热更]** 新增方法/字段属 P1 结构变更，随停服更新发布；patch 发布前 SHALL 由
  `check_hotswap_structural_diff.py --patch-mode` 阻断。

## 实施复核（2026-12-06 · 批次 A/B 收尾）

> 批次 A `c32d84ad`、批次 B `d40e29a5`，均本地提交未 push；change 保持活动（C 未完）。

- **A（#3）**：`SceneRuntimeBootstrap` 构造 `battleHeroTypeAssigner` 并传入
  `SceneServiceConfiguration.battleService`，`BattleService` 构造注入。新增
  `BattleHeroTypeAssignerWiringTest`（3 例），真红：工厂传 null → `Failures: 1`。
  定向 17 例全绿；shape/size/hygiene 门禁 `scanned=1293 violations=0`。
- **B（#1）**：新增 `AiHeroSelectTickSystem` / `AiHeroSelectState` / `AiHeroSelectConsts`，
  由 `BattleService.advanceBattlePhase` 的选英雄阶段每 100ms 驱动；
  `BattleMessageService` 不再把 AI 建战时直接标 `heroChoosed=true`；
  `BattleService` 构造注入 `UnitConfigManager`（同时补齐既有 `unitConfig` 装配缺口）。
  新增 `AiHeroSelectPhaseTest`（3 例，连续 3 次稳定全绿），真红：恢复
  「AI 建战即已选」→ `Failures: 1`；门禁 `scanned=1296 violations=0 stale=0`。
- **B 运行实证**：`python scripts/lastwar.py build` 后启动 `all-in-one`，用 `jshell`
  生成 6 人 `CSToSS.CreateBattle`（1 真人 + 5 AI）并按小端 `[len][16500][payload]`
  注入 SS 50001。日志出现
  `[BATTLE_FLOW] broadcastToBattle: battleId=7777, otherMsgId=21`（AI 最终选定）×2
  与 `otherMsgId=28`（AI 试选）×1，即 C++ `BroadMsgToGC_SelectHero` /
  `BroadMsgToGC_TrySelectHero` 的等价下发，客户端 SHALL 能看到 AI 选英雄操作。
- **C（#2）**：本轮完成排查但未定位到服务端可修点，逐项证据见 tasks 3.1；
  SHALL NOT 记为已修复。change 因此保持活动、不归档。
  > 该结论已被下方「批次 C 复核」推翻，按只增不改留档。

## 实施复核（2026-12-06 · 批次 C 收尾）

- **根因**：`BattleUnitFactory.createHero` 漏传 `battleContext`，英雄全部能力域为 null
  （同文件 `createNpc` 已传）；`GameUnitUtils.getBehaviorAccess` 有新建 service 兜底，
  掩盖了其它能力域缺失，行为树仍能建但只建成兜底树 `HeroRobotBT`，动作一律 FAILURE。
  配置树 `HeroRobotBT-Cfg` 的「进攻」分支（90005 mode=1）本会让 AI 沿路径推进。
- **修复**：`createHero` 传入 `battleContext`，对齐 design D4 与 `createNpc` 写法，一行改动；
  不改行为树、不改配置加载、不改线程模型。
- **门禁**：新增 `BattleUnitFactoryHeroContextTest`（2 例），
  断言能力域绑定与配置树可用；真红移除注入后 `Failures: 2`。
- **运行实证**：`battleId=12345` 6 人局，修复前英雄无 `Unit 11x started moving`，
  修复后出现 `Unit 114/115/116/117/118 started moving (TARGET/TARGET+PATH), speed=720`
  及英雄伤害效果，无相关 ERROR。真人英雄与 AI 共用同一工厂，移动上行所需能力域一并恢复。
- **剩余口径**：客户端若仍不上报 16387/16409，需 Unity 联调日志继续核
  `VirtualStickUI` / `LocalPlayer`；服务端上行链路与能力域已实证完整。

## 架构原则合规对照（检查清单 1–20）

| # | 原则/约束 | 结论 |
|---|---|---|
| 1 | SRP | 触碰：新增阶段驱动只管 AI 选英雄；装配接线只管注入；不塞进 `BattleSession` |
| 2 | OCP | 触碰：以新增 service/system + 显式装配参数扩展，不改既有判定口径 |
| 3 | LSP | 不涉及 |
| 4 | DIP | 触碰且满足：依赖经构造器/工厂参数注入，不反查容器 |
| 5 | ISP | 不涉及：`InBattleService` 等空标记契约不变 |
| 6 | LoD | 满足：阶段驱动经既有 capability/registry 取状态，不穿透到根对象私有字段 |
| 7 | CARP | 不涉及 |
| 8 | A1 BattleSession 边界 | 满足：`BattleSession` 最多补一行薄转发，不承载业务算法 |
| 9 | A2 DI 图 / 无 Spring | 满足：显式工厂方法 + 启动壳构造注入，零 Spring 注解、零 `getInstance()` |
| 10 | A3 VirtualExecutors | 不涉及：不新建线程 |
| 11 | A4 Nacos | 不涉及 |
| 12 | A5 路由唯一归属 | 满足：不改 `ServerConnectionManager` 判定 |
| 13 | A6 完整复刻 C++ | 触碰且满足：#1 逐条对齐 `SSBattle.cpp:206-285`；收尾按 `移植文档沉淀规则.md` 回写 `ss` 知识库 |
| 14 | A7 GUID | 满足：AI guid 仍用 `AI_ROBOT_GUID_BASE + seat`，英雄 objguid 仍走 battle 内计数 |
| 15 | A8 线格式 | 满足：只复用既有 `NotifyTryToChooseHero` / `NotifyBattleHeroInfo` 广播，不改 proto |
| 16 | A9 外部源码只读 | 满足：Unity / C++ 只做只读交叉验证 |
| 17 | A10 一文件一主体 | 满足：新增文件单顶层类型，无 lambda / 匿名类 / 嵌套类 / switch |
| 18 | A10 P1/P5/P6 | 触碰：新增方法与字段随停服更新发布，patch 前由 diff 审查阻断 |
| 19 | J1~J4 | 满足：常量归 `XxxConsts`、按职责声明恰好一个契约、后缀一致、无无谓 `transient` |
| 20 | 源文件规模 | 满足：新增/改动文件保持类 < 2000、方法 < 200 有效行，SHALL NOT 扩 `java_size_allowlist.txt` |

# Proposal：移植引导战结束回大厅与战斗内击杀表现（F4）

## Why

F1 让新号能收到教学进度、F2 让进度能推进并落库、F3 让引导战结束后有专属奖励，
但**引导战场景内的击杀表现与结束回大厅链仍缺失**：评估 change
`audit-newbie-guide-battle-flow` 的 G5（`eBattleEnd_Guide*` 结束链、`AskUserGoHall` 双
`BattleStateChange`、`GuideKillsInfo`(301)）在 Java 生产代码零消费。按用户裁定「按 C++ 完整复刻」
与 F4 分段，本 change 补齐这条流程终点前的战斗内表现与回大厅收口。

实测已确认**不属于本轮缺口**：`AskQuickBattleEnd`(16412) 已由
`AskQuickBattleEndMessageHandler` → `BattlePlayerStateMessageService.handleQuickBattleEnd`
→ `BattleService.finishBattleById` 完整落地（对齐 C++ `OnMsgFromGC_AskQuickBattleEnd`
→ `Finish(eBattleEnd_Guide_AskGoHall, camp)`）；`CSSBattle::Finish` →
`PostMsgToCS_BattleEnd` → `SSToCS.FinishBattle`(8310) 已由
`BattleService.reportFinishBattleToCentral` 落地。本 change SHALL NOT 重复补这两条链。

## What Changes

本 change 是**实施型**，SHALL 完整复刻 C++ 原件以下语义（绝对路径 + 实测行号见 `design.md`）：

1. **301 击杀/建筑击毁表现**（`scene-server`，战斗内）：对齐
   `CSSGuideBattle::SetCaseDeadReasonInfo`（`SSGuideBattle.cpp:287-329`），由
   `SSHero.cpp:2067` / `SSNPC.cpp:429` 在单位死亡时虚调用。Java 侧 SHALL 在
   `UnitBroadcastListener.onDead` 薄委托到 `@BattleScope` `InBattleService`，条件为
   「死者是英雄且击杀者是英雄，或死者是建筑 NPC」，组 `GSToGC.GuideKillsInfo`(301)
   `{guid=击杀者 objGuid, npctype=死者 objType}` 并下发给战斗内真人玩家；
   `GuideSpecializedLifecycle` 保持薄钩子，SHALL NOT 回添 guide-only 状态机。
2. **8226 消费侧双状态下发**（`central-server`）：对齐
   `CCSUserMgr::OnMsgFromSS_AskUserGoHall`（`CSUserMgr_SSMsg.cpp:65-91`）：按 `guid`
  取用户，依次下发 `GSToGC.BattleStateChange{state=finish}` 与 `{state=waiting}`，
  并 `ResetPingTimer()`。SHALL 经具名命令投递全局 actor（既有命令通道形态），
  反序列化器与 `@MessageHandler` 唯一认领者按 F2 的 8231 形态落地。
3. **协议数值口径**：C++ / Unity `BattleState`（`free=0, waiting=1, selecthero=2,
   loading=3, playing=4, finish=5`）与 Java `common/src/main/proto/GSToGC.proto`
  的 `BattleState`（`selecthero=0, selectrune=1, loading=2, playing=3, finish=4`）
  **数值错位**。按 A8 线格式冻结 SHALL NOT 改 `.proto`；8226 消费侧 SHALL 按
  C++ / Unity 线格式数值（`finish=5`、`waiting=1`）组包，常量集中到 `XxxConsts`（J1）。
4. **结束链登记**：`AskQuickBattleEnd` 与 `FinishBattle` 上报已落地，本 change 只在
  design / 知识库登记差异与 `eBattleEnd_Guide*` 结束类型仅见于注释的现状，SHALL NOT
  改动既有结束主链与 `GuideSpecializedLifecycle`。

**SHALL NOT**：不改 `.proto` 字段与 msgId；不动 F1/F2/F3 已归档主 spec 的既有 14 个
requirement；不补 `NotifySSGuideBattleEnd`(16434)、`GuideJumpToHall`(16407)、
`AskUpdateGuideStep`(8225) 空实现、`CompSSGuideBattle` 零调用点，也不补 8226
**发送侧**（C++ 第一方源码零命中，与 F2 的 8231 发送侧同属 G8）；不照抄 C++ 循环里
`pInfo` 未下标化的笔误（见 `design.md` D5 与【待确认】）；死协议销项与真机联调留 F5。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `newbie-guide-progress`：ADDED 4 个 requirement，覆盖 301 击杀表现条件与组包、
  8226 消费侧双状态下发、协议数值冻结与线程归属、零死代码边界；
  既有 14 个 requirement 的 requirement 级行为 SHALL NOT 改变（不生成 MODIFIED 块）。

## Impact

- 代码：`scene-server` 新增 1 个 `@BattleScope` `InBattleService`（`battle/system/`），
  改 `BattleUnitEventBridgeService.java`（`@Inject` 构造器加注入）与
  `UnitBroadcastListener.java`（`onDead` 单行委托）；`central-server` 新增
  8226 handler / 具名命令 / `ProcessService`，改 `CentralServerDeserializerConfig.java`、
  `GuideProgressConsts.java`、`CentralRuntimeBootstrap.java`；两模块各补定向测试。
  SHALL NOT 由 `new` 产生战斗内 service / controller / dao（DI 单轨）。
- 协议：五个 `.proto` 零改动（A8）；301 经既有 `SSToGS.OrderPostToGC` 下发、
  8226 消费侧经既有 `CSToGS.OrderPostToGC`(24581) 下发，SHALL NOT 新建第二个
  msgId 认领者（A5）。
- 线程：301 判定与组包在 battle actor 线程内（战斗内作用域）；8226 消费经具名命令
  投递全局 actor（进程级作用域）；SHALL NOT 新增加锁 / 并发容器 / `volatile`（A1）。
- 文档：本 change 产生 C++ 语义结论且**跨 `cs` 与 `ss` 两服**，归档前 SHALL 按
  `.codebuddy/rules/移植文档沉淀规则.md` 分别回写 `docs/cppToJava/servers/central/`
  与 `docs/cppToJava/servers/scene/` 并登记各自索引，SHALL NOT 全部堆到 `ss`。
- 架构原则：A1（线程边界）、A2（编译期 DI 图 / 无 Spring）、A5（路由唯一归属）、
  A6（完整复刻且无死代码）、A8（线格式冻结）、A9（外部源码只读）、A10（一文件一主体 /
  禁语法糖 / J1–J9 / 源文件规模）**触及**；A3 / A4 / A7 不涉及。
  新增类、改 `@Inject` 构造器 / `implements` 属 A10 P1/P6 结构变更，本 change SHALL 按
  **停服更新**发布，SHALL NOT 走热更 patch。无刻意偏离原则之处。

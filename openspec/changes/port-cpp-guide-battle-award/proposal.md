# Proposal：移植引导战专属结算奖励（F3）

## Why

F1 让新号能收到教学进度、F2 让进度能推进并落库，但**引导战结束后的专属结算仍缺失**：评估 change `audit-newbie-guide-battle-flow` 的 G4（`CCSGuideBattle::CaculateResult`）在 Java 生产代码零消费，`GSToGC.GuideAward`(302)、`CS_Award.xml` 奖励配置、结算后 `taskId` 推进与 `GuideCSStepInfo`(300) 重下发均未落地。当前所有战斗一律走 `BattleSettlementService.settleBattle` 的泛型结算（战绩 / 成就 / 任务 / 首胜奖励），与 C++ 「引导战不需要结算界面、直接给奖励并跳商城」的语义不符。按用户裁定「按 C++ 完整复刻」与 F3 分段，本 change 补齐这条流程终点。

## What Changes

本 change 是**实施型**，SHALL 完整复刻 C++ 原件以下语义（绝对路径 + 实测行号见 `design.md`）：

1. **结算分流**：对齐 `CSBattle.cpp:289-316` `CCSBattle::OnFinish` 的虚调用
   `CaculateResult(pFinishMsg)`（`:296`）与 `CCSGuideBattle::CaculateResult`
   （`CSGuideBattle.cpp:34-115`）。Java 侧 SHALL 在 `BattleSettlementService.settleBattle`
   按 `battle.getBattleType() == Guide1` 分流到引导专属结算，泛型结算主链
   （战绩 / 胜负 / 首胜 / 成就 / 任务）SHALL NOT 被执行 —— 对齐「不需要结算界面」。
2. **奖励配置**：对齐 `CSUserCfgMgr.cpp:824-865/873-880` `LoadGuideBattleEndAward()`
   / `GetGuideAwardInfo(mapId, cfg)` 与 `conf/CSBattleMgr/CS_Award.xml` 原件
   （`<Award><info mapid=...><id><cp><rmb><hero><Rune><skin><exp>`），
   `CSGuideAward` 结构见 `CommonCPlus/Include/FBAll_Const.h:3578-3590`。
3. **逐项发放与下发**：`gold` / `diamond` / `exp` / `heroid` 逐项对齐
   `ChangeUserDbData` + `SynCurGold` / `SynCurDiamond`、`CheckUpgrade` + `SynUserLvInfo`、
   `AddHero(heroid, true)`，并填 `GSToGC.GuideAward.awardlist`
   （`type_gold=1` / `type_diamond=2` / `type_goodsid=3`）；`bFlag` 为真才下发 302。
4. **进度推进与落库**：`taskId>0` SHALL 复用 F2 `GuideStepCompService` 背后的
   `GuideStepDao.appendTask(userId, taskId, false)`，重下发 F1 的 300 进度快照，
   并触发 `flushChanged` 与用户资源落库（对齐 `UpdateGuideInfo` +
   `PosUserCSCurtGuideSteps` + `DBPoster_UpdateUser`）。
5. **重复保护**：对齐 `CheckGuideTaskId(award.taskId)` —— 已完成该任务或教学已结束时
   SHALL 跳过该玩家结算。

**SHALL NOT**：不改 `.proto` 字段与 msgId；不动 F1/F2 已归档主 spec 的既有 9 个 requirement；
不补 `NotifySSGuideBattleEnd`(16434)、`GuideJumpToHall`(16407)、结束回大厅（F4）、
死协议销项（F5）；不照抄 C++ 中 Java 侧无等价仓储的 `runeid` / `skinid` 分支与
`SynCurGold` / `SynUserLvInfo` 等无消费点下发（留【待确认】）。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `newbie-guide-progress`：ADDED 5 个 requirement，覆盖 battleType 分流、奖励配置与重复保护、
  逐项发放与 302 下发、taskId 推进与 300 重下发、协议冻结与零死代码；
  既有 9 个 requirement 的 requirement 级行为 SHALL NOT 改变（不生成 MODIFIED 块）。

## Impact

- 代码：`central-server` 新增 3 个 `.java`（config/cs 配置模型与管理器、battle 专属结算服务），
  新增资源 `CSBattleMgr/CS_Award.xml`；改 `CsConfigConsts.java`、
  `BattleSettlementService.java`、`CentralRuntimeBootstrap.java`；新增定向测试。
  复用 F1 `GuideStepDao` / `GuideLoginService` 与 F2 已落地的转发链，SHALL NOT 回退其行为。
- 协议：五个 `.proto` 零改动（A8）；302 / 300 经既有 `CSToGS.OrderPostToGC`(24581) 下发，
  SHALL NOT 新建第二个 msgId 认领者（A5）。
- 数据：不新增表；复用 `players` 资源列、`gameuser_hero` 与 `gameuser_guide` 表，
  SQL 参数一律占位符绑定。
- 文档：本 change 产生 C++ 语义结论，归档前 SHALL 按 `.codebuddy/rules/移植文档沉淀规则.md`
  以 token=`cs` 回写 `docs/cppToJava/servers/central/`，并登记 `00-索引.md`。
- 架构原则：A1（线程边界）、A2（编译期 DI 图 / 无 Spring）、A5（路由唯一归属）、
  A6（完整复刻且无死代码）、A8（线格式冻结）、A9（外部源码只读）、A10（一文件一主体 /
  禁语法糖 / J1–J9 / 源文件规模）**触及**；A3 / A4 / A7 不涉及。
  新增类、改 `configure` / `implements` 属 A10 P1/P6 结构变更，本 change SHALL 按
  **停服更新**发布，SHALL NOT 走热更 patch。无刻意偏离原则之处。

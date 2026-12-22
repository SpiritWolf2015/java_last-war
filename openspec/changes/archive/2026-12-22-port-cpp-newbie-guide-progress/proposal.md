# Proposal：移植新号新手教学进度链（F1）

## Why

评估 change `audit-newbie-guide-battle-flow` 已实证：Java 侧已有引导战建战入口 8240 与 SS 侧教学战斗规则，但**新号拿不到、也存不下教学进度**——`gameuser_guide` 表 / `SUserGuideSteps` 状态模型、登录下发 `GSToGC.GuideCSStepInfo`(300)、`bSkipGuide` 开关、`CheckIfInGuideBattle` 顶号保护全部零消费（缺口 G1 / G2 / G7）。客户端因此无法知道该从哪个教学步骤开始，也无法触发已有的 8240 建战入口。按用户裁定「按 C++ 完整复刻」与 F1 分段，本 change 补齐这条流程起点，使新号能创建并接收教学进度、老号能加载进度、教学战斗中的新号不会被另一次登录顶掉。

## What Changes

本 change 是**实施型**，SHALL 完整复刻 C++ 原件以下语义（绝对路径 + 实测行号见 `design.md`）：

1. **新号引导行与状态模型**：对齐 `CSUserMgr.cpp:660-703`（`INSERT gameuser_guide(obj_id)`）、
   `CSUserDBDataStruct.h:333-399` `SUserGuideSteps`（`,` 分隔 taskId、`"ok"` 结束标记、
   `ifGuideEnd` / `CheckGuideTaskId` / `UpdateGuideInfo` / `GetCurtGuideInfo` 的 `bIsChange` 门控）、
   `conf/dbsql/fball_gamedb.sql:64-69` 表结构；老玩家加载对齐
   `CSUserMgr_UserAskDBAsyn.cpp:64-67/135` 与 `CSUserMgr_SynUserAskDBCallBack.cpp:189`。
2. **登录下发引导进度**：对齐 `CSUser.cpp:1439` → `CSUserGuideFunc.cpp:13-48`
   `PosUserCSCurtGuideSteps()`（`bSkipGuide` 直接下发 `allcomp=true` 且不落库；否则 split 后逐项
   `add_taskid`），经既有 `CSToGS.OrderPostToGC`(24581) 下发 `GSToGC.GuideCSStepInfo`(300)。
3. **开发开关**：对齐 `CSUserCfgMgr.cpp:341-444` `LoadDevUnlockCfg()` 与
   `conf/CSConfig/DevUnlockCfg.xml`，`Debug` 总开关关闭时强制 `SkipGuide=false`。
4. **顶号保护**：对齐 `CSUserMgr_AskHandler.cpp:41-46/204-210` `CheckIfInGuideBattle`
   （`battleId>0 && battleType==Guide1` 时拒绝登录）与 `CSUserMgr_GCMsg.cpp:110-126`
   `PostMsgToGC_AskReturn(8193, eEC_GuideUserForbit)`。
5. **线程与装配**：新增的引导进度运行态 SHALL 为进程级作用域、全局 actor owner 线程，
   跨线程只经既有 `commandSink` 投递具名 `Runnable` 命令；既有 `UserStatusService.handleUserLogin`
   的线程形态 SHALL NOT 顺手重构（越界登记，见 `design.md`）。

**SHALL NOT**：不改 `.proto` 字段与 msgId；不动 `GuideBattleCreationService` /
`GuideBattleCommand` / `cs-guide-battle-creation-entry` 既有 requirement；不补
`GuideCSStepComp`(8242)（属 F2）、不补结算奖励（F3）、不补结束回大厅（F4）；不照抄 C++ 零调用点
死代码（F5）。

## Capabilities

### New Capabilities

- `newbie-guide-progress`：新号教学进度的创建、持久化、登录下发与教学战斗中顶号保护的可判定契约；
  含 `gameuser_guide` 行、`SUserGuideSteps` 语义、`GuideCSStepInfo`(300) 下发形态、`bSkipGuide`
  开发开关与 `CheckIfInGuideBattle` 门禁。后续 F2（8242 步骤完成）与 F3（奖励推进 taskId）可在此
  capability 下追加 requirement。

### Modified Capabilities

无。既有 `cs-guide-battle-creation-entry`（4 requirements）、`guide-specialization-carrier`
（3 requirements）与其 S6【待确认】口径 SHALL NOT 修改；本 change 不改其行为、不代勾待确认项。

## Impact

- 代码：`central-server` 新增 6 个 `.java`（`config/cs` / `user/guide` / `service` / `handler`），
  改 `ReportGCMsgHandler.java`、`CentralRuntimeBootstrap.java`；新增 2 个资源
  （`CSConfig/DevUnlockCfg.xml`、`schema.sql` 追加 `gameuser_guide` 表）与定向测试。
- 协议：`.proto` 零改动（A8）；300 / `AskRet` / 24581 消费只经既有 `CSToGS.OrderPostToGC`
  与 `ReportGCMsgHandler.othermsgid`(8195) 形态，SHALL NOT 新建第二个 msgId 认领者（A5）。
- 数据：新增 `gameuser_guide` 表（`obj_id` / `obj_cs_guide_com_steps` / `obj_ss_battle_steps`），
  列名与 C++ `fball_gamedb.sql` 对齐；SQL 参数一律占位符绑定。
- 文档：本 change 产生 C++ 语义结论，归档前 SHALL 按 `.codebuddy/rules/移植文档沉淀规则.md`
  以 token=`cs` 回写 `docs/cppToJava/servers/central/`，并登记 `00-索引.md`。
- 架构原则：A1（线程边界）、A2（编译期 DI 图 / 无 Spring）、A5（路由唯一归属）、
  A6（完整复刻且无死代码）、A8（线格式冻结）、A9（外部源码只读）、A10（一文件一主体 /
  禁语法糖 / J1–J9 / 源文件规模）**触及**；A3 / A4 / A7 不涉及。
  新增类、改 `configure` / `implements` 属 A10 P1/P6 结构变更，本 change SHALL 按**停服更新**
  发布，SHALL NOT 走热更 patch。无刻意偏离原则之处。

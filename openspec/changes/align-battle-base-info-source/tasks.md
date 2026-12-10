# Tasks（BattleBaseInfo 回归 SS 建战后下发）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与取证

- [x] 0.1 重建 `18:59:11.0 - 11.6` 全服务日志时序，确认 CS `18:59:11.163` 提前发 msg 8 → 客户端 `18:59:11.207` `AskEnterBattle` → SS `18:59:11.210` 拒收 → `18:59:11.413` 才建战 → `18:59:11.461` 重试成功。
- [x] 0.2 C++ / Unity / Java 只读取证：`SSBattleMgr_CSMsg.cpp:262-280`（SS 发 CreateBattleResponse 与 BattleBaseInfo）、`CSBattle.cpp:123-180`（CS Start 只发 msg 9 与 CreateBattle）、`CSBattle.cpp:275-286`（OnCreate 只改用户状态）、`cpp_lastwar/CentralServer` 全库 `BattleBaseInfo` 零命中、`GSKernel_MainThread_SSMsgHandler.cpp:19-32` 与 `_GCMsgHandler.cpp:118-119`（m_User2SSInfoMap）、`CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`、`BattleMessageService.java:126-134/:168-173`。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `MatchmakingService.createBattle` 删除 `sendBattleBaseInfo(...)` 调用及私有方法 `sendBattleBaseInfo`，保留 `sendBattleSeatPosInfo(...)`；同步订正 `createBattle` 段落注释（msg 8 只由 SS 下发）。
- [x] 1.2 `GuideBattleCreationService.create` 同样删除 `sendBattleBaseInfo(...)` 调用及私有方法，订正类 Javadoc 与段落注释；`GuideBattleCreationServiceTest` 的 S5 断言改为「`times(1)` 且 CS 不下发 msg 8」。
- [x] 1.3 `ReportGCMsgHandler` 竞态兜底恢复 WARN 并把注释改为「防御性兜底：BattleBaseInfo 仅由 SS 建战后下发，正常时序不该出现」，`AskRet(2)` 行为不变。
- [x] 1.4 新增 `MatchmakingServiceBattleBaseInfoSourceTest`：断言 `createBattle` SHALL NOT 下发 `NotifyBattleBaseInfo`(8)、SHALL 仍下发 `NotifyBattleSeatPosInfo`(9)；**真红验证**：临时恢复 `sendBattleBaseInfo` 调用后报 `expected: <true> but was: <false>`。

## 2. 验证与收尾

- [x] 2.1 central-server 定向测试集 + scene-server `ReportGCMsgHandler` 相关定向测试全绿。
- [x] 2.2 `python scripts/ci/check_all.py` 12 步全绿；`openspec validate --changes --specs` 通过。
- [ ] 2.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 doc-syncer 回写 `cs` / `ss` 知识库（含 msg 8 唯一来源、254ms 重试根因、【待确认】真机复测项）。
- [ ] 2.4 `openspec archive` 同步主 spec、回填 Purpose、本地 commit（不 push）。

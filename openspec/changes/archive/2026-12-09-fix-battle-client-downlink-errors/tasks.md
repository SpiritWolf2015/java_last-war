# Tasks（联调报错收口）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与取证

- [x] 0.1 读取 `logs/*.log` 与 Unity `output_log.txt`，按异常栈去重统计（105 NRE / 17 LogError / 201 ERROR / 6 WARN）。
- [x] 0.2 C++ / Unity 只读取证：`SSkillEffect_Buf.cpp:290/:312`、`GSKernel_MainThread.cpp:274-289`、
      `SSBattleMgr_GCMsg.cpp:57-68`、`BuffManager.cs:126-167`、`EffectManager.cs:536-546`、
      `VirtualStickUI.cs:126-133`、`SkillCfg_buff.xml` 三处 ID 集合比对。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 分批实施（每批独立本地 commit）

- [x] 1.1 批次 1（C3）：`SightSystem.addSightObject` 共用 `playerVisibleObjGuids` 判重；
      新增 `rangeEffectShouldNotBeSentTwiceForSameUniqueId`，旧行为真红 `expected 1 but was 2`；
      视野测试集 + `check_all.py` 全绿。commit `24044533`。
- [x] 1.2 批次 2（C2）：`EffectConfig.skillModelBufCfg` + `toBufEffectConfig` 置位 +
      `buildBuffMsg` 收敛；新增 `shouldNotSendBuffEffectForNonBufModelConfig`，旧行为真红；
      `Sight*/Buff*/SkillConfig` 测试集 + `check_all.py` 全绿。commit `ecb88196`。
- [x] 1.3 批次 3（J1）：`GateNettyServer.onConnectionInactive` 发 `GSToSS.UserOffLine`；
      新增 `GateUserOfflineNotifyTest`；`check_all.py` 全绿。commit `207fb505`。
- [x] 1.4 批次 4（J2/J3）：`BattleMessageService` 只登记有效 netinfo、
      `ReportGCMsgHandler` 竞态改 INFO；新增 `BattleMessageServiceAiNetInfoTest`，
      旧行为真红（实参 `[900000003, 1, 0]`）；`check_all.py` 全绿。commit `03558f4d`。
- [x] 1.5 批次 5（C1）排查结论：客户端固有缺陷，Unity 只读不可改；
      bootstrap 静默期无稳定可修延迟，不改服务端时序（见 design.md D4）。

## 2. 验证与收尾

- [x] 2.1 每批定向测试 + 真红验证；`mvn -q -pl scene-server,gate-server -am test` 全量通过
      （surefire 报告无 failures/errors）。
- [x] 2.2 每批 `python scripts/ci/check_all.py` 12 步全绿（spotless / checkstyle /
      热更形态 / 线程归属 / 四层卫生 / java-size / docs 等）。
- [x] 2.3 `openspec validate --changes` 与本 change 产物自检；按
      `.codebuddy/rules/移植文档沉淀规则.md` 回写对应服务器知识库。
- [x] 2.4 `openspec archive` 同步主 spec、归档产物本地 commit（不 push）。

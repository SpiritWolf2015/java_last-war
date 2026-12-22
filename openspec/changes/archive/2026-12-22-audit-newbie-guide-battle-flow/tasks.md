# Tasks：audit-newbie-guide-battle-flow（评估阶段）

本 change 只读评估「新号 → 教学战斗 → 结算 → 回大厅」全流程的移植缺口
（`.openspec.yaml` 设 `skip_specs: true`），SHALL NOT 补 Java 代码、SHALL NOT 改 `.proto`、
SHALL NOT 动既有引导战建战入口。第 0–1 章为本轮已完成的评估工作，第 2 章为后续实施【待裁定，
全部保留未勾选】，第 3 章为真机 / 数值口径【待确认】。

## 0. C++ 与 Java 只读实证（本轮完成）

- [x] 0.1 考古新号创角与引导进度落库：`CSUserMgr_AskHandler.cpp:17-138`（新号分支 `:92-126`）、
  `CSUserMgr.cpp:660-703`（`:696` `INSERT gameuser_guide`）、`CSUserDBDataStruct.h:333-399`
  `SUserGuideSteps`、`CSUserDbDataMgr.cpp:172`、老玩家加载 `CSUserMgr_SynUserAskDBCallBack.cpp:189`
  / `CSUserMgr_RedisSynCallback.cpp:226`。验证：`python .codebuddy/scripts/search_cpp_server.py SUserGuideSteps --server cs`
  命中上述行号，且 `cpp_lastwar` 工作副本未被写入（`git status` 不涉及该目录）。
- [x] 0.2 考古登录下发引导进度：`CSUser.cpp:1439` 调 `PosUserCSCurtGuideSteps()`、
  `CSUserGuideFunc.cpp:13-48`（`bSkipGuide` / `allcomp` / `taskid` split）、
  `GSToGC.proto:268-271` 字段、`CSCfgMgr.h:33/42` 与 `CSUserCfgMgr.cpp:365/427/439` 开关表。
  验证：`grep -n "" CSUserGuideFunc.cpp` 逐行复核 13–48 行语义，design.md B 节登记一致。
- [x] 0.3 考古 CS 界面步骤完成 8242：`CSUserMgr.cpp:268-270` 注册、
  `CSUserMgr_GCGuideMsg.cpp:40-58` handler（`UpdateGuideInfo` 去重 / `eEc_ExistGuideTaskId`）、
  `GCToCS.proto:44/386-391` 字段。验证：design.md C 节与原件行号一一对应。
- [x] 0.4 考古引导战结算与奖励：`CSBattle.cpp:289-316`（`:296` 虚调用 `CaculateResult`）、
  `CSGuideBattle.cpp:34-115`、`CSUserCfgMgr.cpp:824-865/873-880`（`CS_Award.xml` →
  `m_GuideEndAward`）、`CSCfgMgr.h:187/262`、`FBAll_Const.h:3408/3578`、
  `GSToGC.proto:170-172/272-288`。验证：`grep -rn "CaculateResult\|GetGuideAwardInfo" CentralServer/CSBattleMgr`
  命中上述调用点，design.md F 节登记一致。
- [x] 0.5 考古结束 / 回大厅链与死协议：`SSBattleMgr_GCMsg.cpp:375-391`（`AskQuickBattleEnd` →
  `Finish(eBattleEnd_Guide_AskGoHall)`）、`CSUserMgr_SSMsg.cpp:65-91/93-111`、
  `CSUserMgr.cpp:311-316`、`CSUserMgr_GCGuideMsg.cpp:136-140`（8225 空实现）、
  `CSUser.h:245-248`（`CompSSGuideBattle` 零调用点）；全库检索确认
  `NotifySSGuideBattleEnd`(16434) 仅 proto 生成类、`GuideJumpToHall`(16407) 第一方零命中。
  验证：`grep -rn "NotifySSGuideBattleEnd\|GuideJumpToHall" --include=*.cpp --include=*.h .`
  在 CentralServer / SceneServer 下零命中，design.md G 节 / G8 登记一致。
- [x] 0.6 考古 SS 教学战斗场景与登录保护：`SSGuideBattle.cpp:31-42/70-124/149-169/171-239/
  241-285/287-329/360-373/375-421/424-435/437-440/495-506/508-530`、
  `SSBattleMgr_GCGuideMsg.cpp:18-72`、`CSUserMgr_AskHandler.cpp:41-46/204-210`。
  验证：design.md E / H 节行号与原件一致。
- [x] 0.7 Java 侧全库实证：`grep -rn "GuideCSStepInfo\|GuideAward\|GuideCSStepComp\|16434\|8231"`
  在 `central-server/src/main`、`scene-server/src/main`、`gate-server/src/main`、
  `common/src/main` 下零命中；`UserStatusService.java:96-154` 无引导进度下发；
  `BattleSettlementService.java:45` 为泛型结算无引导奖励表；
  `CsCfgManager.java` 无 `GuideAward` 配置。验证：design.md「Java 侧实证」表与 G1–G8 逐项可复核。
- [x] 0.8 复核既有能力边界：spec `cs-guide-battle-creation-entry` S1–S6（S6 冻结四个 `.proto`
  且把 16434 / 8231 / `GuideAward` 留【待确认】）、spec `guide-specialization-carrier` 3 requirements、
  归档 change `2026-11-28-port-cs-guide-battle-creation-entry/design.md:237-244`【待确认】段。
  验证：`openspec show cs-guide-battle-creation-entry --type spec` 输出含 S6 待确认口径。

## 1. 评估结论（本轮完成）与文档沉淀（归档前执行）

- [x] 1.1 登记 D1 判据：以 C++ 生产调用点为唯一判据，把协议分三类（双向有调用点 / 单侧消费 /
  零调用点死协议），G8 明确 `NotifySSGuideBattleEnd`(16434)、`AskUpdateGuideStep`(8225) 空实现、
  `CompSSGuideBattle`、`GuideJumpToHall`(16407) SHALL NOT 照抄（A6）。验证：`design.md` D1 / G8 段落存在且可检索。
- [x] 1.2 登记 G1–G8 缺口清单与「已实现 / 形态偏差」三类实证，并把 D4（线程与装配）、
  D5（路由与协议冻结）写成后续实施硬约束。验证：`design.md` 表格逐项可复核且引用了绝对路径行号。
- [x] 1.3 登记 F1–F5 分段实施口径：每段独立 change、独立回归、独立本地 commit（不 push），
  并按 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1/4.2 给出落层与「恰好一个层次契约」要求。
  验证：`design.md`「实施拆分建议」表存在且与 G1–G8 覆盖关系闭合。
- [x] 1.4 登记【待确认】4 条（8231 发送侧、Unity 客户端解析交叉验证、错误码负值口径、
  真机全流程），SHALL NOT 写成已闭环；`proposal.md` Capabilities 段明确 `skip_specs: true`
  且不修改既有 capability。验证：`openspec validate --changes` 通过（0 errors）且无 delta spec 文件。
- [x] 1.5 【归档前执行，propose 阶段只产出规划产物故本轮未勾选】按
  `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`（token=`cs`，
  知识库目录 `docs/cppToJava/servers/central/`，跨 `ss` / `gs` / `common` 的结论分别归位）
  产出新 detail 并登记 `00-索引.md`；主 agent 以 `git status --short` 与全库 grep 复核结论后提交。
  文档 SHALL 落在 `cppToJava/` 类（status: current / owner / token: cs / updated），
  携带 front matter 并登记到最近的 `00-索引.md`，SHALL NOT 建于 `legacy/`。
  验证：`python scripts/ci/check_docs.py` 通过，`docs/cppToJava/servers/central/00-索引.md`
  新增条目且本地 commit 已产生（未 push）。

## 2. 后续实施【待裁定，全部保留未勾选】

- [x] 2.1（F1）补新号引导行与 `SUserGuideSteps` 等价状态模型、`PosUserCSCurtGuideSteps`
  下发 `GuideCSStepInfo`(300)、`bSkipGuide` 开关与 `CheckIfInGuideBattle` 顶号保护（G1/G2/G7）。
  落点 `central-server/.../user|service|handler|config`，进程级作用域、全局 actor owner 线程，
  新 `.java` 一文件一主体（A10）、声明恰好一个 `Process*` 契约（J2/J3）。
  验证：定向 `mvn -pl central-server -Dtest=XxxGuideStepTest test`（先 export JDK 25）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_all.py`，记录 commit hash 与用例数。
- [x] 2.2（F2）补 `GuideCSStepComp`(8242) 的 GS 转发白名单 / 反序列化器与
  `ReportGCMsgHandler.othermsgid` 分支、`UpdateGuideInfo` 去重 / 落库 / 回
  `eEc_ExistGuideTaskId`；补 `UpGuideBattleStep`(8231) 消费侧落库（G3/G6 消费侧）。
  验证：定向 `mvn -pl central-server,gate-server -Dtest=XxxGuideStepCompTest test` +
  `checkMissingDeserializers()` 无 `[CONFIG ERROR]` + 全量 `check_all.py`。
- [x] 2.3（F3）补引导战专属结算：`CaculateResult` 等价分流、`GuideAward`(302)、
  `CS_Award.xml` 等价配置表、`taskId` 完成与 `PosUserCSCurtGuideSteps` 重下发（G4）。
  SHALL NOT 新建第二个发号器、SHALL NOT 复制整条结算主链。
  验证：定向结算测试 + `openspec validate --changes` + 全量 `check_all.py`。
- [x] 2.4（F4）补 `eBattleEnd_Guide*` 结束链、`AskQuickBattleEnd` → `AskUserGoHall` 双
  `BattleStateChange`、`GuideKillsInfo`(301) 下发（G5）。落点 `scene-server/.../battle/processor/handler`
  与 `battle/system`，`@BattleScope` 图构造、`InBattleController` / `InBattleService` 恰好一个契约；
  `BattleSession` 只加参数校验与单行委托（A1）。
  验证：定向 `mvn -pl scene-server -Dtest=BattleGuideFinishTest test` +
  `python scripts/ci/check_layer_hygiene.py` + `check_di_contract_coverage.py` + 全量 `check_all.py`。
- [x] 2.5（F5）按实证在对应实施 change 的【待确认】段销项 G8 死协议，
  SHALL NOT 回添 `NotifySSGuideBattleEnd`(16434) 发送 / `AskUpdateGuideStep`(8225) 空实现 /
  `CompSSGuideBattle` / `GuideJumpToHall`(16407) handler；`cs-guide-battle-creation-entry` S6
  由该段决定销项方式，SHALL NOT 改冻结协议或绕过真红门禁。
  验证：全库 grep 零命中确认 + 真红 CASE（往生产源码加 16434 发送调用 SHALL FAIL）+ 字节级恢复后 GREEN。
- [x] 2.6 每段 tasks 全部勾选后、归档前派 `doc-syncer` 按 token 回写对应知识库，
  主 agent 复核后提交（规则 1–3）；每段单独本地 commit，不 push。

## 3. 真机 / 数值口径【待确认】

- [ ] 3.1 Unity 真机新号 → GUIDE1 建战 → 加载 → 步骤事件 → 结算奖励 → 回大厅全流程与
  运行日志实证；AI 无法代跑，保留未勾选，SHALL NOT 写成「全链路已验证」。
- [x] 3.2 Unity 客户端对 300 / 301 / 302 的解析交叉验证（`unity_lastwar` 只读），
  协议契约真相以 `ThirdFunc/ProtoFile/*.proto` 为准。
- [ ] 3.3 `eEc_ExistGuideTaskId` / `eEC_GuideUserForbit` 负值 vs Java 小正整数口径与
  C++ `EFBAllErrorCode` 逐一对齐（沿用 `port-cs-guide-battle-creation-entry` D4 待确认）。
  F5 实证：`FBAll_Const.h:645/650` 得 -130761 / -130756，Java 为 9 / 10；
  数值已查明但缺 Unity 解析口径实证，口径对齐仍留【待确认】（见 cs 第 12 篇）。
- [x] 3.4 `UpGuideBattleStep`(8231) 在 SS 侧发送点的实证（C++ 侧亦无命中），
  未证实前 SHALL NOT 补发送侧。

## 验证步骤（评估阶段，只读）

```bash
# C++ 侧只读检索（skill 脚本，自动定位两个工程根）
python .codebuddy/scripts/search_cpp_server.py SUserGuideSteps --server cs
python .codebuddy/scripts/search_cpp_server.py CheckBornSolderOrHero --server ss
# Java 侧缺口复核
grep -rn "GuideCSStepInfo\|GuideAward\|GuideCSStepComp\|16434\|8231" --include=*.java central-server/src/main scene-server/src/main gate-server/src/main common/src/main
# openspec 校验
openspec validate --changes
openspec status --change audit-newbie-guide-battle-flow
# 文档门禁（1.5 完成后）
python scripts/ci/check_docs.py
```

## 约束

- C++（`cpp_lastwar`）与 Unity（`unity_lastwar`）目录只读，SHALL NOT 写入；引用 C++ 一律绝对路径
  + 实测行号（A9）。
- 协议线格式冻结（A8）：SHALL NOT 改动 `GCToCS.proto` / `GCToSS.proto` / `CSToSS.proto` /
  `SSToCS.proto` / `GSToGC.proto` 的字段与 msgId。
- SHALL NOT 新建第二个 battleId 发号器、SHALL NOT 引入 `getInstance()` / 容器反查 /
  Spring 容器注解（A2）；SHALL NOT 起裸虚拟线程（A3）；SHALL NOT 加静态 host 兜底（A4）。
- SHALL NOT 照抄 C++ 零调用点死代码（A6）；每个 msgId 按 `(namespace, msgId)` 唯一归属（A5）。
- 新增 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 / 匿名类 / 嵌套类型 /
  任何 switch 语法（A10），并满足 J1–J9 与单类 2000 / 单方法 200 有效行。
- 本 change 的 C++ 结论按 `移植文档沉淀规则.md` 以 token=`cs`（跨服结论分别归位）回写知识库；
  归档历史文字冻结不改，SHALL NOT 作为结构收敛的阻断理由。

## Workflow follow-up

- 第 2 章各段属独立实施 change，SHALL NOT 与本评估混批；用户裁定后再逐段新建 change 并走 apply。
- 评估结论复核通过后归档本 change（归档由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。
- 提交完成后只报告本地 commit hash 与「已留在本地，未推送」，由程序员自行 push。

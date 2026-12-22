# Tasks：resolve-guide-battle-pending-items（F5 规整）

本 change 按评估 change `audit-newbie-guide-battle-flow` 的 F5 段销项 G8 死协议与
2.6 / 3.2–3.4 的【待确认】；SHALL NOT 改 Java 生产代码与五个 `.proto`，
SHALL NOT 改 F1–F4 归档 change 文字，3.1 真机全流程永久挂起。
所有命令先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. G8 零命中复核与 3.x 销项实证（D2 / D3 / D4）

- [x] 1.1 全库复核 G8 四项死协议在 `central-server` / `scene-server` / `gate-server` /
  `common` 的 `src/main/java` 零命中：
  `grep -rn "NotifySSGuideBattleEnd\|16434\|AskUpdateGuideStep\|8225\|CompSSGuideBattle\|GuideJumpToHall" --include=*.java ...`。
  SHALL 登记两处「非消费命中」：`GateServerDeserializerConfig.java:190-194` 的
  `AskGuideEndJumpToHallDeserializer`（存量死配置，SHALL NOT 删除、SHALL NOT 补 handler）
  与 `SceneServerDeserializerConfig.java:70` 的 16407 数值巧合（D3）。
  验证：逐条记录命令与输出，结论写入 design 事实表与知识库。
- [x] 1.2 实证 3.2：Unity `UIGuideCtrl.cs:40-43` 的
  `GuideRespStep(GSToGC.GuideCSStepInfo)` → `GuideFinishModelList(pMsg.taskid)` 确认 300 解析；
  301 / 302 业务解析全库零命中（仅 `Assets/ProtobuMsg/GSToGC.cs` 生成类）。
  结论：300 销项，301 / 302 保留【待确认】。验证：只读检索命令与命中行号登记。
- [x] 1.3 实证 3.3：`FBAll_Const.h:318/320/645/650` 按 `eEC_Begin=-131072` 起隐式递增算出
  `eEc_ExistGuideTaskId=-130761`、`eEC_GuideUserForbit=-130756`；与
  `GuideProgressConsts.ERR_GUIDE_USER_FORBIT=9` / `ERR_EXIST_GUIDE_TASK_ID=10` 对比。
  结论：数值已查明、口径未对齐，保留【待确认】（与归档 D4 一致），SHALL NOT 改代码。
- [x] 1.4 实证 3.4：C++ `SceneServer/` 与 Java `scene-server/src/main` 下 8231 发送点
  均零命中；消费侧由 F2 唯一认领者承接。结论：销项为「确认死协议发送侧，SHALL NOT 补」。
- [x] 1.5 复用既有真红语义锁做 CASE（评估 tasks 2.5 的验证要求）：往生产源码追加
  `// 16434 NotifySSGuideBattleEnd` 注释 SHALL 令
  `GuideBattleEntryContractTest` S6 与 `GuideGoHallContractTest` S36 FAIL；
  字节级恢复后两个测试 SHALL GREEN。SHALL NOT 新建第二个语义锁、SHALL NOT 降低门禁强度。
  验证：记录真红注入点、FAIL 证据、恢复命令与 GREEN 结果。

## 2. 门禁、文档沉淀与本地提交

- [x] 2.1 `openspec validate --changes` 与 `--strict`、`python scripts/ci/check_docs.py`、
  `python scripts/ci/check_all.py`（13 步）、`git diff --check`、
  `git diff --name-only -- '*.proto'` 为空。验证：逐条记录退出码；
  各 allowlist SHALL 只减不增。
- [x] 2.2 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  （`subagent_type: doc-syncer`，prompt 明确 server token=`cs`、知识库目录
  `docs/cppToJava/servers/central/`、本 change 目录、G8 与 3.x 实证行号、待确认落点），
  产出 `details/` 新篇并登记 `00-索引.md`（只增不改、不重编号）。
  **文档信息架构契约**：目标类 `cppToJava/`，front matter
  （`status: current` / `owner` / `token: cs` / `updated`），SHALL NOT 建于 `legacy/`
  或五类之外；归档历史文字冻结不改，新增 detail 避免 markdown 链接以规避死链门禁。
  验证：`python scripts/ci/check_docs.py` 通过，`git status --short` 与全库 grep 复核结论后由主 agent 提交。
- [x] 2.3 本段独立本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」；
  tasks 全部勾选、`openspec validate --changes` 通过、文档已提交后再归档 change
  （由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。

## 3. 归档 F5 change 并同步 MODIFIED delta spec

- [ ] 3.1 按 `openspec-sync-specs` 智能合并：把
  `specs/cs-guide-battle-creation-entry/spec.md` 的 `## MODIFIED Requirements` 完整替换主 spec
  同名 Requirement 段（含 S5 / S6 两个 scenario），S1–S5 其它 requirement 与 Purpose SHALL
  零改动；主 spec SHALL NOT 残留 `## MODIFIED Requirements` 操作头。
  验证：`openspec validate --specs`、`openspec show cs-guide-battle-creation-entry --type spec`
  含精确化后的 S6 口径，`python scripts/ci/check_docs.py` 通过。
- [ ] 3.2 `git mv` 到 `openspec/changes/archive/2026-12-22-resolve-guide-battle-pending-items/`，
  `openspec validate --changes` 通过，本地 commit（不 push）。

## 4. 归档评估 change `audit-newbie-guide-battle-flow`（D5）

- [ ] 4.1 勾选评估 change `tasks.md` 的 1.5（文档已由 F1 的 cs 第 08 篇覆盖）、2.1–2.6
  与可销项的 3.2 / 3.3（数值已查明）/ 3.4；3.1 与 3.3 的「口径对齐」部分 SHALL
  保留未勾选，SHALL NOT 写成「全链路已验证」。
  验证：`grep -c "^- \[ \]"` 仅剩 3.1 与 3.3 的口径对齐说明，归档前复核文档改动已提交。
- [ ] 4.2 `git mv` 到 `openspec/changes/archive/2026-12-22-audit-newbie-guide-battle-flow/`
  （`skip_specs: true` 无 delta spec 需同步），`openspec validate --changes` 与
  `openspec list` 复核活动 change 清零，本地 commit（不 push）。

## Workflow follow-up

- 3.1 真机全流程与 301/302 Unity 解析、错误码口径对齐 SHALL 永远留【待确认】，
  由真机联调阶段或独立 change 处理，SHALL NOT 在本轮写成闭环。
- 提交完成后只报告本地 commit hash 与「未推送」，由程序员自行 push。

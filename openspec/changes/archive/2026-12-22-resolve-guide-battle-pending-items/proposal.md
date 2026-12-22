# Proposal：销项引导战全流程的【待确认】与死协议（F5）

## Why

F1–F4 已按评估 change `audit-newbie-guide-battle-flow` 的分段把「新号教学进度 → 步骤完成 →
引导结算奖励 → 结束回大厅与 301 表现」逐段落地，但**两处结论面仍停在实施前的状态**：

1. 主 spec `cs-guide-battle-creation-entry` 的 Requirement 与 S6 仍写
   「`NotifySSGuideBattleEnd`(16434)、`UpdateGuideBattleStep`(8231)、`GuideAward` 奖励与
   Unity 真机全流程 SHALL 留【待确认】」，其中 8231 消费侧已由 F2
   (`port-cpp-guide-step-completion`)、302 奖励已由 F3 (`port-cpp-guide-battle-award`) 实施，
   与现行代码矛盾。评估 change G8 明确「`cs-guide-battle-creation-entry` S6 的【待确认】由
   后续实施 change 自身决定销项」，F5 即该段。
2. 评估 change 的 2.6（零消费项）与 3.2–3.4（Unity 解析 / 错误码口径 / 8231 发送侧）
   至今保留【待确认】，需要按 F1–F4 的实证一次性盘清哪些可销项、哪些必须永久挂起。

本 change 是**规整型**（无新 Java 生产代码）：以实测复核 G8 死协议、精确化主 spec 的 S6 口径、
给出 3.2–3.4 的销项/挂起结论，并把 3.1 真机全流程明确登记为 AI 无法代跑的永久【待确认】。
按用户裁定，F5 完成后一并归档评估 change `audit-newbie-guide-battle-flow`。

## What Changes

本 change SHALL：

1. **精确化既有 capability `cs-guide-battle-creation-entry`**（`## MODIFIED Requirements`，
   不生成 ADDED / REMOVED）：把 Requirement 与 S6 的「8231 / `GuideAward` 留【待确认】」
   改为「8231 消费侧由 F2 承接且发送侧零命中、302 由 F3 承接且 SS 侧零发送」，
   `NotifySSGuideBattleEnd`(16434) 与 Unity 真机全流程 SHALL 继续留【待确认】；
   S5 与 S6 的 scenario 名、A8 协议冻结判据与真红门禁要求 SHALL NOT 改动或削弱。
2. **复核 G8 死协议零命中**（`NotifySSGuideBattleEnd`(16434)、`AskUpdateGuideStep`(8225)
   空实现、`CompSSGuideBattle`、`GuideJumpToHall`(16407)），SHALL NOT 回添发送 / handler；
   `GateServerDeserializerConfig` 既有 `AskGuideEndJumpToHallDeserializer` 属死配置，
   SHALL 登记为「有反序列化器、无消费」而 SHALL NOT 删除（协议冻结 + 不扩范围）。
3. **销项 3.2 / 3.3 / 3.4**：
   - 3.2：Unity `UIGuideCtrl.cs:40` 的 `GuideRespStep(GSToGC.GuideCSStepInfo)` 实证 300 的
     客户端解析；301 / 302 的业务解析仍零命中，SHALL 保留【待确认】。
   - 3.3：C++ `EFBAllErrorCode` 负值算出 `eEc_ExistGuideTaskId=-130761` /
     `eEC_GuideUserForbit=-130756`，与 Java 小正整数 9 / 10 不同；缺 Unity 解析口径实证，
     SHALL 保留【待确认】，但登记「数值已查明」的实证结论。
   - 3.4：8231 SS 侧发送点在 C++ 与 Java 两侧均零命中，SHALL 销项为「确认死协议发送侧，
     SHALL NOT 补」。
4. **3.1 永久挂起**：Unity 真机全流程与运行日志实证 AI 无法代跑，
   SHALL NOT 写成「全链路已验证」，评估 change 的 3.1 SHALL 保留未勾选。
5. **评估 change 归档**：勾选 1.5 / 2.1–2.6 与可销项的 3.x，3.1 保留未勾选，
   按 `移植文档沉淀规则.md` 复核文档后归档（由主 agent 执行）。

**SHALL NOT**：不改五个 `.proto` 字段与 msgId（A8）；不改 Java 生产代码（含既有语义锁测试）；
不改 F1–F4 归档 change 的文字（只增不改留档）；不动既有 8231 / 302 的唯一认领者与
真红门禁强度；不把 16434 / 16407 / 8225 / `CompSSGuideBattle` 写成已实现。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `cs-guide-battle-creation-entry`：MODIFIED 1 个 requirement（含 S5/S6 两个 scenario 的
  完整更新后文本），仅把 8231 / `GuideAward` 从【待确认】改为「由 F2/F3 承接」，
  16434 与真机全流程口径不变。

## Impact

- 代码：零 Java 生产代码改动。复用既有 `GuideBattleEntryContractTest` S6 与
  `GuideGoHallContractTest` S36 做「往生产源码加 16434 发送调用 SHALL FAIL」的真红 CASE，
  字节级恢复后 GREEN；SHALL NOT 新建第二个语义锁或降低门禁强度。
- 协议：五个 `.proto` 零改动；`CSToSS.proto:32` 的
  `eMsgToSSFromCS_NotifySkillModelRangeCfgList=16407` 与 `GCToSS.proto:33` 的
  `eMsgToGSToSSFromGC_AskGuideEndJumpToHall=16407` 属**不同命名空间同数值**，按 A5
  `(namespace, msgId)` 唯一归属登记，SHALL NOT 合并或改号。
- 文档：本 change 产生 C++ / Unity 只读实证结论，归档前 SHALL 按
  `.codebuddy/rules/移植文档沉淀规则.md` 以 token=`cs`（跨 `ss` 结论分别归位）回写
  `docs/cppToJava/servers/central/` 并登记索引；评估 change 归档时 SHALL 复核 1.5 已由
  F1 的 cs 第 08 篇覆盖。
- 架构原则：A5（路由唯一归属）、A6（完整复刻 / 无死代码）、A8（线格式冻结）、
  A9（外部源码只读）**触及**；A1 / A2 / A3 / A4 / A7 / A10 不涉及（无 .java 改动）。
  无刻意偏离原则之处。

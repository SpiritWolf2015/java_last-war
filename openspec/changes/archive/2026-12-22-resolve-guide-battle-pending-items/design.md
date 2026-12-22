# Design：销项引导战全流程的【待确认】与死协议（F5）

## Context

评估 change `audit-newbie-guide-battle-flow` 的 F5 段定义为「死协议销项与真机联调」：
按实证在对应 change 的【待确认】段销项 G8；Unity 真机全流程 AI 无法代跑，永远留【待确认】。
F1–F4 已逐段落地 G1–G7（其中 G6 只做消费侧、发送侧留待确认），但**结论面**未同步：
主 spec `cs-guide-battle-creation-entry` 的 S6 仍把 8231 / `GuideAward` 记为【待确认】，
评估 change 的 2.6 / 3.2–3.4 也都还挂着。

本轮全库实测后确定 F5 是**规整型 change**：零 Java 生产代码改动，核心交付为主 spec 的
`## MODIFIED Requirements` 精确化、G8 死协议零命中复核、3.2–3.4 的销项/挂起结论、
3.1 的永久挂起登记，以及评估 change 的归档。按用户裁定，F5 完成后一并归档评估 change。

## Goals / Non-Goals

**Goals**

- 把 `cs-guide-battle-creation-entry` 的 Requirement / S6 精确化到与 F2/F3 已实施状态一致，
  且不降低 A8 协议冻结与真红门禁强度。
- 复核 G8 四项死协议在 Java 生产源码零命中，登记 `GateServerDeserializerConfig` 的
  16407 死配置与「同数值不同命名空间」的 A5 事实。
- 对 3.2 / 3.3 / 3.4 给出可复核的销项或挂起结论；3.1 明确永久挂起。
- 归档评估 change（1.5 与 2.1–2.6 已具备销项条件，3.1 保留未勾选）。

**Non-Goals**

- SHALL NOT 改五个 `.proto` 或任何 Java 生产代码（含既有语义锁测试）。
- SHALL NOT 改 F1–F4 归档 change 的文字（只增不改留档）与 `cs-guide-battle-creation-entry`
  的 S1–S5 正文。
- SHALL NOT 把 16434 / 16407 / 8225 / `CompSSGuideBattle` 写成已实现，SHALL NOT 删除
  既有 16407 反序列化器配置。
- SHALL NOT 把 3.1 写成「全链路已验证」。

## Decisions

### D1 主 spec S6 SHALL 用 MODIFIED 精确化，SHALL NOT 删除或新增 requirement

- **决定**：`specs/cs-guide-battle-creation-entry/spec.md` 用 `## MODIFIED Requirements`
  给出完整更新后的 Requirement（含 S5 / S6 两个 scenario）：Requirement 正文把 8231 消费侧
  与 302 分别指向 F2 / F3，S6 的 THEN 把「生产源码 SHALL NOT 出现 16434/8231/`GuideAward`
  的发送调用」精确化为「16434 零发送 + 8231 唯一认领者且零发送 + 302 恰一处组包且 SS 侧零发送」，
  16434 与 3.1 的【待确认】口径、A8 协议冻结判据与真红门禁要求逐字保留。
- **理由**：评估 change G8 明确「`cs-guide-battle-creation-entry` S6 的【待确认】由后续实施
  change 自身决定销项」；F2/F3 的 D7 只精确化了**测试** `GuideBattleEntryContractTest` S6，
  主 spec 正文按「只增不改」未动，形成结论与代码矛盾。MODIFIED 是 openspec 里唯一不改变
  capability 数量又能更新既有 requirement 的形态。
- **备选（否决）**：新增一个 capability 记录销项。会拆散 `cs-guide-battle-creation-entry`
  已有的 S1–S6 契约链；也否决「直接改主 spec 不走 change」，那绕过 openspec 流程与评审。

### D2 G8 死协议 SHALL 以「生产源码零命中 + 真红 CASE」销项，SHALL NOT 补实现

- **决定**：全库复核 16434 / 8225 / `CompSSGuideBattle` / 16407 在
  `central-server` / `scene-server` / `gate-server` / `common` 的 `src/main/java` 零命中；
  复用既有 `GuideBattleEntryContractTest` S6 与 `GuideGoHallContractTest` S36 做
  「往生产源码加 16434 发送调用 SHALL FAIL」的真红 CASE，字节级恢复后 GREEN。
- **理由**：评估 tasks 2.5 的验证要求即此；A6「SHALL NOT 照抄 C++ 零调用点死代码」。
- **16407 死配置（实测新发现）**：`GateServerDeserializerConfig.java:192` 已有
  `AskGuideEndJumpToHallDeserializer`（`GCToSS.GuideJumpToHall`），但 C++ 第一方源码零命中、
  Java 生产无 handler 消费，属「有反序列化器、无消费」的存量死配置。SHALL 登记该事实，
  SHALL NOT 删除（删配置属协议面改动、超出 F5 范围），也 SHALL NOT 补 handler。

### D3 同数值不同命名空间 SHALL 按 A5 登记，SHALL NOT 合并或改号

- **决定**：`CSToSS.proto:32` 的 `eMsgToSSFromCS_NotifySkillModelRangeCfgList=16407`（CS→SS）
  与 `GCToSS.proto:33` 的 `eMsgToGSToSSFromGC_AskGuideEndJumpToHall=16407`（GC→SS）数值相同
  但命名空间不同；`SceneServerDeserializerConfig.java:70` 的 16407 是前者的反序列化器。
  SHALL 按 `(namespace, msgId)` 唯一归属分别登记，SHALL NOT 因数值相同而合并路由或改 msgId。
- **理由**：项目 `feedback_routing_unique_owner` 与 A5；数值巧合不构成归属歧义。

### D4 3.2 / 3.3 / 3.4 按实证分别销项或挂起，3.1 永久挂起

| 项 | 实证 | 结论 |
|---|---|---|
| 3.2 Unity 对 300/301/302 解析 | `unity_lastwar/Assets/Scripts/GameCtrl/UIGuideCtrl.cs:40-43` 的 `GuideRespStep(GSToGC.GuideCSStepInfo pMsg)` → `UIGuideModel.Instance.GuideFinishModelList(pMsg.taskid)`；301 / 302 业务解析零命中 | 300 客户端解析**销项**（有实证）；301 / 302 保留【待确认】 |
| 3.3 错误码负值口径 | `FBAll_Const.h:318` `eEC_Begin=-0x00010000*2=-131072` 起隐式递增，`:645` `eEc_ExistGuideTaskId=-130761`、`:650` `eEC_GuideUserForbit=-130756`；Java `GuideProgressConsts` 为 9 / 10 小正整数 | 数值已查明，但缺 Unity 解析口径实证，与归档 D4 一致**保留【待确认】**；登记「数值已查明、口径未对齐」 |
| 3.4 8231 SS 侧发送点 | C++ `SceneServer/` 下零命中（评估 G8 / F2 design 已实证）；Java `scene-server/src/main` 零命中 | **销项**：确认死协议发送侧，SHALL NOT 补；消费侧由 F2 承接 |
| 3.1 Unity 真机全流程 | AI 无法代跑 | **永久挂起**，评估 change 的 3.1 SHALL 保留未勾选，SHALL NOT 写成「全链路已验证」 |

### D5 评估 change SHALL 在 F5 复核通过后归档，3.1 保留未勾选

- **决定**：勾选评估 change `tasks.md` 的 1.5（文档回写已由 F1 的 cs 第 08 篇覆盖）、
  2.1–2.6（F1–F4 与本轮 F5 已完成）与 3.2 / 3.3 / 3.4 中已销项部分；3.1 与
  3.3 的「口径对齐」部分保留未勾选。归档前 SHALL 复核文档已提交。
- **理由**：评估 change 的 Workflow follow-up「评估结论复核通过后归档本 change」；
  F1–F5 全部分段完成后其使命终结，change 归档后才不会留在活动列表里反复出现。
- **备选（否决）**：继续保留活动。会让已完成的评估结论停留在活动列表，与分段闭环口径不符。

---

## C++ / Java / Unity 实证（本 design 的事实底座）

### C++ / Unity（只读，绝对路径）

| 事实 | 位置 |
|---|---|
| `NotifySSGuideBattleEnd`(16434) 第一方源码零发送零消费，仅 proto 生成类；`AskUpdateGuideStep`(8225) 空实现；`CompSSGuideBattle` 零调用点；`GuideJumpToHall`(16407) 第一方零命中，真实回大厅路径是 `AskQuickBattleEnd` | `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/CSToSS.proto:49/76-79`、`CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:136-140`、`CSUser.h:245-248`、`ThirdFunc/ProtoFile/GCToSS.proto:28/238-240`、`SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp:375-391`；评估 change design G 节 / G8 |
| `EFBAllErrorCode`：`eEC_Begin=-0x00010000*2`、`eEc_ExistGuideTaskId`、`eEC_GuideUserForbit` | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:318/320/645/650` |
| Unity 300 业务解析：`GuideRespStep(GSToGC.GuideCSStepInfo)` → `GuideFinishModelList(pMsg.taskid)` | `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameCtrl/UIGuideCtrl.cs:40-43`；301 / 302 业务解析全库零命中，仅 `Assets/ProtobuMsg/GSToGC.cs` 生成类 |
| 8231 在 `SceneServer/` 下第一方源码零发送点 | 评估 change design G 节（b 类）、F2 归档 change design 实证 |

### Java（路径以 `java_last-war/` 为根）

| 事实 | 位置 |
|---|---|
| G8 死协议在四个模块 `src/main/java` 零命中（仅 `GuideGoHallContractTest` 的 forbidden 列表含关键字） | 本轮 `grep -rn "NotifySSGuideBattleEnd\|16434\|AskUpdateGuideStep\|8225\|CompSSGuideBattle\|GuideJumpToHall" --include=*.java ...` 实证 |
| `AskGuideEndJumpToHallDeserializer`（16407）为存量死配置，无生产消费点 | `gate-server/src/main/java/.../config/GateServerDeserializerConfig.java:190-194` |
| `eMsgToSSFromCS_NotifySkillModelRangeCfgList=16407`（CS→SS）与 `eMsgToGSToSSFromGC_AskGuideEndJumpToHall=16407`（GC→SS）同数值不同命名空间 | `common/src/main/proto/CSToSS.proto:32`、`common/src/main/proto/GCToSS.proto:33`；`scene-server/.../config/SceneServerDeserializerConfig.java:70` |
| `GuideBattleEntryContractTest` S6 已按 F2/F3 的 D7 精确化（16434 零命中、8231 唯一认领者、302 恰一处组包） | `central-server/src/test/java/.../GuideBattleEntryContractTest.java:98-144` |
| `GuideGoHallContractTest` S36 的 forbidden 含 16434 / 8225 / `GuideJumpToHall` | `central-server/src/test/java/.../GuideGoHallContractTest.java:97-103` |
| 主 spec S6 正文与现行代码矛盾（8231 / `GuideAward` 仍记为【待确认】） | `openspec/specs/cs-guide-battle-creation-entry/spec.md:41-53` |
| F1–F4 归档 change 与评估 change 的 2.6 / 3.1【待确认】段 | `openspec/changes/archive/2026-11-28-port-cs-guide-battle-creation-entry/design.md:237-244`、`openspec/changes/audit-newbie-guide-battle-flow/tasks.md:103-112` |
| F2 / F3 的 D7 明确「归档 change 文字与主 spec 正文不动」，故矛盾留到 F5 处理 | `openspec/changes/archive/2026-12-22-port-cpp-guide-step-completion/design.md` D7、`.../2026-12-22-port-cpp-guide-battle-award/design.md` D7 |

## 新增 / 改动文件清单

| 文件 | 类型 | 说明 |
|---|---|---|
| `openspec/changes/resolve-guide-battle-pending-items/{proposal,design,tasks}.md` | change 产物 | 本轮新建 |
| `openspec/changes/resolve-guide-battle-pending-items/specs/cs-guide-battle-creation-entry/spec.md` | MODIFIED delta spec | 完整更新后的 Requirement（含 S5/S6） |
| `openspec/specs/cs-guide-battle-creation-entry/spec.md` | 主 spec | 归档时按 MODIFIED 替换原 Requirement 段 |
| `openspec/changes/audit-newbie-guide-battle-flow/tasks.md` | 评估 change tasks | 勾选可销项项、3.1 保留未勾选 |
| `docs/cppToJava/servers/central/details/` 新篇 + `00-索引.md` | 知识库 | doc-syncer 回写销项结论（token=`cs`） |

**零 `.java` 生产代码改动，零 `.proto` 改动。**

## Risks / Trade-offs

- [主 spec S6 被改动] → D1 用 MODIFIED 完整复制并逐字保留 A8 判据、S5 与真红门禁要求；
  `openspec validate --changes --strict` 与既有 `GuideBattleEntryContractTest` S6 双重校验。
- [16407 死配置被误当作缺口] → D2 明确「有反序列化器、无消费」，不删不补；D3 按 A5 登记同数值不同命名空间。
- [3.3 被写成已对齐] → 只登记「C++ 负值已查明」，口径对齐仍留【待确认】。
- [3.1 被写成闭环] → D4 永久挂起，评估 tasks 3.1 保留未勾选，SHALL NOT 写成「全链路已验证」。

## Migration Plan

无代码与数据变更，无部署/回滚。主 spec 的 MODIFIED 同步与评估 change 归档按 openspec 流程执行，
均为本地 commit（不 push）。

## Open Questions /【待确认】

1. Unity 客户端对 301 / 302 的业务解析与表现（本轮只读检索仅命中生成类）。
2. `AskRet.errorcode` 是否 SHALL 改用 C++ `EFBAllErrorCode` 负值（-130761 / -130756），
   需 Unity 客户端解析口径实证；当前 Java 小正整数 9 / 10 属已知形态偏差。
3. Unity 真机「新号 → GUIDE1 建战 → 加载 → 步骤事件 → 结算奖励 → 回大厅」全流程与
   运行日志实证，AI 无法代跑，永远留【待确认】。

## Architecture Principles Compliance

| # | 原则 | 触及 | 说明 |
|---|---|---|---|
| 1–4 | SRP / OCP / LSP / DIP | 否 | 无 .java 改动 |
| 5 | A5 路由唯一归属 | 是 | 16407 同数值不同命名空间按 `(namespace, msgId)` 分别登记（D3） |
| 6 | A6 完整复刻 / 无死代码 | 是 | G8 零命中实证、SHALL NOT 补实现（D2） |
| 7 | A7 实体 GUID | 否 | 不涉及 |
| 8 | A8 线格式冻结 | 是 | 五个 `.proto` 零改动、S6 的协议冻结判据逐字保留 |
| 9 | A9 外部源码只读 | 是 | C++ / Unity 仅 Read / Grep / Glob，绝对路径 + 实测行号 |
| 10 | A10 一文件一主体 / 禁语法糖 | 否 | 无 .java 改动 |
| 11–20 | 其余原则与检查项 | 否 | 无代码、无结构变更；MODIFIED 不改变 capability 数量 |

# Proposal：评估新号新手教学战斗场景流程的移植缺口

## Why

Java 侧已实现「引导战 CS 建战入口 8240」与「SS 侧教学战斗内的步骤事件规则」，但**新号从创角到教学战斗结束回大厅的整条流程仍缺失**：Java 生产代码里 `GuideCSStepInfo`(300)、`GuideCSStepComp`(8242)、`GuideAward`(302)、`UpdateGuideBattleStep`(8231)、`NotifySSGuideBattleEnd`(16434) 全部零消费，登录链路也没有引导进度状态与下发。归档 change `2026-11-28-port-cs-guide-battle-creation-entry` 的 `design.md`【待确认】与 spec `cs-guide-battle-creation-entry` S6 明确把这些列为「2.6 零消费项 / 3.1 真机全流程」，SHALL NOT 写成已闭环。现在按用户裁定先把 C++ 全流程考古与 Java 缺口盘清，再按结论逐段新建实施 change。

## What Changes

本 change 是**只读评估与结论登记**（`.openspec.yaml` 设 `skip_specs: true`），SHALL NOT 补 Java 代码、SHALL NOT 改 `.proto` 字段与 msgId、SHALL NOT 动既有引导战建战入口。产出：

1. C++ 原件「新号 → 教学战斗 → 结算 → 回大厅」全流程考古：创角与引导进度落库、登录下发、`8242` 步骤完成、引导战专属结算奖励、`eBattleEnd_Guide*` 结束链、SS 侧教学战斗特化、登录保护，一律绝对路径 + 实测行号。
2. Java 侧缺口实证：把已实现项（8240 建战入口、SS 步骤事件、`GuideBattleSession` 特化、发号单点）与零消费项逐项分开，并给出每个缺口的真实落点（模块 / 现有类 / 线程作用域）。
3. **对抗验证 C++ 调用点**：区分「有 C++ 生产调用点、SHALL 按完整复刻补」与「C++ 侧本身零调用点的死协议 / 空实现」，后者登记为 SHALL NOT 照抄，兑现 A6。
4. 后续实施约束与拆分建议：按用户裁定「按 C++ 完整复刻」定调，把全流程拆成可独立实施、独立回归、独立本地 commit 的子段 change，逐段落实现有架构硬约束。
5. 按 `.codebuddy/rules/移植文档沉淀规则.md` 以 token=`cs`（跨 `ss` / `gs` / `common` 的结论分别归位）回写知识库，主 agent 复核后提交。

## Capabilities

无（评估型 change，无 spec 级行为变更；`skip_specs: true`，不生成 delta spec）。

既有 capability `cs-guide-battle-creation-entry`（4 requirements）与 `guide-specialization-carrier`（3 requirements）**不修改**：本 change 既不改其行为，也不新增 requirement；`cs-guide-battle-creation-entry` S6 的【待确认】口径由后续实施 change 自身决定销项，SHALL NOT 在本评估里代勾「已闭环」。

## Impact

- 代码：无。仅新增本 change 的 `proposal.md` / `design.md` / `tasks.md` 与 `.openspec.yaml`；后续知识库回写为文档改动。
- 协议：`.proto` 线格式冻结（A8），SHALL NOT 改动字段与 msgId；新消息消费 SHALL 只经既有 GS `ReportGCMsg`(8195) 转发 / CS `ReportGCMsgHandler.othermsgid` 分发与既有 `@MessageHandler` 注册形态，SHALL NOT 新建第二个 msgId 认领者（A5）。
- 后续实施涉及：`central-server`（引导进度状态、`8242`、结算奖励、`AskUserGoHall`、`8231`、登录保护、奖励配置表）、`scene-server`（`eBattleEnd_Guide*` 与 `AskQuickBattleEnd` 结束链、`GuideKillsInfo`）、`gate-server`（转发白名单 / 反序列化器）、`common`（proto 只读），以及 `docs/cppToJava/servers/` 知识库。
- 架构原则：A2（编译期 DI 图 / 无 Spring）、A5（路由唯一归属）、A6（完整复刻且无死代码）、A8（线格式冻结）、A9（外部源码只读）、A10（一文件一主体 / 禁语法糖）在本评估的**结论与约束**中被触及；A1（线程边界）、A3（VirtualExecutors）、A4（Nacos 无兜底）、A7（实体 GUID）在后续实施落地时触及，评估阶段只登记约束不改代码。按用户裁定「按 C++ 完整复刻」执行，无刻意偏离原则之处；若后续实施发现必须偏离，SHALL 在对应实施 change 的 Impact 说明原因，SHALL NOT 在本评估里预先豁免。

# Proposal：评估引导战 CS 建战入口的 battleId 发号归属

## Why

`align-battle-id-generator-single-owner` 把 `BattleIdGenerator` 从
`AtomicLong` 降级为普通 `long`，依据是「所有生产发号路径收口到全局 actor
单线程」。该 change 的 `tasks.md` 6.1 与 `design.md`【待确认】明确留了一个
前置条件：**未来「引导战 CS 建战入口」若绕过全局 actor 直调 `next()`，
普通 `long` 会发出重复 battleId**（跨进程主键，后果严重）。

C++ 原件里引导战确实由 CS 建战、且与匹配/房间共用同一个
`GenerateBattleID()`；Java `central-server` 至今没有这条入口。按用户裁定，
本 change 单独评估「补入口时如何保证发号仍收口到全局 actor」，把 6.1 的
【待确认】转成可执行的约束与实施清单。

## What Changes

本 change 是**只读评估与结论登记**（`.openspec.yaml` 设 `skip_specs: true`），
SHALL NOT 补 Java 代码、SHALL NOT 改协议、SHALL NOT 动 `BattleIdGenerator`。产出：

1. C++ 引导战建战链考古：消息注册、handler、`AskCreateGuideBattle` 两分支、
   与匹配/房间共用 `GenerateBattleID()` 的实证。
2. Java 侧缺口实证：协议已定义但 handler / 反序列化器零命中；
   现有 command 通道（`commandSink` → 全局 actor）可复用的落点。
3. 硬约束与实施清单：新入口 SHALL 复用同一个发号器、SHALL 把建战封装成
   具名命令投递全局 actor，SHALL NOT 在连接虚拟线程直接取号或写战斗状态。

## Capabilities

无（评估型 change，无 spec 级行为变更）。

## Impact

- 代码：无。仅新增本 change 的 `proposal.md` / `design.md` / `tasks.md`。
- 后续实施（待用户裁定）：新增一条 CS→SS 建战链路，涉及
  `central-server` 的反序列化器注册、`@MessageHandler`、
  具名 `Runnable` 命令、`AskCreateGuideBattle` 等价服务逻辑，
  以及引导战奖励/结算对齐；属独立 change，SHALL NOT 与本评估混批。
- C++ 原件只读（`cpp_lastwar`）；协议线格式冻结（A8），
  SHALL NOT 改动 `GCToCS.proto` / `CSToSS.proto` 的字段与 msgId。
- 本 change 产生 C++ 语义结论，实施/归档阶段 SHALL 按
  `.codebuddy/rules/移植文档沉淀规则.md` 以 token=`cs` 回写
  `docs/cppToJava/servers/central/`（见 tasks.md 2.8）。

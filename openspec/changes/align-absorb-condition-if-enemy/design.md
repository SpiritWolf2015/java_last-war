# Design

## Context

动机与偏差证据见 `proposal.md` § Why 与 `verify-align-cpp-camp-semantics/design.md` § D7 / 阶段 A 验证记录。C++
吸附条件（`SSAI_Hero.cpp:318-388`）以 `CFunction::IfEnemy(怪物camp, 英雄camp)` 判定敌对，Java 以阵营常量标记近似，
两者未做对抗验证；按规则 5 本 change 只登记偏差、不改 Java 行为。外部源只读（A9），不涉及线格式（A8）。

## Goals / Non-Goals

**Goals:** 登记残余偏差与证据链；给出后续修正 change 的任务与验收口径。

**Non-Goals:** 本 change 不实施 Java 改动、不新增 capability / delta spec（`skip_specs: true`）、不启动联调、不处理其它移植偏差。

## Decisions

### D1 · 只登记、不修正

残余偏差需在「吸附判断能否取得英雄单位」与「`IfEnemy` 与现有机器人条件语义是否等价」两点上先做对抗验证，
超出本 change 的登记边界；按规则 5 另开本 change 记录，修正由后续 change 实施（见 `tasks.md` 第 2 组）。

- 备选「在 `verify-align-cpp-camp-semantics` 内顺手改」：否决，会扩大已收尾 change 的范围并引入未验证行为。
- 备选「写成确定结论」：否决，规则 5 明令未对抗验证不得写成确定结论。

## Risks / Trade-offs

- [偏差长期未修] → `tasks.md` 第 2 组给出明确修正任务与验收口径，后续 change 承接。
- [证据链依赖只读核对] → 阶段 1 任务要求全库 grep 不切片、逐项附 C++/Java 行号。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | N/A：无代码改动，仅登记文档与任务。 |
| 2 | OCP | N/A：同上。 |
| 3 | LSP | N/A。 |
| 4 | DIP | N/A。 |
| 5 | ISP | N/A。 |
| 6 | LoD | N/A。 |
| 7 | CARP | N/A。 |
| 8 | A1 `BattleSession` | N/A：不触碰。 |
| 9 | A2 单例 | N/A：不新增。 |
| 10 | A3 异步 | N/A：不引入。 |
| 11 | A4 Nacos | N/A：不涉及服务发现。 |
| 12 | A5 路由 | N/A。 |
| 13 | A6 完整复刻 C++ 语义 | 触及 / Satisfied：本 change 的目标即把「吸附条件用 `IfEnemy`」的 C++ 语义偏差显式登记，不静默放过。 |
| 14 | A7 GUID | N/A。 |
| 15 | A8 线格式 | N/A：不触及。 |
| 16 | A9 外部源码只读 | 触及 / Satisfied：只 Read / Grep `cpp_lastwar`，绝对路径引用。 |

**无原则偏离**；A4 / A5 / A9 绝对红线均不放宽。

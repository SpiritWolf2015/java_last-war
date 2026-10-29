# architecture-principle-enforcement Specification

## Purpose

保证 `openspec/architecture-principles.md`（SOLID 七原则 + 项目级约束 A1-A9）不是装饰性文档：
在设计阶段被自动注入到产物生成，在评审阶段被逐条核对。

## ADDED Requirements

### Requirement: 设计阶段 SHALL 自动注入架构原则

`openspec/config.yaml` SHALL 提供非空的 `context` 与 `rules`，
使 `openspec instructions <artifact> --change <name>` 的输出同时包含 `context` 与该 artifact 的 `rules`。
`context` SHALL 点名要求先读 `openspec/architecture-principles.md`。
`rules.design` SHALL 要求 design.md 包含「Architecture Principles Compliance」小节，
并逐条走过检查表 1-16；`rules.tasks` SHALL 禁止描述任何违反 A1-A9 的实现方式。

#### Scenario: 生成 design 时携带架构约束
- **WHEN** 执行 `openspec instructions design --change <任意 change> --json`
- **THEN** 输出 JSON SHALL 含非空 `context`（点名 architecture-principles.md）
  与 `rules` 数组（含“Architecture Principles Compliance”那条规则）

#### Scenario: config.yaml 语法错误时 CLI 报错（回归保护）
- **WHEN** `rules` 条目写成含 `:` 的裸多行标量
- **THEN** openspec CLI SHALL 报 `MULTILINE_IMPLICIT_KEY`，因此条目 SHALL 使用块标量 `>-`

### Requirement: 评审阶段 SHALL 覆盖架构原则检查表

`.codebuddy/workflows/change-review.js` 的 `DIMENSIONS` SHALL 包含 `architecture-principles` 维度，
其 `agentType` SHALL 为 `architecture-reviewer`，且该维度的 finding 与其它维度一样
先过对抗验证再汇总。

#### Scenario: 五维并行评审
- **WHEN** 对某个 change 或工作区改动执行 change-review
- **THEN** 评审维度 SHALL 为 rule-compliance / cpp-fidelity / client-consistency /
  test-coverage / architecture-principles 五项，且结果 SHALL 区分 confirmed 与 rejected

#### Scenario: 架构红线违规被判定为 high
- **WHEN** 改动违反 A4（为服务发现加静态兜底）、A5（路由非唯一归属）或 A9（写外部源码）
- **THEN** 该 finding 的 severity SHALL 为 high

### Requirement: 架构评审员 SHALL 只报有证据的架构问题

`.codebuddy/agents/architecture-reviewer.md` SHALL 要求每条 finding 带真实 `文件:行号` 证据
与违反的条目号，SHALL NOT 报告纯风格问题，无证据的疑点 SHALL 进 `uncertain`。

#### Scenario: 无违规时给出完整核对记录
- **WHEN** 本批改动未触及某些检查项
- **THEN** 这些条目 SHALL 出现在 `checked_and_clean` 并注明“不涉及”，SHALL NOT 留白
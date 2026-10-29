## Context

架构原则文档此前是“孤岛文档”：内容正确但无人引用。`.codebuddy/rules/` 是唯一的真门禁，
通过 workflow 的 `BRIEF` / `COLLAB` 常量与 agent 的 frontmatter 硬编码进每条 prompt，
所以能被执行；而 `openspec/` 目录下只有 CLI 读的 `config.yaml` 与人工读的文档，
`config.yaml` 的 `context` / `rules` 恰好为空，原则文档因此永远进不了 prompt。

## Goal

让架构原则在**设计**与**评审**两个环节被强制执行，且不新增需要人工记忆的约定：
设计时由 openspec CLI 注入，评审时由 workflow 维度强制覆盖。

## Decision

### 1. 原则层与细则层分离，不合并

| 层 | 位置 | 作用 | 冲突时 |
|---|---|---|---|
| 原则层 | `openspec/architecture-principles.md` | 通用设计质量 + A1-A9 项目约束，含评审检查表 | 让位 |
| 细则层 | `.codebuddy/rules/*.md` | 可操作步骤 + Why + 判定清单 | 优先 |

不把原则文档改写成第八条 `.codebuddy/rules/`：那样会与 `BattleSession拆分开发规则` /
`禁止手写进程级单例` / `虚拟线程使用规则` 大面积重复，且失去“通用设计质量”这一层覆盖面。

### 2. 设计阶段：`openspec/config.yaml` 是唯一官方注入点

openspec CLI 把 `config.yaml` 的 `context` 注入每次 artifact 生成，
并按 artifact id 取 `rules[artifactId]`（`rules` 是 artifact 到字符串数组的映射）。
因此：

- `context` 写项目事实（技术栈、只读源码、Nacos 强依赖、两种线格式、同名类陷阱、JDK21、禁 push），
  并点名必读 `openspec/architecture-principles.md`；
- `rules.design` 强制 design.md 包含「Architecture Principles Compliance」小节，逐条走检查表 1-16，
  并声明“沉默视为未检查”；
- `rules.tasks` 禁止任务描述中出现违反 A1-A9 的实现方式。

> YAML 注意：含 `:` 与多行换行的条目必须用块标量（`>-`），否则 CLI 报
> `MULTILINE_IMPLICIT_KEY`（本次实施已踩到并修复）。

### 3. 评审阶段：加维度而不是改现有 reviewer

`change-review.js` 的 `DIMENSIONS` 增加第 5 项 `architecture-principles`，
`agentType: architecture-reviewer`。理由：

- 现有 `rule-compliance-reviewer` 的输出格式（violations / checked_and_clean / uncertain）
  被它的系统提示写死，曾导致 verify 阶段字段不匹配、19 条 finding 全被判不成立；
  新增独立 agent 可让输出对齐 `FINDINGS_TEMPLATE`，不影响既有维度；
- 对抗验证（verify）阶段本就不指定 `agentType`，新维度自动复用同一条验证链路；
- 维度之间并行，加一项只增加耗时，不改变既有判定逻辑。

### 4. Architecture Principles Compliance（本 change 自检）

| 检查项 | 结论 |
|---|---|
| 1 SRP | 涉及：评审职责拆分。架构评审独立成 agent，不并进 rule-compliance-reviewer |
| 2 OCP | 满足：通过新增维度/新增 agent 扩展，未修改既有维度判定逻辑 |
| 3 LSP | 不涉及：无继承关系 |
| 4 DIP | 满足：agent 与 workflow 通过 agentType 配置耦合，未硬编码实现 |
| 5 ISP | 满足：新 agent 只暴露一个职责与一种输出格式 |
| 6 LoD | 满足：workflow 只通过 agentType 引用 agent，不读其内部结构 |
| 7 CARP | 满足：用组合（维度组合）而非继承 |
| 8-16 A1-A9 | 涉及：本 change 正是让 A1-A9 可判定；未触碰运行时代码，无违反项 |

## Risks

- **评审变慢**：维度 4 → 5，每个维度还要过对抗验证。可接受（评审是离线动作）。
- **误报噪音**：新维度可能报出与 rule-compliance 重叠的项。已在 agent 里限定
  “只报有证据的问题”“不报风格问题”，并要求在 `why` 里写明条目号。
- **config.yaml 语法脆弱**：`rules` 条目含冒号与换行时必须用块标量，否则整个 openspec CLI 报错、
  影响所有 change。已改用 `>-` 并实测 `openspec instructions` 输出确认注入成功。
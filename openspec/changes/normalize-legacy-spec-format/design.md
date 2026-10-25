## Context

`openspec/specs/` 下有 43 个 capability，`openspec validate --specs` 结果 22 passed / 21 failed。
对 43 份 spec.md 做结构扫描（是否有一级标题 / `## Purpose` / `## Requirements` / `## ADDED Requirements` /
Requirement 数 / Scenario 数）后，结论很清晰：

- 22 份通过的**全部**同时具备 `## Purpose` 与 `## Requirements`。
- 21 份失败的可归为三类：
  - **A 类（17）**：以 `## ADDED Requirements` 或 `## MODIFIED Requirements` 开头，缺一级标题与 `## Purpose`。
    成因是归档 change 时直接把 delta spec 拷成主 spec（本仓库既有先例：`battle-nav-map`、`game-object-appear`）。
  - **B 类（3）**：已有 `## Requirements`，但一级标题是自定义文案（如 `# Remove Sight By Camp`）或缺 `## Purpose`。
  - **C 类（1）**：`send-msg-to-all-watcher` 是早期自定义格式（`# Spec: ...` + "1. 功能规格" + 参数表格），
    0 个 Requirement、0 个 Scenario。

受影响方：所有后续 change 的归档与门禁；不影响 Java 代码与运行时行为。

## Goals / Non-Goals

**Goals:**

- 让 `openspec validate --specs` 达到 43 passed / 0 failed，恢复其门禁价值。
- 沉淀一份可复用的格式规范（新 capability `openspec-spec-document-format`），避免以后再拷坏。
- 21 份 spec 的**行为约定不增不减**，仅调整文档结构；改动可被 `git diff` 逐条审阅。

**Non-Goals:**

- 不重写、不评审、不删除任何 requirement 的语义内容（过时需求另开 change）。
- 不改动 `openspec/changes/archive/` 下已归档的 delta spec（历史记录保留原貌）。
- 不动 Java 代码、配置、协议。

## Decisions

### 决策 1：只改结构，不改语义

A/B 类只做三件事：加 `# <capability> Specification`、补 `## Purpose`、delta 头改 `## Requirements`。

**理由**：这些 requirement 是历史上经过评审的决策文本，重写会引入无谓的语义漂移，也让 diff 无法审阅。
**备选**：逐份重写成统一措辞——否决，成本高且风险大。

### 决策 2：`## Purpose` 的内容来源有优先级

1. 对应归档 change 的 `proposal.md` 的 `## Why` 段（最能代表动机）；
2. 归档 change 的 `design.md` 的 `## Context` 段；
3. 都没有时，从 spec 首个 `### Requirement:` 提炼一句话能力描述。

**理由**：校验器接受 `TBD - created by archiving change ...` 这种占位（仓库里 `server-connection-manager-per-server`
就是这么过的），但占位文案没有信息量且会被永久遗忘。**备选**：全部填 TBD——否决，等于没做。

### 决策 3：C 类 `send-msg-to-all-watcher` 按表格逐条转写

原文档的每张参数表 / 每条处理逻辑 SHALL 对应到 Requirement 或 Scenario；转写后原文档仍保留在
`git history` 中可回溯，若表格描述与代码现状冲突，以**表格描述**为准并在 tasks.md 中标注待确认项。

**理由**：这是唯一一份 0 Requirement 的 spec，不重写无法通过校验；而它的内容是有价值的行为契约
（两个重载 + watcher 集合为空时的全战斗广播兜底），不能简单删掉。
**备选**：把该 capability 整个删掉——否决，会丢失行为约定。

### 决策 4：分三批改，每批跑一次 validate

顺序 A 类 → B 类 → C 类，每批结束跑 `openspec validate --specs` 并对比通过数。

**理由**：A 类是机械替换、量大，先做能最快看到 22 → 39 的跃迁；C 类需要人工判断，放最后单独验收。
**备选**：一次性全改完再验——否决，失败时无法定位是哪一类引入的。

## Risks / Trade-offs

- **[Risk] `## Purpose` 提炼不准，与 spec 实际内容不符** → Mitigation：优先抄归档 proposal 的 `## Why`；
  提炼出来的句子 SHALL 只描述能力范围，不引入新约束。
- **[Risk] C 类重写丢信息** → Mitigation：转写前先完整读原文档，每个表格行都要落到某个 Scenario；
  转写后在 tasks.md 记录"原表格条目数 vs 新 Scenario 数"供人工核对。
- **[Risk] 误改到已通过的 22 份** → Mitigation：任务清单只列 21 个明确名字，改完后 SHALL 复查
  通过数从 22 单调上升到 43，不出现回落。
- **[Trade-off] 本次不清理过时 requirement** → 规范库可读性仍受历史内容质量影响，但把"格式合规"与
  "内容治理"分成两个 change，边界清晰、可分别回滚。

## Migration Plan

1. A 类 17 份：脚本化加标题 + 补 Purpose + 替换 delta 头（逐份人工确认 Purpose 文案）。
2. B 类 3 份：规范化一级标题 + 补 Purpose。
3. C 类 1 份：按 Requirement / Scenario 重写。
4. 每批跑 `openspec validate --specs`，最终 SHALL 为 43 passed / 0 failed。
5. 无代码发布，回滚方式为 `git revert`。

## Open Questions

- C 类 `send-msg-to-all-watcher` 原表格里的"兜底全战斗广播"行为是否仍与当前代码一致？
  转写时按表格原样保留，若后续发现与代码不符，另开 change 修正语义（不在本次范围内）。
- 活跃 change `port-cpp-battle-finish-rules` 的 `battle-finish-rules/spec.md` 有两个 ADDED requirement
  也同样被判 must contain SHALL or MUST（正文首行缺 normative 动词）。它属于那个 change 自己的产物，
  SHALL NOT 在本次 change 里顺带改写；已登记到
  `openspec/changes/port-cpp-battle-finish-rules/tasks.md` 第 6 组，待实施该 change 时处理。

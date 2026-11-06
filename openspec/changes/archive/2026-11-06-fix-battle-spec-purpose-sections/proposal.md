## Why

`openspec validate --specs` 当前报 9 个 `battle-*` 主 spec 校验失败（78 项中 69 passed / 9 failed）。根因是历史归档同步主 spec 时只搬运了 requirement 正文，未按 openspec CLI 要求生成完整结构段：其中 6 个缺 `# <capability> Specification` 标题与 `## Purpose` 段，另 3 个有标题和 Purpose 但缺 `## Requirements` 段标题，导致 Purpose 正文后直接跟裸 `### Requirement:`。CLI 的报错明确要求 `## Purpose` 与 `## Requirements` 两个 header 同时存在。

这类缺陷在归档当时不会暴露（归档流程只跑 `openspec validate --changes`，不跑 `--specs`），却会在后续任何依赖主 spec 校验的流程里持续报错，且让 capability 的目的没有载体、只能靠逐条读 requirement 反推。上一轮归档 `battle-scoped-message-routing` 已在归档 commit 中登记「存量 9 个 battle-* 主 spec 缺 ## Purpose 段，属既有归档遗留，另开 change 处理」，本 change 兑现该登记，并把结构要求固化成可校验约束，防止后续归档再次漏写。

## What Changes

- 为 6 个主 spec 补齐 `# <capability> Specification` 标题与 `## Purpose` 段；用途文案从该 spec 既有的 `### Requirement:` 标题与正文提炼，不新增任何要求。
- 为 3 个主 spec 在 Purpose 正文与首个 `### Requirement:` 之间补 `## Requirements` 段标题。
- 新增 `spec-structure-compliance` capability，把「主 spec 必须包含标题 / Purpose / Requirements 三段」及「补结构段不得改动 requirement 语义」固化为可校验约束。
- **不改动任何 `### Requirement:` / `#### Scenario:` 的语义内容**；不改 Java 代码、不改协议、不改 C++ 语义结论、不改行尾（6 个 LF / 3 个 CRLF 各自保持）。

## Capabilities

### New Capabilities

- `spec-structure-compliance`：openspec 主 spec 文件的结构合规约束——标题、`## Purpose`、`## Requirements` 三段完整，Purpose 用简体中文描述能力目的，补齐结构段 SHALL NOT 改动 requirement / scenario 语义。

### Modified Capabilities

（无。9 个 `battle-*` 主 spec 仅做结构段修复，没有任何 requirement 的新增 / 修改 / 删除，故不建 `## MODIFIED Requirements` delta。按 `openspec instructions specs`，MODIFIED 需重述完整 requirement 块，对零语义变更的修复既不适用，也会引入「部分内容导致归档丢细节」的风险。9 个主 spec 由 tasks 直接修文件。）

## Impact

- **触及文件**：`openspec/specs/` 下 9 个 `spec.md`（6 个前置标题 + Purpose，3 个插入 Requirements 段标题）；新增 `openspec/changes/fix-battle-spec-purpose-sections/specs/spec-structure-compliance/spec.md`（归档同步时生成 `openspec/specs/spec-structure-compliance/spec.md`）。
- **触及的原则与约束**：不涉及 A1-A9 运行时约束（无代码改动）；属于 openspec 规范与 `openspec validate --specs` 的结构合规。
- **验证**：`openspec validate --specs` 由 9 failed 降为 0 failed，其余 69 项保持通过；`openspec validate --changes` 通过。不需要 JDK 21 / `mvn` / 定向单测。
- **文档**：纯 spec 结构修复，不涉及 C++ 语义移植结论，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写，归档说明中注明。
- **依赖**：无代码依赖。

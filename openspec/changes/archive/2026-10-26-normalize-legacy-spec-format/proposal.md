## Why

`openspec validate --specs` 目前 43 项里 21 项失败（Totals: 22 passed, 21 failed）。失败原因不是需求写得不对，
而是这些 spec.md 沿用了历史格式：多数是归档 change 时直接把 delta spec 拷成主 spec（保留了
`## ADDED Requirements` 这类 delta 头），少数是更早期的自定义格式（`# Spec: xxx` 加 "功能规格" 表格）。
它们都缺 `# <capability> Specification` 与 `## Purpose`，因此校验器判为不合规。

规范库处于半损坏状态会让 `openspec validate` 失去门禁价值：归档时无法判断产物是否合规，
后续 change 也无法用它做回归。本次把这 21 份统一成规范格式，只改文档结构、不改任何 requirement 语义。

## What Changes

- 新增 capability `openspec-spec-document-format`：规定 `openspec/specs/<capability>/spec.md` SHALL 具备的文档结构，以及 SHALL NOT 残留 delta 头。
- 修正 21 份不合规 spec，按现状分三类处理：
  - **A 类（17 份，delta 头残留）**：`add-user-to-sight`、`add-user-to-sight-call`、`battle-nav-map`、`battle-state-management`、`cssight-independent-class`、`cssight-isinsight-integration`、`game-object-appear`、`get-sight-by-camp-method`、`heartbeat-architecture-alignment`、`issightlight-isinsight-migration`、`login-result-protocol`、`map-npc-manager-facade`、`remove-user-from-sight`、`send-msg-to-watchers-by-type`、`send-msg-to-watchers-delay`、`sighttype-refactor`、`virtual-thread-usage`。处理方式：加 `# <capability> Specification`、补 `## Purpose`、`## ADDED/MODIFIED Requirements` 改为 `## Requirements`。
  - **B 类（3 份，有 `## Requirements` 但 H1 不规范且缺 Purpose）**：`docs-filename-convention`、`remove-sight-by-camp`、`sight-module-cleanup`。处理方式：H1 统一为 `# <capability> Specification`，补 `## Purpose`。
  - **C 类（1 份，非 spec 格式）**：`send-msg-to-all-watcher`（`# Spec: ...` 加 "1. 功能规格" 表格，0 个 Requirement / 0 个 Scenario）。处理方式：按 `### Requirement:` + `#### Scenario:` 重写，内容从原表格提炼，不新增也不丢弃行为约定。
- 验收口径：`openspec validate --specs` SHALL 为 43 passed / 0 failed。

## Capabilities

### New Capabilities

- `openspec-spec-document-format`：openspec 规范文档（spec.md）的结构约定与校验口径，用于保证 `openspec validate --specs` 能作为归档与回归的门禁。

### Modified Capabilities

无。本次只改文档结构与表述，SHALL NOT 改变任何 capability 的 requirement 语义与验收行为。

## Impact

- 仅 `openspec/specs/**/spec.md` 共 21 个 Markdown 文档，不涉及 Java 代码、配置或协议。
- `send-msg-to-all-watcher` 是唯一需要重写正文的 spec；重写后行为约定 SHALL 与原文档一致，若有分歧以原文档的表格描述为准并在 tasks 中标注。
- 归档后 `openspec/specs/openspec-spec-document-format/spec.md` 成为后续 change 的格式依据。

## 1. A 类：delta 头残留（17 份）

- [ ] 1.1 机械结构转换（不改任何 requirement 正文）：为下列 17 份加一级标题 `# <capability> Specification`，
      并把 `## ADDED Requirements` / `## MODIFIED Requirements` 改为 `## Requirements`：
      `add-user-to-sight`(MODIFIED)、`add-user-to-sight-call`、`battle-nav-map`、`battle-state-management`、
      `cssight-independent-class`、`cssight-isinsight-integration`、`game-object-appear`、
      `get-sight-by-camp-method`、`heartbeat-architecture-alignment`、`issightlight-isinsight-migration`、
      `login-result-protocol`、`map-npc-manager-facade`、`remove-user-from-sight`、
      `send-msg-to-watchers-by-type`、`send-msg-to-watchers-delay`、`sighttype-refactor`、`virtual-thread-usage`
- [ ] 1.2 补 `## Purpose`（前半 9 份）：内容优先取自对应归档 change 的 `proposal.md#Why`，其次 `design.md#Context`，
      都没有时从首个 Requirement 提炼一句话能力描述；SHALL NOT 留 TBD 占位
- [ ] 1.3 补 `## Purpose`（后半 8 份）：同上规则
- [ ] 1.4 跑 `openspec validate --specs`，passed 数 SHALL 由 22 升到 39

## 2. B 类：H1 不规范 / 缺 Purpose（3 份）

- [ ] 2.1 `docs-filename-convention`：H1 由 `# Docs Filename Convention` 改为 `# docs-filename-convention Specification`，补 `## Purpose`
- [ ] 2.2 `remove-sight-by-camp`：H1 由 `# Remove Sight By Camp` 改为 `# remove-sight-by-camp Specification`，补 `## Purpose`
- [ ] 2.3 `sight-module-cleanup`：H1 由 `## Sight Module Cleanup Specification` 改为 `# sight-module-cleanup Specification`，补 `## Purpose`
- [ ] 2.4 跑 `openspec validate --specs`，passed 数 SHALL 由 39 升到 42

## 3. C 类：非 spec 格式重写（1 份）

- [ ] 3.1 通读 `send-msg-to-all-watcher/spec.md` 原文档，列出全部表格条目与处理逻辑（两个重载 + watcher 集合为空时的兜底广播）
- [ ] 3.2 按 `### Requirement:` + `#### Scenario:` 重写，原表格每条逻辑 SHALL 落到对应 Scenario；
      与代码现状冲突时以原表格为准，并在本项备注里标注待确认项
- [ ] 3.3 核对"原表格条目数 vs 新 Scenario 数"，确认无遗漏
- [ ] 3.4 跑 `openspec validate --specs`，SHALL 为 43 passed / 0 failed

## 4. 收尾与归档

- [ ] 4.1 复查原本通过的 22 份未被误改（passed 数全程单调上升，不出现回落）
- [ ] 4.2 归档 change 到 `openspec/changes/archive/YYYY-MM-DD-normalize-legacy-spec-format/`，
      并把 delta spec 同步为 `openspec/specs/openspec-spec-document-format/spec.md`
      （SHALL 按新规范转换：加 H1、补 Purpose、delta 头改 `## Requirements`）
- [ ] 4.3 归档后再跑一次 `openspec validate --specs`，SHALL 为 44 passed / 0 failed
- [ ] 4.4 本地 git commit（不 push）
- [ ] 4.5 交叉核对：`openspec validate --changes` 里 `port-cpp-battle-finish-rules` 的同类报错
      SHALL NOT 在本次 change 修改（属于该 change 自己的产物），仅在
      `port-cpp-battle-finish-rules/tasks.md` 第 6 组登记改法

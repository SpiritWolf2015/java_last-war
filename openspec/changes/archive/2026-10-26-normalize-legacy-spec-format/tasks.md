## 1. A 类：delta 头残留（17 份）

- [x] 1.1 机械结构转换（不改任何 requirement 正文）：为下列 17 份加一级标题 `# <capability> Specification`，
      并把 `## ADDED Requirements` / `## MODIFIED Requirements` 改为 `## Requirements`：
      `add-user-to-sight`(MODIFIED)、`add-user-to-sight-call`、`battle-nav-map`、`battle-state-management`、
      `cssight-independent-class`、`cssight-isinsight-integration`、`game-object-appear`、
      `get-sight-by-camp-method`、`heartbeat-architecture-alignment`、`issightlight-isinsight-migration`、
      `login-result-protocol`、`map-npc-manager-facade`、`remove-user-from-sight`、
      `send-msg-to-watchers-by-type`、`send-msg-to-watchers-delay`、`sighttype-refactor`、`virtual-thread-usage`
- [x] 1.2 补 `## Purpose`（前半 9 份）：内容优先取自对应归档 change 的 `proposal.md#Why`，其次 `design.md#Context`，
      都没有时从首个 Requirement 提炼一句话能力描述；SHALL NOT 留 TBD 占位
- [x] 1.3 补 `## Purpose`（后半 8 份）：同上规则
- [x] 1.4 跑 `openspec validate --specs`，passed 数 SHALL 由 22 升到 39

## 2. B 类：H1 不规范 / 缺 Purpose（3 份）

- [x] 2.1 `docs-filename-convention`：H1 由 `# Docs Filename Convention` 改为 `# docs-filename-convention Specification`，补 `## Purpose`
- [x] 2.2 `remove-sight-by-camp`：H1 由 `# Remove Sight By Camp` 改为 `# remove-sight-by-camp Specification`，补 `## Purpose`
- [x] 2.3 `sight-module-cleanup`：H1 由 `## Sight Module Cleanup Specification` 改为 `# sight-module-cleanup Specification`，补 `## Purpose`
- [x] 2.4 跑 `openspec validate --specs`，passed 数 SHALL 由 39 升到 42

## 3. C 类：非 spec 格式重写（1 份）

- [x] 3.1 通读 `send-msg-to-all-watcher/spec.md` 原文档，列出全部表格条目与处理逻辑（两个重载 + watcher 集合为空时的兜底广播）
- [x] 3.2 按 `### Requirement:` + `#### Scenario:` 重写，原表格每条逻辑 SHALL 落到对应 Scenario；
      与代码现状冲突时以原表格为准，并在本项备注里标注待确认项
- [x] 3.3 核对"原表格条目数 vs 新 Scenario 数"，确认无遗漏
      - 核对结果：原文档 6 段处理逻辑 + 2 张异常行为表（5+3 行）+ 数据规格（4+2 行）→ 新 spec 7 个 Requirement / 25 个 Scenario，逐条对应无遗漏。
      - 待确认项（按 design 决策 3，冲突时以原表格为准，未与代码核对）：
        1. 原文档用 `SightMsgType`（含 DEFAULT），而 `send-msg-to-watchers-by-type` spec 用的是 `SightType`，两者命名不一致，本次按原文档保留 `SightMsgType`。
        2. 重载2 是否包含 OB 观众、延迟发送是否有实际调用场景，原文档即为开放问题，已在 spec 末尾「开放问题（非规范性）」原样保留。
      - 测试规格（原 10 条用例）已并入对应 Scenario：`SendMsgToAllWatcherCallTest` 的 1-8 落在重载1/重载2 的 Scenario，9-10 落在 `sendMsgToWatchers` 的 Scenario。
- [x] 3.4 跑 `openspec validate --specs`，SHALL 为 43 passed / 0 failed

## 4. 收尾与归档

- [x] 4.1 复查原本通过的 22 份未被误改（passed 数全程单调上升，不出现回落）
- [x] 4.2 归档 change 到 `openspec/changes/archive/YYYY-MM-DD-normalize-legacy-spec-format/`，
      并把 delta spec 同步为 `openspec/specs/openspec-spec-document-format/spec.md`
      （SHALL 按新规范转换：加 H1、补 Purpose、delta 头改 `## Requirements`）
- [x] 4.3 归档后再跑一次 `openspec validate --specs`，SHALL 为 44 passed / 0 failed
- [x] 4.4 本地 git commit（不 push）
- [x] 4.5 交叉核对：`openspec validate --changes` 里 `port-cpp-battle-finish-rules` 的同类报错
      SHALL NOT 在本次 change 修改（属于该 change 自己的产物），仅在
      `port-cpp-battle-finish-rules/tasks.md` 第 6 组登记改法

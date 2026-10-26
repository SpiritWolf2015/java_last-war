# openspec-spec-document-format Specification

## Purpose
TBD - created by archiving change normalize-legacy-spec-format. Update Purpose after archive.
## Requirements
### Requirement: 每个 capability 的 spec.md SHALL 具备规范结构

`openspec/specs/<capability>/spec.md` SHALL 按下列结构组织，使 `openspec validate --specs` 能通过：

1. 一级标题 `# <capability> Specification`（capability 名与目录名一致）；
2. `## Purpose` 段，用一段话说明该 capability 覆盖的范围与动机；
3. `## Requirements` 段（SHALL NOT 使用 `## ADDED Requirements`、`## MODIFIED Requirements`、
   `## REMOVED Requirements`、`## RENAMED Requirements` 这些 delta 头）；
4. 至少一个 `### Requirement: <name>`，正文用 SHALL / SHALL NOT 表述；
5. 每个 requirement 至少一个 `#### Scenario: <name>`，且 Scenario SHALL 恰好使用 4 个 `#`，
   内部用 `- **WHEN**` / `- **THEN**` 条目。

#### Scenario: 结构完整时校验通过

- **WHEN** 一个 spec.md 同时具备一级标题、`## Purpose`、`## Requirements`、至少一个 Requirement 与对应 Scenario
- **THEN** `openspec validate --specs` SHALL 将该 capability 判为通过

#### Scenario: 残留 delta 头时校验失败

- **WHEN** 一个已归档 capability 的 spec.md 仍以 `## ADDED Requirements` 或 `## MODIFIED Requirements` 开头
- **THEN** `openspec validate --specs` SHALL 判其为失败
- **AND** 修正方式 SHALL 是把该头改为 `## Requirements`，SHALL NOT 直接删除整段 requirement

#### Scenario: 缺 Purpose 时校验失败

- **WHEN** spec.md 有 `## Requirements` 但没有 `## Purpose` 段
- **THEN** `openspec validate --specs` SHALL 判其为失败

### Requirement: 归档 change 时 SHALL 把 delta spec 转换成主 spec 格式

把 delta spec 同步到主 spec 时，SHALL 做下列转换，SHALL NOT 原样复制 delta 文件：
同步路径为 `openspec/changes/<name>/specs/<capability>/spec.md`（delta）到
`openspec/specs/<capability>/spec.md`（主 spec）。

- delta 头（`## ADDED/MODIFIED/REMOVED/RENAMED Requirements`）SHALL 改为 `## Requirements`；
- SHALL 补一级标题 `# <capability> Specification`（已存在且规范时可保留）；
- SHALL 补 `## Purpose` 段，内容优先取自该 change 的 `proposal.md#Why`，其次 `design.md#Context`，
  都没有时从首个 Requirement 提炼一句话；SHALL NOT 留下 `TBD` 占位文案。

#### Scenario: delta 头被正确转换

- **WHEN** 归档一个 delta 头为 `## ADDED Requirements` 的 change
- **THEN** 同步后的主 spec SHALL 以 `## Requirements` 开头该段
- **AND** `openspec validate --specs` SHALL 判该 capability 通过

#### Scenario: 不允许 TBD 占位

- **WHEN** 同步后需要填写 `## Purpose`
- **THEN** SHALL 写入真实的能力描述
- **AND** SHALL NOT 写入 `TBD - created by archiving change ...` 这类占位文案

### Requirement: `openspec validate --specs` SHALL 作为归档与回归门禁

每次 change 归档并同步 delta spec 后，SHALL 运行 `openspec validate --specs`，
通过项数量 SHALL 不低于归档前，且本次涉及的 capability SHALL 全部为通过。

#### Scenario: 归档后校验不回落

- **WHEN** 完成一次 change 归档与 spec 同步
- **THEN** `openspec validate --specs` 的 passed 数 SHALL 不小于归档前
- **AND** 本次新增或修改的 capability SHALL 全部为 `✓`

#### Scenario: 存量 spec 不合规时不得静默

- **WHEN** `openspec validate --specs` 存在失败项
- **THEN** SHALL 立一个独立 change 修正格式（只改结构、不改语义），SHALL NOT 在业务 change 里顺带改写无关 spec


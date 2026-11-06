# spec-structure-compliance Specification

## Purpose
约定 openspec 主 spec 文件的结构合规要求：每个主 spec SHALL 以 capability 标题开头，并依次包含 `## Purpose` 与 `## Requirements` 两个二级段，Purpose 用简体中文描述能力目的；补齐缺失结构段时 SHALL NOT 改动任何 requirement / scenario 语义。本约束的执行点为 `openspec validate --specs`。

## Requirements
### Requirement: 主 spec 文件 SHALL 具备完整结构段
每个 `openspec/specs/<capability>/spec.md` SHALL 以 `# <capability> Specification` 标题开头，并依次包含 `## Purpose` 与 `## Requirements` 两个二级段；`## Purpose` SHALL 以简体中文简述该能力的目的与边界，`## Requirements` 下 SHALL NOT 出现缺少段标题的裸 `### Requirement:`。

#### Scenario: 归档同步的主 spec 通过校验
- **WHEN** 一个 change 归档并把 delta spec 同步为主 spec
- **THEN** 同步产物 SHALL 包含标题、`## Purpose`、`## Requirements` 三段，且 `openspec validate --specs` 对该 capability SHALL 通过

#### Scenario: 存量主 spec 补齐结构段不改语义
- **WHEN** 存量主 spec 缺少上述任一结构段并补齐
- **THEN** 补齐 SHALL NOT 改动任何 `### Requirement:` 或 `#### Scenario:` 的文本，补齐前后 requirement 与 scenario 数量 SHALL 相等

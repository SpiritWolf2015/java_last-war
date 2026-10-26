# docs-filename-convention Specification

## Purpose

约定同一业务模块下文档的层级命名规范：用 `XX.Y.Z-模块名-文档名.md` 的层级编号表达模块-子模块-子子模块关系，避免同模块文档被编号成互不相关的平级模块。

## Requirements

### Requirement: Hierarchical Naming Convention
所有同一业务模块下的文档SHALL使用层级编号来表示模块-子模块关系。格式：`XX.Y.Z-模块名-文档名.md`，其中 XX 是主模块编号，Y 是子模块编号，Z 是子子模块编号（可选）。

#### Scenario: Valid hierarchical filename for submodule
- **WHEN** 一个文档是模块 07（视野系统）的子模块
- **THEN** 文件名SHALL以 `07.1-`、`07.2-` 等开头（对于顶级子模块）或以 `07.1.1-`、`07.1.2-` 等开头（对于二级子模块）

#### Scenario: Invalid flat filename for same module
- **WHEN** 一个属于模块 07 的文档被命名为 `08-*` 或 `09-*`
- **THEN** 这是无效的，SHALL被重命名为 `07.x-*` 格式

### Requirement: File Renaming Preserves History
重命名文件时，系统SHALL使用 `git mv` 来保留 git 历史记录。

#### Scenario: Rename using git mv
- **WHEN** 将文件从 `08-视野系统-*.md` 重命名为 `07.1.2-*.md`
- **THEN** 系统SHALL使用 `git mv` 命令

### Requirement: Internal Links Update
重命名文件后，系统SHALL更新所有内部链接以反映新的文件名。

#### Scenario: Update internal links
- **WHEN** 文件从 `old-filename.md` 重命名为 `new-filename.md`
- **THEN** 所有链接到 `old-filename.md` 的文档SHALL被更新为链接到 `new-filename.md`

### Requirement: Index Document Update
系统SHALL更新 `00-索引与写作约定.md` 以反映新的文件名规范。

#### Scenario: Update index document
- **WHEN** 文件名规范被更改
- **THEN** 索引文档SHALL被更新以列出所有文档的新名称

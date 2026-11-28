# docs-information-architecture Specification

## Purpose

定义 docs 信息架构的可判定契约：唯一总入口与 5 类目录、文档状态元数据与索引登记、历史文档消化删除与 legacy 冻结、以及挂到 CI 与 openspec 注入点的强制门禁，使文档结构能随代码演进而不依赖人工约定。

## Requirements

### Requirement: docs SHALL 有唯一总入口与 5 类目录，且 ss 知识库 SHALL 收敛为单一入口

`docs/README.md` SHALL 是唯一总入口并列出 `architecture/` / `runbooks/` / `topics/` / `cppToJava/` / `legacy/` 五类与三态图例；`ss` 知识库 SHALL 由 `cppToJava/servers/ss/` 的入口页统一导航，旧 `battle/SceneServerAnalysis/` SHALL 保留为单一事实来源并附迁移提示页，归档 `openspec/changes/archive/` SHALL NOT 因迁移被修改。

#### Scenario: S1 总入口与 ss 单一入口可解析

- **WHEN** 检查 `docs/README.md`、5 类目录、`servers/ss/00-索引.md` 与 `SceneServerAnalysis/MIGRATION.md`，并跑 `check_docs.py`
- **THEN** 总入口 SHALL 链接到每一类索引，ss 入口页 SHALL 指向 73 篇原地文档，迁移提示页 SHALL 说明旧路径仍是事实来源，且归档目录 SHALL 无改动

### Requirement: 新增或修改的文档 SHALL 声明状态元数据并登记进索引

新写或改到的 `.md` SHALL 带 `status: current|legacy|deprecated` / `owner` / `token` / `updated` front matter，并 SHALL 登记进最近一级 `00-索引.md` 或 `docs/README.md`；front matter 缺失、状态枚举越界或未登记索引 SHALL 被门禁拦下，存量文件按渐进口径不强制一次补齐。

#### Scenario: S2 front matter 与索引登记被强制

- **WHEN** 新增一篇未登记索引或缺 `status` 的文档，再补齐元数据与索引登记
- **THEN** `check_docs.py` SHALL 先 FAIL、补齐后 GREEN，且存量未改文件 SHALL NOT 因此被判违规

### Requirement: legacy SHALL 冻结且 docs 内引用 SHALL 无死链

`docs/legacy/` SHALL NOT 新增文件，历史文档 SHALL 经内容消化后删除或降级，SHALL NOT 靠文首「现状说明」打补丁保留过期架构描述；`docs/` 内所有相对路径与链接 SHALL 可解析，`check_docs.py` SHALL 对新增 legacy 文件与死链报违规，归档里的历史文字引用 SHALL NOT 计入死链。

#### Scenario: S3 legacy 冻结与死链零容忍

- **WHEN** 在 `docs/legacy/` 新增文件、或制造一条指向已删除文档的链接，再撤销
- **THEN** 门禁 SHALL 分别报 `LEGACY_ADDED` 与 `DEAD_LINK`，撤销后 SHALL GREEN；归档历史文字 SHALL NOT 触发违规

### Requirement: 文档门禁 SHALL 挂到 CI 与 openspec 注入点且回退可真红

`check_docs.py` SHALL 作为 `check_all.py` 第 10 步执行，`openspec/config.yaml` 的 context 与 rules SHALL 注入文档约束；删除门禁步骤、放松判据或移除配置注入 SHALL 令对应语义锁 FAIL，恢复后 SHALL GREEN，SHALL NOT 只把规范留在文档里。

#### Scenario: S4 真红拒绝门禁回退

- **WHEN** 从 `check_all.py` 移除第 10 步、或把 `check_docs.py` 的违规判据改为空实现、或删掉 `config.yaml` 的文档 rules
- **THEN** 门禁自测与 `check_all.py` SHALL FAIL，恢复后 SHALL GREEN，且规范 SHALL 至少有一处可执行注入点

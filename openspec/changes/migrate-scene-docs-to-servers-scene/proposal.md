# 迁移 SceneServerAnalysis 文档到 servers 按服知识库

## Why

`docs/cppToJava/servers/scene/` 至今仍是场景服 C++→Java 移植结论的
唯一事实来源，实测 83 个文件（9 篇主文档 + 73 篇 details + 1 篇 MIGRATION.md）都堆在
`battle/` 下，没有按 `docs/cppToJava/servers/` 的 token→目录体系归位。
现行规则、`openspec/specs/docs-information-architecture/spec.md` 与
`servers/scene/00-索引.md` 更是写死「73 篇原地保留、不物理搬迁」，使 `servers/scene/`
退化成一个只有两篇文件的导航壳，与其余七服的知识库形态不一致。

此外 `SceneServerAnalysis` 里混有纯 CentralServer 逻辑（FinishBattle 落库链、
CS 侧建战状态机、battleId 来源与对账、CS→SS 建战选路）与跨服公共主题
（CS↔SS 协议闭环、CS→SS 配置下发、六服线程模型、三作用域门禁），
它们按现有分类应分别落到 `servers/central/` 与 `servers/common/`，
却一直混在场景服目录里。

`ss` 目录名也与 Java 模块名 `scene-server`、用户口径「场景服」不一致，
查找和记忆成本偏高。

## What Changes

- 目录改名：`docs/cppToJava/servers/scene/` → `docs/cppToJava/servers/scene/`，
  **token `ss` 保留**（C++ 搜索根 `SceneServer`、脚本 `--server ss`、agent / skill
  角色名、规则与 `SERVER_ROOTS` 全部不动）。
- 物理迁移 `SceneServerAnalysis/` 下 82 篇文档到 `servers/scene/`：
  9 篇主文档 + 65 篇场景战斗 details + 原 `ss/01-SSBattle.h接口字典.md`。
- 按内容主题分流 8 篇：4 篇纯 CS/Central 逻辑迁 `servers/central/details/`，
  4 篇跨服公共主题迁 `servers/common/details/`。
- 旧路径 `servers/scene/` 只保留 `MIGRATION.md` 提示页，
  指向新目录；归档 `openspec/changes/archive/` 的历史文字引用按「只增不改」冻结，
  一律不改。
- 同步全部现行执行点：索引、规则、agent、skill、workflow、脚本、门禁基线、
  `CODEBUDDY.md`、`README.md`、`openspec/config.yaml` 与 spec。
- 重建 `servers/scene/00-索引.md` 为唯一事实来源入口，
  在 `central/00-索引.md` 与 `common/00-索引.md` 追加分流文档登记。

## Capabilities

### New Capabilities

无新增运行时能力，本 change 只做文档信息架构整理。

### Modified Capabilities

- `docs-information-architecture`：`ss` 知识库由「入口页 + 旧路径事实来源」双轨
  收敛为 `servers/scene/` 单一事实来源；旧路径只留迁移提示页。

## Impact

- 仅改动 `docs/` 与文档相关执行点文件，不改任何 Java 源码、配置与协议。
- `scripts/ci/check_docs.py` 的 S1 锚点、`docs_baseline.txt` 存量快照需同步迁移，
  否则会报 `SS_ENTRY_MISSING` 与 `STALE`。
- 归档 change 历史引用保持原样，不计入死链判据。
- 文档间相对引用需按新目录层级修正；行尾按各文件实测结果保持（MIXED / CRLF / LF
  三类并存，禁止整体规范化）。

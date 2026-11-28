---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-27
---

# docs 总入口

本文件是 `docs/` 的**唯一总入口**。所有现行文档按读者与生命周期归入 5 类；
历史文档经内容消化后删除或降级，SHALL NOT 靠文首「现状说明」打补丁保留过期架构描述。
本规范由 `scripts/ci/check_docs.py` 强制执行（接入 `scripts/ci/check_all.py` 第 10 步，
并注入 `openspec/config.yaml` 的 context 与 rules）。

## 5 类目录

| 类 | 定位 | 索引 |
|---|---|---|
| `architecture/` | 现行架构、拓扑、端口、线程模型、配置单一来源（Reference） | [architecture/00-索引.md](architecture/00-索引.md) |
| `runbooks/` | 启动、运维、排障、部署形态（How-to） | [runbooks/00-索引.md](runbooks/00-索引.md) |
| `topics/` | 专题：network / thread / cacheAndDB / nacos / 编码 / 日志 / 版本 / 开发流程 | [topics/00-索引.md](topics/00-索引.md) |
| `cppToJava/` | C++→Java 移植知识库，按服务器 token 分类 | [cppToJava/00-索引.md](cppToJava/00-索引.md) |
| `legacy/` | 消化后仍有维护价值的历史文档，**冻结，SHALL NOT 新增** | [legacy/00-索引.md](legacy/00-索引.md) |

分类不硬套 Diátaxis 四象限：本项目多数文档是移植知识库（Reference / Explanation），
为凑齐 Tutorial / How-to 建空目录反而降低可读性。

**批 3（2026-11-28）已物理归位**：顶层散目录 `network/` / `thread/` /
`cacheAndDB/` / `nacos/` / `dev-workflow/` 收进 `topics/`（保留专题子目录、
文件名统一 `NN-主题-子主题.md`）；`cpp/cppSrc/SSBattle.h接口分析.md` 归位
`cppToJava/servers/ss/`；D4 四篇原始报告归位 `legacy/`。移动文件全量补齐
front matter 并登记进最近一级索引。现行规则 / 主 spec / 架构原则的路径引用
已同步；归档与 `SceneServerAnalysis/` 73 篇事实来源的历史文字引用按冻结原则
保留原文。

## 状态三态图例

| status | 含义 | 可否作为设计依据 |
|---|---|---|
| `current` | 现行有效，随代码演进维护 | 可以 |
| `legacy` | 历史留档，内容已被现行文档消化 | SHALL NOT |
| `deprecated` | 明确废弃，等待删除 | SHALL NOT |

## Front matter 规范

新写或改到的 `.md` SHALL 在文件首部带 front matter，四个字段必填：

```yaml
---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-27
---
```

- `status`：枚举 `current` / `legacy` / `deprecated`，越界即违规。
- `owner`：维护责任方。
- `token`：`cppToJava/servers/<token>/` 下填服务器 token
  （`ss` / `cs` / `ls` / `gs` / `bs` / `robot` / `lg` / `share` / `ucore` / `proto` / `all`），
  其余四类填 `docs`。
- `updated`：`YYYY-MM-DD` 最后修订日期。

**存量渐进口径**：批 0 实测 221 篇存量文档零 front matter，已在
`scripts/ci/docs_baseline.txt` 登记快照。快照内且未改动的文件暂不强制；
一旦被改动（或为快照外新增文件），即 SHALL 补齐 front matter 并登记进最近一级
`00-索引*.md` 或本总入口。快照中已删除 / 移动的条目 SHALL 同步销项（STALE 强制）。

## 命名规范

新增 / 改动文档的文件名 SHALL 为下列形态之一（`legacy/` 保留历史原名）：
`README.md`、`MIGRATION.md`、`00-索引*.md`、`NN-主题-子主题.md`。
沿用 `cppToJava/battle/SceneServerAnalysis/details/00-索引与写作约定.md` 的层级编号，
SHALL NOT 另发明一套。

## 门禁与强制点

| 执行点 | 位置 |
|---|---|
| 五项检查 | `scripts/ci/check_docs.py`：LAYOUT / FRONTMATTER / INDEX / LEGACY / DEAD_LINK |
| S1 ss 导航语义锁 | `check_docs.py#check_ss_navigation` + 自测 `SS_NAVIGATION_OK` / `SS_NAVIGATION_MISSING`（删入口页真红） |
| CI 第 10 步 | `scripts/ci/check_all.py` |
| 产物注入 | `openspec/config.yaml` 的 context 与 rules（`docs-information-architecture`） |
| 存量快照 | `scripts/ci/docs_baseline.txt`（STALE 销项） |
| legacy 冻结清单 | `scripts/ci/docs_legacy_allowlist.txt`（STALE 销项） |

增量口径与 spotless 的 `ratchetFrom=origin/main` 一致；额外的 baseline 快照兜底
是为了防止本地 `origin/main` 与 HEAD 同步时 `git diff` 为空、本批新增文件被误判为存量。
`docs/` 内本地链接 SHALL 可解析，存量 16 条死链按 baseline 显式登记，
改动到该文档即 SHALL 一并修复。

## 归档冻结

`openspec/changes/archive/` 里的历史文字引用 SHALL NOT 因本整改被修改，
且 SHALL NOT 作为结构演进的阻断理由；归档引用也不计入死链。

`ss` 已按「入口页 + 提示页」收敛：[servers/ss/00-索引.md](cppToJava/servers/ss/00-索引.md)
为单一导航入口；73 篇事实来源仍原地保留在 `cppToJava/battle/SceneServerAnalysis/`，
旧目录留 [MIGRATION.md](cppToJava/battle/SceneServerAnalysis/MIGRATION.md) 提示页。

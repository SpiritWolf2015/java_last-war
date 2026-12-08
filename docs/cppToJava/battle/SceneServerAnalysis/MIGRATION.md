---
status: legacy
owner: lastwar-docs
token: ss
updated: 2026-12-08
---

# 迁移提示：本目录已不再是 ss 知识库的事实来源

## 结论先说

2026-12-08 起，场景服（`ss`）C++→Java 移植结论的**唯一事实来源**已物理迁移到
[servers/scene/](../../servers/scene/00-索引.md)。本目录 `battle/SceneServerAnalysis/`
只保留这一页 `MIGRATION.md`，不再存放任何结论文档。

此前「本目录 73 篇原地保留、不会搬迁」的约定已被 2026-12-08 的 change
`migrate-scene-docs-to-servers-scene` 推翻：目录结构按 `cppToJava/servers/` 的
token→目录体系收敛，场景服与其它七服一样在 `servers/` 下有独立知识库目录。

## 迁移落点

| 原位置 | 数量 | 新位置 |
|---|---|---|
| `SceneServerAnalysis/` 顶层主文档 | 9 篇 | `servers/scene/00-索引与术语对照.md` ~ `08-Java迁移代码对照表.md` |
| `SceneServerAnalysis/details/` 场景战斗主题 | 65 篇 | `servers/scene/details/` |
| `servers/ss/01-SSBattle.h接口字典.md` | 1 篇 | `servers/scene/01-SSBattle.h接口字典.md` |
| `details/` 纯 CS/Central 逻辑 | 4 篇 | `servers/central/details/`，登记于 `servers/central/00-索引.md` |
| `details/` 跨服公共主题 | 4 篇 | `servers/common/details/`，登记于 `servers/common/00-索引.md` |

分流的 8 篇按内容主题判定，清单见 change `migrate-scene-docs-to-servers-scene`
的 `design.md` §3。场景服主体文档（含 `02.1.3-Battle主循环-战斗结束规则与Finish结算链.md`、
`05.1.4-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`）仍留在 `servers/scene/`。

## 目录改名与 token 边界

`servers/ss/` 目录名已改为 `servers/scene/`，与 Java 模块 `scene-server` 一致。
**token `ss` 保留不变**：C++ 搜索根 `SceneServer`、`.codebuddy/scripts/search_cpp_server.py`
的 `SERVER_ROOTS`、脚本 `--server ss` 参数、agent / skill 角色名、规则与 spec 中的
`ss` token 全部沿用，不要批量改成 `scene`。

## 对既有引用的处置

| 引用类型 | 处置 |
|---|---|
| 归档 `openspec/changes/archive/` 里的历史文字 | **一字不改**，不批量替换；按「只增不改留档」冻结 |
| 现行配置里的导航 / 条款 | 已同步指向 [servers/scene/00-索引.md](../../servers/scene/00-索引.md) |
| 原 `details/` 文档之间的相对引用 | 随文件一起迁移，同目录内引用继续有效 |
| 指向分流文档的引用 | 已改为 `../central/details/…` / `../common/details/…` 相对路径 |
| `docs/` 内可解析链接 | 由 `scripts/ci/check_docs.py` 强制；归档历史文字不计入死链判据 |

## 导航

- [servers/scene/00-索引.md](../../servers/scene/00-索引.md) — 场景服唯一事实来源入口
- [servers/00-服务器知识库索引与写作约定.md](../../servers/00-服务器知识库索引与写作约定.md) — token→目录映射
- [servers/central/00-索引.md](../../servers/central/00-索引.md) · [servers/common/00-索引.md](../../servers/common/00-索引.md)

---
status: current
owner: lastwar-docs
token: ss
updated: 2026-11-27
---

# 迁移提示：本目录仍是 ss 知识库的单一事实来源

## 结论先说

本目录 `docs/cppToJava/battle/SceneServerAnalysis/` **没有搬迁，也不会搬迁**。
实测 73 篇（9 篇主文档 `00`~`08` + 64 篇 `details/`）原地保留，仍是场景服
（`ss`）C++→Java 移植结论的**唯一权威事实来源**。新增的
[servers/ss/00-索引.md](../../servers/ss/00-索引.md) 只是**导航入口**，
按服务器分类把 `ss` 归位到 `cppToJava/servers/` 体系，不复制、不改写、
不替代这里的任何一篇文档。

需要查结论、补结论、对齐 C++ 语义时，SHALL 继续落到本目录，并按
[details/00-索引与写作约定.md](details/00-索引与写作约定.md) 与
[08-Java迁移代码对照表.md](08-Java迁移代码对照表.md) 的固定结构登记。

## 为什么要加这一页

此前 `servers/` 总索引与现行规则写有一条边界：
「`ss` 不搬进 `servers/ss/`，因为 61 篇 details 与已归档 openspec change
都以相对路径引用 `battle/SceneServerAnalysis/`，搬迁会作废这些引用」。
这条因果被外推成了「结构永不演进」。

2026-11-27 全库实证推翻了这个前提：

- 归档 `openspec/changes/archive/` 里的 234 行命中是**历史文字记录**，
  没有一行是可点击的 markdown 链接；
- 归档按「只增不改留档」本就 SHALL NOT 修改，改不改结构都不该去动它；
- 真正需要同步的只是**现行配置**（规则 / agent / skill / 脚本 /
  `CODEBUDDY.md` / `README.md` / `openspec/config.yaml`）约 34 行。

因此正确做法是**归档冻结 + 旧路径留迁移提示页 + 同步现行配置**，
而不是把目录结构永久钉死。归档历史引用 SHALL NOT 作为结构演进的阻断理由。

## 对既有引用的处置

| 引用类型 | 处置 |
|---|---|
| 归档 `openspec/changes/archive/` 里的历史文字 | **一字不改**，不批量替换 |
| 现行配置里的导航 / 条款 | 已同步指向 [servers/ss/00-索引.md](../../servers/ss/00-索引.md) |
| 本目录内部 `details/` 之间的相对引用 | 原地不动，继续有效 |
| 其它服 `00-索引.md` 对本文的交叉引用 | 保留原路径，无需改写 |

`docs/` 内可解析链接由 `scripts/ci/check_docs.py` 强制；归档历史文字
不计入死链判据。

## 导航

- [servers/ss/00-索引.md](../../servers/ss/00-索引.md) — `ss` 单一导航入口（新）
- [00-索引与术语对照.md](00-索引与术语对照.md) — 本目录主索引与阅读顺序
- [servers 总索引](../../servers/00-服务器知识库索引与写作约定.md) — token→目录映射
- [cppToJava 索引](../../00-索引.md) · [docs 总入口](../../../README.md)

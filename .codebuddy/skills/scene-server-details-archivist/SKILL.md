---
name: scene-server-details-archivist
description: (ss instance) Continue SceneServerAnalysis/details docs or mine C++ SceneServer battle logic. The ss navigation entry is docs/cppToJava/servers/ss/00-索引.md, while the 73 source docs stay in place at battle/SceneServerAnalysis/ (not moved, see MIGRATION.md). For other C++ servers use .codebuddy/scripts/search_cpp_server.py --server <token> plus the token-to-directory map in docs/cppToJava/servers/00-服务器知识库索引与写作约定.md; create_detail_doc.py accepts --server.
---

# Scene Server Details Archivist

## Overview

为 `java_last-war/docs/cppToJava/battle/SceneServerAnalysis/details` 提供固定化的“选题 → 检索 → 归纳 → 沉淀”工作流。把分散在 C++ `SceneServer` 源码中的调用链、关键函数、算法语义、设计原因、优缺点与 Java 迁移提示整理成稳定文档，并通过内置脚本降低后续重复搜索成本。

**本技能是 `ss`（SceneServer）专用实例**，服务已有的 64 篇 details。`ss` 的单一导航入口是 `docs/cppToJava/servers/ss/00-索引.md`，但 73 篇事实来源（9 主文档 + 64 details）仍原地保留、不物理搬迁，旧目录有 `MIGRATION.md` 提示页。服务器分类、token→目录映射与其它服的沉淀入口统一见 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md`；非 `ss` 的考古请用 `.codebuddy/scripts/search_cpp_server.py --server <token>`，骨架生成用 `create_detail_doc.py --server <token>`。

## When To Use

在以下场景触发此技能：

- 继续撰写或补充 `SceneServerAnalysis/details/*.md`。
- 需要快速定位 C++ `SceneServer` 某条战斗逻辑的入口、主链、状态边界或算法细节。
- 需要把一次稳定的 C++ 检索结果沉淀成长期可复用的模块文档，而不是停留在临时聊天结论。
- 主题属于其它服务器时 SHALL NOT 默认落到 `SceneServerAnalysis`；按总索引的 token→目录映射走。
- 需要在 Java 迁移、差异分析、Code Review 前先建立可靠的 C++ 上下文。

## Core Workflow

### 1. 锁定本轮主题

1. 读取 `SceneServerAnalysis/00-索引与术语对照.md`、目标章节 `01`~`07`、`08-Java迁移代码对照表.md`。
2. 读取 `details/00-索引与写作约定.md` 与同模块已有 `details/*.md`，先确认是否已经沉淀过同一主题。
3. 只选择一个窄主题推进，优先选择“单条调用链 / 单组边界 / 单个算法面”。
4. 若主题还不存在，运行 `scripts/create_detail_doc.py` 先生成标准骨架。

### 2. 快速检索 C++ 语义

1. 优先运行 `scripts/search_scene_server.py` 缩小搜索范围，不要一上来全仓库盲搜。
2. 先搜“入口名或协议名”，再搜“核心类/函数”，最后搜“收尾与边界函数”。
3. 需要同时核对已有总文档时，加 `--include-docs` 把 `SceneServerAnalysis/*.md` 一并纳入检索结果。
4. 先拿到主链，再回头补充设计原因、保护阈值、失败收敛和异常路径。

常用示例：

```bash
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py AskStartMoveToTar --module move --head 20
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py NotifyPassitiveSkillLoad --module passive --include-docs
python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py "GetLastFreePosByPath|ResetPos" --module move --regex --head 30
```

### 3. 形成稳定结论

1. 把检索结果收敛为“类职责、调用链、状态机、算法语义、设计原因、优缺点、迁移提示”七类信息。
2. 只写已经在源码中看到的结论；无法确认的点保留为“待继续验收”，不要猜测。
3. 优先沉淀能减少未来重复搜索的内容：
   - 关键入口函数
   - 关键阈值/保护条件
   - 容易误判的时序
   - Battle / Manager / Unit / Effect 之间的职责边界

### 4. 回写 `details` 文档

1. 使用既有文风，按“背景与范围 → 结论摘要 → 关键类与职责 → 主链 → 技术细节 → 设计原因 → 优缺点/坑点 → Java 迁移提示 → 源码定位”组织内容。
2. 文档标题尽量做到“模块 + 主题 + 语义焦点”，避免过宽命名。
3. 当本轮结论会影响总览状态时，再同步更新 `00-索引与术语对照.md` 或 `08-Java迁移代码对照表.md`。
4. 保证文档是“后续可直接复用的稳定上下文”，而不是零散搜索日志。

### 5. 交付本轮结果

1. 输出本轮新增或更新了哪篇 `details` 文档。
2. 概括本轮新确认的关键语义和仍未确认的边界。
3. 给出下一轮最值得继续深挖的 1~2 个邻近主题。

## Bundled Resources

### `scripts/search_scene_server.py`

执行面向 `SceneServer` 战斗逻辑的定向搜索：

- 支持模块过滤：`thread` / `battle` / `damage` / `move` / `skill` / `passive` / `ai` / `sight`
- 支持正则、大小写控制、whole-word、结果截断
- 支持同时搜索 `SceneServerAnalysis` 文档
- 支持列出可用模块，帮助快速选范围

### `scripts/create_detail_doc.py`

按 `--server <token>` 在对应服务器知识库的 `details/` 下生成标准 Markdown 骨架（默认 `ss`，即 `java_last-war/docs/cppToJava/battle/SceneServerAnalysis/details`）：

- 防止每次手写标题结构
- 默认与现有 `details` 文风一致
- 适合新主题首次沉淀时快速起稿
- 非 `ss` 时自动把「源码定位」段落的 C++ / Java 路径占位换成该服对应目录

### `references/details-sedimentation-playbook.md`

提供 `details` 文档沉淀的完整写作与验收规则：选题、搜证顺序、成文标准、回写边界、常见误区。

### `references/scene-server-search-cheatsheet.md`

提供模块级文件分布、关键词、推荐搜索姿势、现有 `details` 覆盖面与下一批高价值选题建议。

## 其它服务器怎么用（不复制本技能）

本技能的 `search_scene_server.py` 只搜 `SceneServer/SSBattleMgr`，**不要**拿去搜别的服。其它 token 的等价流程：

1. 读 `docs/cppToJava/servers/00-服务器知识库索引与写作约定.md` 确认 token → 知识库目录。
2. 检索：`python .codebuddy/scripts/search_cpp_server.py <关键字> --server <token> --include-docs`。
3. 骨架：`python .codebuddy/skills/scene-server-details-archivist/scripts/create_detail_doc.py <文件名> --server <token>`。
4. 按该服 `00-索引.md` 的结构成文并登记索引；收尾走 `.codebuddy/rules/移植文档沉淀规则.md`。

**不要**为其它服复制一份 `scene-server-*` skill；命名与目录由总索引统一收口。

## Quality Bar

每次使用此技能输出 `details` 文档时，至少满足：

- 能回答“这段 C++ 逻辑的入口在哪里、主链怎么走、边界怎么收口”。
- 至少落到“类/函数/调用链”粒度，而不是泛泛模块摘要。
- 明确区分“已确认语义”和“仍待验收边界”。
- 尽量沉淀会在后续 Java 迁移中反复复用的信息。

## Guardrails

- 避免在同一轮文档中同时深挖多个高风险主题，防止结论发散。
- 避免把一次临时搜索命中直接写成最终结论，至少回看主链上下文。
- 避免重复创建与已有 `details` 文档高度重叠的新文件；能补充就补充，必须拆分时再新建。
- 避免只抄源码片段；优先抽象出“为什么这样写”和“迁移时要保什么语义”。

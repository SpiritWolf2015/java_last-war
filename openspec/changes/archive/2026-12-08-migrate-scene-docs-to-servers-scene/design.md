# Design：迁移 SceneServerAnalysis 文档到 servers 按服知识库

## 1. 目标与非目标

**目标**

1. 把 `servers/scene/` 的 82 篇文档物理迁入
   `docs/cppToJava/servers/` 按服体系，场景服主体落 `servers/scene/`。
2. `ss` 目录名改为 `scene`，与 Java 模块 `scene-server` 和用户口径一致。
3. 混在场景服资料里的 CentralServer 逻辑与跨服公共主题按内容分流到
   `servers/central/` 与 `servers/common/`。
4. 旧路径留 `MIGRATION.md` 提示页，归档历史文字一字不改。
5. 所有现行执行点（规则 / agent / skill / workflow / 脚本 / 门禁 / config / spec）
   同步到新路径，CI 全绿。

**非目标**

- 不改 Java 源码、pom、proto、配置与任何运行时行为。
- 不改 token `ss`，不改 `SERVER_ROOTS`、`--server ss`、agent/skill 角色名。
- 不重写文档正文结论；只做路径归位、索引重建与必要的引用修正。
- 不修改 `openspec/changes/archive/` 下任何历史文字。

## 2. 实测数据（2026-12-08）

| 项 | 实测值 |
|---|---|
| `SceneServerAnalysis/` 文件总数 | 83（顶层 10：9 主文档 + MIGRATION；`details/` 73） |
| `servers/scene/` 文件数 | 2（`00-索引.md` + `01-SSBattle.h接口字典.md`） |
| 引用 `SceneServerAnalysis` 的文件 | 现行配置约 30 个 + 归档 180+ 个 |
| 引用 `servers/ss` 的文件 | 现行配置约 15 个 + 归档若干 |
| 行尾分布 | MIXED 5 篇、CRLF only 42 篇、LF only 36 篇 |
| 被分流 8 篇文档内的相对 md 链接 | 0（无需修文档内链接） |
| scene 侧指向被分流文档的纯文本引用 | 多处，集中在 `01-C++消息与线程模型.md`、`08-Java迁移代码对照表.md`、`details/00-索引与写作约定.md` |

行尾处理铁律：`git mv` 不改行尾；用 Python 按字节替换，SHALL NOT 用 Edit 工具改
MIXED 文件（Edit 会把整文件规范化成 LF）。

## 3. 分流清单（按内容主题逐篇判定）

### 3.1 迁 `servers/central/details/`（4 篇，纯 CS/Central 逻辑）

| 文件 | 判定依据 |
|---|---|
| `01-消息与线程模型-玩家数据所有权、FinishBattle结算与Central落库链.md` | 主题为 CCSUser / SUserDBData / MySQL / Redis 落库主链，CS 信号 166 次；SS 只是快照持有方 |
| `02-Battle主循环-CS侧建战状态机Wait-Async-Play.md` | 主题为 `CCSBattle` 四态状态机与 Wait→Async→Play 门禁，CS 信号 105 次、SS 仅 7 次 |
| `02-Battle主循环-battleId来源与CS-SS对账.md` | 主题为 `CCSBattleMgr::GenerateBattleID()` 唯一生成器与 `SyncAllBattleInfo` 对账，CS 信号 206 次 |
| `02-Battle主循环-CS到SS建战实例选路与归属绑定.md` | 主题为 `CCSKernel::GetMiniBattleNumSS()` 选路决策与 `m_n32SSID` 归属落地，CS 信号 78 次 |

### 3.2 迁 `servers/common/details/`（4 篇，跨服公共主题）

| 文件 | 判定依据 |
|---|---|
| `01-消息与线程模型-CS到SS到CS协议主链、支线与迁移收敛.md` | 主题为 CS↔SS 完整服务间协议闭环与跨所有权边界，跨服协议类与既有 `common/details/03`、`04` 同类 |
| `01-消息与线程模型-CS到SS配置下发payload编码与msgpack化.md` | 主题为跨服配置下发线格式（struct 裸内存→msgpack）与共享 POJO，协议/公共层主题 |
| `01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md` | 主题为六服入口主循环异构对照，与既有 `common/details/02-线程模型…` 同类 |
| `01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md` | 主题为进程级 / TCP 会话级 / 战斗内三作用域门禁推广，cross-cutting 公共规则 |

### 3.3 留 `servers/scene/`（75 篇）

- 主文档 9 篇：`00-索引与术语对照.md` ~ `08-Java迁移代码对照表.md`。
- 接口字典 1 篇：`01-SSBattle.h接口字典.md`（原 `servers/scene/`）。
- details 65 篇：`SceneServerAnalysis/details/` 73 篇减去上表 8 篇。
  含 `02-Battle主循环-战斗结束规则与Finish结算链.md`（SS 结束条件主体，CS 信号仅 17 次）、
  `05-技能系统-SSNewSkillCfg二进制布局与CS-SS编解码偏移.md`（SS 技能配置主体）。
- 新增导航入口 `servers/scene/00-索引.md`（由原 `servers/scene/00-索引.md` 改名后重写）。

### 3.4 旧目录

`servers/scene/` 只留 `MIGRATION.md`，重写为指向 `servers/scene/` 的提示页，
SHALL 说明「8 篇按主题分流到 central / common，归档历史引用冻结不改」。

## 4. 目录结构（目标态）

```
docs/cppToJava/servers/
├── scene/
│   ├── 00-索引.md                  ← 唯一导航入口（原 scene/00-索引.md 改名重写）
│   ├── 00-索引与术语对照.md
│   ├── 01-C++消息与线程模型.md
│   ├── ... 07-C++视野与广播系统.md
│   ├── 08-Java迁移代码对照表.md
│   ├── 01-SSBattle.h接口字典.md
│   └── details/                    ← 65 篇
├── central/
│   ├── 00-索引.md                  ← 末尾追加 4 篇登记
│   └── details/                    ← +4 篇
├── common/
│   ├── 00-索引.md                  ← 末尾追加 4 篇登记
│   └── details/                    ← +4 篇
└── ...
docs/cppToJava/servers/scene/
└── MIGRATION.md                    ← 唯一留存，迁移提示页
```

## 5. 执行点同步清单（现行文件，归档不改）

| 类别 | 文件 |
|---|---|
| 总索引 | `docs/README.md`、`docs/cppToJava/00-索引.md`、`docs/cppToJava/servers/00-服务器知识库索引与写作约定.md`、`docs/topics/00-索引.md` |
| 项目入口 | `CODEBUDDY.md`、`README.md` |
| 长期规则 | `.codebuddy/rules/移植文档沉淀规则.md`、`.codebuddy/rules/线程归属与零额外加锁规则.md` |
| agent | `.codebuddy/agents/doc-syncer.md` |
| skill | `.codebuddy/skills/scene-server-cpp-java-migration/SKILL.md` + `references/migration-playbook.md`；`.codebuddy/skills/scene-server-details-archivist/SKILL.md` + `references/scene-server-search-cheatsheet.md` + `scripts/create_detail_doc.py` + `scripts/search_scene_server.py` |
| workflow | `.codebuddy/workflows/porting-survey.js`（`DOC_ROOTS`） |
| token 定义 | `.codebuddy/scripts/search_cpp_server.py`（仅注释 / 说明文字，不改 `SERVER_ROOTS`） |
| 门禁 | `scripts/ci/check_docs.py`（S1 锚点 `SS_ENTRY_REL` → `servers/scene/00-索引.md`）、`scripts/ci/docs_baseline.txt`（全量重映射） |
| openspec | `openspec/config.yaml`（context 第 30-32 行）、`openspec/specs/docs-information-architecture/spec.md`、`openspec/architecture-principles.md`（第 167 行） |

## 6. 迁移手法

1. `git mv docs/cppToJava/servers/ss docs/cppToJava/servers/scene`（目录整体改名）。
2. `git mv` 82 篇文档到目标目录，逐篇按 §3 清单归类。
3. Python 脚本按字节做路径替换（保持各文件真实行尾）：
   - `servers/scene/` → `servers/scene/`（按上下文调整为相对路径）
   - `servers/scene/` / `../scene/` → `servers/scene/` / `../scene/`
   - 被分流 8 篇文件名引用 → `../central/details/…` / `../common/details/…`
   - 排除 `openspec/changes/archive/`、`logs/`、`__pycache__/`、二进制文件。
4. 重写 `servers/scene/00-索引.md`、`MIGRATION.md`；在 central / common 索引末尾追加登记。
5. 更新 §5 全部现行执行点与门禁基线。
6. 不批量替换归档历史文字；仅在 new change 文档里记录「归档冻结」。

## 7. 验证计划

- `python scripts/ci/check_docs.py`：`violations=0`，S1 锚点指向 `servers/scene/00-索引.md`，
  `MIGRATION.md` 仍可解析，基线无 `STALE`。
- `python scripts/ci/check_all.py`：12 步全绿（encoding / docs / 契约 / 热更 / 线程 / 规模等）。
- `openspec validate --changes --specs`：通过。
- 全库 grep 实证：现行配置中 `servers/scene/` 与 `servers/scene/` 零命中
  （归档与 MIGRATION.md 的历史说明文字除外）。
- git status 复核：改动文件清单与 §5 一致，无 Java 源码改动。

## 8. 风险与对策

| 风险 | 对策 |
|---|---|
| MIXED 行尾文件被 Edit 整体规范化 | 全部路径替换用 Python 按字节处理，禁用 Edit 改 MIXED 文件 |
| 归档历史引用失效 | 按既有约定冻结不改，不计入死链判据；MIGRATION.md 说明旧路径 |
| `docs_baseline.txt` 存量条目移动后报 STALE | 全量重映射到新路径，不删除条目 |
| `check_docs.py` S1 锚点仍指向 `servers/ss` | 同步改 `SS_ENTRY_REL` 为 `servers/scene/00-索引.md` |
| scene 文档里指向 8 篇分流文档的纯文本引用失准 | 逐处替换为跨目录相对路径；保留原结论文字 |
| token `ss` 与目录 `scene` 认知不一致 | 在 scene 索引与 rules 里明确「目录 scene / token ss」的分工，不改脚本参数 |

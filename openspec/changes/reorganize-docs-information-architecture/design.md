# Design：docs 信息架构重整（5 类 + 生命周期 + 强制门禁）

## 定位与裁定

用户 2026-11-27 三条裁定：**① 批 1 走「入口页 + 提示页」**（不物理搬迁
`SceneServerAnalysis` 73 篇）；**② 批 2 移进 `docs/legacy/`，但内容整理迁移消化后
该删除的就删除，只留有维护价值的**；**③ 接受 5 类分类法**。按项目惯例开 change
承载，规范 SHALL 挂 `check_all.py` / `openspec/config.yaml` 强制执行点。

## 只读实证基线（2026-11-27）

### 规模与分类

| 指标 | 实测 |
|---|---|
| `docs/` 下 md 文件 | **221**（另有 1 个 .txt） |
| 目录数 | 47 |
| CURRENT（现行） | 131 篇 / 50,346 行 |
| HISTORY（历史） | 81 篇 / 29,994 行 |
| OTHER | 9 篇 / 3,363 行 |
| 文首带「现状说明 / 早期 Spring Boot / 已废弃」 | 26 篇 |

### 引用翻案（全库扫描 1247 个文本源）

`SceneServerAnalysis` 共 290 行 / 180 文件：**可点击 markdown 链接 0 行**、
完整路径 57 行、仅名字 233 行。按来源：`openspec/changes/archive/` 234 行
（历史文字记录）、活动 change 1 行、`.codebuddy/` 29 行、
`CODEBUDDY.md`/`README.md`/`scripts` 3 行、`docs/` 内 21 行。

结论：归档 234 行 SHALL NOT 修改（既不是链接，也是历史事实陈述）；
**真正要同步的现行配置约 34 行**。「归档引用会失效」被误外推成
「结构永不演进」，SHALL 在规则层订正。

### 历史文档引用分布（按目录聚合，现行引用数）

| 目录 | 文件 | 行数 | 现状说明 | 现行引用 |
|---|---|---|---|---|
| `docs/` 根 7 报告 | 7 | 1670 | 7 | 13 |
| `docs/all-in-one/` | 6 | 2068 | 6 | 3 |
| `docs/cpp/cppSrc/` | 1 | 819 | 0 | 0 |
| `docs/cppToJava/login/` | 3 | 174 | 0 | 0 |
| `docs/cppToJava/network/` | 1 | 140 | 0 | 0 |
| `docs/cppToJava/phase2.3/` | 5 | 2498 | 0 | 0 |
| `docs/cppToJava/phase3/`（含 3.2/3.3/3.4） | 13 | 6843 | 0 | 0 |
| `docs/cppToJava/phase4/`（含 4.1/4.2/4.3/fixBuild*） | 35 | 13000+ | 0 | **36**（4.3） |
| `docs/cppToJava/robot/` | 6 | 1522 | 0 | 0 |
| `docs/fileEncode/` | 2 | 181 | 2 | 0 |
| `docs/libVersion/` | 1 | 70 | 1 | 0 |
| `docs/logger/` | 1 | 141 | 0 | 0 |

**删除判据**（粗筛，需用户确认）：属 HISTORY 目录 ∧ 现行引用=0 ∧
`docs/` 内交叉引用=0 ∧ 内容已被现行文档覆盖或无独特价值 → 消化后删除。

**21 篇 / 6934 行删除候选**（现行引用=0、docs 引用=0）：

```
docs/all-in-one/ALL_IN_ONE_USAGE_GUIDE.md           324  note=Y
docs/all-in-one/DEPLOYMENT_GUIDE.md                601  note=Y
docs/all-in-one/IMPLEMENTATION_DETAILS.md          472  note=Y
docs/cpp/cppSrc/SSBattle.h接口分析.md               819  arc_refs=2
docs/cppToJava/phase2.3/README_PHASE_2_3.md        410
docs/cppToJava/phase3/3.2/PHASE3_EXECUTIVE_SUMMARY.md        470
docs/cppToJava/phase3/3.3/PHASE3_EXECUTION_SUMMARY.md         468
docs/cppToJava/phase4/4.1/4.1-2/PHASE41_VERIFICATION_CHECKLIST.md  585
docs/cppToJava/phase4/4.1/4.1-2/fixBuild03/COMPILATION_FIXES_COMPLETE.md 235
docs/cppToJava/phase4/4.1/4.1-2/fixBuild04-ok/COMPILATION_FIXES_OK.md    135
docs/cppToJava/phase4/4.1/4.1-3/PHASE4_1_UNIT_TEST_COMPLETION_REPORT.md  161
docs/cppToJava/phase4/4.2/COMPLETE_FIX_SUMMARY.md  357
docs/cppToJava/phase4/4.2/DIRECTORY_STRUCTURE_FIX_REPORT.md 107
docs/cppToJava/phase4/4.2/INDEX.md                 453
docs/cppToJava/phase4/4.2/benchmark_results_report.md 128
docs/cppToJava/phase4/4.3/PHASE43_COMPLETION_REPORT.md 368
docs/cppToJava/phase4/PHASE4_READY.md              449
docs/fileEncode/ENCODING_FIX_REPORT.md             64  note=Y
docs/fileEncode/FILE_ENCODING.md                  117  note=Y
docs/libVersion/VERSION_COMPATIBILITY.md           70  note=Y arc_refs=1
docs/logger/LOG4J2_MIGRATION.md                   141
```

**60 篇需先消化再处理**（有引用）：根目录 7 篇（现行引用 1–3，
CODEBUDDY.md/README.md 提及，SHALL 消化到 `architecture/` + `runbooks/` 后
更新引用再删）、`all-in-one/QUICK_START.md`（20 处 docs 内引用 + 3 处现行引用）、
`all-in-one/IMPLEMENTATION_SUMMARY.md`（6 处 docs 引用）、
`phase3/*` 与 `phase4/4.3/*`（大量 docs 内交叉引用 + 36 处现行引用）、
`cppToJava/login/` 3 篇、`cppToJava/network/` 1 篇（按 `servers/00-索引:15-16`
已交叉引用登记到服务器知识库）。

## 目标结构（5 类，用户裁定）

```
docs/
├── README.md                 # 唯一总入口 + 状态图例（current/legacy/deprecated）
├── architecture/             # 现行架构/拓扑/端口/线程模型（Reference，消化根报告）
├── runbooks/                 # 启动/运维/排障（How-to，消化 DEPLOYMENT / QUICK_START）
├── topics/                   # network/ thread/ cacheAndDB/ nacos/ fileEncode/
│                             #   libVersion/ logger/ dev-workflow 合并（单文件目录收敛）
├── cppToJava/
│   ├── servers/<token>/      # 按服务器分类的移植知识库（现行）
│   │   └── ss/               # 新增入口页 → 指向 battle/SceneServerAnalysis/
│   ├── battle/
│   │   ├── SceneServerAnalysis/   # 73 篇原地保留（单一事实来源）
│   │   │   └── MIGRATION.md       # 旧路径迁移提示页
│   │   └── refactor/              # 6 篇，按 00-索引:81 既有约定登记
│   └── 对照表等现行文档
└── legacy/                   # 消化后仍有维护价值的历史文档（SHALL NOT 新增）
```

分类不硬套 Diátaxis 四象限：本项目 166/222 是移植知识库（Reference/Explanation），
强行拆 Tutorial/How-to 会产生空目录（业界明确「不为凑齐四类建空目录」）。

## 分批实施方案

**批 0 · 立规矩**（先做，成本最低）
- 新增 `docs/README.md` 唯一总入口，列 5 类 + 三态图例。
- front matter 规范：`status: current|legacy|deprecated` + `owner` + `token` +
  `updated`；**新写/改到的文件必填**，存量渐进（抄 Microsoft Learn 缺项构建失败）。
- 新增 `scripts/ci/check_docs.py`（跨平台 Python）：① 新文档 SHALL 登记进最近一级
  索引；② `docs/` 内相对路径/链接存在性（死链）；③ 命名规范；
  ④ `legacy/` SHALL NOT 新增；⑤ front matter 必填与状态枚举校验。
  接入 `check_all.py` 第 10 步；`openspec/config.yaml` 的 context/rules 注入约束。

**批 1 · 双轨收敛**（入口页 + 提示页）
- 归档 `openspec/changes/archive/` **一字不改**。
- `docs/cppToJava/servers/ss/00-索引.md` 作为单一入口页，指向
  `battle/SceneServerAnalysis/`；旧目录加 `MIGRATION.md` 迁移提示页。
- 同步现行配置（约 34 行硬编码）：`移植文档沉淀规则.md` token 表、
  `servers/00-索引:20,32-33`「ss 不搬进 servers/ss/」条款、`doc-syncer.md`、
  `scene-server-cpp-java-migration/SKILL.md`、`scene-server-details-archivist/SKILL.md`、
  `search_cpp_server.py`、`CODEBUDDY.md`、`README.md`。
- 规则层订正：「归档历史引用 SHALL NOT 作为结构演进的阻断理由」。

**批 2 · 历史消化与删除**（用户裁定：该删就删）
- 先消化：把 60 篇里有独特内容（现行架构、端口、线程模型、启动时序、
  协议要点、C++ 语义结论）的段落合并进 `architecture/` / `runbooks/` /
  `topics/` / `cppToJava/servers/<token>/`，并更新所有引用指向新位置。
- 再删除：21 篇无引用、无独特价值的一次性报告 / 编译修复记录 / 检查清单；
  `git rm`，SHALL NOT 留进 `legacy/`。
- 剩余有维护价值的历史文档移入 `docs/legacy/`，加统一 front matter 状态与
  过期横幅（抄 CPython `outdated` / K8s 过期横幅），SHALL NOT 作为设计依据。
- `legacy/` 冻结由批 0 门禁强制。

**批 3 · 分类归位**
- 现行 131 篇按 5 类移动（多数只移动、不改内容）；单文件目录全部收进 `topics/`。
- 文件名统一 `NN-主题-子主题.md`（沿用 `details/00-索引与写作约定.md` 已有的
  层级编号规范，SHALL NOT 另发明一套）。
- 每类建 `00-索引.md`，`docs/README.md` 汇总全部索引。

**批 4 · 全量回归**
- `python scripts/ci/check_all.py`（10 步）、`openspec validate --changes/--specs`、
  `git diff --check`、死链检查 0 违规、legacy 冻结 0 新增。
- 逐批独立本地 commit（不 push），change 保持 ACTIVE 待用户 push 后归档。

## Architecture Principles Compliance

| # | 结论 |
|---|---|
| A2 单例 / 无 Spring | 不涉及。 |
| A6 完整移植 / 无死代码 | 满足：删除无维护价值文档，SHALL NOT 留尸体。 |
| A8 线格式 | 不涉及。 |
| A9 外部源码只读 | 满足：Linux 内核目录与 C++/Unity 全程只读。 |
| A10 一文件一主体 / 禁 lambda | 满足：`check_docs.py` 为独立脚本，无 lambda/匿名类。 |
| 规范强制点 | 满足：`check_all.py` 第 10 步 + `openspec/config.yaml` context/rules 双注入。 |

## 【待确认】

- **21 篇删除清单 SHALL 由用户确认后执行**（不可逆，虽 git 可回滚）；
  其中 `docs/cpp/cppSrc/SSBattle.h接口分析.md`（819 行，2 处归档引用）
  与 `docs/libVersion/VERSION_COMPATIBILITY.md`（1 处归档引用）需重点复核
  是否含未被现行文档覆盖的 C++ 接口/版本结论。
- 60 篇「需消化」文档的逐篇价值判定需人工过目，SHALL NOT 仅凭引用计数删除。
- 无真机 / Unity 行为验证需求，文档整改不涉及运行时。

### 2026-11-27 复核结论（用户裁定：20 删 + 1 保留，只增不改）

只读复核 21 篇 / 6934 行，逐篇查内容性质、C++ 源码行号、全库 markdown 链接
与现行文档覆盖度；工作树全程干净、归档目录 0 改动。

- **粗筛误判 1 篇**：`docs/cpp/cppSrc/SSBattle.h接口分析.md`（819 行）不是
  一次性报告，而是 C++ `SSBattle.h` 的**完整接口字典**——7 章、结构体/枚举
  逐字段表、`CSSBattle` 5.0–5.22 共 23 组方法、Private 成员变量清单、Java
  移植进度总览；含 124 处 cpp 行号与 37 个 C++ 符号。`un16RunePage` /
  `un32MaxKills` / `CSSBattle::DelaySendMsg` 全库仅此一份，
  `SceneServerAnalysis/` 按调用链/算法语义组织、无法覆盖。归档
  `2026-06-23-align-battle-type-enum-with-cpp/migration-guide.md:209` 有可点击
  链接指向它，`migrate-ssbattle-map-npc-mgmt/proposal.md:66` 引用其 5.9 节。
  **SHALL 从删除清单移除**（上方 21 篇表中该行作废）：不删、不进 `legacy/`，
  批 3 归位到 `cppToJava/servers/ss/` 并于 `00-索引.md` 登记。
- **其余 20 篇可直接删**：全库**已解析的** markdown 链接指向候选 **0 条**；
  宽松匹配仅 1 条归档坏链（路径带空格且相对归档目录本就解析不到），按冻结
  原则一字不改，删/移目标不新增死链。`phase4` 里 16 处 `INDEX` 命中是通用词
  误报，精确引用只有本 design.md 的清单本身。
- `docs/libVersion/VERSION_COMPATIBILITY.md` 复核结论：100% Spring Boot
  3.2.8 / Spring Cloud 2023.0.6 时代版本记录；唯一仍属实的 Log4j2 2.23.1 /
  SLF4J 2.0.12 由 `pom.xml` 权威承载，无消化必要，可直接删。
- **实施风险**：① 删 20 篇后 `scripts/ci/docs_baseline.txt` SHALL 同步 STALE
  销项，否则 `check_docs.py#check_stale_baseline` 报 `STALE_BASELINE` 并令
  `check_all.py` 第 10 步 FAIL；② `phase4/4.2/INDEX.md` 删后该目录还剩 8 篇
  （属 60 篇需消化），批 2 逐篇消化 + 批 3 归位时处理，不阻断删除。

### 2.2 逐篇评估结论（2026-11-27，用户裁定启动，只增不改）

逐篇评估真源见同目录 `batch2-assessment.md`（60 篇逐篇表 + 处置依据）。
本轮只做评估，未执行消化 / 删除。

- 60 篇精确对上粗筛数；**全部 `cpp_lines=0`**（无 C++ 源码行号一手结论），
  与已保留的 `SSBattle.h接口分析.md` 性质不同。
- **全库可解析 markdown 链接指向候选 0 条、现行配置引用 0 条**；
  粗筛所称「phase4/4.3 有 36 处现行引用」是 `all-in-one` 等通用词误报
  （该篇实为对话记录，端口 70001、Spring Boot 形态）。
- 分类：**D 需消化 4 篇**（`login/` 3 篇 + `network/CPP_GUID_NETINFO_ROUTING_FLOW.md`），
  **K 可直接删 56 篇**，**L 进 legacy 0 篇**。
  4 篇的依据是 `servers/login|common|central/00-索引.md` 只登记路径、
  「待沉淀主题」全为 `[ ]`，且 `SUserNetInfo` 语义在现行体系仅 proto 一处。
- 56 篇依据：root / all-in-one 10 篇是废弃端口 8081–8085 的 Spring Boot 形态；
  phase2.3 / 3 / 4 共 40 篇是阶段报告、文件索引、进度统计、编译修复与早期
  Java 速查表（已重构失效）；robot 6 篇的协议要点已被现行 `docs/network/` 覆盖。
- 执行影响：消化 4 篇须按知识库「新建主文档 / details」约定；
  2.3 须更新 `servers/login|central|common|robot` 四个索引的「已有资料」表；
  删 56 篇后 `docs_baseline.txt` 须由 201 销到 145 条；归档历史文字一字不改。

## 文档沉淀声明

本 change 为纯工程化文档治理（信息架构、命名、生命周期、门禁），
不产生新的 C++ 语义移植结论；按 `.codebuddy/rules/移植文档沉淀规则.md`
第 4 节不适用按 server token 回写知识库，SHALL 在归档说明注明
「无 C++ 语义变更，不同步对应服务器知识库」。

## 2026-11-28 批 3 实施口径（用户裁定，只增不改）

批 3 前置审计实证 design 批 3 原文与批 0/1/2 落地后的现状存在矛盾，用户在
AskUserQuestion 中一次裁定三项口径，并要求「批 3 + 批 4 连续做完、中途不打断」：

- **归位方式 = 严格按 design 物理移动**（不采用「仅索引登记 + 原地保留」的
  导航层方案）。据此把 design 原文「现行 131 篇」精确化：该数字是批 0 前对
  当时 221 篇的统计，批 2 删 76 篇后现为 155 篇（baseline 145 + 受管 10）；
  实际归位范围 **42 篇**。
- **文件名统一 `NN-主题-子主题.md` + 全量补 front matter**：移动文件一律改名并
  注入 `status/owner/token/updated`（按各文件原行尾插入，不改正文一个字节）。
  保留专题子目录 `topics/network|thread|cacheAndDB|nacos|dev-workflow/` 以收敛
  顶层散目录而不丢子结构；沿用 `details/00-索引与写作约定.md` 的 NN 层级编号。
- **`SSBattle.h接口分析.md` 与 D4 四篇物理归位、原路径不留提示页**：前者归
  `cppToJava/servers/ss/`（819 行 C++ 接口字典，见上方复核结论），后者归
  `legacy/`（已消化的历史原始素材，`status: legacy` + 过期横幅 + allowlist 登记）。
  归档 `openspec/changes/archive/` 与 `SceneServerAnalysis/` 73 篇事实来源里的
  **历史文字引用按用户裁定接受失效、一字不改**（冻结原则）。
- **现行配置引用全量同步**：`CODEBUDDY.md` / `README.md` /
  `openspec/architecture-principles.md` / `openspec/specs/battle-thread-safety/spec.md` /
  `.codebuddy/rules/战斗内线程安全与零额外加锁规则.md` / `servers/*/00-索引.md`
  里指向专题文档的路径一律改到新位置；`docs/all-in-one/` 已删空的失效引用一并清理。
- **baseline 全量重写**：旧路径 42 条销项；原地保留未改动的 103 篇继续在快照内；
  新路径不进 baseline（靠 front matter + 索引登记 + NN-* 命名合规）。
- **风险登记（用户知情选择）**：`BATTLE_THREAD_OWNERSHIP_AUDIT.md` 改名后，
  73 篇事实来源里 10+ 处、归档 9 处指向旧路径的历史文字引用 SHALL 保留原文；
  现行规则 / 主 spec / 架构原则的引用已同步到新路径。门禁 `check_docs.py` 不把
  归档与 baseline 内未改动文档计入死链，故 `check_all.py` 第 10 步仍 SHALL 0 违规。

归位映射（42 篇）由临时脚本 `.batch3_exec.py` 的 `MAPPING` 表驱动，dry-run 实证：
42 篇全部存在、目标无冲突、**内部 markdown 链接 0 条**（改名不产生文档内死链），
行尾 CRLF 38 篇 / LF 4 篇 / 混合 0 篇，全部无 front matter。

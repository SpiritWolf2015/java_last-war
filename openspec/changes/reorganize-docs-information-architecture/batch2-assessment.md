---
status: current
owner: lastwar-docs
token: all
updated: 2026-11-27
---

# 批 2 / 2.2 逐篇评估结论（60 篇）

本文件是 `tasks.md#2.2` 的逐篇评估真源，供用户拍板后执行消化 / 删除。
评估全程只读，未改动任何被评估文档；归档 `openspec/changes/archive/` 0 改动。

## 评估方法

不按 design.md 的引用计数粗筛，逐篇查四个维度：

1. **内容性质**：标题结构、C++ 源码行号 / 符号密度、过期形态标记。
2. **全库引用**：完整路径文本 + 可解析 markdown 链接，区分现行配置 / docs 内 /
   归档 / baseline 快照，排除通用词误报。
3. **现行权威覆盖度**：`CODEBUDDY.md`、`README.md`、`docs/README.md`、
   `docs/network/`（含 `protocol/`、`deserializerAndRouter/`）、`docs/thread/`、
   `docs/cacheAndDB/`、`docs/cppToJava/servers/`、
   `battle/SceneServerAnalysis/` 73 篇、`common/src/main/proto/`。
4. **知识库消化状态**：`servers/*/00-索引.md` 的「待沉淀主题」是否仍为 `[ ]`。

## 关键实证

- 60 篇精确对上 design 粗筛数：root 7 / all-in-one 3 / cppToJava 50
  （login 3 + network 1 + phase2.3 4 + phase3 11 + phase4 25 + robot 6）。
- **全部 60 篇 `cpp_lines=0`**（无 `.cpp:N` 行号一手结论）。与批 2 保留的
  `cpp/cppSrc/SSBattle.h接口分析.md`（124 处行号、37 符号）性质完全不同。
- **全库可解析 markdown 链接指向候选 = 0 条**；**无任何现行配置引用**这 60 篇。
  design 粗筛所称「phase4/4.3 有 36 处现行引用」是 `all-in-one` 等通用词误报
  （`phase4/4.3/all-in-one.md` 实为对话记录，端口写 70001、Spring Boot 形态）。
- 真实登记只有 `servers/login|central|common|robot/00-索引.md` 的
  「已有资料（不搬迁）」表，共 10 篇（login 3 + network 1 + robot 6），是路径文字。
- `SUserNetInfo` 在现行文档 / proto 中仅 `common/src/main/proto/CSToSS.proto` 一处；
  `CPP_GUID_NETINFO_ROUTING_FLOW.md` 的「身份/连接解耦、CS 权威、SS 双快表、重连」
  语义未被知识库覆盖。
- root / all-in-one 10 篇的端口是已废弃的 8081–8085（`DEPLOYMENT.md` 实测），
  现行 31001/40001/50001/60001/7001 由 `CODEBUDDY.md` + `ServerConfig.xml` 承载。
- `PHASE3_DETAILED_PLAN.md` 的 20 个 C++ 符号只是类名清单（`CSSBuild`、`SSAI_Hero`…），
  无调用链 / 行号；`BATTLE_SYSTEM_QUICK_REFERENCE.md` 的速查表是已失效的早期 Java
  示例（`BattleInfo.setBattleId`、`battleService.getBattleInfo`）。

## 分类汇总

| 类 | 篇数 | 处置 |
|---|---|---|
| **D 需消化** | **4** | 把稳定结论新建到 `servers/<token>/` 主文档或 details，再删原报告 |
| **K 可直接删** | **56** | 无独特价值；现行文档已覆盖或纯一次性报告 |
| **L 进 legacy** | **0** | 按用户裁定「只留有维护价值的文档」，本批无适用项 |

## D 类：4 篇需消化

| 文件 | 行数 | 独特结论 | 目标落点 |
|---|---|---|---|
| `docs/cppToJava/login/CENTRAL_SERVER_LOGIN_ANALYSIS.md` | 100 | LS/GS/CS 登录注册职责归属、完整消息链路、对 Java 移植的指导 | `servers/login/` details；CS 侧职责归 `servers/central/` |
| `docs/cppToJava/login/登录协议改造移植总结.md` | 41 | `AskLogin 40961`、`NotifyLoginResult 512`、`NotifyServerBSAddr 513`、`uin/sessionid/platform` 字段 | `servers/login/` details |
| `docs/cppToJava/login/登录流程对比分析.md` | 33 | Java 与 C++ 登录流程逐项对比结论、AuthService 现状 | `servers/login/` details |
| `docs/cppToJava/network/CPP_GUID_NETINFO_ROUTING_FLOW.md` | 140 | `guid` 稳定标识与 `SUserNetInfo(gsid,gcnid)` 解耦、CS 权威写入、SS 双快表、重连 / 顶号语义、Java 落地清单 | `servers/common/` 主文档（跨服路由）；CS 侧归 `servers/central/` |

依据：`servers/login/00-索引.md` 明确写「这三篇是分析 / 总结 / 对比类实施报告，
留原地。后续若要把其中稳定结论升级为可复用知识库，SHALL 在本目录**新建**主文档或
details，不改写原报告」，且其「待沉淀主题」4 条全为 `[ ]`；
`servers/common/00-索引.md` 与 `servers/central/00-索引.md` 同样只登记路径、
待沉淀主题全为 `[ ]`。消化动作 SHALL 按该约定**新建**文档，不改写原报告。

## 逐篇评估表（60 篇）

> 处置列：`D` = 需消化后删（详见上表）；`K` = 可直接删。
> 「依据」为逐篇内容性质 + 引用 + 覆盖度的浓缩结论。

### docs/ 根 7 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `ARCHITECTURE_OVERVIEW.md` | 468 | Spring Boot 时代分层架构 / 缓存策略，文首 2026-11-25 现状说明；现行 CODEBUDDY.md 已覆盖运行时拓扑与线程模型 | K |
| `DEPLOYMENT.md` | 185 | 端口表实测为废弃的 8081–8085 + docker-compose 旧形态 | K |
| `FINAL_PROJECT_STATUS.md` | 114 | 一次性状态报告，7 处过期标记 | K |
| `FUNCTIONALITY_ANALYSIS.md` | 179 | 一次性功能完整性评估与修复建议 | K |
| `PROJECT_ANALYSIS_SUMMARY.md` | 167 | 项目分析摘要，零现行引用 | K |
| `PROJECT_REORGANIZATION_SUMMARY.md` | 118 | 重组总结，12 处过期标记（旧目录结构） | K |
| `QUICK_START_GUIDE.md` | 439 | MySQL 初始化 + Spring Profile 快速启动，16 处过期标记 | K |

### docs/all-in-one/ 3 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `ALL_IN_ONE_IMPLEMENTATION_GUIDE.md` | 317 | `application*.yml` / Spring 形态实现指南；现行 `scripts/lastwar.py` + XML 配置权威 | K |
| `IMPLEMENTATION_SUMMARY.md` | 218 | 实现总结，9 处过期标记 | K |
| `QUICK_START.md` | 136 | `spring.profiles.active=dev-all-in-one` 快速开始；docs 内 17 处提及均为路径文字、0 可解析链接 | K |

### docs/cppToJava/login/ 3 篇（D）与 network/ 1 篇（D）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `login/CENTRAL_SERVER_LOGIN_ANALYSIS.md` | 100 | C++ 登录注册职责归属与消息链；`servers/login`、`servers/central` 已登记、待沉淀主题未消化 | D |
| `login/登录协议改造移植总结.md` | 41 | 协议 ID / 字段表；`servers/login` 已登记 | D |
| `login/登录流程对比分析.md` | 33 | C++/Java 登录流程对比结论；`servers/login` 已登记 | D |
| `network/CPP_GUID_NETINFO_ROUTING_FLOW.md` | 140 | `SUserNetInfo` 语义全库仅此一篇 + proto 定义；`servers/common`、`servers/central` 已登记 | D |

### docs/cppToJava/phase2.3/ 4 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `BATTLE_SYSTEM_QUICK_REFERENCE.md` | 436 | 早期 Java 类 / API 速查表，代码已重构失效 | K |
| `IMPLEMENTATION_STATUS.md` | 581 | 阶段实现状态与代码统计 | K |
| `PHASE2_3_BATTLE_SUMMARY.md` | 535 | 阶段总结、API 端点、数据模型（早期形态） | K |
| `PHASE_2_3_DELIVERY_REPORT.md` | 536 | 交付报告，9 处过期标记 | K |

### docs/cppToJava/phase3/ 11 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `3.2/FILES_INDEX.md` | 514 | 阶段文件索引 | K |
| `3.2/PHASE3_COMPLETE_SUMMARY.md` | 607 | 阶段完整总结 + 类名映射清单 | K |
| `3.2/PHASE3_STAGE2_PROGRESS.md` | 545 | 阶段进度报告 | K |
| `3.3/PHASE3_STAGE3_PROGRESS.md` | 459 | 阶段进度报告 | K |
| `3.4/PHASE3_STAGE4_PROGRESS.md` | 446 | 阶段进度报告 | K |
| `PHASE3_BATTLE_IMPLEMENTATION_REPORT.md` | 723 | 阶段实现报告，早期 API / 数据库集成准备 | K |
| `PHASE3_DETAILED_PLAN.md` | 768 | 详细实现计划；20 个 C++ 符号仅类名清单、无行号 / 调用链 | K |
| `PHASE3_IMPLEMENTATION_PROGRESS.md` | 448 | 实现进度报告 | K |
| `PHASE3_QUICK_START.md` | 481 | 快速开始（早期 API） | K |
| `PHASE3_SESSION_SUMMARY.md` | 498 | 开发会话总结 | K |
| `README_PHASE3.md` | 416 | 阶段文档导航 | K |

### docs/cppToJava/phase4/ 25 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `4.1/4.1-2/PHASE41_COMPLETION_REPORT.md` | 497 | 单元测试框架完成报告 | K |
| `4.1/4.1-2/PHASE41_FINAL_SUMMARY.md` | 630 | 单元测试最终总结 | K |
| `4.1/4.1-2/TEST_STATISTICS.md` | 508 | 测试统计快照（已过时） | K |
| `4.1/4.1-2/fixBuild01/COMPILATION_FIX_REPORT.md` | 145 | 编译修复记录 | K |
| `4.1/4.1-2/fixBuild02/COMPILATION_FIXES_PHASE2.md` | 379 | 编译修复记录 | K |
| `4.1/PHASE41_LAUNCH_SUMMARY.md` | 518 | 阶段启动总结 | K |
| `4.1/PHASE4_STAGE1_PROGRESS.md` | 486 | 阶段进度报告 | K |
| `4.1/UNIT_TEST_QUICKSTART.md` | 433 | 测试快速启动（早期命令） | K |
| `4.2/BENCHMARK_EXECUTION_GUIDE.md` | 464 | 基准测试执行指南（JMH 早期形态） | K |
| `4.2/COMPILATION_FIX_REPORT.md` | 140 | 编译修复记录 | K |
| `4.2/DELIVERABLES.md` | 486 | 交付物清单 | K |
| `4.2/PHASE42_EXECUTION_SUMMARY.md` | 537 | 阶段执行总结 | K |
| `4.2/PHASE42_LAUNCH_SUMMARY.md` | 412 | 阶段启动总结 | K |
| `4.2/QUICK_REFERENCE.md` | 415 | 快速参考卡片 | K |
| `4.2/README_PHASE42.md` | 397 | 阶段文档导航 | K |
| `4.2/TEST_EXECUTION_FIX_REPORT.md` | 301 | 测试执行修复记录 | K |
| `4.3/PERFORMANCE_OPTIMIZATION.md` | 222 | 性能优化指南（Spring / JPA 时代） | K |
| `4.3/all-in-one.md` | 192 | **对话记录**，端口 70001、Spring Boot 形态、`application.yml`；无文档价值 | K |
| `EXECUTION_SUMMARY.md` | 449 | 阶段执行摘要 | K |
| `FILES_INDEX.md` | 530 | 阶段文件索引 | K |
| `PHASE4_DETAILED_PLAN.md` | 586 | 详细实施计划 | K |
| `PHASE4_IMPLEMENTATION_CHECKLIST.md` | 799 | 实施检查清单 | K |
| `PHASE4_OVERVIEW.md` | 513 | 阶段概览 | K |
| `PHASE4_QUICK_START.md` | 394 | 快速启动指南 | K |
| `README_PHASE4.md` | 457 | 阶段文档导航 | K |

### docs/cppToJava/robot/ 6 篇（K）

| 文件 | 行数 | 性质 / 依据 | 处置 |
|---|---|---|---|
| `ROBOT_FILES_INDEX.md` | 279 | 文件索引 | K |
| `ROBOT_IMPLEMENTATION_SUMMARY.md` | 384 | 迁移总结 | K |
| `ROBOT_MIGRATION_COMPLETE.md` | 438 | 迁移完成总结 | K |
| `ROBOT_MODULE_CHECKLIST.md` | 360 | 交付清单 | K |
| `Robot客户端协议迁移完成总结.md` | 28 | 任务完成总结（1 个标题） | K |
| `Robot客户端协议迁移规划.md` | 33 | 协议规划；所列消息 ID（`NotifyHeroList` 等）在现行 `docs/network/` 与 proto 中已覆盖 3–4 处，状态机已按 CODEBUDDY.md 走完整链路 | K |

## 执行影响（供下一子批实施时对照）

1. **消化 4 篇**：按 `servers/login|common|central/00-索引.md` 的「新建主文档或
   details」约定产出，并在对应索引登记；SHALL NOT 改写原报告。
2. **2.3 引用更新**：`servers/login/00-索引.md`（3 条）、
   `servers/central/00-索引.md`（2 条）、`servers/common/00-索引.md`（1 条）、
   `servers/robot/00-索引.md`（6 条）的「已有资料（不搬迁）」表 SHALL 同步删除
   已删文档的路径文字；其余现行配置无引用、无需改动。
3. **归档冻结**：root 7 + all-in-one 3 共 10 篇在归档 change 里有历史文字引用
   （`2026-11-16-scene-global-actor-and-di-migration`、
   `2026-11-22-remove-spring-boot`、`2026-11-25-remove-integration-test-module-and-refresh-docs`），
   SHALL 一字不改；归档引用不计入 `check_docs.py` 死链判据。
4. **baseline 销项**：删 56 篇后 `scripts/ci/docs_baseline.txt` SHALL 从 201 条
   销到 145 条，否则 `check_stale_baseline` 报 STALE。
5. **legacy**：本批 L 类 0 篇，`2.5` 无适用项，SHALL 在归档说明注明理由。

## 实施结果（2026-11-27，只增不改）

用户裁定「按结论全做」，选项口径为「消化 4 篇 + 更新四个索引 + `git rm` 56 篇 +
baseline 销到 145 条」。实施按该口径执行：

- **消化 4 篇**：新建
  `servers/login/details/01-登录链路-LS-GS-CS职责归属与消息ID.md`（合并 login 3 篇）与
  `servers/common/details/01-跨服路由-guid与SUserNetInfo解耦.md`（network 1 篇），
  均带 front matter、【待确认】段与现行 Java 落点说明；按
  `servers/login/00-索引.md` 约定**新建**、未改写原报告。
- **D4 原报告保留**：选项只授权 `git rm` 56 篇 / baseline 145 条，故 4 篇原报告
  **留原地作为原始素材**（与本文件「分类汇总」里 D 类「再删原报告」的建议不同，
  以用户最新裁定为准）。`servers/login|central|common/00-索引.md` 的措辞已同步为
  「已消化，原报告留原地」，SHALL NOT 出现「已删除」的不实描述。
- **2.3 引用更新**：`servers/login|central|common|robot/00-索引.md` 四个索引的
  「已有资料」表已改为新文档登记 / 已清理说明，并同步补齐 front matter。
- **删除 56 篇 K 类**：`docs/` 根 7 + `all-in-one/` 3 + `phase2.3/` 4 +
  `phase3/` 11 + `phase4/` 25 + `robot/` 6；`docs_baseline.txt` **201 → 145**。
- **L 类 0 篇**：`docs/legacy/` 未新增文件，冻结仍由 `check_docs.py` 强制。
- 归档 `openspec/changes/archive/` 一字不改。

## 批 3 实施结果（2026-11-28，只增不改）

用户批 3 裁定「严格按 design 物理移动」，D4 四篇原始报告按 Q2 裁定
**物理归位 `docs/legacy/`**（01~04 篇，`status: legacy` + 过期横幅 +
`docs_legacy_allowlist.txt` 登记），原路径不留提示页——与上文 2.2
「D4 原报告留原地」的实施结果不同，**以用户最新裁定为准**。
四个索引里「已消化，原报告留原地」的措辞已同步为「已按批 3 归位 `docs/legacy/`」。
顶层 5 个专题目录 37 篇归位 `docs/topics/`，`SSBattle.h接口分析.md` 归位
`cppToJava/servers/ss/`；`docs_baseline.txt` **145 → 103**（销 42 条归位旧路径）。
归档 `openspec/changes/archive/` 与 `SceneServerAnalysis/` 73 篇事实来源的
历史文字引用一字不改。

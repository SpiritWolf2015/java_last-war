# Tasks：reorganize-docs-information-architecture（实施阶段）

用户 2026-11-27 裁定：批 1 走「入口页 + 提示页」；批 2 移 `docs/legacy/` 且
消化后删除无维护价值文档；分类接受 5 类；SHALL 开 change 承载并挂
`check_all.py` / `openspec/config.yaml` 强制点。每批独立验证、独立本地 commit
（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

2026-11-27 本轮范围裁定：只做批 0 立规矩；21 篇删除清单暂不确认，
AI SHALL NOT 凭引用计数自行删除。

## 0. 立规矩（批 0）

- [x] 0.1 新增 `docs/README.md` 唯一总入口：5 类骨架 + `current/legacy/deprecated`
  三态图例 + 各类索引链接；同步新建 5 类目录与各自 `00-索引.md` 骨架。
- [x] 0.2 定 front matter 规范（`status` / `owner` / `token` / `updated`），
  新写或改到的文件必填，存量渐进；写进 `docs/README.md`。实测存量 221 篇零
  front matter，故按 `docs_baseline.txt` 快照 + ratchet 增量口径。
- [x] 0.3 新增 `scripts/ci/check_docs.py`（跨平台 Python，独立文件）：
  索引登记 / 死链 / 命名 / `legacy/` 冻结 / front matter 五项检查；存量 16 条
  死链按 baseline 显式登记，改动即受检，删除即 STALE 销项。
- [x] 0.4 接入 `scripts/ci/check_all.py` 为第 10 步（9 步扩为 10 步，标签全量同步）；
  `openspec/config.yaml` 的 context 与 rules 注入文档约束
  （`docs-information-architecture`）。
- [x] 0.5 补 `check_docs.py` 的自测（迷你 docs 树 fixture）：新增未登记索引、
  死链、legacy 新增、front matter 缺失四类违规 SHALL 被拦下；实测 7 个 CASE
  （另含 BASELINE_GREEN / RESTORED_GREEN / WIRING_INJECTIONS）。
- [x] 0.6 联动订正：`check_all.py` 扩为 10 步后，同步更新
  `openspec/specs/di-contract-coverage/spec.md` 的 S1 scenario 与
  `DiContractCoverageContractTest.scenarioS1_gateIsWiredIntoCheckAll`（并新增
  第 10 步常驻断言，使「删第 10 步」能被第 9 步契约测试拦下）；
  归档 `openspec/changes/archive/` 的历史证据一字不改。

### Scenario → 命名验收项/测试映射

| Scenario | 命名验收项 | 门禁 |
|---|---|---|
| S1 总入口与 ss 单一入口 | 0.1 / 1.1 / 1.2 / 1.5 / 3.2 | `check_docs.py#checkLayout` + `check_docs.py#check_ss_navigation` + 自测 `SS_NAVIGATION_*` |
| S2 front matter 与索引登记 | 0.2 / 0.3 | `check_docs.py#frontmatterAndIndex` |
| S3 legacy 冻结与死链 | 0.3 / 2.3 | `check_docs.py#legacyFreezeAndLinks` |
| S4 真红拒绝门禁回退 | 0.4 / 0.5 / 4.2 | `check_docs.py --self-test` wiring CASE + `DiContractCoverageContractTest.scenarioS1_gateIsWiredIntoCheckAll` |

## 1. 双轨收敛（批 1：入口页 + 提示页）

- [x] 1.1 新增 `docs/cppToJava/servers/ss/00-索引.md` 单一入口页，指向
  `battle/SceneServerAnalysis/`（实测 9 篇主文档 + **64 篇** details + `08` 对照表
  = 73 篇），并订正 servers 总索引里过时的「61 篇」。
- [x] 1.2 在 `SceneServerAnalysis/` 加 `MIGRATION.md` 迁移提示页，说明
  「单一事实来源不变、导航入口归 servers/」。
- [x] 1.3 同步现行配置：实证**路径本身无需改动**（不物理搬迁），改的是条款措辞
  与入口页登记。已同步 `移植文档沉淀规则.md`（token 表 + 归档引用订正段 + Why 注记）、
  `servers/00-服务器知识库索引与写作约定.md`（token 表 / 边界说明 1 / 理由段 /
  执行点表 / 新增「归档引用与结构演进」节）、`doc-syncer.md`、两个
  `scene-server-*` SKILL.md、`search_cpp_server.py`、`CODEBUDDY.md`、`README.md`、
  `openspec/config.yaml`、`cppToJava/00-索引.md`、`docs/README.md`，共 12 个文件。
- [x] 1.4 规则层订正：「归档历史引用 SHALL NOT 作为结构演进的阻断理由」；
  归档 `openspec/changes/archive/` SHALL 一字不改——实测归档命中
  **234 行 / 153 文件**，与批 0 基线完全一致，`git status` 归档目录 0 改动。
- [x] 1.5 补 S1 语义锁：`check_docs.py` 新增 `check_ss_navigation()`（入口页 /
  提示页存在 + 入口页链接原地两级索引），自测加 `SS_NAVIGATION_OK` 与
  `SS_NAVIGATION_MISSING` 两 CASE；真红移走 `servers/ss/00-索引.md` 后
  `SS_ENTRY_MISSING` FAIL、恢复后 GREEN。

## 2. 历史消化与删除（批 2，用户裁定：该删就删）

- [x] 2.1 **用户确认删除清单：20 篇删 + 1 篇保留**（2026-11-27 复核裁定，
  详见 design.md【待确认】复核结论）。原 21 篇清单中
  `cpp/cppSrc/SSBattle.h接口分析.md` 经实证为 C++ `SSBattle.h` 完整接口字典，
  **SHALL 移出删除清单**；`libVersion/VERSION_COMPATIBILITY.md` 复核为
  Spring Boot 时代版本记录、可删。2 篇重点复核均已有结论。
- [x] 2.2 逐篇复核 60 篇「有引用」历史文档，把有独特价值的内容
  （现行架构/端口/线程模型/启动时序/协议要点/C++ 语义结论）消化进
  `architecture/` / `runbooks/` / `topics/` / `cppToJava/servers/<token>/`。
  **2026-11-27 完成**：逐篇评估（60 篇，结论见 `batch2-assessment.md`）+ 按用户
  裁定「按结论全做」消化 D 类 4 篇——新建
  `servers/login/details/01-登录链路-LS-GS-CS职责归属与消息ID.md` 与
  `servers/common/details/01-跨服路由-guid与SUserNetInfo解耦.md` 两个知识库文档
  （含 front matter、【待确认】段与现行 Java 落点说明），按索引约定**新建**、
  未改写原报告。4 篇原报告按选项口径**留原地作为原始素材**。
- [x] 2.3 更新所有指向被消化文档的引用（现行配置 + `docs/` 内交叉引用），
  SHALL NOT 留死链；归档引用保持原样。
  **2026-11-27 完成**：`servers/login|central|common|robot/00-索引.md` 四个索引的
  「已有资料」表已改为新文档登记 / 已清理说明，并同步补齐 front matter；
  实证现行配置对 60 篇的引用为 0、可解析 markdown 链接为 0 条，归档历史文字一字不改。
- [x] 2.4 `git rm` **20 篇**无维护价值文档（design.md 21 篇表扣除
  `SSBattle.h接口分析.md`），SHALL NOT 移进 `legacy/`；
  `SSBattle.h接口分析.md` SHALL 原地保留并留待批 3 归位。
- [x] 2.5 剩余有维护价值的历史文档移入 `docs/legacy/`，统一 front matter
  `status: legacy` + 过期横幅，SHALL NOT 作为设计依据。
  **2026-11-27 无适用项**：逐篇评估结论 L 类 0 篇，`docs/legacy/` 未新增文件；
  按用户裁定「只留有维护价值的文档」，SHALL 在归档说明注明理由。
- [x] 2.6 `legacy/` 冻结由 `check_docs.py` 强制（批 0 已实现 `check_legacy`
  + `docs_legacy_allowlist.txt` + 自测 `LEGACY_ADDED` CASE，本轮实证在册）。
- [x] 2.7 同步 `scripts/ci/docs_baseline.txt` 的 **STALE 销项**：删除 20 篇后
  快照里对应条目 SHALL 一并移除，否则 `check_docs.py#check_stale_baseline`
  报 `STALE_BASELINE` 并令 `check_all.py` 第 10 步 FAIL（批 0 门禁在册）；
  销项后 `python scripts/ci/check_docs.py` SHALL 仍 `violations=0`。
  实测 `baseline=221 → 201`（销 20 条），纯 LF / UTF-8 无 BOM 保持不变。
- [x] 2.8 联动修复批 0 门禁缺陷：`git diff` 会把**已删除**的 .md 收进变更集，
  `check_naming` 未像 `check_managed` 那样跳过不存在的文件，导致 20 个删除项
  全被误报 `NAMING`。修法为 `scan()` 的 subject 增加 `is_file()` 过滤，
  并补自测 `DELETED_FILE_NO_NAMING` CASE（9 → 10 CASE）；真红去掉过滤后
  `VIOLATION NAMING` 1 条 / exit 1，字节级恢复后 0 违规。
- [x] 2.9 完成 2.2 的**逐篇评估**并落盘 `batch2-assessment.md`（60 篇逐篇表 +
  处置依据）：实证 60 篇全部 `cpp_lines=0`、全库可解析 markdown 链接指向候选
  0 条、现行配置引用 0 条；结论 **D 需消化 4 篇 / K 可直接删 56 篇 /
  L 进 legacy 0 篇**。评估全程只读，归档 0 改动，未删除 / 未移动任何文档。
- [x] 2.10 按用户「按结论全做」裁定执行 K 类删除：**`git rm` 56 篇**
  （root 7 / all-in-one 3 / phase2.3 4 / phase3 11 / phase4 25 / robot 6），
  `scripts/ci/docs_baseline.txt` **201 → 145**（销 56 条），纯 LF / UTF-8 无 BOM 不变；
  删除前实证 56 篇全在快照内、非归档现行引用 0 条、归档 0 改动。

## 3. 分类归位（批 3：5 类）

口径见 `design.md`「2026-11-28 批 3 实施口径（用户裁定）」：用户选
「严格按 design 物理移动 + 特殊文档物理归位不留提示 + 批 3 批 4 连续做完」。

- [x] 3.1 现行 131 篇按 `architecture/` / `runbooks/` / `topics/` /
  `cppToJava/` / `legacy/` 归位；多数只移动不改内容。
  **2026-11-28 完成**：design 的 131 篇是批 0 前对当时 221 篇的统计，
  批 2 删 76 篇后现 155 篇；实际归位 **42 篇**——顶层 5 专题目录 37 篇 →
  `topics/`、`SSBattle.h接口分析.md` → `cppToJava/servers/ss/`、
  D4 4 篇 → `legacy/`。`SceneServerAnalysis/` 73 篇 + details + servers
  索引原地保留（已在目标类 `cppToJava/` 内，符合批 1 裁定）。8 个顶层散目录
  清空，docs md 总数仍 155（移动不增删）。
- [x] 3.2 单文件目录（`cpp/cppSrc`、`fileEncode`、`libVersion`、`logger`、
  `nacos` 等）全部收进 `topics/`；文件名统一 `NN-主题-子主题.md`
  （沿用 `details/00-索引与写作约定.md` 的层级编号，SHALL NOT 另发明）。
  **2026-11-28 完成**：37 篇专题文档统一 `NN-主题-子主题.md` 命名并全量补齐
  front matter（CRLF 38 / LF 4，按各文件原行尾插入、正文零改动）；
  `fileEncode` / `libVersion` / `logger` 在批 2 已删。dry-run 实证 42 篇内部
  markdown 链接 0 条，改名未产生文档内死链。现行规则 / 主 spec / 架构原则 /
  测试 / 脚本 / 各索引的路径引用 32 处全量同步（含 `ConfigSingleSourceTest.java`
  的 `EFFECTIVE_SOURCES`）；归档与 73 篇事实来源的历史文字引用按用户裁定
  接受失效、一字不改。
- [x] 3.3 每类建 `00-索引.md`，`docs/README.md` 汇总全部索引。
  **2026-11-28 完成**：`topics/00-索引.md` 登记 37 篇、`legacy/00-索引.md`
  登记 4 篇、`servers/ss/00-索引.md` 登记接口字典；`docs/README.md` 汇总 5 类
  索引并补批 3 归位说明；`architecture/00-索引.md` 补 topics 交叉链接；
  `servers/00-服务器知识库索引与写作约定.md` 与 `batch2-assessment.md`
  追加批 3 订正注记（只增不改）。`docs_baseline.txt` **145 → 103**（销 42 条
  归位旧路径），`docs_legacy_allowlist.txt` **1 → 5**（登记 4 篇 legacy）。

## 4. 全量回归与真红（批 4）

- [x] 4.1 `python scripts/ci/check_all.py`（10 步）+ `openspec validate --changes`
  / `--specs` + `git diff --check` + 死链检查 0 违规 + legacy 冻结 0 新增。
  详见下方「批 3 + 批 4 验证证据」。
- [x] 4.2 真红：① 四个文档破坏点（移走 topics 索引 / README 造死链 /
  legacy 新增未登记 / 去掉归位文件 front matter）各自 `exit=1`，恢复后
  `RESTORED_GREEN OK`（5 CASE 全过）；② 三个门禁回退破坏点（删
  `config.yaml` 文档 rules / 改 `check_all.py` 第 10 步标签 / 改空
  `check_docs.py#check_legacy` 判据）各自 `exit=1`，恢复后自测 + 契约测试 +
  全量扫描 GREEN（4 CASE 全过）。
- [x] 4.3 逐批本地 commit（不 push），tasks 勾选并写入验证证据与 commit hash。

## 5. 【待确认】

- [x] 5.1 删除清单最终确认（2026-11-27 用户裁定 **20 删 + 1 保留**）：
  `SSBattle.h接口分析.md` 移出清单保留，2 篇重点复核均已有实证结论，
  详见 design.md【待确认】。AI SHALL NOT 凭引用计数自行删除。
- [x] 5.2 无 C++ 语义变更，归档说明注明「不同步对应服务器知识库」。
  本 change 全程为文档信息架构治理（移动 / 改名 / front matter / 索引 / 门禁 /
  引用同步），未产生新的 C++ 语义移植结论；按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用按 server token 回写，
  SHALL 在归档说明写明该理由（见 `design.md`「文档沉淀声明」）。

## 验证步骤

```bash
python scripts/ci/check_docs.py
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 批 0 验证证据（2026-11-27，基线 commit `514fd1f0` + 本批改动工作树）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python scripts/ci/check_docs.py --generate-baseline` | 0 | `generated=221`（存量快照） |
| `python scripts/ci/check_docs.py --self-test` | 0 | `cases=7 failed=0` |
| `python scripts/ci/check_docs.py` | 0 | `baseline=221 legacy_allowed=1 violations=0` |
| `mvn -q -pl common -Dtest=DiContractCoverageContractTest test` | 0 | 定向契约测试通过 |
| `python scripts/ci/check_all.py` | 0 | 10 步 `ALL CHECKS PASSED` |
| `openspec validate --changes` | 0 | 4 passed / 0 failed |
| `openspec validate --specs` | 0 | 134 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误 |

真红实证（S4）：两处注入点落地**之前**跑 `--self-test`，
`WIRING_INJECTIONS` FAIL（`WIRING_CHECK_ALL_MISSING` + `WIRING_CONFIG_MISSING`），
6 个文档 CASE 全 OK；落地 `check_all.py` 第 10 步与 `config.yaml` 注入后
7 CASE 全 OK。另：`check_all.py` 由 9 步扩为 10 步时，
`DiContractCoverageContractTest.scenarioS1_gateIsWiredIntoCheckAll` 实测 FAIL
（`gate must be step 4 of 9`），订正后定向测试 GREEN——证明步骤编号语义锁生效。

## 批 1 验证证据（2026-11-27，基线 commit `b82de8bf` + 本批改动工作树）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python scripts/ci/check_docs.py --self-test` | 0 | `cases=9 failed=0`（批 0 的 7 CASE + S1 两 CASE） |
| `python scripts/ci/check_docs.py` | 0 | `baseline=221 legacy_allowed=1 violations=0` |
| `python scripts/ci/check_all.py` | 0 | 10 步 `ALL CHECKS PASSED` |
| `openspec validate --changes` | 0 | 4 passed / 0 failed |
| `openspec validate --specs` | 0 | 134 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误 |

真红实证（S1）：临时移走 `docs/cppToJava/servers/ss/00-索引.md` 后
`--self-test` 报 `SS_NAVIGATION_OK FAIL` + `SS_ENTRY_MISSING`（exit 1），
恢复后 9 CASE 全 OK（exit 0），无残留临时文件。

边界实证：

- 归档 `openspec/changes/archive/`：`git status` 0 改动，`SceneServerAnalysis`
  命中仍是 234 行 / 153 文件，与批 0 基线一致。
- `SceneServerAnalysis/` 73 篇原地文件：`git status` 仅新增 `MIGRATION.md`，
  其余零改动；`docs_baseline.txt` 无需销项（无删除、无移动）。
- 纯 CRLF 文件（两个 SKILL.md、`README.md`）改动后仍为纯 CRLF；
  纯 LF 文件仍为纯 LF。
- 残留「不搬进 / 61 篇 / 既有，原地保留」扫描：仅 2 处，均在新写的入口页与
  提示页中作为**被实证推翻的历史陈述**引用，非现行条款。

路径实证结论：design.md 批 1 估计「同步约 34 行硬编码路径」，按用户裁定的
「入口页 + 提示页」方案落地时**路径本身保持不变**（73 篇不物理搬迁），
实际改的是阻断性条款措辞与入口页登记，涉及 12 个现行配置文件；
归档 234 行历史文字一字不改。

## 批 2 验证证据（2026-11-27，基线 commit `f51251ce` + 本批改动工作树）

本轮子批范围：执行用户已确认的 **20 篇删除 + 2.7 销项**；
`2.2`（60 篇逐篇消化）与 `2.5`（legacy 迁入）在 design.md 明确列为
【待确认】「逐篇价值判定需人工过目，SHALL NOT 仅凭引用计数删除」，
按拆子批节奏留下一子批，本轮保持未勾选。

删除前实证：

- 21 篇候选全部存在；20 篇全在 `docs_baseline.txt`，保留篇
  `cpp/cppSrc/SSBattle.h接口分析.md` 也在快照内。
- **非归档现行引用 0 条**（按完整路径文本扫描全库，排除本 change 产物、
  baseline 快照与归档）；归档命中 1 条按冻结原则一字不改。
- 全库已解析 markdown 链接指向候选 0 条（上一轮复核结论）。

执行结果：

- `git rm` 20 篇，`SSBattle.h接口分析.md` 原地保留、留待批 3 归位。
- `docs_baseline.txt` 销项 20 条：`221 → 201`，纯 LF / UTF-8 无 BOM 不变。
- 归档 `openspec/changes/archive/` 0 改动。

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python scripts/ci/check_docs.py --self-test` | 0 | `cases=10 failed=0` |
| `python scripts/ci/check_docs.py` | 0 | `baseline=201 legacy_allowed=1 violations=0` |
| `python scripts/ci/check_all.py` | 0 | 10 步 `ALL CHECKS PASSED` |
| `openspec validate --changes` | 0 | 4 passed / 0 failed |
| `openspec validate --specs` | 0 | 134 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误 |

真红实证（2.8）：把 `scan()` 的 `is_file()` 过滤临时去掉后，
`--changed docs/fileEncode/FILE_ENCODING.md` 报 `VIOLATION NAMING` 1 条 /
`violations=1` / exit 1；字节级恢复后 10 CASE 全 OK、0 违规。

## 批 2 / 2.2 逐篇评估证据（2026-11-27，基线 commit `420f61ef` + 本子批改动工作树）

评估方法：不按引用计数粗筛，逐篇查内容性质、全库引用（完整路径 +
可解析链接）、现行权威覆盖度、`servers/*/00-索引.md` 消化状态。
评估真源：`batch2-assessment.md`（60 篇逐篇表 + 处置依据）。

关键实证：

- 候选精确 **60 篇**（root 7 / all-in-one 3 / cppToJava 50）；全部 `cpp_lines=0`。
- 全库可解析 markdown 链接指向候选 **0 条**；**无任何现行配置引用**这 60 篇。
  粗筛所称「phase4/4.3 有 36 处现行引用」是 `all-in-one` 等通用词误报。
- `SUserNetInfo` 在现行体系仅 `common/src/main/proto/CSToSS.proto` 一处。
- root / all-in-one 端口为废弃的 8081–8085；`phase4/4.3/all-in-one.md`
  是对话记录（端口 70001、Spring Boot 形态）。
- `servers/login|central|common|robot/00-索引.md` 共登记 10 篇路径文字，
  待沉淀主题全为 `[ ]`，结论尚未消化。

结论：**D 需消化 4 篇**（`login/` 3 篇 + `network/CPP_GUID_NETINFO_ROUTING_FLOW.md`）、
**K 可直接删 56 篇**、**L 进 legacy 0 篇**。执行影响（四个索引「已有资料」表
更新、`docs_baseline.txt` 201 → 145 销项、归档历史文字冻结）已写入
`batch2-assessment.md` 末节，SHALL 在用户确认处置后由下一子批执行。

本子批全程只读评估，未删除 / 未移动任何文档；归档 0 改动。
验证：`openspec validate --changes` 4/0、`--specs` 134/0、
`python scripts/ci/check_docs.py` 0 违规、`git diff --check` 0。

## 批 2 / 2.2 执行证据（2026-11-27，基线 commit `193b87fc` + 本子批改动工作树）

按用户「按结论全做」裁定执行，`2.2 / 2.3 / 2.5 / 2.10` 已勾选。

| 项 | 结果 |
|---|---|
| 消化 D4 | 新建 `servers/login/details/01-…` 与 `servers/common/details/01-…` 两个知识库文档；4 个索引更新并补 front matter |
| D4 原报告 | 按选项口径**保留**，留原地作为原始素材 |
| 删除 K56 | `git rm` 56 篇，归档 `openspec/changes/archive/` 0 改动 |
| baseline | `201 → 145`（销 56 条），纯 LF / UTF-8 无 BOM 不变 |
| L 类 | 0 篇，`docs/legacy/` 未新增文件 |

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python scripts/ci/check_docs.py` | 0 | `baseline=145 legacy_allowed=1 violations=0` |
| `python scripts/ci/check_all.py` | 0 | 10 步 `ALL CHECKS PASSED` |
| `openspec validate --changes` | 0 | 4 passed / 0 failed |
| `openspec validate --specs` | 0 | 134 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误 |

口径说明：`batch2-assessment.md`「分类汇总」把 D 类记作「再删原报告」，
但用户选项明确为「`git rm` 56 篇 + baseline 销到 145 条」，**以用户最新裁定为准**，
4 篇原报告保留；评估文档已追加「实施结果」注记，四个索引措辞同步为
「已消化，原报告留原地」，SHALL NOT 出现不实描述。

## 约束

- 归档 `openspec/changes/archive/` SHALL NOT 修改（历史只增不改）。
- C++（`cpp_lastwar`）、Unity（`unity_lastwar`）、Linux 内核目录
  （`E:/learn/projects/linux/github/linux`）全程只读，SHALL NOT 写入。
- 新增脚本 SHALL 用跨平台 Python（脚本选型长期规则），SHALL NOT 用
  平台专用 shell；外部命令用列表形式、不经过 shell。
- 规范 SHALL 挂 `check_all.py` 第 10 步与 `openspec/config.yaml` context/rules，
  SHALL NOT 只留在文档里。
- 删除文件属不可逆动作，SHALL 在用户确认清单后执行；逐批本地 commit、
  不 push。

## 批 3 + 批 4 验证证据（2026-11-28，基线 commit `3c8327ed` + 本批改动工作树）

本轮按用户裁定「严格按 design 物理移动 + 特殊文档物理归位不留提示 +
批 3 批 4 连续做完」一次做完，工作树起点 `HEAD == origin/main == 3c8327ed`。

| 命令 | 退出码 | 结果 |
|---|---|---|
| `python .batch3_exec.py`（dry-run） | 0 | 42 篇全部存在、目标无冲突、内部 markdown 链接 0 条；CRLF 38 / LF 4 / 混合 0 |
| `python .batch3_exec.py --apply` | 0 | `git mv` 42 篇，front matter 42/42 注入，行尾保持，8 个顶层目录清空，docs md 仍 155 |
| `python .batch3_refs.py` | 0 | 现行配置 / 索引 32 处路径与措辞替换，17 文件全命中；残留旧路径 0（临时脚本除外） |
| `python .batch3_lists.py` | 0 | `docs_baseline.txt` 145 → 103（销 42），`docs_legacy_allowlist.txt` 1 → 5 |
| `python scripts/ci/check_docs.py` | 0 | 自测 10 CASE 全 OK；`baseline=103 legacy_allowed=5 violations=0` |
| `mvn -q -pl common -Dtest=ConfigSingleSourceTest test` | 0 | 路径同步后配置单一来源门禁通过 |
| `python scripts/ci/check_all.py` | 0 | **10 步 ALL CHECKS PASSED**：encoding 2871/0、language 1567/0、battle-no-lock 664/0、di-contract 89 点 21 合规 0 违规、hotswap full 1244/0、spotless/checkstyle 通过、docs 103/5/0 |
| `openspec validate --changes` | 0 | 4 passed / 0 failed |
| `openspec validate --specs` | 0 | 134 passed / 0 failed |
| `git diff --check` | 0 | 无空白错误（仅 core.autocrlf 提示） |
| `git status --short -- openspec/changes/archive` | 0 | 0 行，归档一字不改 |

真红实证：

- `.batch3_red.py`：四个文档破坏点各自 `exit=1` 且命中
  `LAYOUT_INDEX_MISSING` / `DEAD_LINK` / `LEGACY_ADDED` / `FRONTMATTER_MISSING`，
  字节级恢复后 `check_docs.py` 全绿，`RED_SUMMARY cases=5 failed=0`。
- `.batch3_red2.py`：三个门禁回退破坏点各自 `exit=1`
  （`WIRING_CONFIG_MISSING` / `DiContractCoverageContractTest` S1 /
  自测 `LEGACY_ADDED` CASE），恢复后自测 + 契约测试 + 全量扫描 GREEN，
  `RED2_SUMMARY cases=4 failed=0`。首轮因 Windows 下 `mvn` 需
  `shutil.which()` 解析为 `mvn.CMD` 中断一次，`finally` 已字节级恢复
  （`git status` 三个门禁文件 0 改动），改用 `shutil.which` 后重跑全过。

边界实证：

- 归档 `openspec/changes/archive/` 0 改动；`SceneServerAnalysis/` 73 篇
  与 `details/` 原地文件 0 改动（仅 `servers/ss/00-索引.md` 新增登记行）。
- 纯 CRLF 的 `README.md` 改动后仍 248/248 纯 CRLF；`ConfigSingleSourceTest.java`
  仍 147/147 纯 CRLF；纯 LF 文件仍纯 LF；42 个移动文件按原行尾注入 front matter。
- 现行配置旧路径残留 0 条；冻结的 73 篇 / 归档历史文字引用按用户裁定
  保留原文（指向旧路径），不计入门禁死链判据。
- 上述 `.batch3_*.py` / `.batch3.out` 为一次性临时脚本，验证完成后删除，
  不进仓库；证据以本段记录与 `git status` 文件清单为准。

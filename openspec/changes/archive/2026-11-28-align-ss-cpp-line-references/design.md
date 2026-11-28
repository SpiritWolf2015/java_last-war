# Design：订正 ss 知识库 C++ 行号引用（引导战 / 匹配 / 房间建战入口）

## 定位

把 `port-cs-guide-battle-creation-entry` 实施时实测到的 C++ 原件行号，回写到 ss 知识库
两篇现行文档，订正一套整体偏移的旧行号与一处写反的校验顺序语义。本 change 只做文档
订正，不产生新的 Java 行为、不改协议、不写外部源码。

## 实证结论（2026-11-28，C++ 只读）

C++ 引用一律绝对路径（根 `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/`），
行号经 `grep -nE` 与 `Read` 逐项实测，`SCANNED FILES` 全部非 0。

### `CSUserMgr_GCGuideMsg.cpp`（实测 140 行）

| 语义 | 实测行号 | ss 文档旧记 |
|---|---|---|
| `GetMapCfgMap()` → `eEC_InvalidMapID` | `:62-67` | — |
| 已在战 `GetBattleID()>0` → `eEC_JustInBattle` | `:69-73`（return `:72`） | `:77` |
| `GetMapLogicCfg(mapId)` → `eEC_InvalidMapID` | `:75-79`（return `:78`） | — |
| 选路 `GetMiniBattleNumSS()` → `eEC_NullSceneServer` | `:80-84`（return `:83`） | `:73` / `:74-76` |
| 非 Free `GetBattleType()!=eBattleType_Free` → `eEC_JustInBattle` | `:85-88`（return `:87`） | — |
| 真人 seat=1 | `:90-91` | — |
| Guide1：`ChangeTypeWithState` / `GenerateBattleID()` / `Start()` | `:95` / `:97` / `:99`（分支 `:93-99`） | `:87-89` |
| Guide2：AI 补位（`PlayerModel` `:105`、`insert` `:114`） | `:101-116` | `:107-109` |
| Guide2：`ChangeTypeWithState` / `new CCSBattle` / `Start()` | `:118` / `:119-120` / `:122` | — |
| 其它 ntype → `eEC_InvalidMapID` | `:124-129`（return `:128`） | — |
| `AddBattleNum(1)` | `:131` | `:118` |
| 8225 `OnMsgFromSS_AskUpdateGuideStep` 空实现 | `:136-140` | — |

**校验顺序（订正 `:206` 的关键）**：map 校验 `:62-67` → 已在战 `:69-73` →
logic cfg `:75-79` → **选路 `:80-84`** → 非 Free `:85-88`。即「已在战」在选路之前，
选路在非 Free 之前；文档原写「选路先于已在战」是反的。

### `CSBattleMgr_AskHandler.cpp`（实测 371 行）

| 语义 | 实测行号 | ss 文档旧记 |
|---|---|---|
| 匹配 `OnBattleMached` | `:35-60` | `:31` |
| 匹配成功分支：`GetMiniBattleNumSS()` / `GenerateBattleID()` / `AddBattleNum(1)` | `:38-45`（取号 `:42`） | `:31` |
| 匹配失败 else 逐个回 `eEC_NullSceneServer` | `:47-59`（回包 `:56`） | `:38-45`（错指成功分支） |
| 房间 `OnBattleRoomStart` | `:301-360` | `:253-292` |
| 房间 `GetMiniBattleNumSS()` | `:304` | `:255` |
| 房间扫描桩 AI 注入 | `:307-346`（`aiRobots = &scanAiRobots` `:344`） | `:257-279` |
| 房间 `GenerateBattleID()` / `Start()` / `AddBattleNum(1)` | `:348` / `:352` / `:353` | `:280` / `:283` / `:284` |
| 房间成功分支 `m_BattleRoomList.erase` | `:355`（在 `if (piSSInfo)` 块内） | `:286` |
| 房间选路失败 `return eEC_InvalidSSID` | `:360` | `:291` |
| `OnBattleRoomAbort` 的 `m_BattleRoomList.erase` | `:366`（独立函数，与选路失败无关） | — |

`details/02:205` 的语义结论「房间对象不删（erase 在成功分支内）」**正确**，只需把
`:286` / `:291` 订正为 `:355` / `:360`；`:366` 属 abort 路径，SHALL NOT 混入选路失败分支。

### ss 文档漂移清单（本轮订正范围）

- `details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`：
  `:51-52`（三入口调用点）、`:134`（引导入口表格）、`:136`（选路三处）、
  `:204-206`（5.3 选路失败收敛表）、`:314-315`（源码定位表）。
- `details/00-索引与写作约定.md:423`（三入口调用点交叉登记）。

用户 2026-11-28 裁定「同批全订正」：SHALL 覆盖以上同批引用，SHALL NOT 扩到 73 篇全库扫描。

### 全量扫描补充（2026-11-28，只增不改）

上述清单是首轮定位结果。对两篇文档全量 Grep（`CSUserMgr_GCGuideMsg` /
`CSBattleMgr_AskHandler` / `AskHandler:` / `GCGuideMsg:` 及旧行号模式）后，确认同一套
偏移行号还出现在：

- `details/02`：`:69-70`（`AddBattleNum` 三处）、`:88`（关键类表函数定义行）、
  `:132-133`（主链三入口定义行）、`:139-142`（主链伪代码建战 / insert / Start / +1）、
  `:241`（坑点 1 的 `AddBattleNum` 三处）、`:313`（源码定位匹配入口）、`:317`
  （`AddBattleNum` 全部调用点）、`:392` / `:394-395` / `:397`（越界发现段）。
- `00-索引与写作约定.md`：`:255`（`GenerateBattleID` 三处）、`:428`（失败收敛三处）、
  `:429`（`AddBattleNum` 三处）、`:437`（越界发现的 `:280`）。

用户裁定「同批全订正」覆盖以上全部引用（均属这两个 C++ 文件的行号），SHALL NOT
只改首轮清单而留下自相矛盾的残留。基线里的 `CSKernel.cpp` / `CSSSInfo.cpp` /
`CSBattleMgr_SSMsg.cpp` / `BattleMgr.cpp` 与 Java 源码行号不在本轮范围。逐处
「旧值 → 实测值」映射由 doc-syncer prompt 承载，并在两文档「行号订正记录」小节留档。

### docs 门禁连带要求（实测）

两文档均在 `scripts/ci/docs_baseline.txt` 且**无 front matter**。用
`python scripts/ci/check_docs.py --changed <两文件>` 模拟改动，输出
`FRONTMATTER_MISSING` × 2、`violations=2`；索引登记与本地链接检查均通过。故订正时
SHALL 一并补 front matter（否则 `check_all.py` 第 10 步 FAIL）。行尾实测：
`details/02` 纯 LF（CR=0 / LF=686）、`00-索引与写作约定.md` 纯 CRLF（CR=772 / LF=772），
SHALL 分别保持，SHALL NOT 整文件规范化。

## 设计决策

### D1 直接改正原文 + 追加订正记录，而非只追加注记

ss 73 篇是现行事实来源（不是 `openspec/changes/archive/` 的冻结历史文字）。若只在文末
追加「正确行号」而不改表格，读者会同时看到两套互相矛盾的行号。故 SHALL 直接把表格与
正文里的错误行号改成实测值，并在文末追加「行号订正记录（2026-11-28）」小节登记
订正依据与前后对照，保证可追溯。归档目录历史文字 SHALL NOT 因本订正被改写。

### D2 front matter 是改动的必要配套，不是额外扩范围

按 `docs-information-architecture`，baseline 内文档一旦被改动即进入受检集。补
`status/owner/token/updated` 是让订正能通过门禁的最小必要动作，SHALL NOT 借机重排
文档结构、不新增索引条目、不改 5 类目录归属。

### D3 行尾与编码保持原状

`details/02` 纯 LF、`00-索引与写作约定.md` 纯 CRLF，均以 UTF-8 无 BOM 保存。订正 SHALL
按目标文件实际行尾构造新增内容；`Edit` 工具对混合行尾文件会整体转 LF，故本轮 SHALL
用按字节读写的脚本或逐行精确替换，并在提交前用 Python 统计 CR/LF 复核。

### D4 不扩范围、不改代码

只订正 D1 清单里的行号与 `:206` 语义顺序。SHALL NOT 顺手改写这两篇文档的其它结论、
SHALL NOT 改 Java / proto / C++ / Unity、SHALL NOT 动 `docs_baseline.txt` 与
`docs_legacy_allowlist.txt`。其余 73 篇同类引用留【待确认】。

## Architecture Principles Compliance（检查表 1-18）

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP 只做一件事 | 满足。本 change 只做「按实测订正 ss 知识库行号引用」一件事。 |
| 2 | OCP 扩展优先 | 不涉及。不改框架 / 接口。 |
| 3 | LSP 子类可替换 | 不涉及。无继承。 |
| 4 | DIP 依赖抽象 | 不涉及。纯文档。 |
| 5 | ISP 接口精简 | 不涉及。纯文档。 |
| 6 | LoD 最少知道 | 不涉及。纯文档。 |
| 7 | CARP 组合优先 | 不涉及。纯文档。 |
| 8 | A1 BattleSession 边界 | 不涉及。不触碰战斗内代码。 |
| 9 | A2 编译期 DI 图 / 无 Spring | 不涉及。不改装配。 |
| 10 | A3 VirtualExecutors | 不涉及。不新建线程。 |
| 11 | A4 Nacos 无兜底 | 不涉及。不改服务发现。 |
| 12 | A5 路由唯一归属 | 不涉及。不改消息路由。 |
| 13 | A6 完整复刻 / 无死代码 | 触及。C++ 行号与校验顺序 SHALL 逐项按实测订正，SHALL NOT 保留已知错误；SHALL NOT 照抄 C++ 死代码（未新增代码）。 |
| 14 | A7 实体 GUID | 不涉及。 |
| 15 | A8 线格式冻结 | 满足。`.proto` 零改动。 |
| 16 | A9 外部源码只读 | 触及（重点）。C++ / Unity 仅 Read / Grep / Glob，引用绝对路径，SHALL NOT 写入。 |
| 17 | A10 一文件一主体 / 禁语法糖 | 不涉及。无 Java 改动。 |
| 18 | A10 结构变更 / patch | 不涉及。纯文档，无字节码结构变更。 |

## 发布口径

纯文档订正，无停服 / 热更差异。`check_all.py` 10 步全绿、`openspec validate --changes`
/ `--specs`、`git diff --check`、编码与行尾复核为放行条件。change 实施完成后保持
ACTIVE，待用户手动 push 后按同一流程归档。

## 【待确认】

- **旧行号来源未实证**：这套整体偏移的行号可能来自早期考古所用的另一版本 C++ 原件
  或不同分支，本轮 SHALL NOT 臆测来源，只按当前只读原件订正。
- **其余 73 篇同类引用未全库核对**：用户裁定「同批全订正」，本轮只覆盖 D1 清单；
  其它篇里若仍引用 `CSUserMgr_GCGuideMsg.cpp` / `CSBattleMgr_AskHandler.cpp` 旧行号，
  留后续 change 处理，SHALL NOT 写成「全库已核对」。
- **不涉真机**：本 change 是文档订正，Unity 真机引导战全流程仍由
  `port-cs-guide-battle-creation-entry` 3.1 保留【待确认】，SHALL NOT 写成已验证。

## 文档沉淀声明

本 change 涉及 C++ 语义结论的更正（建战入口行号与校验顺序），按
`.codebuddy/rules/移植文档沉淀规则.md` 第 0 节 token=`ss` 回写
`docs/cppToJava/battle/SceneServerAnalysis/`（73 篇原地保留，单一导航入口
`servers/ss/00-索引.md`）。tasks 全部勾选之后、归档之前 SHALL 派 `doc-syncer`
（`subagent_type: doc-syncer`）以 token=`ss` 复核订正并同步 details 索引登记，
主 agent 复核后提交；doc-syncer 不做归档、不 commit、不改 Java 代码。

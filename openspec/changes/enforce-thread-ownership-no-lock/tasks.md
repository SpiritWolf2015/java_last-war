# Tasks：enforce-thread-ownership-no-lock（实施阶段）

把零额外加锁规则从战斗内扩到进程级 / TCP 会话级 / 战斗内三作用域，门禁全库化，
并收口 `MatchmakingService` 的越界写入。每阶段独立验证、独立本地 commit（不 push），
change 保持 ACTIVE 待用户手动 push 后同步主 spec 并归档。C++ / Unity 只读；`.proto` 零改动。

## 0. 前置实证复核（已完成，只读）

- [x] 0.1 全库实测 8 模块 `src/main/java` 并发 API：**87 文件 / 358 处**；现有门禁只覆盖
  `scene-server` 22 文件（全在 22 项 ALLOWED），盲区 **65 文件 / 300 处**
  （common 27 / central-server 16 / robot-client 10 / gate 3 / login 4 / balance 3 / all-in-one 2）。
- [x] 0.2 实证 `MatchmakingService#matchPlayers`（`:70` ConcurrentHashMap）读写点全在
  `ReportGCMsgHandler`（`peer=GS`，`:134/143/152/161` 直接调用）的消息线程；
  `updateMatchMgr` / `onBattleMatched` / `createBattle` 在全局 actor
  （`CentralProcessGraphEntry.java:131` 100ms periodicTask）。
- [x] 0.3 实证 `lastSceneNotReadyLogMs`（`:310` volatile）只在 `createBattle` 读写
  （`:369-370`），`:309` 注释「匹配调度线程与消息线程均可能读写」与实证不符。
- [x] 0.4 实证 `openspec/config.yaml` / workflows / agents 均未注入该规则；
  现行非归档引用 9 处（CODEBUDDY.md、check_all.py、check_hotswap_shape.py、4 处 docs、规则、脚本）。
- [x] 0.5 实测待改文件行尾：规则 / 脚本 / check_all.py / check_hotswap_shape.py /
  CODEBUDDY.md / config.yaml 纯 LF；`01-C++消息与线程模型.md` 纯 CRLF、其余 3 篇 docs 纯 LF；
  4 篇 docs 均在 `docs_baseline.txt`，3 篇无 front matter。

## 1. 规则文档改名并重写为三作用域

- [x] 1.1 `git mv .codebuddy/rules/战斗内线程安全与零额外加锁规则.md`
  → `.codebuddy/rules/线程归属与零额外加锁规则.md`；重写 §1 适用范围为进程级 / TCP 会话级 /
  战斗内三作用域（各作用域 owner 线程见表），§3 规则 1 补「层内单线程串行」，
  规则 2 改为「跨线程 SHALL 只用并发队列投递命令消息」，补命令队列合法边界与框架层例外，
  §6 执行点同步新脚本名 + config.yaml / workflows / agents 注入点；保持纯 LF。
- [x] 1.2 规则文档写明基线白名单 + STALE 销项 + 「不得用加锁替代 command 收口」，
  并登记 65 个存量文件留后续逐批销项，SHALL NOT 写成「全库已零锁」。

## 2. 门禁脚本改名并全库化重写

- [x] 2.1 `git mv scripts/ci/check_battle_no_lock.py`
  → `scripts/ci/check_thread_ownership_no_lock.py`；扫描 8 模块 `src/main/java`，
  按包路径判 scope（战斗内 / TCP 会话级 / 进程级）；违规 API 清单沿用既有 `API_PATTERN`；
  复用 `code_hits`（剔除 import / 注释 / 字符串）；`--self-test` 覆盖新增违规、命令队列合法、
  STALE、三作用域分类、未登记 API、恢复 GREEN 六类真红。
- [x] 2.2 新建 `scripts/ci/thread_ownership_allowlist.txt`：迁移现有 22 项（补 scope /
  allowed_apis）+ 登记 65 个盲区文件，逐条 reason；命令队列 / 框架线程模型文件标为合法
  跨线程边界；基线文件命中**未登记** API 亦报违规；条目已无违规 API 报 `STALE`。
- [x] 2.3 `--self-test` 与 `--root` 实跑：全库 `violations=0`，且故意破坏点各自 FAIL。

## 3. 注入点与现行引用同步

- [x] 3.1 `scripts/ci/check_all.py:111,130` 改脚本名与第 3 步标题（保持 10 步编号不变）；
  `scripts/ci/check_hotswap_shape.py:20` 注释改新脚本名；`CODEBUDDY.md:87` 改规则 / 脚本名。
- [x] 3.2 `openspec/config.yaml` 的 context 与 design/tasks rules 注入三作用域零锁约束；
  `.codebuddy/workflows/change-review.js` 增 `thread-ownership` 评审维度；
  相关 agent 检查表补该维度（SHALL NOT 只留文档）。
- [x] 3.3 同步 4 处现行 docs 引用（`SceneServerAnalysis/01-C++消息与线程模型.md:265-267`、
  `08-Java迁移代码对照表.md:2365,2377-2379`、`details/01-...:320`、
  `servers/00-服务器知识库索引与写作约定.md:150,170-171`）：按 docs-information-architecture
  归入 `cppToJava/` 类、补 front matter（status: current / owner / token: ss / updated:
  2026-11-28，servers 索引已有则保留）、登记到最近 `00-索引*.md`、跑 `check_docs.py`；
  `01-C++消息与线程模型.md` 保持纯 CRLF、其余保持纯 LF，SHALL NOT 整文件规范化。
  归档 `openspec/changes/archive/` 历史文字 SHALL NOT 改动。

## 4. `MatchmakingService` 线程归属收口与容器降级

- [x] 4.1 `central-server/.../handler/` 新增 4 个具名命令类
  `CreateMatchTeamCommand` / `StartMatchCommand` / `StopMatchCommand` /
  `RequestMatchTeamListCommand`：各 1 个顶层类型、`implements Runnable`（A10：一文件一主体，
  SHALL NOT lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch），字段为 service + nsid +
  msg + `ChannelHandlerContext`，`run()` 单行委托对应 `handle*`。
- [x] 4.2 `central-server/.../handler/ReportGCMsgHandler.java`：8280 / 8284 / 8285 / 8287
  四个 `othermsgid` 分支改为 `commandSink.accept(new XxxMatchCommand(...))`
  （复用 `:48,70-74` 既有 `commandSink`）；8240 引导战分支保持不变。
- [x] 4.3 `central-server/.../service/MatchmakingService.java`：`matchPlayers` 降级 `HashMap`
  （删 `ConcurrentHashMap` import）、`lastSceneNotReadyLogMs` 去 `volatile`、
  `:309` 注释按实测订正为单线程归属；SHALL NOT 改其它业务逻辑。
- [x] 4.4 新增 `central-server/src/test/.../ThreadOwnershipContractTest.java`：
  `s4_matchShallBeDispatchedViaCommands`（源码检查 4 分支 + 4 命令类）、
  `s5_noRedundantConcurrencyApis`（HashMap / 无 volatile / 注释一致）、
  `s1_gateShallScanAllModules`（门禁全库化）、`s3_injectionPointsShallExist`；
  更新 `ReportGCMsgHandlerMatchTeamListTest` 等受影响测试为验证命令投递。

### Scenario → 命名验收项 / 测试映射

| Scenario | 命名验收项 | 测试 / 门禁 |
|---|---|---|
| S1 三作用域全库扫描 | 2.1 / 2.3 / 3.1 | `check_thread_ownership_no_lock.py --self-test`、`ThreadOwnershipContractTest#s1_gateShallScanAllModules` |
| S2 命令队列例外 | 2.2 / 2.3 | `check_thread_ownership_no_lock.py --self-test`（合法边界 + 未登记 API） |
| S3 基线 STALE 与注入点 | 2.2 / 3.2 | 门禁 `STALE` 自测、`ThreadOwnershipContractTest#s3_injectionPointsShallExist` |
| S4 四分支命令投递 | 4.1 / 4.2 / 4.4 | `ThreadOwnershipContractTest#s4_matchShallBeDispatchedViaCommands` |
| S5 无冗余并发保护 | 4.3 / 4.4 | `ThreadOwnershipContractTest#s5_noRedundantConcurrencyApis` |

每个语义锁用例 SHALL 在方法名或 `@DisplayName` 携带对应 S 编号；真红口径见 5.3。

## 5. 全量验证、真红与门禁

- [x] 5.1 定向回归（JDK 21）：`mvn -pl central-server -am "-Dtest=ThreadOwnershipContractTest,ReportGCMsgHandlerMatchTeamListTest,GuideBattleEntryContractTest,MatchmakingServiceIdentityTest,MatchmakingServiceCreateTeamBattleStateTest" -Dsurefire.failIfNoSpecifiedTests=false test`；
  记录 exit code 与用例数。
- [x] 5.2 `mvn clean test`（全 8 模块）+ `python scripts/ci/check_all.py`（10 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`；编码 / 行尾复核。
- [x] 5.3 真红（逐点破坏 + 字节级恢复）：① 把 8280 分支改回直接调用、
  ② 恢复 `ConcurrentHashMap`、③ 删 `check_all.py` 第 3 步、④ 删 `config.yaml` 规则注入、
  ⑤ 制造 STALE 基线条目、⑥ 门禁脚本违规判据改空实现；每点 SHALL 令对应测试 / 门禁 FAIL
  （exit 1），恢复后 GREEN，最后 `git status --short` 为空。临时脚本执行后删除。

## 6. 逐阶段本地 commit 与收尾

- [x] 6.1 分阶段本地 commit（不 push）：阶段 0-1（产物）、阶段 2-3（规则 + 门禁 + 注入点
  + 引用同步）、阶段 4（生产代码收口 + 测试）、阶段 5-6（验证证据 + tasks 勾选）；
  tasks.md 写入验证证据与 commit hash。
- [x] 6.2 tasks 全部勾选之后、归档之前派 `doc-syncer`，prompt SHALL 给出
  server token=`ss` 与 `common`、对应知识库目录、活动 change 目录、改动文件清单与
  C++ 原件绝对路径；回写文档 SHALL 遵守 docs-information-architecture（front matter /
  索引登记 / `check_docs.py`），主 agent 复核后提交。
- [ ] 6.3 change 保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec
  `thread-ownership-no-lock` 并归档；【待确认】三项（存量 65 文件逐批销项、多 GS nsid 冲突、
  未展开新 C++ 考古）保留未勾选，SHALL NOT 写成已闭环。

## 验证步骤

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"

mvn -pl central-server -am "-Dtest=ThreadOwnershipContractTest,ReportGCMsgHandlerMatchTeamListTest,GuideBattleEntryContractTest" -Dsurefire.failIfNoSpecifiedTests=false test
mvn clean test
python scripts/ci/check_all.py
python scripts/ci/check_thread_ownership_no_lock.py --self-test
python scripts/ci/check_thread_ownership_no_lock.py --root .
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT lambda / 方法引用 / 匿名类 /
  嵌套类型 / `switch(enum)`（A10）；新增命令类落 `central-server/.../handler/`。
- SHALL NOT 引入 `getInstance()` / 容器反查 / Spring 注解（A2）；SHALL NOT 新建第二个
  发号器（A7）；SHALL NOT 改 `.proto`（A8）；C++ / Unity 只读（A9）。
- 新增 / 改动 `docs/` 下 `.md` SHALL 归入 `cppToJava/` 类、带 front matter、登记最近
  `00-索引*.md`、跑 `check_docs.py`；SHALL NOT 在 `legacy/` 新建，SHALL NOT 改归档历史文字。
- 结构变更（新增类 / 方法 / `implements` / 注解值）SHALL 按停服更新发布，SHALL NOT 走热更 patch。
- 65 个存量盲区文件本轮只登记基线，SHALL NOT 顺手改业务代码（不静默扩范围）。
- 归档目录 `openspec/changes/archive/` 全程冻结，历史文字 SHALL NOT 修改。

## 验证证据与 commit 记录（2026-11-28）

### 验证结果

- 定向回归（JDK 21）：`mvn -pl central-server -am "-Dtest=ThreadOwnershipContractTest,ReportGCMsgHandlerMatchTeamListTest,BattleHandlerCommandDispatchTest,GuideBattleEntryContractTest,MatchmakingServiceIdentityTest,MatchmakingServiceCreateTeamBattleStateTest,MatchmakingServiceCreateBattleTest,MatchmakingServiceBattleSeatPosInfoTest" -Dsurefire.failIfNoSpecifiedTests=false test` → BUILD SUCCESS，20 用例 / 8 类，0 失败。
- `mvn clean test`（全 8 模块）→ BUILD SUCCESS（04:06）。
- `python scripts/ci/check_all.py` → ALL CHECKS PASSED（10 步）：[3/10] thread-ownership `scanned=1250 modules=8 allowlist=86 used=86 violations=0 stale=0` + `--self-test` 7 CASE；[4/10] di-contract `compliant=136 exempt=18 allowlisted=0 violations=0` + 11 CASE；[5/10] hotswap-shape `mode=all scanned=1250 violations=0`；[6/10] hotswap-structural `mode=report changes=0`；[7/10] spotless:check / [8/10] checkstyle:check / [9/10] layer contract gate tests 通过；[10/10] docs `baseline=103 legacy_allowed=5 violations=0` + 10 CASE。
- `openspec validate --changes` 1 passed / 0 failed；`openspec validate --specs` 137 passed / 0 failed；`git diff --check` exit 0；编码复核 9 文件 UTF-8 无 BOM / 无 NUL。
- 5.3 六点真红（逐点字节级破坏 → 对应测试 / 门禁 FAIL → 字节级恢复 → GREEN）：① 8280 改回直接调用 → `s4` FAIL；② 恢复 `ConcurrentHashMap` → `s5` FAIL；③ 删 `check_all.py` 第 3 步 → `s3` FAIL；④ 删 `config.yaml` 规则注入 → `s3` FAIL；⑤ 注入 STALE 基线条目 → 门禁 `--root` FAIL；⑥ 门禁违规判据改空实现 → `--self-test` FAIL。`git status unchanged: True`，`RED_SUMMARY cases=6 failed=0`。
- 行尾：`ReportGCMsgHandler.java` / `MatchmakingService.java` / 测试文件保持纯 CRLF；`thread_ownership_allowlist.txt` / `tasks.md` / 6 篇 docs 保持纯 LF；新增 Java 文件经 `spotless:apply` 统一为 CRLF 工作副本（提交态 LF，合规）。

### 本地 commit（未 push）

- `aa54c2fa` 建 change 产物（阶段 0-1）。
- `e3824b6d` 规则改名重写 + 门禁全库化 + 注入点与现行引用同步（阶段 2-3）。
- `d881cf69` 匹配四分支命令投递收口 + 容器降级 + 基线销项 + 测试（阶段 4）。
- 阶段 5-6（验证证据 + tasks 勾选 + doc-syncer 回写）为本批最后一个本地 commit，hash 不自引用。

### doc-syncer 回写（token ss / common）

- 新增 `SceneServerAnalysis/details/01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md`（ss）与 `servers/common/details/02-线程模型-进程级与TCP会话级线程归属及命令通道.md`（common）。
- 更新 `details/00-索引与写作约定.md`、`08-Java迁移代码对照表.md` §34、`servers/ss/00-索引.md`、`servers/common/00-索引.md`（均只增不改、补 front matter、登记索引、`check_docs.py violations=0`）。
- 主 agent 复核闭环：`servers/00-服务器知识库索引与写作约定.md:170` 去掉硬编码「全库 87 条基线」改为「全库基线（条数随逐批收口递减，不写死）」，并清理 4 处随之过时的「越界发现」陈述；`updated` 同步刷新为 2026-11-28。
- 【待确认】三项（存量 65 文件逐批销项、多 GS nsid 冲突、未展开新 C++ 考古）在 A1 §11 / A2 / §34.3 保留留白，SHALL NOT 写成已闭环。

### 收尾状态

change 保持 **ACTIVE**（6.3 未勾），待用户手动 push 后按同一流程同步主 spec `thread-ownership-no-lock` 并归档；三项【待确认】保留。

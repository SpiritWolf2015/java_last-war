# Tasks

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 无法编译本工程）。
> 本 change 分两批推进：批 1 = 提案 + CI 门禁（本轮）；批 2 = 五服务收口 + API 收敛（后续子批）。
> 每批独立回归、单独本地 commit（不 push），change 保持活动直到批 2 完成后再同步主 spec 并归档。

## 1. 全库实测与方案裁定（批 1）

- [x] 1.1 实测五服务的 DI 作用域：`ProcessSingletonModule.java:45-161` 的 `@Provides` 全为
  `BattleRootComponent` 的 `@Singleton`；`BattleSessionModule.provideBattleSession` 为
  `@BattleScope` 子组件出口，确认 `@Singleton` SHALL NOT 反向依赖子作用域对象。
- [x] 1.2 实测投递链与 API 形态：`BattleMessageGatewayImpl.submitMessage` → `BattleInbox` →
  `BattleActorRuntime.drainOneFrame` → `BattleThreadContext.submitCommand` 内联分支；
  全量统计 `submitCommand` / `offerCommand` / `executeInBattle` 调用点约 40 处并分类。
- [x] 1.3 实测两处语义锁：`BattleActorRuntimeTest.submitCommandInsideBattleThreadShouldExecuteImmediately`
  与 `BattleThreadGateNoDuplicationTest` 的 `submitCommand` 签名锁。
- [x] 1.4 用户裁定三项：CI 判据 = 入口白名单 + 只减不增基线；API 边界 = 删内联分支 + 转发壳只留纯入队；
  节奏 = 拆子批本轮只做一块；并明确否决「app service 注入 / 传递 `BattleSession`」方向，
  收口 SHALL 按 `@BattleScope` 子域 service + DI 注入实际依赖。
- [x] 1.5 实证 API 收敛与五服务收口的编译耦合（`BattleCommandExecutor.java:45/59` 调
  `session.submitCommand`），据此把两组合并为批 2，本轮调整为「提案 + CI 门禁」。

## 2. 变更提案与 spec（批 1）

- [x] 2.1 创建 change `2026-12-14-enforce-cross-thread-dispatch-only`，产出 proposal / design /
  specs/cross-thread-dispatch-only / tasks 四件产物；design 写清 D1 白名单判据、D2 DI 方向、
  D3 编译耦合、D4 五处执行点。
- [x] 2.2 `openspec validate --changes` / `--specs` 与 `openspec status --change` 通过。

## 3. CI 门禁脚本与基线（批 1）

- [x] 3.1 新增 `scripts/ci/check_cross_thread_dispatch.py`：扫描 8 模块 `src/main/java` 的
  `submitCommand` / `offerCommand` / `executeInBattle` 调用点；未登记 / `thread-origin` 缺失报
  `VIOLATION`；基线条目已无调用点报 `STALE`；`--self-test` 覆盖四类具名真红。
- [x] 3.2 新增 `scripts/ci/cross_thread_dispatch_allowlist.txt`，逐文件登记存量投递点的
  scope / 线程归属 / reason；条目只减不增，批 2 逐批销项。
- [x] 3.3 脚本 SHALL 用列表形式调用外部命令、不经过 shell；用 `D:/...` 之外不依赖平台路径形式，
  遵循「脚本优先跨平台语言」与 `check_all.py` 的既有实现约定。

## 4. 执行点与语义锁（批 1）

- [x] 4.1 `scripts/ci/check_all.py` 由 12 步改 13 步，第 13 步调用新脚本；同步脚本存在性检查清单与
  步骤注释。
- [x] 4.2 `openspec/config.yaml` 的 context / rules 增补本契约约束；
  `.codebuddy/workflows/change-review.js` 增补评审维度；只读评审 agent 检查表同步。
- [x] 4.3 补一个 `*ContractTest` 源码锁，锁定接线、白名单形态、`STALE` 判据与 `--self-test` 真红，
  随 `check_all.py` 第 9 步执行；`check_all.py` 第 13 步注释同步更新。

## 5. 批 1 回归与提交

- [x] 5.1 `python scripts/ci/check_all.py` 13 步 → `ALL CHECKS PASSED`；定向 `-Dtest=*ContractTest` 全绿。
- [x] 5.2 `git diff --check` CLEAN；新增文件 UTF-8 无 BOM、LF、末尾单换行。
- [x] 5.3 本地 `git commit`（不 push），**change 保持活动**，批 2 另起 commit。

## 6. 批 2：五服务收口 + API 收敛（后续子批，本轮不实施）

- [x] 6.1 把 5 个进程级 app service 的 `runXxx(BattleSession session, ...)` 逻辑迁到
  `@BattleScope` 子域 service，由编译期图注入实际依赖（窄接口 / 子域服务）；
  message service / handler 直接注入调用，签名不带 `BattleSession`、不带 `userId` 反查。
- [x] 6.2 删 `ProcessSingletonModule` 的 5 个 `@Provides`、`ProcessSingletonSeed` 对应字段、
  `SceneMiscConfiguration` / `SceneServiceConfiguration` 显式工厂方法、
  `BattleCommandExecutor`、约 20 个具名 `*Action` 与 `ConsumerBattleCommandAdapter`。
- [x] 6.3 删 `BattleThreadContext.submitCommand` 内联分支与 `BattleSession.submitCommand` /
  `BattleActorRuntime.submitCommand` 两个转发壳，只留 `offerCommand` 纯入队；
  改写 `BattleActorRuntimeTest` / `BattleThreadGateNoDuplicationTest` 两处语义锁与
  `.codebuddy/rules/BattleSession拆分开发规则.md` 第 5 节。
- [x] 6.4 逐项从 `cross_thread_dispatch_allowlist.txt` 销项至只剩确属跨线程的入口；
  每销一批独立回归 + 本地 commit。
- [x] 6.5 全批完成后同步主 spec（`cross-thread-dispatch-only`）、`openspec validate` 并归档 change。

## 验证证据（批 1，2026-12-14）

被验证树在 commit `25ce3fbf` 之前（基线 HEAD=`074daea3`），本批 commit hash=`25ce3fbf`。

- `python scripts/ci/check_cross_thread_dispatch.py --self-test` → EXIT=0，`cases=10 failed=0`
  （未登记 / CALLS_INCREASE / STALE / STALE_CALLS / NEW_IN_BATTLE_ENTRY / 扫描口径共 10 组真红）。
- 真红实证：临时新增 `battle/CiDispatchProbe.java` 含一处未登记 `submitCommand`，
  `python scripts/ci/check_cross_thread_dispatch.py` → EXIT=1，
  报 `VIOLATION UNDECLARED_DISPATCH ... calls=1`、`violations=1`；删除探针后 EXIT=0、`violations=0`。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 13 步 `cross-thread-dispatch: mode=all scanned=41 allowlist=17 violations=0`；
  第 9 步 `*ContractTest` 含新增 `CrossThreadDispatchContractTest`（`tests="3" errors="0" failures="0"`）。
- 首次运行第 7 步 `spotless:check` 因新语义锁文件报格式违规（EXIT=1），
  `./mvnw.cmd -q spotless:apply` 修复后重跑全套通过；修复未改变判据与业务内容。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` → `182 passed, 0 failed`
  （1 条存量 `user-profile-completion` Purpose 占位符 WARNING，与本 change 无关）。
- `git diff --check` CLEAN；既有 CRLF 文件保持 CRLF（`config.yaml` 261/261、`check_all.py` 215/215、
  5 个 ContractTest 均 CRLF），新建文件 UTF-8 无 BOM、末尾单换行。

## 验证证据（批 2，2026-12-14）

- 五服务编译期图实证：`./mvnw.cmd -q -pl scene-server -am compile` 通过，Dagger 接受
  `@BattleScope` + `@Inject` 构造器注入 `BattleSession`，无依赖环。
- 删除清单实证：15 个具名 `*Action` + `ConsumerBattleCommandAdapter` + `BattleCommandExecutor`
  + 9 个 `BattlePlayerStateMessageService` 用 `*Command` + 3 个移动 `*Command`，共 28 个文件 `git rm`；
  生产源码 `grep -rn "submitCommand"` 零命中。
- 基线销项：`cross_thread_dispatch_allowlist.txt` 17 条 → 9 条（8 条 `in-battle` 全部销项），
  投递调用点 41 → 11；`MAX_KNOWN_IN_BATTLE_ENTRIES` 7 → 0；
  `python scripts/ci/check_cross_thread_dispatch.py --self-test` → `cases=10 failed=0`，
  实测 `scanned=11 allowlist=9 violations=0`。
- `./mvnw.cmd -q -pl scene-server test` 模块全量通过；`./mvnw.cmd -q -pl scene-server test-compile` 通过。
- `python scripts/ci/check_all.py` 13 步 `===== ALL CHECKS PASSED =====`；第 13 步
  `cross-thread-dispatch: mode=all scanned=11 allowlist=9 violations=0`；
  第 9 步 `*ContractTest` 含 `CrossThreadDispatchContractTest` 3 例全绿。
- 首次门禁在第 8 步 `checkstyle:check` 报 43 条 warning（连续空行 + 行宽 >120），
  按规则 5 / 2.7 逐条修正后复跑通过；`mvn spotless:apply` 用于 import 与空白收敛。
- `openspec validate --changes` / `--specs` 通过；归档后主 spec `cross-thread-dispatch-only` 同步。

## Workflow follow-up

- 归档时注明「无 C++ 语义变更，不同步对应服务器知识库」（`.codebuddy/rules/移植文档沉淀规则.md` 第 4 节）。
- 按 `.codebuddy/rules/Git操作边界规则.md` 只做本地 commit，push 由用户手动执行。

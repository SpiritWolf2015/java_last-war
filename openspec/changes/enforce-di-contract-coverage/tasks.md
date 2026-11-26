# Tasks：enforce-di-contract-coverage

## 0. 开工前全库实测盘点

- [x] 0.1 实证 `BattleManager` 形态：`public class` 无 implements、无 `getInstance()`；由 `CentralProcessSingletonSeed` 持有、`CentralSingletonModule.provideBattleManager` 以 `@Provides @Singleton` 提供，确认是 Dagger 图进程级单例。
- [x] 0.2 实证现有门禁盲区：`CentralServerLayerContractTest.initImplementations()` 只纳入已声明契约的类（`:68`），四个 `@Test` 全遍历 `IMPLEMENTATIONS`，漏声明类零断言覆盖；`check_battle_no_lock.py:29` 扫描根硬编码 `scene-server/.../sceneserver`，central-server 完全不扫。
- [x] 0.3 实证规则强制点：`openspec/config.yaml` / `change-review.js` / `architecture-reviewer.md` 均为评审期注入，`scripts/ci/` 6 个脚本 grep「DI 构造 / @Provides / 契约覆盖」零命中；`禁止手写进程级单例.md` 无 CI 执行点。
- [x] 0.4 全库盘点 DI 构造点：早期粗测并集 115 / 未合规 88；门禁正式口径（剥注释 + 构造器限定）**points 87 / compliant 17 / exempt 11 / violating 59**，作为真值。
- [x] 0.5 实证 `BattleManager` 依赖接线状态：`MatchmakingService` / 两个 `@MessageHandler` / `BattleReconciliationService` 的 `battleManager` 全库零注入点；运行日志 `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` / `Async state timeout` / `Cleaning up expired battle` 全部 0 命中，`BattleManager destroyed` 有命中。
- [x] 0.6 实证关闭时序：`CentralRuntimeBootstrap.close()` 里 `shutdownGraph()` 先于 `battleManager.destroy()`；`BattleCleanupTask` 经 `registerPeriodicTask` 跑在全局 actor 单线程；`createRoom` / `createBattleRoom` 生产调用点零命中。
- [x] 0.7 用户裁定三项：本轮范围「一个 change 分批次全做完」；门禁口径「增量 ratchet + 存量 allowlist」；豁免「装配类+第三方+接口（含作用域匹配）」。后续再裁定「取消收口、收敛本 change」。

## 1. DI 覆盖率门禁脚本

- [x] 1.1 新增 `scripts/ci/check_di_contract_coverage.py`：四类 DI 构造点静态解析（`PROVIDES_RE` / `BINDS_INSTANCE_RE` / `SEED_FIELD_RE` / `INJECT_CTOR_RE`），`strip_comments` 剔除 Javadoc 误判。
- [x] 1.2 实现豁免判据：`ASSEMBLY_NAME_MARKERS` / `ASSEMBLY_ANNOTATIONS` / 纯接口 / 无项目内源文件，`enum` / `record` 不豁免。
- [x] 1.3 实现作用域匹配：`process` / `battle` 判定与 `scope-mismatch` 报错。
- [x] 1.4 实现增量 ratchet（`changed_java_files` 取 `git diff --name-only origin/main -- '*.java'`）、`MISSING` / `CHANGED` 违规分类、allowlist `STALE` 销项。
- [x] 1.5 实现 `--report` / `--generate-allowlist` / 默认检查三态；allowlist 随 `--root` 定位（修复迷你仓库全量误判 STALE）。
- [x] 1.6 生成 `scripts/ci/di_contract_allowlist.txt`：59 条，逐条注明类型与理由，头部写明 ratchet 与 STALE 语义。

## 2. 接入 CI 与契约测试

- [x] 2.1 `scripts/ci/check_all.py` 由 8 步扩为 9 步：注册 `di_contract_script`、加入脚本存在性检查、新增 `[4/9]` 步骤、全部标签同步改 `/9`。
- [x] 2.2 新增 `common/src/test/java/com/gzc/just/play/last/war/common/di/DiContractCoverageContractTest.java`：S1 接入 / S2 判据 / S3 仓库全绿 / S4 未声明被拦 / S5 声明放行 / S6 作用域错配被拦。
- [x] 2.3 修复新 Java 文件纯 LF 被 spotless ratchet 判整文件违规：转 CRLF + `mvn -q -pl common spotless:apply`，实测 `CR=194 / LF=194`。
- [x] 2.4 定向测试：`mvn -pl common -Dtest=DiContractCoverageContractTest test` → 6 tests / 0 failures / 0 errors。
- [x] 2.5 真实仓库三项真红：R1 注入假 allowlist 条目 → `STALE` exit 1；R2 改动已登记文件 → `CHANGED` exit 1；R3 恢复 → `points=87 compliant=17 exempt=11 allowlisted=59 changed=0 violations=0 stale=0` exit 0。
- [x] 2.6 全套 9 步门禁：`python scripts/ci/check_all.py` → ALL CHECKS PASSED（含 `[4/9] di-contract coverage`）。

## 3. BattleManager 契约声明与并发容器降级

- [x] 3.1 `BattleManager.java` 补 `implements ProcessService` 与对应 import（`common.layer.process`）。
- [x] 3.2 4 个 `ConcurrentHashMap` → `HashMap`，`AtomicLong roomIdGenerator`（初值 1000）→ `long` + `++roomIdGenerator`，删除 `ConcurrentHashMap` / `AtomicLong` import。
- [x] 3.3 跑 `mvn -pl central-server -am` 定向测试，确认 `CentralServerLayerContractTest` 的 `everyImplementationDeclaresExactlyOneContract` / `scopesAreNotMixed` / `dependenciesAreOneWay` 全通过。

## 4. allowlist 销项

- [x] 4.1 从 `di_contract_allowlist.txt` 删除 `BattleManager.java` 条目（59 → 58）。
- [x] 4.2 跑门禁确认 `violations=0 stale=0` 且 `compliant` 计数 +1，SHALL NOT 报 STALE。

## 5. 登记后续 change 与规则文档同步

- [x] 5.1 新建独立活动 change `wire-central-battlemanager-dependencies`（proposal + tasks 草稿，skip_specs），写明零注入点清单、运行日志 0 命中证据、接线与真机联调范围，以及「接线前 SHALL 先按 command 通道收口，SHALL NOT 直接恢复并发容器」约束。
- [x] 5.2 同步 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.2：补「覆盖率」为第五项校验并登记 `check_di_contract_coverage.py` 执行点。
- [x] 5.3 同步 `.codebuddy/rules/禁止手写进程级单例.md`：补执行点段落，说明图构造对象由新门禁判定；改前 SHALL 用 Python 实测各 md 行尾并保持原行尾。

## 6. 全量回归与收尾

- [x] 6.1 `mvn clean test` 全量回归（预期 1535+ 用例 / 0 failures / 0 errors）。
- [x] 6.2 `python scripts/ci/check_all.py` 9 步全绿、`openspec validate --changes` / `--specs` 全绿、`git diff --check` CLEAN。
- [x] 6.3 勾选全部 tasks，写入验证证据与 commit hash。
- [x] 6.4 本地 `git add` + `git commit`（**不 push**），change 保持 ACTIVE 待用户 push 后归档。

## Scenario → 验收映射

| Scenario | 验收项 / 测试 |
|---|---|
| S1 门禁接入且编号一致 | `DiContractCoverageContractTest.scenarioS1` + 2.1 |
| S2 判据覆盖增量/豁免/销项 | `DiContractCoverageContractTest.scenarioS2` + 1.1-1.6 |
| S3 仓库零违规零 stale | `DiContractCoverageContractTest.scenarioS3` + 2.6 |
| S4 未声明被拦 | `DiContractCoverageContractTest.scenarioS4` |
| S5 声明放行 | `DiContractCoverageContractTest.scenarioS5` |
| S6 作用域错配被拦 | `DiContractCoverageContractTest.scenarioS6` |
| S7 ratchet 与 STALE 生效 | 2.5 R1 / R2 / R3 |
| S8 BattleManager 契约唯一且单向 | 3.1 + 3.3 `CentralServerLayerContractTest` |
| S9 allowlist 销项 | 4.1 + 4.2 |
| S10 关闭时序无并发写 | 0.6 + 3.2 |
| S11 并发保护 API 清零 | 3.2 + 3.3 |
| S12 注入缺失显式登记 | 5.1 |
| S13 消息处理行为不变 | 3.3 + 6.1 |

## 验证证据

- 门禁盘点：`di-contract REPORT: points=87 compliant=17 exempt=11 violating=59`
- 门禁默认：`points=87 compliant=17 exempt=11 allowlisted=59 changed=0 violations=0 stale=0`
- 真红：R1 STALE exit 1 / R2 CHANGED exit 1 / R3 RESTORED exit 0
- 定向：`mvn -pl common -Dtest=DiContractCoverageContractTest test` → 6 tests / 0 failures
- 全套：`check_all.py` 9 步 ALL CHECKS PASSED（2026-11-26）

## 最终验证证据（2026-11-26）

- `mvn clean test` → BUILD SUCCESS，`SUREFIRE reports=305 tests=1541 failures=0 errors=0`。
- `python scripts/ci/check_all.py` → 9 步 ALL CHECKS PASSED：
  `[4/9] di-contract: points=87 compliant=18 exempt=11 allowlisted=58 changed=1 violations=0 stale=0`。
- 结构 diff（第 6 步 report 模式，不阻断）：`BattleManager.java` 的 P1 字段类型变更与
  P6 `implements ProcessService` 变更均为本轮预期，按停服更新发布，SHALL NOT 走热更 patch。
- `openspec validate --changes` → 10 passed / 0 failed（含登记态
  `wire-central-battlemanager-dependencies`，skip_specs 被接受）。
- `openspec validate --specs` → 121 passed / 0 failed。
- `git diff --check` → CLEAN。
- 定向：`mvn -pl central-server -am -Dtest=CentralServerLayerContractTest,BattleReconciliationServiceTest test`
  → 12 tests / 0 failures / 0 errors。
- 定向：`mvn -pl common -Dtest=DiContractCoverageContractTest test` → 6 tests / 0 failures。

# Tasks：align-battle-id-generator-single-owner（实施阶段）

本 change 由 2026-11-27 对 `BattleIdGenerator` 的只读核查派生。用户裁定：接口取
`ProcessService`、`AtomicLong` 一并降级；按「不静默扩范围」只收敛发号器本身，门禁
盲区里其它手写 `new` 对象另开 change 登记。每阶段独立验证、独立本地 commit（不 push），
change 保持 ACTIVE 待用户手动 push 后归档。

## 0. 实施前实证复核（已完成）

- [x] 0.1 全库 Grep 复核 `BattleIdGenerator` 只 `new` 一次、三处注入共享同一实例
  （A7）。
- [x] 0.2 实证 `check_di_contract_coverage.py` 的 88 个构造点里该类为
  `NOT_A_POINT`，且 `di_contract_allowlist.txt` 无此条目。
- [x] 0.3 实证所有生产 `next()` / `raiseTo()` 收口全局 actor 单线程；
  `current()` 只有测试调用、`BattleManager.createBattle` 无生产调用点。
- [x] 0.4 复核 C++ `CSBattleMgr.h:41` 的 `++m_un64MaxBattleID` 无锁语义，以及
  `check_battle_no_lock.py:29` 的扫描范围只含 `scene-server`。

### Scenario → 命名验收项/测试映射

| Scenario | 命名验收项 | 测试类 / 方法 |
|---|---|---|
| S1 契约与 DI 图覆盖 | 1.1 / 2.1 / 3.1 | `BattleIdGeneratorContractTest#s1_generatorShallDeclareProcessServiceAndBeCovered` |
| S2 无并发保护 API | 1.2 / 3.2 | `BattleIdGeneratorContractTest#s2_generatorShallNotUseConcurrencyApis` |
| S3 真红拒绝回退 | 4.2 真红 | `BattleIdGeneratorContractTest#s1` / `#s2`（三个破坏点） |

## 1. 生产代码：接口与 AtomicLong 降级（D1 / D2）

- [x] 1.1 `BattleIdGenerator` SHALL `implements ProcessService`，补 import 与类级
  Javadoc（写明进程级单线程归属）；落点：`battle/`。
- [x] 1.2 `AtomicLong` SHALL 降级为普通 `long`：`next()` 前自增、`raiseTo()` 取大值、
  `current()` 直读；删除 CAS 循环与 `java.util.concurrent.atomic` import；
  SHALL NOT 残留 `Atomic*` / `synchronized` / `volatile` / 显式锁。
- [x] 1.3 定向复核 `BattleIdGeneratorTest` 三个用例仍绿（改造见 3.1）。

## 2. DI 图覆盖（D3 / A2 / A6）

- [x] 2.1 `CentralSingletonModule` 增加 `@Provides @Singleton static BattleIdGenerator
  provideBattleIdGenerator(BattleManager)`，返回 `battleManager.getBattleIdGenerator()`；
  `BattleManager` 增加 public getter 并注明「供编译期 DI 图转发，SHALL NOT 用于业务取号」。
- [x] 2.2 实证覆盖率门禁把发号器判为 compliant（非 allowlist 放行），且 SHALL NOT
  修改 `check_di_contract_coverage.py` 判据、SHALL NOT 向
  `di_contract_allowlist.txt` 新增条目。

## 3. 测试与语义锁（D4 / A10）

- [x] 3.1 `BattleIdGeneratorTest` 的 `concurrentNextProducesUniqueIds` 改为单线程
  「连续发号严格递增且无重复」，去掉线程池 / `CountDownLatch` / lambda 依赖；
  `BattleReconciliationServiceTest` 的 `current()` 断言不变。
- [x] 3.2 新增独立文件 `BattleIdGeneratorContractTest`：源码检查
  `implements ProcessService`、`CentralSingletonModule` 含 `provideBattleIdGenerator`、
  `BattleIdGenerator.java` 不含并发 API 与 CAS 循环；并断言
  `next()` 严格递增、`raiseTo` 只升不降。
- [x] 3.3 复核 `*LayerContractTest` 与 `CentralBattleChainWiringTest` 仍绿
  （三处共享同一发号器断言不因 getter / `@Provides` 变化而失效）。

## 4. 全量回归与真红（A10 / 发布口径）

- [x] 4.1 `mvn clean test` + `python scripts/ci/check_all.py`（9 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [x] 4.2 真红：删除 `implements ProcessService`、恢复 `AtomicLong`、删除
  `@Provides provideBattleIdGenerator` 三个破坏点 SHALL 各自令语义锁测试 FAIL，
  字节级恢复后 SHALL GREEN。
- [x] 4.3 复核 `check_all.py` 第 5 步 hotswap-shape 与第 6 步 structural diff
  （P1/P6 结构变更登记为停服更新，report 模式不阻断）。

## 5. 逐阶段本地 commit 与收尾

- [x] 5.1 逐阶段本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档；
  tasks.md 勾选并写入验证证据与 commit hash。

## 验证证据与本地 commit（2026-11-27）

- 定向回归：`mvn -pl central-server -am "-Dtest=BattleIdGeneratorTest,BattleIdGeneratorContractTest,BattleReconciliationServiceTest,CentralBattleChainWiringTest,CentralProcessGraphSmokeTest,CentralServerLayerContractTest" -Dsurefire.failIfNoSpecifiedTests=false test` → **30 tests / 0 failures / 0 errors**，spotless:check 显示 5 个变更文件全部 clean。
- 全量：`mvn clean test`（JDK 21.0.12）→ BUILD SUCCESS，8 模块全 SUCCESS，Total 05:23。
- `python scripts/ci/check_all.py` → **9 步 ALL CHECKS PASSED**：encoding 2915/0、language 1567/0、battle-no-lock 664/0、di-contract `points=89 compliant=21 exempt=11 allowlisted=57 changed=5 violations=0 stale=0`、hotswap-shape 1244/0、hotswap-structural report、spotless、checkstyle、layer-contract gate tests。
- 第 6 步 report 列出 4 个结构变更（P1 字段类型 `AtomicLong` → `long`、P6 `implements ProcessService`、P1 新增 `getBattleIdGenerator`、P1 新增 `provideBattleIdGenerator`），与 design.md 第 18 项「停服更新、SHALL NOT 走热更 patch」登记一致；`HOTSWAP_PATCH_MODE` 未启用，非阻断项。
- `openspec validate --changes` 1 passed / 0 failed（exit 0）；`--specs` 134 passed / 0 failed；`git diff --check` exit 0。
- 覆盖率门禁实证：`BattleIdGenerator` 由 `NOT_A_POINT` 变为 `POINT(process)` / `compliant`，来源 `provides@CentralSingletonModule.java`；`allowlisted` 仍 57、`stale=0`，SHALL NOT 改判据、SHALL NOT 扩 allowlist。
- 真红（`.red_tmp.py` 逐点破坏 + 字节级恢复，执行后已删除）：
  - CASE_1 删 `implements ProcessService` → `mvn_exit=1`，RESTORE_OK=True。
  - CASE_2 恢复 `java.util.concurrent.atomic.AtomicLong` import → `mvn_exit=1`，RESTORE_OK=True。
  - CASE_3 删除 `@Provides provideBattleIdGenerator` 方法块 → `mvn_exit=1`，RESTORE_OK=True。
  - `FINAL_RESTORED_TEST_exit=0`、`RED_SUMMARY=ALL_OK`；恢复后 `git status --short` 为空。
  - 注：首轮用不带 `-am` 的 `mvn -pl central-server` 时依赖解析失败导致编译错误，已按 `-am` 重跑；FINAL exit=0 证明命令本身可成功、CASE 失败来自语义锁。

本地 commit（3 个，全部不 push、未 push）：
- `3fdd4101` 阶段 0：change 产物（spec delta / design / tasks / proposal）。
- `fb974815` 阶段 1-3：生产代码 + 测试改造 + 语义锁。
- 阶段 4-5 收尾 commit（本次提交：tasks.md 勾选与验证证据），hash 由最终回复给出。

change 保持 ACTIVE 待用户手动 push 后归档；6.1 已于 2026-11-28 销项（见文末销项结论）。

## 6. 【待确认】

- [x] 6.1 未来「引导战 CS 建战入口」SHALL 复核所有发号入口仍收口到全局 actor；
  该入口当前不存在、无法真机实证，**【待确认】**，AI 无法代跑，保留未勾选
  （见 design.md【待确认】）。

## 验证步骤

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"

# 定向
mvn -pl central-server -am "-Dtest=BattleIdGeneratorTest,BattleIdGeneratorContractTest,BattleReconciliationServiceTest,CentralBattleChainWiringTest,CentralProcessGraphSmokeTest,CentralServerLayerContractTest" -Dsurefire.failIfNoSpecifiedTests=false test

# 全量
mvn clean test
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / enum-switch（A10）；`src/test/java` 的热更形态按规范豁免，但本轮改造
  SHALL 主动去掉线程池 lambda。
- SHALL NOT 引入 `getInstance()` / 容器反查 / 反射字段注入（A2）。
- SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 判据、SHALL NOT 向
  `di_contract_allowlist.txt` 新增放行条目。
- 结构变更（P1 字段类型 / 新增方法、P6 implements）SHALL 按停服更新发布，
  SHALL NOT 走热更 patch。
- C++ 与 Unity 目录只读，SHALL NOT 写入；无 C++ 语义变更，不适用知识库回写
  （归档说明注明）。

## 6.1 销项结论（2026-11-28）

原 6.1 的前提「引导战 CS 建战入口当前不存在、无法真机实证」已被后续实施型 change
`port-cs-guide-battle-creation-entry`（2026-11-28 已归档）推翻：该 change 补齐了引导战
CS 建战入口，并由 `GuideBattleEntryContractTest#s2_nextShallOnlyReachGlobalActorPaths`
全库扫描生产 `battleIdGenerator.next()` 调用点、断言每个入口都落在全局 actor 可达路径
（具名 `GuideBattleCommand` → `commandSink` → 全局 actor），且经 S2 真红破坏点验证。
故 6.1 销项，SHALL NOT 再写成「待确认」。

**真机联调仍留【待确认】**（见 port change 3.1 / 本 change design.md【待确认】），
SHALL NOT 写成「全链路已验证」。本 change 为纯工程化 / 重构，无 C++ 语义变更，
按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用按 server token 回写知识库。

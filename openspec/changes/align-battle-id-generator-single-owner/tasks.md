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

- [ ] 1.1 `BattleIdGenerator` SHALL `implements ProcessService`，补 import 与类级
  Javadoc（写明进程级单线程归属）；落点：`battle/`。
- [ ] 1.2 `AtomicLong` SHALL 降级为普通 `long`：`next()` 前自增、`raiseTo()` 取大值、
  `current()` 直读；删除 CAS 循环与 `java.util.concurrent.atomic` import；
  SHALL NOT 残留 `Atomic*` / `synchronized` / `volatile` / 显式锁。
- [ ] 1.3 定向复核 `BattleIdGeneratorTest` 三个用例仍绿（改造见 3.1）。

## 2. DI 图覆盖（D3 / A2 / A6）

- [ ] 2.1 `CentralSingletonModule` 增加 `@Provides @Singleton static BattleIdGenerator
  provideBattleIdGenerator(BattleManager)`，返回 `battleManager.getBattleIdGenerator()`；
  `BattleManager` 增加 public getter 并注明「供编译期 DI 图转发，SHALL NOT 用于业务取号」。
- [ ] 2.2 实证覆盖率门禁把发号器判为 compliant（非 allowlist 放行），且 SHALL NOT
  修改 `check_di_contract_coverage.py` 判据、SHALL NOT 向
  `di_contract_allowlist.txt` 新增条目。

## 3. 测试与语义锁（D4 / A10）

- [ ] 3.1 `BattleIdGeneratorTest` 的 `concurrentNextProducesUniqueIds` 改为单线程
  「连续发号严格递增且无重复」，去掉线程池 / `CountDownLatch` / lambda 依赖；
  `BattleReconciliationServiceTest` 的 `current()` 断言不变。
- [ ] 3.2 新增独立文件 `BattleIdGeneratorContractTest`：源码检查
  `implements ProcessService`、`CentralSingletonModule` 含 `provideBattleIdGenerator`、
  `BattleIdGenerator.java` 不含并发 API 与 CAS 循环；并断言
  `next()` 严格递增、`raiseTo` 只升不降。
- [ ] 3.3 复核 `*LayerContractTest` 与 `CentralBattleChainWiringTest` 仍绿
  （三处共享同一发号器断言不因 getter / `@Provides` 变化而失效）。

## 4. 全量回归与真红（A10 / 发布口径）

- [ ] 4.1 `mvn clean test` + `python scripts/ci/check_all.py`（9 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [ ] 4.2 真红：删除 `implements ProcessService`、恢复 `AtomicLong`、删除
  `@Provides provideBattleIdGenerator` 三个破坏点 SHALL 各自令语义锁测试 FAIL，
  字节级恢复后 SHALL GREEN。
- [ ] 4.3 复核 `check_all.py` 第 5 步 hotswap-shape 与第 6 步 structural diff
  （P1/P6 结构变更登记为停服更新，report 模式不阻断）。

## 5. 逐阶段本地 commit 与收尾

- [ ] 5.1 逐阶段本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档；
  tasks.md 勾选并写入验证证据与 commit hash。

## 6. 【待确认】

- [ ] 6.1 未来「引导战 CS 建战入口」SHALL 复核所有发号入口仍收口到全局 actor；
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

# Tasks：activate-battle-full-chain（实施阶段）

本 change 由前序归档 `2026-11-26-wire-central-battlemanager-dependencies` 的
「越界登记」派生，按 `移植文档沉淀规则.md` 规则 5 建立。2026-11-26 按用户裁定
先建登记态 change；2026-11-27 用户裁定进入实施阶段，按以下分阶段清单逐项落地，
每阶段独立验证、独立本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

实施口径（用户 2026-11-26 / 2026-11-27 裁定）：删除零调用死工厂（只删
`CentralMiscConfiguration`）、C++ 语义对齐纳入本 change（SHALL NOT 另开 change）、
匹配节拍按 C++ 结论收敛；详见 `design.md` D2 / D3 / D5。

## 0. 实施前实证复核（重做，防止其它 change 已顺手接线）

- [x] 0.1 复核 `MatchmakingService.java:60/70-72/434-438` 的 7 个字段与
  `defaultGateServerId` 仍零注入（全库 Grep setter / configure / 反射注入点）。
- [x] 0.2 复核 `BattleManager.java:28-49` 的 6 个业务依赖仍零注入。
- [x] 0.3 复核 `CentralMiscConfiguration` 仍全库零调用、
  `SsAskRegisteHandler.java:27` 的 `sceneServerRegistry` 仍零注入。
- [x] 0.4 复核 `CentralRuntimeBootstrap.java:214` 的 `BattleIdGenerator` 仍只注入
  对账服务，`MatchmakingService` / `BattleManager` 字段仍 null。
- [x] 0.5 复核 `logs/central-server*.log` 里 `BATTLE_FLOW` / `BATTLE_FINISH` /
  `Async state timeout` / `Cleaning up expired battle` 仍 0 命中。

## 1. 实施阶段前置动作（D3 / `skip_specs`）

- [x] 1.1 删除 `openspec/changes/activate-battle-full-chain/.openspec.yaml` 的
  `skip_specs: true`，使本 change 可承载 spec delta。
- [x] 1.2 只读考古 `cpp_lastwar/CentralServer/`（`CSBattleMgr_AskHandler.cpp` /
  `CMatchMgr.cpp` / `CSBattle.cpp` / `CSKernel` GSID 基准），产出 C++ 结论；
  触及文件：`openspec/changes/activate-battle-full-chain/design.md` 的
  「C++ 语义实证结论」与【待确认】章节。
- [x] 1.3 新增 `openspec/changes/activate-battle-full-chain/specs/` delta：
  匹配节拍对齐 requirement 与 GSID 单一来源 requirement，各含 `#### Scenario:`；
  每个 Scenario SHALL 在本文件有对应命名验收项 / 测试任务（openspec config.yaml
  tasks rules），映射见 5.4。
- [x] 1.4 按 C++ 结论订正 `design.md` D3 / D5 与 `proposal.md` What Changes，
  SHALL NOT 把未实证的 C++ 行为写成确定结论。

## 2. 进程级对象构造与死工厂治理（D2 / A6）

- [x] 2.1 删除 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/CentralMiscConfiguration.java`
  （全库零调用死工厂），同步清理其 import 引用；落点：`central-server/.../config/`。
- [x] 2.2 在 `central-server/.../bootstrap/CentralRuntimeBootstrap.java` 显式构造
  `SceneServerRegistry`（`new SceneServerRegistry()`），并注入
  `SsAskRegisteHandler` 与 `MatchmakingService` / `BattleManager`；落点：`bootstrap/`。
- [x] 2.3 在同一装配段构造 `MatchMgr`（`new MatchMgr(mapLogicCfgManager,
  matchAiFillWaitConfig)`），注入 `MatchmakingService` 与 `BattleManager`；
  `MatchmakingService.init()` SHALL 注册 `setMatchedHandler(this)`，装配顺序 SHALL
  保证 init() 在 matchMgr 注入之后；落点：`bootstrap/`。
- [x] 2.4 构造 `JdbcUserHeroRepository(jdbcTemplate)` / `MatchAiFillWaitConfig` /
  `CsCfgManager` / `CsUserCfgManager` 依赖后构造 `HeroOwnershipService`，
  注入 `MatchmakingService`；落点：`bootstrap/` 与 `hero/`。
- [x] 2.5 构造 `BattleSettlementService` / `BattleRewardProperties` /
  `QuestManager` 依赖并注入，使 `BattleManager.completeBattleFromSceneResult`
  的结算链可用；落点：`bootstrap/` 与 `battle/`。

## 3. 字段注入（D6 / A4）

- [x] 3.1 扩展 `central-server/.../service/MatchmakingService.java` 的
  `configure(...)`（或构造器），注入 7 个字段与 `defaultGateServerId`；
  删除各处 `!= null` 静默短路，由真实接线取代；落点：`service/`。
- [x] 3.2 扩展 `central-server/.../battle/BattleManager.java` 的显式注入，
  覆盖 `config` / `userService` / `battleSettlementService` / `battleIdGenerator` /
  `sceneServerRegistry` / `matchMgr`；SHALL NOT 改 `implements ProcessService`
  与 `HashMap` / `long` 集合类型；落点：`battle/`。
- [x] 3.3 扩展 `central-server/.../battle/BattleSettlementService.java` 的显式注入，
  覆盖 4 个业务依赖；落点：`battle/`。
- [x] 3.4 给 `central-server/.../handler/SsAskRegisteHandler.java` 补
  `configure(SceneServerRegistry)`，使 SS 注册真正写表；落点：`handler/`。
- [x] 3.5 复核 `SsAskRegisteHandler` 注册表的 (ssid, channel) 唯一归属（A5），
  歧义 SHALL 报错而非误投；落点：`connection/SceneServerRegistry.java` 与 `handler/`。

## 4. battleId 单点发号与 GSID 单一来源（D4 / D5 / A7 / A8）

- [x] 4.1 `CentralRuntimeBootstrap.java` 只构造一次 `BattleIdGenerator`，
  注入 `MatchmakingService` / `BattleManager` / `BattleReconciliationService`
  三处；SHALL NOT 各自 `new`；落点：`bootstrap/`。
- [x] 4.2 `defaultGateServerId` SHALL 从
  `common/src/main/resources/ServerConfig.xml` 的 `gate.server.id` 读取，
  SHALL NOT 保留默认 0；落点：`bootstrap/` 与 `service/MatchmakingService.java`。
- [x] 4.3 `SsAskRegisteHandler.BASE_GS_ID` 硬编码 SHALL 收敛到同一配置键，
  SHALL NOT 维护第二套常量；落点：`handler/SsAskRegisteHandler.java`。

## 5. C++ 语义对齐（D3）

- [x] 5.1 按 1.2 的 C++ 结论对齐匹配节拍（`UpdateMatchMgrTask` 1000ms /
  `ProcessMatchingTask` 2000ms vs C++ `c_matcherDelay=100`），SHALL 单独评估
  行为变更、SHALL 同步 `CentralProcessGraphEntry.java` 的间隔常量与既有
  `CentralPeriodicTaskTest` 断言；落点：`bootstrap/`、`global/` 与
  `central-server/src/test/java/.../global/`。
- [x] 5.2 对齐 GSID 基准与 `AskRegisteRet.basegsid`，SHALL 与 `gate.server.id`
  单一真值一致；落点：`handler/SsAskRegisteHandler.java` 与
  `config/cs/` 配置读取。
- [x] 5.3 把 spec delta 的 Scenario 逐条映射到本文件命名验收项 / 测试类，
  SHALL NOT 留下无测试的 Scenario；落点：`tasks.md` 与
  `central-server/src/test/java/.../`。
- [x] 5.4 Scenario → 命名验收项/测试映射表（见下）落盘并逐条复核（S1–S4）。

### Scenario → 命名验收项/测试映射（1.3 / 5.3 / 5.4）

| Scenario | 命名验收项 | 测试类 / 方法（名称或短注释携带相同引用） |
|---|---|---|
| S1 匹配节拍常量 SHALL 为 100ms | 5.1 常量收敛 | `MatchCadenceAlignmentTest#s1_matchCadenceConstantsShallBe100ms` |
| S2 真红拒绝节拍回退 | 6.2 真红 | `MatchCadenceAlignmentTest#s2_redWhenCadenceRevertsToLegacyInterval` |
| S3 GSID 三处 SHALL 同源且无第二套常量 | 4.2 / 4.3 / 5.2 | `GsidSingleSourceTest#s3_gsidShallShareSingleConfigKey` |
| S4 真红拒绝 GSID 回退 | 6.2 真红 | `GsidSingleSourceTest#s4_redWhenGsidRevertsToZeroOrHardcoded` |

## 6. 定向测试与真红

- [x] 6.1 新增定向测试覆盖：匹配达成回调注册、`createBattle` 不再 NPE、
  SS 注册表写入、battleId 三处共享、GSID 单一来源、结算链可用；另含
  `MatchCadenceAlignmentTest`（S1 / S2）与 `GsidSingleSourceTest`（S3 / S4）
  两个语义锁测试类；落点：`central-server/src/test/java/.../bootstrap/`、
  `central-server/src/test/java/.../service/` 与 `.../global/`。
- [x] 6.2 真红验证（每个语义锁测试 SHALL 命名确切生产破坏点并要求 FAIL）：
  - 破坏 `CentralRuntimeBootstrap` 的 `setMatchedHandler` 注册 → 回调注册测试 FAIL；
  - 破坏 `SsAskRegisteHandler.configure(...)` 的装配调用 → 注册表写入测试 FAIL；
  - 破坏三处共享发号器（改回各自 `new`）→ 单点发号测试 FAIL；
  - 破坏 `MATCH_MGR_UPDATE_INTERVAL_MILLIS`（改回 1000L）→
    `MatchCadenceAlignmentTest` 的 S2 SHALL FAIL；
  - 破坏 `gate.server.id` 读取（改回常量 0 或 `BASE_GS_ID` 硬编码）→
    `GsidSingleSourceTest` 的 S4 SHALL FAIL。
  恢复后 SHALL 全部 GREEN，并做字节级恢复校验。
- [x] 6.3 既有定向回归：`CentralRuntimeWiringTest` /
  `CentralProcessGraphSmokeTest` / `CentralServerLayerContractTest` /
  `BattleManagerSceneFinishBattleTest` / `MatchmakingServiceCreateBattleTest`
  SHALL 全部通过。

### 验证证据（阶段 6，2026-11-27）

基线 commit：`748e885e`（接线主体）；以下测试含其后的新增测试文件（工作树，尚未提交）。全量回归的最终 commit hash 由 7.1 记录。

| 验证项 | 命令 | 退出码 | 用例数 / 结果 |
|---|---|---|---|
| 定向回归（6.1/6.3） | `mvn -pl central-server -am "-Dtest=CentralBattleChainWiringTest,MatchCadenceAlignmentTest,GsidSingleSourceTest,CentralRuntimeWiringTest,CentralProcessGraphSmokeTest,CentralServerLayerContractTest,BattleManagerSceneFinishBattleTest,MatchmakingServiceCreateBattleTest,SceneServerRegistryTest,BattleSettlementServiceTest" -Dsurefire.failIfNoSpecifiedTests=false test` | 0 | 40 / 全绿 |
| 真红 CASE_1 回调注册 | `-Dtest=CentralBattleChainWiringTest#matchedHandlerShallBeRegistered` | 1 | 1 FAILURE |
| 真红 CASE_2 handler 装配 | `-Dtest=CentralBattleChainWiringTest#sceneServerRegistryShallBeShared` | 1 | 1 FAILURE |
| 真红 CASE_3 共享发号器 | `-Dtest=CentralBattleChainWiringTest#battleIdGeneratorShallBeShared` | 1 | 1 FAILURE |
| 真红 CASE_4 节拍回退 | `-Dtest=MatchCadenceAlignmentTest` | 1 | 2 FAILURES |
| 真红 CASE_5 GSID 回退 | `-Dtest=GsidSingleSourceTest` | 1 | 2 FAILURES |
| 字节级恢复校验 | sha256 比对：`CentralRuntimeBootstrap.java`=`f8d610059b16074a…`、`CentralProcessGraphEntry.java`=`318ba15275065ade…` | 0 | 5/5 恢复一致 |
| 恢复后全绿 | 同定向回归命令 | 0 | 40 / 全绿 |
| A10 形态门禁 | `python scripts/ci/check_hotswap_shape.py` | 0 | violations=0 |
| 空白检查 | `git diff --check` | 0 | 无违规 |

真红破坏点（每个 SHALL 命名确切生产行）：

- CASE_1 `CentralRuntimeBootstrap.java` 的 `matchmakingService.init();` → 注释掉。
- CASE_2 `CentralRuntimeBootstrap.java` 的 `registeHandler.configure(sceneServerRegistry, gateServerId);` → 注释掉。
- CASE_3 `CentralRuntimeBootstrap.java` 的 `matchmakingService.configure(battleManager, battleIdGenerator, …)` → `battleIdGenerator` 换成 `new BattleIdGenerator()`。
- CASE_4 `CentralProcessGraphEntry.java` 的 `MATCH_MGR_UPDATE_INTERVAL_MILLIS = 100L` → `1000L`。
- CASE_5 `CentralRuntimeBootstrap.java` 的 `int gateServerId = configXml.intConfig(config, "gate.server.id", 1);` → `int gateServerId = 0;`。


## 7. 全量回归与文档沉淀

- [x] 7.1 `mvn clean test` + `python scripts/ci/check_all.py`（9 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [x] 7.2 派 `doc-syncer`（token=`cs`）回写 `docs/cppToJava/servers/central/`；
  无 C++ 语义变更的部分 SHALL 在归档说明注明。
- [x] 7.3 逐阶段本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档；
  另开 change 登记 `CentralBattleConfiguration` 死工厂与 `ProcessMatchingTask`
  自造队列（A6）。

### 验证证据（阶段 7.1，2026-11-27）

基线 commit：`3a3ac67c`（阶段 6）；以下验证在其后的工作树（含 2 个测试适配文件、
`doc-syncer` 的 cs 知识库文档、新登记态 change）上执行，阶段 7 提交 hash 由 `git log -1` 记录。

| 验证项 | 命令 | 退出码 | 结果 |
|---|---|---|---|
| 全量回归 | `mvn clean test` | 0 | Reactor 9/9 SUCCESS（common / scene-server / gate-server / login-server / central-server / balance-server / robot-client / all-in-one 全绿） |
| 定向回归 | `mvn -pl central-server -am "-Dtest=<10 类>" -Dsurefire.failIfNoSpecifiedTests=false test` | 0 | 40 例全绿（阶段 6 证据） |
| 9 步 CI 门禁 | `python scripts/ci/check_all.py` | 0 | ALL CHECKS PASSED：encoding 2895 文件 / language 1568 / battle-no-lock 664 / di-contract violations=0 / hotswap-shape --all 1248 文件 violations=0 / structural P1 6 处 report / spotless:check / checkstyle:check / layer contract tests |
| change 校验 | `openspec validate --changes` | 0 | 8 passed / 0 failed（含新登记态 change） |
| 主 spec 校验 | `openspec validate --specs` | 0 | 125 passed / 0 failed（2 条存量 `overview` placeholder warning，与本 change 无关） |
| 空白检查 | `git diff --check` | 0 | 无违规 |
| 文档沉淀 | `doc-syncer`（token=`cs`） | — | 新增 `docs/cppToJava/servers/central/details/01-*.md` + 更新 `00-索引.md`，主 agent 已复核 |

P1 结构变更（hotswap-structural report，按停服更新发布）：`BattleManager` / `MatchmakingService`
字段类型收敛、`SceneServerRegistry` 新增 `LOGGER`、`SsAskRegisteHandler` 新增 configure 与
`baseGsId`、删除 `MatchmakingService.configure(BattleManager)` 旧签名；已在 design.md 第 18 项
登记，SHALL NOT 走热更 patch。

全量回归期间发现并修复的两处既有测试适配（均为删除 null 短路 / 死工厂后的规模变化）：

- `MatchmakingServiceBattleSeatPosInfoTest#seatMatchesCreateBattle` 改用 `configure(...)` 注入全部依赖。
- `InjectionAnnotationMigrationTest` 的 `MIN_NAMED_IMPORT_FILES` 由 14 同步为 13
  （删除零调用死工厂 `CentralMiscConfiguration` 后 `@Named` import 文件数下降；下限语义仍为
  「JSR-330 覆盖规模未倒退」）。


## 8. 真机联调【待确认】

- [ ] 8.1 真机 robot-client 全流程联调：登录 → 匹配 → 建战 → 选英雄 → 加载 →
  移动 / 技能 → 结算，抓取 `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志作为实证。
  **【待确认】** AI 无法代跑，保留未勾选；SHALL NOT 写成「全链路已激活」。

## 验证步骤（实施阶段）

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"

# 定向（按触达模块）
mvn -pl central-server -am "-Dtest=XxxTest" -Dsurefire.failIfNoSpecifiedTests=false test

# 全量
mvn clean test
python scripts/ci/check_all.py
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 本 change SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 判据、
  SHALL NOT 向 `di_contract_allowlist.txt` 新增放行条目。
- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / enum-switch（A10）。
- SHALL NOT 恢复 `ConcurrentHashMap` / `AtomicLong` 到 `BattleManager`；
  SHALL NOT 引入 `getInstance()` / 容器反查 / 反射字段注入（A2）。
- SHALL NOT 删除 `CentralBattleConfiguration` / `ProcessMatchingTask`（另开 change 登记）。
- 激活流程属重大行为变更（P1 结构变更），SHALL 按停服更新发布，
  SHALL NOT 走热更 patch。
- C++ 与 Unity 目录只读，SHALL NOT 写入。

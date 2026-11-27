# Tasks：register-central-battle-chain-residual-gaps（实施阶段）

本 change 由活动 `activate-battle-full-chain` 实施阶段「不静默扩范围」派生的越界登记，
按 `移植文档沉淀规则.md` 规则 5 建立。2026-11-27 用户裁定进入实施阶段：一路做到阶段 5、
按 C++ 实证删除整条自造匹配链、6.1 真机联调保留未勾选；每阶段独立验证、独立本地
commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

## 0. 实施前实证复核（防止其它 change 已顺手处理）

- [x] 0.1 全库 Grep 复核 `CentralBattleConfiguration` 仍零调用（仅类声明 + 归档文档）。
- [x] 0.2 复核 `SsToCsHeartbeatHandler.sceneServerRegistry` 仍零注入、
  `:56` 的 `!= null` 静默短路仍在。
- [x] 0.3 复核 `ProcessMatchingTask` / `waitingPlayers` 队列仍是 C++ 无对应的自造路径，
  `CentralRuntimeBootstrap` 仍注册第三个 periodicTask。
- [x] 0.4 复核 `scene-server` 全库 `basegsid` 仍零命中。

## 1. 实施阶段前置动作

- [x] 1.1 删除本 change `.openspec.yaml` 的 `skip_specs: true`，补对应 spec delta
  （心跳注册接线 / 死代码清零 requirement，各含 `#### Scenario:`），
  每个 Scenario SHALL 在本文件有对应命名验收项 / 测试任务（见 1.3 映射表）。
- [x] 1.2 按 `移植文档沉淀规则.md` 完成 C++ 考古（token=`cs`），确认自造队列在 C++
  全库确无调用点，SHALL NOT 把未实证行为写成确定结论。
- [x] 1.3 把 spec delta 的 Scenario 逐条映射到本文件命名验收项 / 测试类，
  SHALL NOT 留下无测试的 Scenario（映射表见下）。

### Scenario → 命名验收项/测试映射（1.1 / 1.3）

| Scenario | 命名验收项 | 测试类 / 方法（名称或短注释携带相同引用） |
|---|---|---|
| S1 心跳 SHALL 保持实例在 60s 阈值内可选 | 3.3 | `SsHeartbeatRegistryWiringTest#s1_heartbeatShallKeepInstanceSelectable` |
| S2 真红拒绝心跳接线回退 | 5.1 真红 | `SsHeartbeatRegistryWiringTest#s2_redWhenHeartbeatWiringReverts` |
| S3 死代码 SHALL 零残留 | 2.1 / 4.2 | `CentralDeadCodeHygieneTest#s3_deadCodeShallBeRemoved` |
| S4 真红拒绝死代码回退 | 5.1 真红 | `CentralDeadCodeHygieneTest#s4_redWhenDeadCodeReturns` |

## 2. 死工厂治理（D2 / A6）

- [x] 2.1 删除 `central-server/.../config/CentralBattleConfiguration.java`，
  同步清理 import 引用；落点：`config/`。
- [x] 2.2 复核删除后 `InjectionAnnotationMigrationTest` 的 `@Named` / `@Inject` import
  文件下限断言（该门禁统计全库规模，删除合法文件 SHALL 同步调整下限并注明原因）。

  复核结论（2026-11-27）：`CentralBattleConfiguration` 无 `javax.inject` import，
  删除后 `@Named` / `@Inject` import 文件数不变；`InjectionAnnotationMigrationTest`
  3 例通过（exit 0），下限 `MIN_NAMED_IMPORT_FILES=13` / `MIN_INJECT_IMPORT_FILES=50`
  SHALL NOT 调整。命令：`mvn -pl central-server -am "-Dtest=InjectionAnnotationMigrationTest"
  -Dsurefire.failIfNoSpecifiedTests=false test`。

## 3. 心跳注册接线（D3 / A4 / A5）

- [x] 3.1 给 `SsToCsHeartbeatHandler` 补 `configure(SceneServerRegistry)`，
  删除 `:56` 的 `!= null` 静默短路；落点：`handler/`。
- [x] 3.2 `CentralRuntimeBootstrap` 用与 `MatchmakingService` / `SsAskRegisteHandler` /
  `BattleManager` 共享的同一 `SceneServerRegistry` 实例调用该 configure；落点：`bootstrap/`。
- [x] 3.3 新增定向测试：SS 心跳后 `touchPing` 刷新 `lastPingTimeMillis`，
  60s 阈值内 `selectLeastLoadedSsid()` SHALL 仍可选中该实例（S1）；
  落点：`handler/` 与 `connection/`。

## 4. 自造队列评估与清理（D4 / A6）

- [x] 4.1 按 1.2 的 C++ 结论评估 `ProcessMatchingTask` / `waitingPlayers` 删除的下行影响，
  SHALL 单独评估行为变更、SHALL 同步 `CentralProcessGraphSmokeTest` 断言；
  落点：`bootstrap/`、`service/` 与 `handler/`。评估结论：C++ 无对应 + Java 无真实
  客户端调用方，确认删除（用户 2026-11-27 裁定）。
- [x] 4.2 删除整条路径：`ProcessMatchingTask.java`、`MatchmakingService` 的老队列字段与
  `startMatchmaking` / `cancelMatchmaking` / `getMatchmakingStatus` / `processMatching` /
  `addPlayerToQueue` / `removePlayerFromQueue` 方法、`MatchmakingHandler` 的 JSON 命令路径
  与其工厂 / bootstrap 装配、`CentralProcessGraphEntry` 的第三个 periodicTask 与
  `MATCHING_INTERVAL_MILLIS` 常量；SHALL NOT 留下死代码（S3）。

  跨 change 联动登记（2026-11-27，非激活改动混批）：删除 `MATCHING_INTERVAL_MILLIS` 后，
  `activate-battle-full-chain` 的 `specs/match-cadence-alignment/spec.md` 与
  `MatchCadenceAlignmentTest` 引用失效，SHALL 同步收敛为「唯一匹配判定常量」口径
  （S1/S2 编号与语义锁保留，非降低门禁）；`CentralProcessGraphSmokeTest` 的
  periodicTask 计数由 3 同步为 2。该联动是编译依赖 + 契约一致性的必然要求，
  已在本阶段显式登记，SHALL NOT 静默放过。

## 5. 全量回归与文档沉淀

- [x] 5.1 `mvn clean test` + `python scripts/ci/check_all.py`（9 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`；
  真红验证 S2 / S4 两个破坏点 SHALL FAIL 并字节级恢复后 GREEN。

  验证证据（2026-11-27，JDK 21.0.12 `openjdk version "21.0.12"`）：
  - `mvn clean test`：BUILD SUCCESS，8 模块全 SUCCESS（common / scene-server /
    gate-server / login-server / central-server / balance-server / robot-client /
    all-in-one），Total time 04:08。
  - `python scripts/ci/check_all.py`：9 步 ALL CHECKS PASSED（encoding 2899/0、
    language 1566/0、battle-no-lock 664/0、di-contract violations=0/stale=0、
    hotswap-shape 1244/0、hotswap-structural report、spotless、checkstyle、
    layer-contract gate tests）。第 6 步 report 模式列出 5 个 P1 结构变更
    （删 `MATCHING_INTERVAL_MILLIS` 字段 / 删 `matchmakingHandler()` 工厂 /
    新增 `configure(SceneServerRegistry)` / 删 7 个老队列方法 / 删 3 个老队列字段），
    与 design.md 第 18 项「按停服更新发布、SHALL NOT 走热更 patch」登记一致，非 patch 阻断项。
  - `openspec validate --changes` 8 passed / 0 failed（exit 0）；
    `openspec validate --specs` 125 passed / 0 failed（exit 0，仅存量 overview /
    requirement 长度 WARNING，本 change 两条 delta 无新增告警）；`git diff --check` exit 0。
  - 真红（阶段 4 收尾边界）：5 个生产破坏点（注释 `touchPing` / 删心跳 `configure` /
    恢复 `!= null` 短路 / 恢复 `CentralBattleConfiguration` / 恢复 `MATCHING_INTERVAL_MILLIS`）
    逐个对应语义锁测试 FAIL（`mvn_exit=1`），字节级恢复校验 `RESTORE OK bytes-identical`
    / `RESTORE OK file-absent`，恢复后 37 例定向全绿、工作树干净。

- [x] 5.2 若产生 C++ 语义结论，派 `doc-syncer`（token=`cs`）回写
  `docs/cppToJava/servers/central/`；无 C++ 语义变更的部分 SHALL 在归档说明注明。

  文档沉淀（2026-11-27，`doc-syncer`，server token=`cs`）：产出 3 个 `.md` ——
  - 新建 `details/02-匹配与注册-建战全链路残留缺口清理.md`：按 details/01 的 9 段
    固定结构，承载三条 Java 结论（删整条自造匹配链 / 心跳注册接线 / 死工厂清零）
    + C++ 绝对路径行号 + 改动文件清单 + S1–S4 语义锁 + 5.1 证据 + 【待确认】2 条。
  - `details/01` 文末纯追加「后续结论（residual change 2026-11-27，只增不覆盖）」
    小节（+40 行，原【待确认】/「越界发现」段落文字一字未动）。
  - `00-索引.md` 登记 details/02 条目（+4 行，既有条目不变、未重编号）。
  - 主 agent 复核：`git diff --stat` 纯增 44 行、`git diff --check` exit 0、
    details/01 为 `@@ -333,3 +333,43 @@` 纯追加；C++ 新增行号抽查实测命中
    （`CSSSInfo.cpp:58` `ResetPing()` 定义、`CSUser.cpp:516` `ResetPingTimer()`、
    `CSKernel_MainThread.cpp:156` `OnMsgFromSS_AskPing` 内 `piSSInfo->ResetPing()`、
    `CMatchMgr.h:25` `mAllMatchList[eMatchType_Total]`）；三文件纯 LF / UTF-8 无 BOM。
  - cs 知识库尚无主文档 / 对照表，按 `移植文档沉淀规则.md` 规则 1.5「不预造空文档」
    只做上述三项；【待确认】2 条（`basegsid` SS 侧零消费、真机联调 6.1）显式保留，
    SHALL NOT 写成「全链路已激活 / 已验证」。

- [x] 5.3 逐阶段本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后归档。

  本地 commit（5 个，全部不 push、未 push）：
  - `20e10af2` 阶段 1 前置动作（skip_specs / spec delta / C++ 结论订正 / Scenario 映射）
  - `7fd68a99` 阶段 2 删除零调用死工厂 `CentralBattleConfiguration`
  - `2cd301c0` 阶段 3 SS 心跳接线到实例注册表并补语义锁测试
  - `ade01e23` 阶段 4 删除整条 Java 自造匹配链（D4/A6）+ 跨 change 联动
  - 阶段 5 收尾 commit（本次提交：`tasks.md` 勾选与证据 + cs 知识库 3 个文档），
    hash 由最终回复给出（commit 时产生，先于本文件无法自引用）。
  - change 保持 ACTIVE；6.1 真机联调按用户裁定保留未勾选（AI 无法代跑）。

## 6. 真机联调【待确认】

- [ ] 6.1 真机 robot-client 全流程联调，实证 `AskRegisteRet.basegsid` 的 SS 侧消费口径
  与心跳刷新后的建战选路；**【待确认】** AI 无法代跑，保留未勾选。

## 验证步骤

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

- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / enum-switch（A10）；`src/test/java` 的热更形态按规范豁免。
- SHALL NOT 引入 `getInstance()` / 容器反查 / 反射字段注入（A2）。
- 删除 / 新增方法属 P1 结构变更，SHALL 按停服更新发布，SHALL NOT 走热更 patch。
- C++ 与 Unity 目录只读，SHALL NOT 写入。
- SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 判据、
  SHALL NOT 向 `di_contract_allowlist.txt` 新增放行条目。

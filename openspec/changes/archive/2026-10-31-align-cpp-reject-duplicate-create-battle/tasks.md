## 1. 重复 CreateBattle 改为拒绝（对齐 C++ `eEc_existBattle`）

- [x] 1.1 改 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/EnhancedBattleSessionManager.java`
      的 `createBattleWithId`：battleId 已存在（battleInfo 与 session 均在）时记 warn（含 battleId、mapId）并返回既有 `BattleInfo`
- [x] 1.2 删除 `:76-89` 的 `refreshExistingRuntime` 调用分支
- [x] 1.3 删除 `:96-126` 的「停止旧 session + 注销 + 重建」分支（含 `existingSession.stop()`、`unregisterBattle`、`createStartedRuntime`）

## 2. 删除运行期重装配与特化替换能力

- [x] 2.1 删除 `scene-server/.../battle/manager/BattleSessionRuntimeFactory.java` 的 `refreshExistingRuntime`（`:136`）
- [x] 2.2 删除同文件的 `requiresRuntimeReplacement`（`:150`）；保留 `isGuideBattleRuntimeType` 与 `createBattleSession`
- [x] 2.3 保留 `BattleSession.supportsGuideBattleSpecialization()`（`BattleSession.java:794`），不得连带删除

## 3. 删除 EnterBattle 的占位建战兜底（对齐 C++ `eEC_InvalidBattleID`）

- [x] 3.1 改 `scene-server/.../battle/service/BattleService.java` 的 `ensureBattleForEnter`（`:166`）：
      战斗不存在时不再创建占位战斗，改为返回空并记录 warn（含 battleId、userId）
- [x] 3.2 改 `scene-server/.../battle/manager/EnhancedBattleSessionManager.java` 的 `submitBattleMessage`（`:509-527`）：
      删除 `createBattleWithId(battleId, MATCH, 1002, 10)` 占位创建，改为拒绝该消息并记 warn
- [x] 3.3 改 `scene-server/.../battle/entry/BattleEntryAppService.java`（`:63`）：`ensureBattleForEnter` 返回空时走拒绝流程，
      不进入后续 phase

## 4. 建战响应与加玩家对齐 C++（早退不发响应）

- [x] 4.1 改 `scene-server/.../service/BattleMessageService.java` 的 `handleCreateBattle`：调用 `createBattleWithId` 前先判
      `getBattleInfo(battleId)`，命中既有战斗时跳过 deadline 重置、跳过 `addPlayerToBattle`、跳过 `sendCreateBattleResponse`
- [x] 4.2 校验 `BattleService.java:173` 的 `createBattleWithId` 调用点在拒绝场景下的行为（不得覆盖既有战斗的 deadline）

## 5. 同步测试

- [x] 5.1 删除/改写 `scene-server/src/test/.../BattleSessionRuntimeFactoryTest.java` 的
      `refreshExistingRuntimeShouldRefreshBattleInfo`（`:64`）与 `requiresRuntimeReplacement` 断言（`:182-185`）
- [x] 5.2 补充用例：重复 `CreateBattle` 保持既有战斗不变（地图/导航网格/成员）且不发响应
- [x] 5.3 补充用例：`AskEnterBattle` 指向不存在的 battleId 时被拒绝且不创建任何战斗

## 6. 验证

- [x] 6.1 先导出 JDK 21：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [x] 6.2 定向回归：
      `mvn -pl scene-server "-Dtest=BattleSessionRuntimeFactoryTest,BattleActorRuntimeTest,BattleLifecycleCoordinatorTest" test`
- [x] 6.3 全模块：`mvn test`
- [x] 6.4 `openspec validate align-cpp-reject-duplicate-create-battle` 通过
- [x] 6.5 联调复验：确认日志不再出现 `Refreshed existing battle runtime` / `Recreating battle runtime` /
      `CreateBattle miss detected`，且 EnterBattle 不再先于 CreateBattle 到达

## 7. 归档前文档回写

- [x] 7.1 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`（details 新增/补充、00 索引登记、
      `08-Java迁移代码对照表.md` 把 §15 中「CreateBattle 重复建战」「装配期写入」两条状态更新为已对齐）
- [x] 7.2 复核后提交（不 push）

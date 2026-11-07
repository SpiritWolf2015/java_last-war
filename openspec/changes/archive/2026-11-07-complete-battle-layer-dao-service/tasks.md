> 前置：本仓库默认 `JAVA_HOME` 指向 JDK 11，所有 `mvn` 命令前必须先
> `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 所有路径相对 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`（任务中另注明的除外）。

## 1. 调研与清单定稿

- [x] 1.1 全量核实 dao / service 候选清单（37 个：2 dao + 35 service）、各有无类级 Javadoc、
      既有 `implements`、行尾分布（36 CRLF + 1 LF，无混合）与 controller 反向依赖，写入
      `design.md` 的「类清单定稿」与 Decisions D1-D5；产物落在
      `openspec/changes/complete-battle-layer-dao-service/design.md`

## 2. dao 层声明补齐（落点 `battle/world/`，契约 `battle/layer/`）

- [x] 2.1 `battle/world/UnitRegistry.java`：追加 `implements InBattleDao` 与 import；保留既有
      `implements BattleUnitLookup`；Javadoc 不改（空标记接口不改变职责描述，见 design D5）
- [x] 2.2 `battle/world/PlayerRegistry.java`：同上，保留既有 `implements BattlePlayerLookup`

## 3. service 层声明补齐（落点为各类既有包，契约 `battle/layer/`）

- [x] 3.1 `battle/action/BattleSpecialActionAppService.java`、
      `battle/combat/BattleCombatAppService.java`、`battle/effect/BattleEffectChainService.java`、
      `battle/entry/BattleEntryAppService.java`、`battle/finish/BattleFinishRulesService.java`
      共 5 个类追加 `implements InBattleService` 与 import（Javadoc 不改，见 design D5）
- [x] 3.2 `battle/goods/BattleGoodsRuleService.java`、`battle/goods/BattleGoodsService.java`、
      `battle/move/BattleMovementAppService.java`、`battle/move/BattlePathCacheService.java`、
      `battle/move/MoveRejectStateSyncService.java`、`battle/move/NavigationService.java`、
      `battle/phase/BattlePhaseAppService.java`、`battle/recovery/BattleRecoveryAppService.java`
      共 8 个类同样追加
- [x] 3.3 `battle/service/BattleService.java`、`battle/service/BattleSyncAllBattleInfoService.java`、
      `battle/space/BattleSpaceService.java`、`battle/target/TargetSelectionService.java`
      共 4 个类同样追加
- [x] 3.4 `battle/system/` 下 15 个类同样追加：`ActionStateSyncSystem`、`BattleEffectTickSystem`、
      `BattleGuideEventService`、`BattleHurtRuleService`、`BattleNotifyService`、
      `BattlePassiveTickSystem`、`BattleRobotAiTickSystem`、`BattleSightTickSystem`、
      `BattleSpawnSystem`、`BattleUnitEventBridgeService`、`BattleUnitTickSystem`、
      `MovementSyncSystem`、`RobotAiSystem`、`SightSystem`、`SkillStateSyncSystem`
- [x] 3.5 `battle/world/BattlePlayerMembershipService.java`（LF 行尾，按 LF 构造）、
      `battle/world/BattlePlayerRuntimeService.java`、`battle/world/BattleWorldLifecycleService.java`
      共 3 个类同样追加
- [x] 3.6 复核 37 个类无重复声明、无漏项、无整文件行尾变化（`git diff --check` / `git diff --stat`）

## 4. 契约静态检查扩充（落点 `scene-server/src/test/java/.../battle/layer/`）

- [x] 4.1 `BattleLayerContractTest.java`：新增 `DAO_CLASSES` / `SERVICE_CLASSES` 清单，
      import 全部 37 个类，保留既有 controller / pojo 清单
- [x] 4.2 新增「所有纳入类恰好实现一个层次契约」与「service / dao 各自只声明对应单层」断言
- [x] 4.3 新增依赖单向断言：遍历字段、构造参数、方法参数与返回类型；
      service 层 SHALL NOT 引用 controller 层实现类型，dao 层 SHALL NOT 引用 controller / service 层
- [x] 4.4 保留既有 6 个用例（契约为空标记、pojo 不反向依赖、controller 不持状态容器、
      两场战斗 pojo 隔离等），不削弱原断言

## 5. 验证

- [x] 5.1 每个 `mvn` 命令前置 JDK 21 导出（见文件头）
- [x] 5.2 `mvn -pl scene-server "-Dtest=BattleLayerContractTest,BattleMessageRouterTest,BattleMessageHandlerDispatchTest" test`
- [x] 5.3 最小回归集 `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- [x] 5.4 `mvn -pl scene-server test`（模块全量）
- [x] 5.5 全模块 `mvn test`
- [x] 5.6 `mvn -pl scene-server spotless:apply` → `spotless:check`；`mvn checkstyle:check` 本次改动文件无新增 WARN
- [x] 5.7 `git diff --check` 无行尾空白；37 个 Java 文件 UTF-8 无 BOM、行尾保持（36 CRLF + 1 LF）
- [x] 5.8 `openspec validate complete-battle-layer-dao-service --strict` 与 `openspec validate --changes` 通过

## 6. 收尾

- [x] 6.1 勾选 tasks、同步主 spec（新建 `openspec/specs/battle-layer-dao-service-declaration/spec.md`）、归档
- [x] 6.2 归档说明注明「纯 Java 重构，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步
      SceneServerAnalysis」
- [x] 6.3 本地提交（不 push）


## 验证记录（2026-11-07）

- **5.2 / 5.3 / 5.4**：`mvn -pl scene-server -Dtest=BattleLayerContractTest test` → 10/10 全绿；
  `mvn -pl scene-server test` → **1084 tests / 0 failures / 0 errors**，`BUILD SUCCESS`；
  最小回归集三个类均包含在模块全量中。
- **5.5**：全模块 `mvn test` → 9 个模块 Reactor 全部 `SUCCESS`。
- **5.6**：`spotless:apply` → `spotless:check` 通过，`git diff --stat` 前后一致（38 files, +208/−41）；
  `git diff --check` 无行尾空白错误。`checkstyle:check` 报 12 条存量违规，其中 3 条落在本轮改动文件
  （`BattlePlayerRuntimeService.java:69`、`PlayerRegistry.java:20/74` 的 `[RegexpMultiline]`）为存量
  Javadoc 空行，项目 `Java代码格式规范.md` 规则 28 已决定不批量清理；本轮只加 import 与类声明、
  Javadoc 段落零改动，行号偏移由新增 import 引起，**无新增 WARN**。其余 9 条在无关文件。
- **5.7**：本次改动 38 个 Java 文件全部 UTF-8 无 BOM、工作副本纯 CRLF；无整文件重写。
- **5.8**：`openspec validate complete-battle-layer-dao-service --strict` 通过；
  `openspec validate --changes` → 14 passed / 0 failed。
- **补充实证**：新增的 `serviceDoesNotDependOnController` / `daoDoesNotDependOnUpperLayers` 遍历字段、
  构造参数与方法签名，10 个用例全绿，实证 37 个纳入类无 controller 反向依赖、dao 无上层依赖。
- **6.3**：与归档同一批本地提交完成，未 push。
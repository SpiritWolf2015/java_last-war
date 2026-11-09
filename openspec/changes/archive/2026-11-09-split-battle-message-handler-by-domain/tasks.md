## 1. 建立 artifacts（本轮 · 定稿批）

- [x] 1.1 建 `openspec/changes/split-battle-message-handler-by-domain/` 下 `proposal.md`、`design.md`、
      `tasks.md`、`specs/battle-message-service-segregation/spec.md`（delta 用 `## ADDED Requirements`，
      零语义变更不建 MODIFIED，依据 `fix-battle-spec-purpose-sections` D1）
- [x] 1.2 proposal 写明 Why（<1000 字符）/ What / Capabilities / Impact（含 A1-A9 与
      「change 保持活动不归档」说明）
- [x] 1.3 design 写明 D1-D10、逐方法归属表、共享元素归属、装配 / 测试 / 门禁影响、
      分批计划、Architecture Principles Compliance 16 项

## 2. 前置实测（本轮 · 已完成，作为方案依据）

- [x] 2.1 目标类实测：646 行、`@BattleScope` + `implements InBattleService`、`@Inject` 8 依赖；
      34 方法 = 22 `handleXxx` + 11 `EnterBattleResult` 访问器 + 1 构造器（修正 design「33 个」快照）
- [x] 2.2 调用点实测：93 处（生产 26 / 测试 67）；25 个 `*MessageHandler` 各 1 处委托；
      8 个定向测试类约 32 个 `@Test`
- [x] 2.3 逐方法 → 委托目标矩阵（7 个能力域）与私有辅助方法调用点实测
- [x] 2.4 装配实测：`BattleComponent` / `BattleMessageRoutingModule`（`@Binds @IntoMap @IntKey` 4 表）/
      `GuideBattleMessageRoutingModule` / `SpringBridgeModule`；Dagger 生成各 handler `_Factory`
- [x] 2.5 连带约束核实：P0-1 空标记契约、P1-4 `SERVICE_CLASSES` 门禁、
      `BattleLayerContractTest:543-546` 字段断言、`EnterBattleResult` 限定名引用点

## 3. 方案定稿（本轮 · 全部定稿，不改 Java 代码）

- [x] 3.1 D1：22 个方法归属 7 个 `BattleXxxMessageService`，逐方法 / 落点 / 注入依赖 / 私有元素表定稿
- [x] 3.2 D2：`@BattleScope` + `implements InBattleService` + `@Inject`、落在既有能力域包、不新建包
- [x] 3.3 D3：`EnterBattleResult` 提到 `battle/model/`（批 6 一次性迁移）、3 个私有辅助方法与
      `DEFAULT_MOVE_SPEED` 随组、`battlePhaseAppService` 零调用待核实
- [x] 3.4 D4：facade 全部迁出后删除，不留空壳；门禁清单与字段断言收尾处置
- [x] 3.5 D5：25 个 handler 改注入类型、引导战特化 handler 归批 2
- [x] 3.6 D6：Dagger 装配影响与「每批先跑 `mvn -pl scene-server -am clean compile -DskipTests`」门禁
- [x] 3.7 D7：P1-4 门禁 `SERVICE_CLASSES` 逐批登记、批 8 移除 facade 项
- [x] 3.8 D8：测试影响清单（8 定向测试 / 分发表 / 其余引用）定稿
- [x] 3.9 D9：7 个能力域批 + 1 个收尾批的分批计划与每批固定动作定稿
- [x] 3.10 D10：新增 Java 文件编码 / 行尾 / 格式口径定稿

## 4. 实施批次（留后续轮次，本轮不勾选、不实施）

> 每批固定动作：新建 service → 改对应 handler → `SERVICE_CLASSES` 登记 → 改对应测试 →
> D6 编译验证 → 定向 + 模块全量 + 全模块回归 → spotless / checkstyle / diff --check /
> openspec validate → 单独本地 commit（不 push）。change 全程保持活动。

- [x] 4.1 批 1 · 道具组（4 方法 / 4 handler）：`BattleGoodsMessageService`；试点验证全链路，
      重点 `handleUseGoods` 的 `attack` 方法引用与 `GoodsAbsorbTest` 19 处调用
- [x] 4.2 批 2 · 战斗组（2 / 2）：`BattleCombatMessageService`；核对 `handlePlayerAttack` 多 handler 复用
- [x] 4.3 批 3 · 特殊行为组（2 / 2）：`BattleSpecialActionMessageService`
- [x] 4.4 批 4 · 回生组（1 / 1）：`BattleRecoveryMessageService`；`sendFreeStateSnapshotNow` 回调随组
- [x] 4.5 批 5 · 移动组（3 / 3）：`BattleMovementMessageService`；`resolveBattleSession`、
      `DEFAULT_MOVE_SPEED`（核实 `BattleMovementAppService` 是否已有等价常量）与 C++ 行号注释随组
- [x] 4.6 批 6 · 入场组（1 / 1）：`BattleEntryMessageService`；`EnterBattleResult` 提到
      `battle/model/EnterBattleResult`（`implements InBattlePojo`），改 `BattleEntryAppService`、
      3 个定向测试与 `BattleMessageHandlerDispatchTest` 的限定名引用
- [x] 4.7 批 7 · 玩家状态组（9，最大）：`BattlePlayerStateMessageService`；`resolveHeroCamp`、
      `handleQuickBattleEnd` 的 `submitCommand`、引导战特化 handler；核实 `battlePhaseAppService` 零调用
- [x] 4.8 批 8 · 收尾：删除 `VirtualThreadBattleMessageHandler`、门禁清单与字段断言清理、
      全库残留归零、全量回归、同步主 spec、归档（注明「无 C++ 语义变更，不同步 SceneServerAnalysis」）

## 5. 验证

- [x] 5.1 本轮（纯方案文档，按 `fix-battle-spec-purpose-sections` 先例不跑 mvn）：
      `openspec validate --changes` / `--specs` 通过、tasks 勾选复核、行尾与 git status 复核
- [x] 5.2 后续各批：定向 / 模块全量 / 全模块 `mvn test`、`spotless:check`、`checkstyle:check`、
      `git diff --check`、`openspec validate`（均先 export JDK 21）——由各实施批次勾选
- [x] 5.3 批 8：全库 `VirtualThreadBattleMessageHandler` 残留归零、全部批次回归汇总

## 6. 归档与提交（留后续）

- [x] 6.1 全部实施批次完成、tasks 全勾选后，同步 `battle-message-service-segregation` 主 spec 并归档
- [x] 6.2 归档说明注明：纯 Java 重构、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`
      第 4 节**不适用** `SceneServerAnalysis` 回写
- [x] 6.3 各批单独本地 commit（不 push）；批 8 后报告最终 commit hash

## 验证记录（本轮 · 定稿批）

- 本轮（定稿批）：`openspec validate split-battle-message-handler-by-domain --strict` → valid；
  `--changes` **13 / 0**（新增活动 change）、`--specs` **86 / 0**（主 spec 零改动，change 保持活动）；
  proposal Why 段 591 字符（<1000）；4 个 artifacts 全纯 LF / UTF-8 无 BOM；
  tasks **19 项勾选**（本轮定稿）、**13 项留后续**（实施 8 批 + 验证 2 + 归档 3）。
- 纯方案文档，未跑 mvn / JDK 21（按 `fix-battle-spec-purpose-sections` 先例）；Java 代码零改动。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。
  后续实施批次各自在本文件追加验证记录。

### 批 1 验证记录（2026-11-08）

- 范围：4 个道具方法 → 新建 `BattleGoodsMessageService`（`battle/goods/`）；
  4 个 `Ask*GoodsMessageHandler` 改注入；`SERVICE_CLASSES` 登记新类。
- **实施决策**：facade 只删 4 个方法体，保留 8 参构造器与全部字段
  （`battleGoodsService` 暂时未使用，统一在批 8 清理），避免每批扰动构造器与 Dagger Factory。
- **两处跨批耦合处置**：
  ① `GoodsAbsorbTest` 同时测批 1 的 4 个道具方法（16 处）与批 3 的
     `handleAbsorbMonster` / `handleGasExplosion`（3 处）→ 新增 `goodsHandler` 实例承载 16 处，
     3 处仍走 facade；`battleCombatAppService` mock 同时注入两处，保证 4 处 `verify(attack)` 不失效。
  ② `BattleMessageHandlerDispatchTest` 22 个 case 原统一 mock facade → 引入 `ServiceMocks`
     载体（facade + goods），4 个道具 case 用 `m.goods()`、其余 18 个用 `m.facade()`；
     该载体为后续批次按需扩组件，避免每批重构测试结构。
- `ReportGCMsgHandler` 的 4 个私有同名 `handleXxxGoods`（自解析协议）实测不属于批 1，零改动。
- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 402 / 测试 208 源文件，
  Dagger 生成 `BattleGoodsMessageService_Factory`）。
- 回归（JDK 21）：定向 `GoodsAbsorbTest,DispatchTest,BattleLayerContractTest` **52 / 0 / 0**；
  模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。
- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /
  `openspec validate`（--changes 13/0、--specs 86/0）全通过；
  8 文件 / 99 增 / 124 删 + 1 个新增 Java 文件，行尾全纯 CRLF。
- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 2 验证记录（2026-11-08）

- 范围：`handlePlayerAttack` / `handleLockTarget` 2 方法 → 新建

  `BattleCombatMessageService`（`battle/combat/`）；4 个复用 handler

  （AskAttack / AskUseSkill / AskAutoAttack → handlePlayerAttack，AskLockTarget → handleLockTarget）

  改注入新 service；`SERVICE_CLASSES` 登记。

- 实测：`ReportGCMsgHandler` 另有私有同名 `handleLockTarget`（自解析协议），不属批 2，零改动；

  `GoodsAbsorbTest` 不触及这 2 个方法，零改动（批 1 的 16 处 goodsHandler 调用回归仍通过）。

- `DispatchTest`：`ServiceMocks` 扩为 3 组件（facade / goods / combat），

  4 个 case 改用 `m.combat()`（8 处），其余 18 个仍用 `m.facade()`。

- facade 删除 2 个方法后，`battleCombatAppService` 字段在生产代码零引用，

  但 `GoodsAbsorbTest` 仍以 setField/getField 用于 `verify(attack)`，故保留至批 8 统一清理。

- 行尾修正：本文件批 1 追加段落原为 CRLF、主体为 LF，本轮统一收敛为纯 LF（内容不变）。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 403 / 测试 208 源文件，

  Dagger 生成 `BattleCombatMessageService_Factory`）。

- 回归（JDK 21）：定向 `DispatchTest,GoodsAbsorbTest,BattleLayerContractTest` **52 / 0 / 0**；

  模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  7 文件 / 25 增 / 47 删 + 1 个新增 Java 文件，行尾全纯 CRLF。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 3 验证记录（2026-11-08）

- 范围：`handleAbsorbMonster` / `handleGasExplosion` 2 方法 → 新建

  `BattleSpecialActionMessageService`（`battle/action/`）；2 个 handler 改注入；

  `SERVICE_CLASSES` 登记。

- `GoodsAbsorbTest` 3 处 absorb/gas 调用迁到新 `specialActionHandler` 实例

  （复用 @BeforeEach 已构造并注入 battleCommandExecutor 的

  `BattleSpecialActionAppService` 真实实例）；16 个用例全通过，批 1 / 2 回归不回退。

- `DispatchTest`：`ServiceMocks` 扩为 4 组件（facade / goods / combat / specialAction），

  2 个 case 用 `m.specialAction()`（4 处）。

- `ReportGCMsgHandler` 另有私有同名 `handleAbsorbMonster` / `handleGasExplosion`

  （自解析协议），实测不属批 3，零改动。

- facade 删除 2 个方法后，`battleSpecialActionAppService` 字段在生产代码零引用，

  保留至批 8 统一清理；`GoodsAbsorbTest` 的 setField 仍保留（无害）。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 404 / 测试 208 源文件，

  Dagger 生成 `BattleSpecialActionMessageService_Factory`）。

- 回归（JDK 21）：定向 `GoodsAbsorbTest,DispatchTest,BattleLayerContractTest` **52 / 0 / 0**；

  模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  6 文件 / 26 增 / 37 删 + 1 个新增 Java 文件，行尾全纯 CRLF。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 4 验证记录（2026-11-08）

- 范围：`handleBuyRebornHero` + 私有回调 `sendFreeStateSnapshotNow` → 新建

  `BattleRecoveryMessageService`（`battle/recovery/`）；1 个 handler 改注入；

  `SERVICE_CLASSES` 登记。

- **实测简化 design D1**：`sendFreeStateSnapshotNow` 只用回调参数 `session`，

  不依赖 facade 的 `battleSession` 字段 → 新 service 仅注入 `battleRecoveryAppService`

  一个依赖（design 表格写的第二个依赖 `battleSession` 去掉），符合不引入无用依赖。

- `RebornTest` 2 处调用迁到新 `recoveryHandler` 实例（复用 @BeforeEach 已构造并注入

  battleCommandExecutor 的 `BattleRecoveryAppService` 真实实例），2 个用例全通过；

  回生回调经 `battleSession.getMoveRejectStateSyncService()` 的语义保持不变。

- `DispatchTest`：`ServiceMocks` 扩为 5 组件

  （facade / goods / combat / specialAction / recovery），1 个 case 用 `m.recovery()`（2 处）。

- `ReportGCMsgHandler` 另有私有同名 `handleBuyRebornHero`（自解析协议），实测不属批 4，零改动。

- facade 删除方法 + 回调后，`battleRecoveryAppService` 字段在生产代码零引用，

  保留至批 8 统一清理。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 405 / 测试 208 源文件，

  Dagger 生成 `BattleRecoveryMessageService_Factory`）。

- 回归（JDK 21）：定向 `RebornTest,GoodsAbsorbTest,DispatchTest,BattleLayerContractTest`

  **54 / 0 / 0**；模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  5 文件 / 17 增 / 28 删 + 1 个新增 Java 文件，行尾全纯 CRLF。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 5 验证记录（2026-11-08）

- 范围：`handlePlayerMove` / `handleMoveToPosition` / `handleStopMove` 3 方法 +

  私有 `resolveBattleSession` + `DEFAULT_MOVE_SPEED` 常量（含 C++ HeroCfg.xml 行号 Javadoc）

  → 新建 `BattleMovementMessageService`（`battle/move/`）；3 个 handler 改注入；

  `SERVICE_CLASSES` 登记。

- **常量迁移实测**：`BattleMovementAppService` 无等价常量（`normalizeMoveDir` 把速度当参数），

  `BattleService` 有独立 `DEFAULT_HERO_MOVE_SPEED`（int 720）但 Javadoc 引用 facade 常量；

  全库 3 处外部引用 `VirtualThreadBattleMessageHandler.DEFAULT_MOVE_SPEED`

  （`GameUnitMoveBoundaryTest` / `MoveGateTest` 代码 + `BattleService` Javadoc）全部改为

  `BattleMovementMessageService.DEFAULT_MOVE_SPEED`，C++ 行号引用完整保留。

- `MoveGateTest` 9 处调用迁到新 `movementHandler` 实例（注入 battleSession / battleService mock），

  7 个用例全通过；`GameUnitMoveBoundaryTest` 4 个用例全通过。

- `DispatchTest`：`ServiceMocks` 扩为 6 组件，3 个 case 用 `m.movement()`（6 处），

  `handlePlayerMove` 的 `when(...)` stub 同步改到 movement mock。

- 同名干扰排除：`ReportGCMsgHandler` 私有 `handleStopMove`；`SkillEffect` / `FlyEffect` /

  `BattleCommandExecutor` 各自的 `resolveBattleSession()`，均不属批 5，零改动。

- facade 删除 3 块后 `battleService` / `battleSession` 字段仍被玩家状态组使用，保留。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 406 / 测试 208 源文件，

  Dagger 生成 `BattleMovementMessageService_Factory`）。

- 回归（JDK 21）：定向 `MoveGateTest,GameUnitMoveBoundaryTest,GoodsAbsorbTest,RebornTest,

  DispatchTest,BattleLayerContractTest` **65 / 0 / 0**；模块全量 **1088 / 0 / 0**；

  全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  9 文件 / 41 增 / 99 删 + 1 个新增 Java 文件，行尾全纯 CRLF；

  旧常量引用与 facade 移动方法零残留。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 6 验证记录（2026-11-08）

- 范围：`handleAskEnterBattle` → 新建 `BattleEntryMessageService`（`battle/entry/`）；

  `EnterBattleResult` 从 `VirtualThreadBattleMessageHandler.EnterBattleResult` 提到顶层

  `battle/model/EnterBattleResult`（`implements InBattlePojo`）；1 个 handler 改注入（两参构造）。

- **门禁双登记**：新 service 进 `SERVICE_CLASSES`，新 pojo 进 `POJO_CLASSES`

  （P1-4 `everyContractImplementorIsRegistered` 强制）；`pojoClassesHaveNoBusinessMethods`

  复核 11 个 getter/setter + `isSuccess()` 均符合访问器白名单，字段类型 `GSToGC.*` 不触上层契约。

- **限定名引用全量改**：`BattleEntryAppService`（3 处 + import）、

  `EnterBattleTest`（6 处限定名 + 2 处调用）、`BattleMessageHandlerDispatchTest`（import + stub + verify）

  全部改为顶层 `EnterBattleResult`；`ERR_OK` 随 `isSuccess()` 迁入新类（自带常量），

  facade 的 `ERR_OK` 常量删除、`GSToGC` 未使用 import 由 spotless 清理。

- `EnterBattleTest` 2 处调用迁到新 `entryHandler` 实例（注入 `battleEntryAppService` mock），

  2 个用例全通过；`DispatchTest` 的 `ServiceMocks` 扩为 7 组件，1 个 case 用 `m.entry()`（2 处），

  `when(...handleAskEnterBattle)` stub 同步改到 entry mock。

- `ReportGCMsgHandler` 私有同名 `handleAskEnterBattle` 实测不属批 6，零改动。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 407 / 测试 208 源文件，

  Dagger 生成 `BattleEntryMessageService_Factory`）。

- 回归（JDK 21）：定向 `EnterBattleTest,GoodsAbsorbTest,RebornTest,MoveGateTest,

  GameUnitMoveBoundaryTest,DispatchTest,BattleLayerContractTest` **67 / 0 / 0**；

  模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  6 文件 / 32 增 / 95 删 + 2 个新增 Java 文件，行尾全纯 CRLF；

  旧内部类限定名与 facade 入场成员零残留。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 7 验证记录（2026-11-09）

- 范围：9 个玩家状态方法（handleSelectCharacter / handleTrySelectHero / handleSelectHero /

  handleSelectRunePage / handleLoadBattleComplete / handleReportAltarStrawSolder /

  handleGuideStepComp / handlePlayerDisconnect / handleQuickBattleEnd）+ 私有 `resolveHeroCamp`

  → 新建 `BattlePlayerStateMessageService`（`battle/service/`，与 `BattleService` 同包）；

  `@Inject` 构造仅 2 依赖 `battleService` + `battleSession`（与 D1 一致）；

  C++ 行号 Javadoc（祭坛 / Guide 步骤 / 快速结束）逐字保留。

- **实测修正 design D1 的 handler 数**：注入 facade 的玩家状态 message handler 只有 **8 个**

  （AskGuideStepComp / AskQuickBattleEnd / AskSelectHero / AskSelectRunePage /

  AskTrySelectHero / GuideStepCompGuide / ReportAltarStrawSolder / ReportLoadBattleComplete）。

  `handleSelectCharacter` 与 `handlePlayerDisconnect` 无任何 handler / 测试调用点，是 facade 自身

  的死方法；按 D1「9 方法全迁」随组迁移（迁移后仍零调用点），不在本批做删除决策。

- **死代码不迁移（留批 8 随 facade 删除）**：`findBattleUser` 私有辅助全库零调用点；

  `ERR_INVALID_BATTLE` / `ERR_JOIN_FAILED` / `ERR_NOT_IN_BATTLE` / `ERR_INVALID_DIR` / `EPS`

  5 个常量各仅定义处 1 处；D1 私有辅助清单本就只有 `resolveHeroCamp` / `LOGGER`。

  facade 从 399 行削到 **92 行**，仅剩字段 / 8 参构造器 / 死常量 / 类 Javadoc 壳。

- `battlePhaseAppService` 在 facade 生产代码零方法调用（仅字段 + 构造器参数），

  Dagger 仍经 `SpringBridgeModule` / `BattleSessionRuntimeFactory` 提供；移除属批 8

  （删 facade + 收尾 DI 图），本批按前 6 批口径不动构造器。

- **同名干扰排除**：`BattleEntryAppService.handlePlayerDisconnect`（独立实现）、

  `BattleSession` / `BattleGuideEventService.handleGuideStepComp`、

  `ReportGCMsgHandler` 6 个私有同名、`BattleService.handlePlayerDisconnection` /

  `handleSelectHeroPhase`、`BattlePhaseAppService` 的日志字符串，均不属批 7，零改动。

- 3 个 facade 定向测试：`AltarTest` / `GuideStepTest` / `PhaseBridgeTest` 各新增

  `playerStateHandler` 实例（直接构造注入 battleService / battleSession mock），

  调用点 1 / 1 / 3 处迁过去；原 `handler` 声明 + `new` + setField 保留（与前批一致，批 8 清理）。

- `DispatchTest`：`ServiceMocks` 扩为 8 组件（facade / goods / combat / specialAction /

  recovery / movement / entry / playerState），7 个 case 的 factory + verify 改用

  `m.playerState()`（14 处），全库 `m.facade()` 归零。

- 门禁：`SERVICE_CLASSES` 登记新类（P1-4 `everyContractImplementorIsRegistered` 通过）；

  `:588` 对 facade 字段的断言不受影响（本批不动 facade 字段）。

- **checkstyle 如实登记**：新 service 初版逐字复制 facade，缺 6 个方法 Javadoc 与 LOGGER 字段

  Javadoc → 报 `MissingJavadocMethod`×6 + `JavadocVariable`×1；已补齐 7 处 Javadoc 与既有

  6 个 MessageService 写法对齐。补齐后新 service 仅剩 14 条 `JavadocStyle`

  （「首句应以句号结尾」），根因是 checkstyle 只认英文 `.` 不认中文 `。`，是本系列 7 个

  service + 全库中文 Javadoc 的既有同构 WARN（severity=warning、不阻断构建）；

  另发现批 5 遗留 `BattleMovementMessageService:76` 同类 1 条，均留批 8 收尾统一评估。

- D6 编译：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 409 / 测试 208

  源文件，Dagger 生成 `BattlePlayerStateMessageService_Factory`）。

- 回归（JDK 21）：定向 10 个测试类（本批 3 + 前 6 批回归 + Dispatch + 门禁）**72 / 0 / 0**；

  模块全量 **1088 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  14 文件 / 66 增 / 353 删 + 1 个新增 Java 文件，行尾全纯 CRLF；

  facade 9 方法与 8 handler 旧 facade 引用零残留，临时脚本已删。

- 提交：见本 change 的本地 commit（change 保持活动、未归档、未 push，由用户推送）。

### 批 8 验证记录（2026-11-09，收尾）

- 前置实测：全库 `VirtualThreadBattleMessageHandler` 残留 **11 文件 / 32 行**（facade 本体、

  `MoveDirResult` 的 `{@link}`、7 个测试的字段 / `new` / setField、门禁 import / 清单项 /

  字段断言、DispatchTest import / ServiceMocks / Javadoc）；7 个测试 `handler.` 使用点全为 0；

  Dagger 模块零 facade 引用（`design:165` 定稿：`@Binds` 绑的是 25 个 handler，不是 facade）。

- 实施（4.8）：

  ① 删除 `VirtualThreadBattleMessageHandler.java`（92 行壳，含死常量 / 8 参构造器 / 过时 Javadoc）；

  ② 7 个测试删 `handler` 字段、`new VirtualThreadBattleMessageHandler(null×8)`、

     全部 `ReflectionTestUtils.setField(handler, ...)`（均为死代码，各 service 实例早已独立构造）；

  ③ `GoodsAbsorbTest` 编译修复：4 处 `ReflectionTestUtils.getField(handler,

     "battleCombatAppService")` 从 facade 反射取 mock 做 `verify(attack)` → 把该 mock 从

     `@BeforeEach` 局部变量提升为字段（带 Javadoc），4 处 verify 直接引用，语义不变。

     首次 D6 `testCompile` 因此失败，修复后通过；

  ④ `MoveDirResult` Javadoc 的 `{@link ...facade}` 改指同包 `{@link BattleMovementMessageService}`；

  ⑤ 门禁删 import / `SERVICE_CLASSES` 的 facade 项；`upperLayersDoNotBypassServiceBoundary`

     对 facade 的字段断言按 D4 选项一改为对 **7 个新 service** 的等效检查（保留门禁价值）；

  ⑥ `DispatchTest` 删 import、`ServiceMocks` 的 facade 组件与 mock 参数（8→7 组件）、

     Javadoc 改通用表述；spotless:apply 清理各测试未使用的 `ReflectionTestUtils` 等 import。

- **checkstyle 修复**：删 `handler` 字段后 Javadoc 前残留双空行，触发 7 条

  `RegexpMultiline`（`(\r?\n){3,}`「不允许连续两个以上的空行」）→ 压成单空行后 WARN 归零。

- D6：`mvn -pl scene-server -am clean test-compile` BUILD SUCCESS（主 + 测试 208 源文件，

  Dagger 生成 7 个新 service 的 `_Factory`，facade 的 `_Factory` 已消失）。

- **残留归零（5.3）**：全库 `scene-server/src` 中 facade 的**类型引用归零**

  （import / new / `.class` / 字段 / setField / getField / `{@link}` / ServiceMocks 全部清除）；

  仅剩 **7 处测试类名 class 声明**（`VirtualThreadBattleMessageHandler*Test`）为历史命名残留。

  保留理由：D8 定稿「测试 SHALL 只改注入类型 / 限定名引用」；surefire 靠文件名匹配，改名

  无功能收益；`GoodsAbsorbTest` 跨 2 个 service，新名需逐个决策，不在收尾批扩大范围。

  登记为后续命名候选，可与 P2-6（命名措辞残留）合并处理。

- 回归（JDK 21）：定向 10 测试类 **72 / 0 / 0**；模块全量 **1088 / 0 / 0**；

  全模块 `mvn test` **BUILD SUCCESS**（9 模块全绿）。

- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 86/0）全通过；

  **11 文件 / 22 增 / 154 删**（含删除 facade 92 行），Java 文件全纯 CRLF。

- 归档与提交（6.1 / 6.2 / 6.3）：同步 `battle-message-service-segregation` 主 spec、

  修正归档生成的 TBD Purpose、change 归档；见最终本地 commit（不 push，由用户推送）。

  **6.2 说明**：本 change 为纯 Java 四层架构重构、无 C++ 语义变更，按

  `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节**不适用** `SceneServerAnalysis` 回写。


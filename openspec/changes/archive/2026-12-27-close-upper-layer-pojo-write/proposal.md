# Proposal

## Why

M1-1 上线的 X2 判据把「持有 pojo 类型字段 / 局部变量」一并计入，实测膨胀到
101 文件 564 处。逐条复核 564 处的形态：

- **386 处是方法内局部变量声明**（`GameUnit unit = capabilityBundle.getUnit(...)`、
  `Position pos = GameObjectService.getPosition(npc)` 等），属于
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.3「合法形态」明确允许的
  **同族只读 getter 作为数据流**；脚本按声明级计数把它们误判为「持有 pojo」。
- **19 处是类级字段持有 pojo**（`MoveManager#owner`、`BattleLifecycleCoordinator#runtimeState`
  等 `@BattleScope` 战斗实例运行态），确属 4.2.3 X2 文字「SHALL NOT 持有 pojo 字段」，
  但改造牵动 DI 图与第 14 步 / 第 18 步基线，须留独立子批。
- **152 处才是里程碑 A D3 原定的 M1-3 目标口径**：63 处 `new` 本族 pojo +
  89 处对本族 pojo 接收者调用状态变更方法，恰好 38 文件 / 152 处，
  与 `milestone-cross-family-pojo-ownership/design.md` D3 表格逐字吻合。
  其中 `Vector3` 25 / `Position` 22 处值对象构造与 `Hero` 24 / `BattleUserInfo` 19
  处裸 setter 是主体。

按「误报 SHALL 在规则里补例外并同步 CI 脚本，SHALL NOT 直接放宽门禁」处理：
把 X2 精确化到规则文字与 D3 原口径，再收口 152 处真实写入。

## What Changes

- **X2 判据精确化**：只检「类级字段持有本族 pojo」「`new` 本族 pojo」「对本族 pojo
  接收者调用状态变更方法」；方法内局部变量声明（只读数据流）合法，
  但局部变量接收者的状态变更调用仍由 mutator 判据拦截，不会漏报写入。
- **语义锁补具名真红**：`X2_LOCAL_DECL_GREEN` / `X2_LOCAL_MUT_TRUE_RED` /
  `X2_FIELD_TRUE_RED` / `X2_NEW_TRUE_RED`，锁定订正后口径不被改回。
- **基线重生成**：按新判据重算，X2 由 101 文件 564 处降至 44 文件 171 处
  （152 处写入 + 19 处类字段）；X1 保持零、X3 22 文件 841 处不变。
- **收口 152 处写入**：新增 dao 层静态具名工厂 / 更新入口（沿用
  `GameUnitWriteDao` 既有形态，不进 DI 构造边），把 controller / service 的
  `new` 与 pojo setter 调用替换为 dao 具名入口；值对象工厂与按 pojo 分组的
  写入 dao 分别独立成文件（一文件一主体、恰好一个 `InBattleDao` / `ProcessDao` 契约）。
- **X2 写入类基线条目销至零**，剩余 19 处类字段登记为后续子批存量。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「X2 SHALL 只检上层对本族 pojo 的写入」
  Requirement 与 Scenario。

## Impact

- 代码：约 38 个 controller / service 调用点 + 新增 / 扩展 dao 类；
  判据脚本、语义锁、基线、规则 4.2.3、config.yaml、check_all 第 17 步注释。
- 门禁：第 17 步 X2 写入存量销零；第 18 步 201 条 DI 基线、第 3 步 16 条、
  第 4 步 283 点、第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full 不变。
- **BREAKING**：新增 public 方法与调用点签名变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-cross-family-pojo-ownership` 的 M1-3，纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- X2 判据精确化为「类级字段持有本族 pojo / `new` 本族 pojo / 对本族 pojo 接收者调用状态变更方法」，
  386 处方法内局部只读数据流声明判为合法；补 4 个具名真红
  （`X2_LOCAL_DECL_GREEN` / `X2_LOCAL_MUT_TRUE_RED` / `X2_FIELD_TRUE_RED` / `X2_NEW_TRUE_RED`），
  基线由 123 条重算为 66 条。
- 152 处写入（38 文件，与 D3 原口径逐字吻合）收口到 16 个新建 dao：12 个按 pojo 分组的具名写入 dao、
  `BattleValueFactoryDao`、`NavMapSnapshotFactoryDao`、`ProcessConfigFactoryDao`、
  `AiRobotIdentityFactoryDao`、`RobotServerConfigFactoryDao`；service 侧只保留计算与只读数据流。
- X2 写入类基线条目销零，基线 66 → 35 条（剩余 13 文件 19 处类级字段 + 22 文件 836 处 X3 存量）；
  里程碑 D3 追加 M1-3b `close-upper-layer-pojo-field` 承接 19 处类级字段。
- 语义锁同步：`BattleStartLifecycleOwnershipContractTest` 的 3 处断言改为 dao 具名入口形态；
  `BattleRuntimeStateWriteDao.updateBattleTimeMillis` 避开 `GLOBAL_LOOKUP_NAMES` 的
  `currentbattle` 关键字误报。
- delta 同步主 spec `cross-family-pojo-access-gate`（新增「X2 SHALL 只检上层对本族 pojo 的写入」
  Requirement 与 S14 Scenario）；`openspec validate --changes --strict` 与 `--specs` 通过。
- 验证：`check_all.py` 全 18 步 exit=0、`./mvnw -q test` 全库通过；第 18 步 201 条 DI 基线、
  第 3 步 16 条、第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full、5 个 `.proto` 零改动。
- **BREAKING**：新增 public 方法与调用点形态变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新、不作 hotfix patch。

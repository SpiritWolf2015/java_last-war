# Proposal

## Why

M1-3 把 X2 精确化为「类级字段持有本族 pojo / `new` 本族 pojo / 状态变更调用」后，
剩余 19 处类级字段（13 文件）逐条复核，分三类：

- **5 处是词法误报**：
  - 3 处字段类型是**声明 pojo 契约的 enum**（`AIState` / `SessionLifecycleState` /
    `SceneBattleType`）。enum 是发布后只读的不可变常量，不构成 pojo 状态所有权；
    与 4.2.1 P3 / 4.2.2 T3「pojo（非 enum）」豁免口径一致。
  - 2 处是 `RobotClientProperties` 的 `loginServer` / `gateServer`，实际类型是
    `robotclient.ServerConfig`（无契约、同包同名类），判据按简单类名 `ServerConfig`
    映射到 `common.config.ServerConfig`（ProcessPojo）造成误报。
- **7 处属于 3 个零生产引用行为类**：`NPCBehavior`（2）、`GoodsUseSystem`（1）、
  `MoveManager`（4）。全库无 `new Xxx(`、无生产调用点，仅 `MoveManagerTest` 直接测它们；
  按 A9 死代码清理删除，字段违规随之销项。
- **剩 7 处涉及 @BattleScope 图注入运行态**：5 处 `BattleRuntimeState`、
  1 处 `BattleSeed`、1 处 `NavMapSnapshot`。它们由编译期 Dagger 图 / 装配期 bind
  注入，收口需改 `BattleGraphInitializer` / `BattleSessionModule` 与多个 service
  构造参数，SHALL 另开 M1-3c 独立论证，本批不动。

按「误报 SHALL 在规则里补例外并同步 CI 脚本，SHALL NOT 直接放宽门禁」处理。

## What Changes

- **X2 判据精确化**：类级字段判据按**全限定名解析**（宿主 import 或同包），
  排除同包同名非契约类；**豁免 enum 类型**字段。写入（`new` / 状态变更）口径不变。
- **补 3 个具名真红**：`X2_ENUM_FIELD_GREEN` / `X2_SAME_NAME_NON_POJO_GREEN` /
  `X2_IMPORTED_POJO_FIELD_TRUE_RED`，锁定订正后口径不被改回。
- **按 A9 删除 3 个零生产引用行为类**及 `MoveManagerTest`；同步
  `thread_ownership_contract_scope_allowlist.txt` 2 条 STALE 销项。
- **基线重算**：X2 由 13 文件 19 处降至 7 文件 7 处；X3 22 文件 836 处不变。
- **里程碑 D3 追加 M1-3c** `close-battle-scope-state-field` 承接剩余 7 处。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「X2 类级字段 SHALL 按 FQN 解析并豁免 enum」
  Requirement 与 Scenario。

## Impact

- 代码：删除 3 个生产类 + 1 个测试类；判据脚本、语义锁、基线、规则 4.2.3、
  config.yaml、里程碑 D3 / tasks。
- 门禁：第 17 步 X2 存量 19 → 7；第 18 步 201 条 DI 基线、第 3 步 16 条、
  第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full 不变。
- **BREAKING**：删除生产类属 P1 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-cross-family-pojo-ownership` 的 M1-3b，纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- X2 类级字段判据订正为「按 FQN 解析（宿主 import 或同包）+ 豁免 enum 类型字段」，
  消掉 5 处词法误报（3 处 enum、2 处 `robotclient.ServerConfig` 同包同名非契约类）；
  补 3 个具名真红（`X2_ENUM_FIELD_GREEN` / `X2_SAME_NAME_NON_POJO_GREEN` /
  `X2_IMPORTED_POJO_FIELD_TRUE_RED`），`--self-test` 用例 20 → 23。
- 按 A9 删除 3 个零生产引用行为类（`NPCBehavior` / `GoodsUseSystem` / `MoveManager`）
  与 `MoveManagerTest`，消掉 7 处字段违规；`thread_ownership_contract_scope_allowlist.txt`
  的 2 条 `adapter` 条目按规则 7 STALE 销项，`MessageHandlerManagerScopeContractTest`
  的基线计数断言同步为 23 条。
- X2 存量由 13 文件 19 处降至 7 文件 7 处；基线 35 → 29 条（X2 7 条 + X3 22 条 836 处）。
  剩余 7 处（5×`BattleRuntimeState` / `BattleSeed` / `NavMapSnapshot`）涉及
  `BattleGraphInitializer` / `BattleSessionModule` 图入参形态，里程碑 D3 追加
  M1-3c `close-battle-scope-state-field` 独立论证。
- delta 同步主 spec `cross-family-pojo-access-gate`（新增「X2 类级字段 SHALL 按 FQN 解析
  并豁免 enum」Requirement 与 S15 Scenario）；`openspec validate --changes --strict`
  与 `--specs` 通过。
- 验证：`check_all.py` 全 18 步 exit=0、`./mvnw -q test` 全库通过；第 18 步 201 条 DI 基线、
  第 3 步 16 条、第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full、
  5 个 `.proto` 零改动。
- **BREAKING**：删除生产类属 P1 结构变更，发布 SHALL 走停服更新、不作 hotfix patch。

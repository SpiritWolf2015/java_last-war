# Proposal

## Why

M1-3b 后 X2 仅剩 7 处类级字段，全部是「@BattleScope 编译期图 / 装配期注入的运行态 pojo」：

- 5 处 `BattleRuntimeState`（`BattleLifecycleCoordinator` / `BattlePhaseAppService` /
  `BattlePlayerStateMessageService` / `BattleIdentityAccessImpl` / `BattleLookupGatewayImpl`）。
- 1 处 `BattleSeed`（`BattleHeartbeatTickSystem`）。
- 1 处 `NavMapSnapshot`（`NavMapManager`）。

`BattleRuntimeState` 由 `BattleContextModule.provideRuntimeState()` 的 `@Provides @BattleScope`
构造，`BattleSeed` 由 `@BindsInstance` 绑定；`BattleGraphInitializer` 持 `runtimeState` 并经
`bindDependencies(...)` 传给协调器。`NavMapSnapshot` 是启动期一次性发布的不可变只读快照。
这些 pojo 按 4.2.3 SHALL 由 dao 独占所有权，上层 SHALL 经具名入口访问，
SHALL NOT 靠改契约声明、移包或换字段类型绕过。

## What Changes

- **新建 `BattleRuntimeStateDao`**（`InBattleDao`、`@BattleScope` + `@Inject` 构造 `BattleRuntimeState`）
  持有该 pojo，提供 `queryBattleInfo` / `queryBattleState` / `queryMapId` /
  `queryCreationTime` / `queryBattleTimeMillis` 具名查询与 `updateBattleTimeMillis` /
  `updateBattleState` 具名更新入口；5 个上层类改为注入 dao 并经具名入口访问，
  `BattleGraphInitializer` 加 dao 图入参承接 `bindDependencies` 链。
- **新建 `BattleSeedDao`**（`InBattleDao`、`@BattleScope` + `@Inject` 构造 `BattleSeed`）
  持有 seed，`BattleHeartbeatTickSystem` 改注入该 dao 并 `queryBattleInfo()`。
- **NavMapManager 收口到 dao 只读快照**：`NavMapSnapshotFactoryDao` 新增具名查询入口
  `queryByMapId(...)`，dao 内部构造 `NavMapSnapshot` 并返回其 `ImmutableMap`；
  `NavMapManager` 只持不可变容器（与 J10 `readonly-snapshot`、M1-2 `UserNetSnapshot` 同构），
  pojo 由 dao 完全拥有。
- **语义锁同步**：`BattlePhaseContextAccessOwnershipContractTest.s2` 心跳链断言改为 dao 具名入口形态。
- **X2 基线清零**：29 条 → 22 条（仅剩 X3 22 文件 836 处），里程碑 tasks 1.3c 勾选。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「@BattleScope 运行态 pojo SHALL 由 dao 独占并经具名入口访问」
  Requirement 与 Scenario。

## Impact

- 代码：2 个新 dao + 7 个上层类 + `BattleGraphInitializer` + `NavMapSnapshotFactoryDao`
  + 1 个语义锁；判据脚本不变，基线 X2 销零。
- 门禁：第 17 步 X2 存量清零；第 18 步 201 条 DI 基线、第 3 步 16 条、
  第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full 不变。
- **BREAKING**：@Inject 构造参数、字段类型与图入参变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-cross-family-pojo-ownership` 的 M1-3c，纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- 新建 `BattleRuntimeStateDao` / `BattleSeedDao`（@BattleScope 编译期图构造、具名 query / update 入口），
  5 个 `BattleRuntimeState` 宿主与 `BattleHeartbeatTickSystem` 改注入 dao；
  `BattleGraphInitializer` 加 dao 图入参承接 `bindDependencies` 链；
  `BattleContextModule` / `BattleComponent` 图接口零改动，Dagger 自动解析新 binding。
- `NavMapSnapshotFactoryDao.queryByMapId` 由 dao 内部构造 pojo 并返回 `ImmutableMap` 只读快照；
  `NavMapManager` 只持不可变容器（J10 `readonly-snapshot`、M1-2 `UserNetSnapshot` 同构）。
- 删除零调用点 `BattleRuntimeStateWriteDao`；6 个测试构造点包一层 dao 承载者；
  `BattleStartLifecycleOwnershipContractTest`（3 处）与
  `BattlePhaseContextAccessOwnershipContractTest.s2` 语义锁断言同步为 dao 具名入口形态。
- **X2 基线清零**：29 → 22 条（仅剩 X3 22 文件 836 处，留 M1-4~M1-6）；
  里程碑 tasks 1.3c 勾选。判据脚本未改动（M1-3b 口径不变）。
- delta 同步主 spec `cross-family-pojo-access-gate`（新增「@BattleScope 运行态 pojo SHALL 由 dao
  独占并经具名入口访问」Requirement 与 S16 Scenario）；`openspec validate --changes --strict`
  与 `--specs` 通过。
- 验证：`check_all.py` 全 18 步 exit=0、`./mvnw -q test` 全库通过；第 18 步 201 条 DI 基线、
  第 3 步 16 条、第 13 步 8 条、第 14 步 refs=155、第 15 / 16 步 mode=full、
  5 个 `.proto` 零改动。
- **BREAKING**：@Inject 构造参数、字段类型与图入参变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新、不作 hotfix patch。

# Tasks（里程碑 A / M1-3c）

- [x] 1.1 新建 `BattleRuntimeStateDao` / `BattleSeedDao`（@BattleScope 图构造、具名 query / update 入口）。
- [x] 1.2 5 个 `BattleRuntimeState` 宿主改注入 dao，`BattleLifecycleCoordinator.bindDependencies`
  与 `BattleGraphInitializer` 图入参同步。
- [x] 1.3 `BattleHeartbeatTickSystem` 改注入 `BattleSeedDao`；语义锁 s2 断言同步。
- [x] 1.4 `NavMapSnapshotFactoryDao` 新增 `queryByMapId` 具名入口，
  `NavMapManager` 改为持有不可变 `ImmutableMap` 只读快照。
- [x] 1.5 X2 基线条目销零（29 → 22 条）；验证全 18 步、`./mvnw -q test`、
  `openspec validate --changes --strict` / `--specs`；同步 delta 到主 spec、
  里程碑 tasks 1.3c 勾选、归档并本地 commit（未 push）。

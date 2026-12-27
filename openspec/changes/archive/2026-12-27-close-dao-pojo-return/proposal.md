# Proposal

## Why

M1-1 上线的 X1 判据把 28 处 dao 方法返回 pojo 全登记为存量，实施实测发现**过宽**：

- 14 处是 `private` / `private static` 内部辅助方法（`parsePosition` / `toVector3` /
  `movementOf` / `sanitizeOffset` / `hero` / `toConfig` 等），dao 内部构造与解析 pojo
  正是「dao 完全拥有 pojo」的目标态，不构成"外泄给上层"。
- 12 处是**同族**数据源形态（`UnitTable.getUnit` 返回 `GameUnit`、
  `GameUnitQueryDao.getMovement` 返回 `UnitMovementState`、三个 `JdbcRepository.save(row)`、
  `ServerConfigXml.load()` 返回 `ServerConfig` 等），与 `BattleSession拆分开发规则.md` 4.1
  的"dao = 战斗状态访问与变更入口唯一收口（内存仓储）"及 J6/J7 既有设计一致，
  SHALL NOT 为过门禁而破坏 InBattle 数据源架构。
- 真正跨族外泄只有 2 处：`GridNavMap`（`ProcessDao`）返回 `TriBlockDir`（`InBattlePojo`）、
  `UserNetRegistry`（`ProcessDao`）返回 `UserNetInfo`（`InBattlePojo`）。

按「误报 SHALL 在规则里补例外并同步 CI 脚本，SHALL NOT 直接放宽门禁」处理。

## What Changes

- **X1 判据精确化**：只检 `public` / `protected` 方法签名，且只检**异族** pojo 返回类型；
  `private` 内部辅助方法与同族 dao 数据源形态合法。
- **语义锁补具名真红**：`X1_CROSS_TRUE_RED` / `X1_SAME_FAMILY_GREEN` /
  `X1_PRIVATE_GREEN`，锁定订正后的口径不被改回。
- **基线重生成**：按新判据重算，X1 条目由 17 文件降至 2 文件；X2 / X3 条目不变。
- **收口 2 处真实外泄**：
  - `GridNavMap.getStaticTriBlockDir`（全库零调用点）按 A9 删除。
  - `UserNetRegistry.getUserNetInfo` 改为按主键的具名查询入口（返回基本类型），
    消费链 `EnhancedBattleSessionManager` / `BattleMessageOutbound` 与相关测试同步。
- **X1 基线条目销至零**，其余存量留给 M1-3~M1-7。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「X1 SHALL 只检 dao 对外方法的异族 pojo 返回」Requirement
  与 Scenario。

## Impact

- 代码：`GridNavMap` / `UserNetRegistry` / `EnhancedBattleSessionManager` /
  `BattleMessageOutbound` 及约 10 个测试文件；判据脚本、语义锁、基线。
- 门禁：第 17 步 X1 存量销零；第 18 步 201 条 DI 基线、第 3 步 16 条、
  第 4 步 283 点、第 13 步 8 条、第 14 步 refs=155 不变。
- **BREAKING**：删除 public 方法与返回类型变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 `milestone-cross-family-pojo-ownership` 的 M1-2，纯 Java 架构收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- X1 判据精确化为「dao 的 public/protected 方法返回异族 pojo」，14 处 private 内部辅助与 12 处同族数据源形态判为合法；补 3 个具名真红（`X1_CROSS_TRUE_RED` / `X1_SAME_FAMILY_GREEN` / `X1_PRIVATE_GREEN`），基线由 140 条重算为 125 条。
- 两处真实跨族外泄收口：`GridNavMap.getStaticTriBlockDir`（零调用点）按 A9 删除；`UserNetRegistry` 新增类 DB 具名查询 `queryUserNetSnapshot` 返回不可变 `UserNetSnapshot`，整条消费链（`EnhancedBattleSessionManager` / `BattleOutboundOwnerSink` / 2 个命令 / `BattleMessageOutbound` / `UserNetInfoService` / 7 个测试）改为快照，dao 完全拥有 `UserNetInfo` pojo。
- X1 基线 2 条销至零（剩余 123 条为 X2/X3 存量，留 M1-3~M1-7）；第 18 步 201 条 DI 基线、第 3 步 16 条、第 4 步 283 点、第 13 步 8 条、第 14 步 refs=155 不变。
- delta 同步主 spec `cross-family-pojo-access-gate`（新增「X1 SHALL 只检 dao 对外方法的异族 pojo 返回」Requirement 与 S13 Scenario），`openspec validate --specs` 通过。
- **BREAKING**：删除 public 方法与返回类型 / 接口方法签名变化属 P1 / P6 结构变更，发布 SHALL 走停服更新、不作 hotfix patch。

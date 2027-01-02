# Proposal

## Why

里程碑 `milestone-cross-family-pojo-semantic-closure` 收官时登记了后续 change
`semanticize-process-query-daos`：把 `Process*QueryDao` 的「pojo 透传首参」改为按主键定位的
具名入口与不可变快照。实证（2027-01-02）显示该目标在当前目标态下**架构不可达**：
`scene-server/.../process/dao/` 下 20 个 dao 全部声明 `ProcessDao`（进程级），
而按主键定位所需的 `UnitTable` / `GameUnitTableDao` / `BattleDataSource` 均是
`@BattleScope` 的 `InBattleDao`（战斗级）；进程级 dao 注入战斗级数据源会同时撞
Dagger 作用域、第 14 步 J10 基线（`cross_scope_dependency_allowlist.txt` 仅剩 1 条且只减不增）
与规则 7 契约作用域交叉校验。规模为 20 个 dao / 256 个方法 / 1032 处调用点。

同时，这 256 个方法名仍是 `getXxx` / `setXxx` / `x` / `z` 等访问器透传形态，
与规则 4.2.1 P2、4.2.2 T4「按主键定位的具名 `insert*` / `update*` / `delete*` / `query*`
入口」的**语句式命名**要求存在可消除的差距。本轮落地可达部分：把入口规范为语句式命名，
并以纯全量硬门禁锁定；按主键化的阻塞结论写进 `design.md`，留待后续契约作用域对齐里程碑。

## What Changes

- **语句式入口规范化**：20 个 `Process*Dao` 的 256 个方法与 1032 处调用点机械改名
  （`get*` / `is*` / `x` / `z` / `getByMapId` → `query*`，`set*` → `update*`，
  `create` 保持）；由 `ProcessDao` 实现的窄接口同步改名。方法体与首参形态不变，
  不动 DI 图、线程归属、契约声明与包路径。
- **新增门禁判据**：`scripts/ci/check_dao_statement_naming.py` 接 `check_all.py` 第 20 步，
  声明 `ProcessDao` 的类其 `public` 方法名 SHALL 以 `query|update|insert|delete|create` 开头；
  纯全量硬门禁（无基线、无销项分支），`--self-test` 具名真红 +
  `DaoStatementNamingContractTest` 源码语义锁。
- **执行点注入**：`openspec/config.yaml`、`.codebuddy/workflows/change-review.js` 维度、
  四个 agent 检查表、`openspec/architecture-principles.md` 检查项、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.1、`check_all.py` 第 20 步。
- **BREAKING**：方法名变化属 P1 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `process-layer-contract`：新增「进程级 dao 具名入口 SHALL 为语句式命名」Requirement
  与 Scenario；本 change 归档时同步主 spec。

## Impact

- 门禁：`check_all.py` 由 19 步扩为 20 步；新增判据脚本、语义锁与六处执行点；
  第 3 步 16 条、第 13 步 8 条 calls=10、第 14 步、第 15/16 步 mode=full、
  第 17 步纯全量硬门禁、第 18/19 步计数保持不变。
- 代码：`scene-server/.../process/dao/` 下 20 个 dao 与其窄接口、
  约 19 个 `scene-server/.../process/` 与 `battle/` 调用点文件、相关测试夹具；
  5 个 `.proto` 与只读外部源码零改动。
- 架构：触及 A2（依赖方向）、A4（单一职责）、A10；不改 `BattleSession`、
  不改三族契约声明与包路径、不改消息 ID / 线格式、不新增 Spring 注解、
  不新增业务单例、不新增并发保护 API、不动 C++ 移植语义。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

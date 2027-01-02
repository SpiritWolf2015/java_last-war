# Proposal

## Why

订正论证 change `correct-process-dao-scope-argument` 的 D3 推荐顺序是：先做
「契约同族化 + 移包」的**单 dao 完整样板**，验证第 3/4/14/17/18/20 步与全库测试全绿后
再批量推广。试点 B 已证明 `ProcessPositionQueryDao` 改为 `InBattleDao` 并注入 `UnitTable`
时 Dagger 编译通过、第 14 步转绿，唯一违规是第 3 步规则 7 的
`CONTRACT_SCOPE_MISMATCH`（包路径 `process/dao/` 被 `scope_of()` 判 process）。

本轮选最小的 `ProcessPositionQueryDao`（3 个方法、21 处 dao 调用、154 处引用）做完整样板：
移入 `scene-server/.../sceneserver/battle/world/` 并改名为 `PositionQueryDao`，
契约改 `InBattleDao`，同步调用点、DI 绑定、第 20 步判据面与语义锁，
验证「契约族标签 / 包路径口径」这条真实阻塞可被消除。

## What Changes

- **单 dao 迁移**：`ProcessPositionQueryDao` → `battle/world/PositionQueryDao`，
  `ProcessDao` → `InBattleDao`，`@BattleScope`，方法签名与语句式命名保持不变；
  删除旧文件，更新 154 处引用（import / 类型 / 变量名 / 构造参数 / 测试夹具）。
- **判据面同步**：`check_dao_statement_naming.py` 以有限具名集合
  `MIGRATED_QUERY_DAOS` 登记已迁移承载者，使其仍受第 20 步语句式命名约束；
  `DaoStatementNamingContractTest` 计数锁与 `--self-test` 真红同步。
- **执行点**：`openspec/config.yaml`、规则 4.2.1、架构原则检查项 26、
  `change-review.js` 与四个 agent 检查表补一句迁移形态说明。
- **BREAKING**：类名 / 包名 / `implements` 变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `process-layer-contract`：订正「进程级 dao 具名入口 SHALL 为语句式命名」Requirement
  的判据面，纳入已迁移到战斗作用域的具名入口承载者。

## Impact

- 代码：`scene-server` 主代码 6 个文件 + 约 40 个测试夹具；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 20 步判据面扩展；第 3 步规则 7 错位基线、第 14 步 J10 基线、
  第 4 步 DI 覆盖率、第 17 步 X1~X3、第 18 步单轨计数 SHALL 只减不增或零变化。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

# Proposal

## Why

`BattleService#joinBattle`（`scene-server/.../process/BattleService.java:114`）里
`BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);`
`BattleUserInfo existing = battle.getPlayerInfos().get(userId);` 之后直接
`existing.setNickname(...)` / `new BattleUserInfo()` / 8 处 setter，是典型的
「dao 把 pojo 交给 service、service 直接读写」。用户实证指出它违反 DAO 层封装，
并要求把「dao 完全拥有 pojo 所有权」推广到三族交叉。

实证（2026-12-27）：`BattleService` 声明 `ProcessService`，而 `BattleInfo` /
`BattleUserInfo` / `BattleState` 均为 `InBattlePojo`，属**跨族**。现有 6 道判据全部
按「族内」或「字段/构造参数」判定，因此全绿：

| 判据 | 口径 | 为何放行 |
|---|---|---|
| `check_process_layer_access.py` P2 | 只认 `ProcessPojo` 接收者状态变更 | `BattleUserInfo` 不在 `by_name`，27 处 setter 全跳过 |
| `check_tcpsession_layer_access.py` T2 | 只认 `TcpSessionPojo` | 不适用 |
| `check_layer_hygiene.py` J7 | 只认 `InBattleEntity` 推导的 setter | 全库仅 `GameUnit` 直接声明 `InBattleEntity` |
| `BattleLayerContractTest` | 只扫 `InBattle*` 实现类 | `BattleService` 是 ProcessService |
| `check_cross_scope_dependency.py`（14 步） | 只检字段 / 构造参数跨族引用 | `BattleInfo battle` 是方法局部变量 |
| 前轮 Process* design D2 | 只禁状态变更、pojo 作为参数/返回值合法 | 连读 `getPlayerInfos().get()` 都不算违规 |

## What Changes

建立**跨族 pojo 所有权**的三类判据与硬门禁，再分多个子 change 逐批销项至零：

- **X1 所有权外泄**：dao 层方法签名 SHALL NOT 返回 pojo 类型给上层（28 处 / 17 文件）。
- **X2 上层写 pojo**：controller / service（任意族）SHALL NOT `new` pojo、持有 pojo 字段、
  或对本族 pojo 接收者调用状态变更方法（152 处 / 38 文件）。
- **X3 跨族碰 pojo**：controller / service SHALL NOT 对**异族** pojo 接收者调用任何方法
  （含 getter）、SHALL NOT `new` 异族 pojo（841 处 / 22 文件，其中 7 个 `scene-server/process/`
  大文件占 779 处）。
- **收口形态**：状态读写 SHALL 经 dao 按主键定位的具名增删改查入口；dao 需要向上层给数据时
  SHALL 返回基本类型 / 不可变快照，SHALL NOT 返回 pojo 对象。
- **存量治理**：只减不增基线登记 → 逐批销项至零 → 删除基线、转纯全量硬门禁。
- **执行点**：`check_all.py` 第 17 步、源码语义锁、`openspec/config.yaml`、
  `change-review.js` 维度、四个 agent、规则文档 4.2.3、架构原则检查项。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-ownership`：新增「三族交叉 pojo 所有权 SHALL 由 dao 独占」Requirement
  与 Scenario（本里程碑归档时同步主 spec）。

## Impact

- 代码：约 77 个 `src/main` 文件（X1/X2/X3 并集）、新增判据脚本与基线、
  新增源码语义锁、相关测试；5 个 `.proto` 与只读外部源码零改动。
- 门禁：`check_all.py` 由 16 步扩为 17 步；第 3 步 16 条、第 4 步 283 点、
  第 13 步 8 条 calls=10、第 14 步 refs=155、第 15/16 步 mode=full 保持不变。
- 架构：触及 A2（依赖方向 / DIP）、A4（单一职责）、A6（不引入 Java 自造兜底）、A10。
- 约束：`scene-server/process/` 下的 `ProcessService` 因 `scope_of()` 判 process，
  SHALL NOT 通过改声明为 `InBattleService` 或大规模移包来绕过（会新增契约作用域错位，
  规则 7 SHALL NOT 扩基线）；唯一合规路径是把 pojo 访问收口到 dao 具名入口。
- **BREAKING**：dao 返回类型变化、新增具名入口属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁与收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

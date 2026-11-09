## 1. 定稿（本轮）

- [x] 1.1 实测三类残留：注释归属错误 / 中文「上下文」措辞 / 7 个测试类名
- [x] 1.2 核实 `BattleContextView` 及 13 个窄接口均未声明 `isDynamicBlockedAt`，真正实现在 `BattleSession:969` 与本 service 私有 `:740`
- [x] 1.3 核实全库 34 行「上下文」里多数是同形异义的合理语义，定「不改」边界
- [x] 1.4 核实 7 个测试类名的全库引用只剩归档 change 文档、`@DisplayName` 不含旧名
- [x] 1.5 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（本轮）

- [x] 2.1 `BattleUnitMovementService:819` 注释改指本类私有 `isDynamicBlockedAt(...)`，去掉错误的 `BattleContextView` 类型限定
- [x] 2.2 `BattleContextView.java:4`「战斗单位上下文」→「战斗单位能力视图」
- [x] 2.3 `BattleContextViewContractTest.java:22`「战斗上下文能力域契约」→「战斗能力视图契约」
- [x] 2.4 复核 3 个文件仍纯 CRLF、无代码逻辑改动

## 3. 验证（本轮）

- [x] 3.1 先 export JDK 21；定向相关测试、模块全量 `mvn -pl scene-server test`、全模块 `mvn test`
- [x] 3.2 `mvn spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --changes --specs`
- [x] 3.3 复核 diff 仅 3 处注释行、行尾纯 CRLF、旧措辞与错误归属归零、无临时文件残留

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填
- [x] 4.2 `openspec archive` 同步 `battle-naming-consistency` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯注释收敛、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、diff 统计、行尾复核、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：三类残留归类；`BattleContextView` 及 13 个窄接口均未声明

  `isDynamicBlockedAt`（真正实现在 `BattleSession:969` 与本 service 私有 `:740`）；

  全库 34 行「上下文」多数是同形异义的合理语义；7 个测试类名引用只剩归档文档。

- 实施（2.x）：**3 文件 / 3 增 3 删**，纯 CRLF（951/951、16/16、120/120）：

  ① `BattleUnitMovementService:819` 改指「本类私有 isDynamicBlockedAt(...)」，去掉错误的

  `BattleContextView` 类型限定；② `BattleContextView.java:4`「战斗单位上下文」→

  「战斗单位能力视图」；③ `BattleContextViewContractTest.java:22`「战斗上下文能力域契约」

  →「战斗能力视图契约」。零代码逻辑 / 签名 / 类名变更，不动其它「上下文」语义与归档文档。

- 验证（3.x，JDK 21）：定向 `BattleContextViewContractTest,MoveGateTest,

  GameUnitMoveBoundaryTest,BattleLayerContractTest` **32 / 0 / 0**；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（3 个改动文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 90/0）全通过；

  旧措辞 `BattleContextView.isDynamicBlockedAt` / `战斗单位上下文：` /

  `战斗上下文能力域契约` 全库归零，无临时文件残留。

- 归档与提交（4.x）：同步 `battle-naming-consistency` 主 spec、修 TBD Purpose、归档；

  见最终本地 commit（不 push，由用户推送）。

  **归档说明**：纯注释收敛、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`

  第 4 节**不适用** `SceneServerAnalysis` 回写。7 个测试类名与全库其它「上下文」措辞

  按 design 边界保留，登记为剩余候选。


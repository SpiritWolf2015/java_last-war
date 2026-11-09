## 1. 定稿（本轮）

- [x] 1.1 实测 7 个测试的实际被测 service、`@Test` 数、旧类名在文件内只出现 1 次
- [x] 1.2 核实 7 个短名全库零冲突、`@DisplayName` 不含旧名、7 文件纯 CRLF
- [x] 1.3 实测全库引用：7 文件自身 + 2 个归档 change 文档 + 14 个 docs 约 55 处，抽查均为带日期的历史叙述
- [x] 1.4 写 proposal / design / tasks / delta spec，`openspec validate --strict`

## 2. 实施（本轮）

- [x] 2.1 `git mv` 7 个测试文件为短名文件名
- [x] 2.2 改 7 处 class 声明为新短名；`@DisplayName` / 断言 / 用例 / 注释零改动
- [x] 2.3 复核 `git status` 识别为 rename、7 文件仍纯 CRLF

## 3. 验证（本轮）

- [x] 3.1 先 export JDK 21；D6 `mvn -pl scene-server -am clean test-compile`
- [x] 3.2 定向新类名 7 个测试 + 门禁、模块全量 `mvn -pl scene-server test`、全模块 `mvn test`
- [x] 3.3 `mvn spotless:check` / `checkstyle:check` / `git diff --check` / `openspec validate --changes --specs`
- [x] 3.4 复核 Java 代码里旧类名零残留；docs / 归档 change 文档按 D2 保留并登记为已知残留

## 4. 归档与提交（本轮）

- [x] 4.1 tasks 全勾选 + 验证记录回填（含 docs 已知残留登记）
- [x] 4.2 `openspec archive` 同步 `battle-test-naming-consistency` 主 spec，修正归档生成的 TBD Purpose
- [x] 4.3 `openspec validate` 复核、本地 commit（不 push）；归档说明注明「纯测试类名收敛、无 C++ 语义变更，不适用 SceneServerAnalysis 回写」

（实施后回填：各命令结果、rename 识别、残留复核、commit hash）

### 验证记录（2026-11-09）

- 前置实测（1.x）：7 个测试实际被测 service（3 个同测 PlayerState、GoodsAbsorb 跨 2 个）、

  旧类名在每文件只出现 1 次、7 个短名零冲突、`@DisplayName` 不含旧名、7 文件纯 CRLF；

  全库引用 = 7 文件自身 + 2 归档 change 文档 + 14 个 docs 约 55 处（均为带日期历史叙述）。

- 实施（2.x）：`git mv` 7 个文件为 `AltarTest` / `EnterBattleTest` / `GoodsAbsorbTest` /

  `GuideStepTest` / `MoveGateTest` / `PhaseBridgeTest` / `RebornTest`，同步 7 处 class 声明；

  `@DisplayName` / 断言 / 用例 / 注释零改动；`git status` 识别为 rename（RM）；行尾全纯 CRLF。

- 验证（3.x，JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；

  定向新类名 7 个 + `BattleLayerContractTest` **48 / 0 / 0**；

  模块全量 `mvn -pl scene-server test` **BUILD SUCCESS**；全模块 `mvn test` **BUILD SUCCESS**。

- 静态校验：`spotless:check` / `checkstyle:check`（7 个改名文件零新增 WARN）/

  `git diff --check` / `openspec validate`（--changes 13/0、--specs 91/0）全通过；

  **Java 代码里 `VirtualThreadBattleMessageHandler` 残留归零**。

- **docs / 归档文档已知残留登记（3.4 / design D2）**：14 个 `docs/` 文档约 55 处与

  2 个归档 change 文档仍引用旧测试类名，全部是带日期的历史叙述，按历史快照**零改动**；

  且 `SceneServerAnalysis` 下 md 行尾混合、批量 Edit 会造成整文件规范化巨量 diff。

  本轮纯 Java 测试改名、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md`

  第 4 节**不适用** `SceneServerAnalysis` 回写。此处显式登记，不静默放过。

- 归档与提交（4.x）：同步 `battle-test-naming-consistency` 主 spec、修 TBD Purpose、归档；

  见最终本地 commit（不 push，由用户推送）。


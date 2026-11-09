## Context

P2-6 上一轮已收敛注释措辞，本轮处理剩余项：7 个测试类名仍沿用已删除的 facade 名 `VirtualThreadBattleMessageHandler`。该 facade 在 `split-battle-message-handler-by-domain` 批 8 删除，22 个入站消息方法由 7 个能力域 service 承接；测试类早已改为直接构造对应 service 实例，类名滞后。

### 实测：7 个测试的实际被测对象

| 旧类名 | @Test | 实际测的 service |
|---|---|---|
| `VirtualThreadBattleMessageHandlerAltarTest` | 1 | `BattlePlayerStateMessageService`（祭坛 `handleReportAltarStrawSolder`） |
| `VirtualThreadBattleMessageHandlerEnterBattleTest` | 2 | `BattleEntryMessageService` |
| `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` | 16 | **跨 2 个**：`BattleGoodsMessageService` + `BattleSpecialActionMessageService` |
| `VirtualThreadBattleMessageHandlerGuideStepTest` | 1 | `BattlePlayerStateMessageService`（引导步骤） |
| `VirtualThreadBattleMessageHandlerMoveGateTest` | 7 | `BattleMovementMessageService` |
| `VirtualThreadBattleMessageHandlerPhaseBridgeTest` | 3 | `BattlePlayerStateMessageService`（phase 桥接） |
| `VirtualThreadBattleMessageHandlerRebornTest` | 2 | `BattleRecoveryMessageService` |

- 每个文件里旧类名**只出现 1 次**（class 声明），`@DisplayName` 均不含旧名 → 改名零连带改动。
- 短名 `AltarTest` / `EnterBattleTest` / `GoodsAbsorbTest` / `GuideStepTest` / `MoveGateTest` / `PhaseBridgeTest` / `RebornTest` 全库**零冲突**。
- 7 个文件均纯 CRLF。

## Decisions

### D1 · 命名映射：去旧前缀保留主题

| 旧 | 新 |
|---|---|
| `VirtualThreadBattleMessageHandlerAltarTest` | `AltarTest` |
| `VirtualThreadBattleMessageHandlerEnterBattleTest` | `EnterBattleTest` |
| `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` | `GoodsAbsorbTest` |
| `VirtualThreadBattleMessageHandlerGuideStepTest` | `GuideStepTest` |
| `VirtualThreadBattleMessageHandlerMoveGateTest` | `MoveGateTest` |
| `VirtualThreadBattleMessageHandlerPhaseBridgeTest` | `PhaseBridgeTest` |
| `VirtualThreadBattleMessageHandlerRebornTest` | `RebornTest` |

选短名而非 service 前缀名，理由：① 3 个测试同测 `BattlePlayerStateMessageService`，用 service 前缀仍需主题后缀区分，名字长达 47 字符；② `GoodsAbsorbTest` 跨 2 个 service，任何单一 service 前缀都会误导；③ 这些测试本就按**场景主题**组织，主题名是最准确标识；④ 同包下短名零冲突。surefire 靠文件名匹配 `*Test`，文件名与类名保持一致即可，零配置改动。

### D2 · docs / 归档文档按历史快照保留

全库引用实测：7 个测试文件自身 + 2 个归档 change 文档（`2026-11-06-battle-scoped-message-routing/tasks.md`、`2026-11-06-refine-battle-context-contracts/design.md`）+ **14 个 `docs/` 文档约 55 处**。

抽查 14 个 docs 的引用上下文，全部是带日期的历史叙述（「**已补齐（2026-03-23，phase桥接）**」「已新增 X 覆盖…」「回归 X」等），与 `battle-naming-consistency` 主 spec 的「归档文档按历史快照保留」scenario 同性质。且按既有教训，`SceneServerAnalysis` 下各 md 行尾不统一（details/00 为 CRLF、06/08 为 LF、部分主文档混合），Edit 对混合行尾文件会把**整个文件**规范化成 LF，批量改 55 处会产生巨量无业务价值 diff 并掩盖历史语义。故：

- docs 与归档 change 文档**零改动**，旧类名作为已知残留**显式登记**在 tasks / 归档说明与 design 本段，不静默放过；
- 本轮纯 Java 测试改名、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写。

### D3 · 零语义变更，不建 MODIFIED delta

按 `fix-battle-spec-purpose-sections` 先例，主 spec requirement 无新增 / 修改 / 删除，不建 `## MODIFIED Requirements`；delta spec 用新 capability `battle-test-naming-consistency` 承载一条可校验约束（不编码类名，符合 `config.yaml` specs 规则）。

### D4 · 行尾与提交

7 个文件纯 CRLF，`git mv` 不改内容、class 声明按 CRLF 精确替换；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check`、`spotless:check` 兜底，并复核 `git status` 识别为 rename 而非 delete+add。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / OCP | 只改标识，不动职责与依赖 |
| A1-A9 | 不改线程模型、不引入全局结构、不改层次契约、不放宽既有断言、不新增依赖 |
| 规则 29 | 改代码同步改注释——兑现改名后遗留的类名不一致 |

## Risks / Trade-offs

- 短名不体现具体 service，但主题名 + 包路径（`battle/handler`）+ 文件内显式 service 实例字段已足够定位；相比 service 前缀名更贴近 `GoodsAbsorbTest` 跨 2 个 service 的现实。
- docs 55 处旧类名继续存在，未来全库 grep 会命中；已按 D2 显式登记，属可追溯的历史残留而非遗漏。

## Non-Goals

不改任何代码逻辑 / 断言 / 用例 / `@DisplayName`、不动 docs 与归档 change 文档、不新建类、不改任何主 spec requirement 文本、不做 P1-4 扫描驱动重构 / 清单收敛试点等其它候选。

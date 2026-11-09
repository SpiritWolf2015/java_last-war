## Why

P2-6 剩余项：7 个 `VirtualThreadBattleMessageHandler*Test` 测试类名仍沿用已删除的生产类型名（facade 在批 8 已删除，7 个能力域 service 承接全部入站消息）。实测这些测试实质分别测 `BattlePlayerStateMessageService` / `BattleEntryMessageService` / `BattleGoodsMessageService` + `BattleSpecialActionMessageService` / `BattleMovementMessageService` / `BattleRecoveryMessageService`，类名与被测实现已不一致；短名（`AltarTest` 等）全库零冲突，`@DisplayName` 均不含旧名，改名只需 7 个 `git mv` + 7 处 class 声明。

全库引用除 7 个文件自身外还有 2 个归档 change 文档与 **14 个 `docs/` 文档约 55 处**，抽查全部是带日期的历史叙述（「已补齐（2026-03-23）…」），与归档文档同性质；且 `SceneServerAnalysis` 下 md 行尾混合、批量 Edit 会造成整文件规范化巨量 diff。本轮按历史快照保留 docs 与归档文档，在 design/tasks 显式登记为已知残留。

## What Changes

- 7 个测试文件重命名为去旧前缀的短名，同步 7 处 class 声明；零代码逻辑 / 断言 / 用例变更。
- 新增 capability `battle-test-naming-consistency`，用 ADDED requirement 固化「测试类名 SHALL 反映实际被测能力域 / 主题、SHALL NOT 沿用已删除的生产类型名，历史文档引用按快照保留」。
- 零语义变更按 `fix-battle-spec-purpose-sections` 先例不建 MODIFIED delta。

## Impact

- 仅 `scene-server/src/test/.../battle/handler/` 下 7 个文件 + openspec change；production 行为零改动。
- 归档后新增主 spec `battle-test-naming-consistency`；docs / 归档 change 文档的旧类名按历史保留，登记为已知残留。
- 纯测试类名收敛、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写。

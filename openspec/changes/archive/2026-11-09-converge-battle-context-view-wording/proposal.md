## Why

`rename-battle-unit-context-to-view`（2026-11-08）把聚合契约 `BattleUnitContext` 改名为 `BattleContextView` 后，`scene-server/src` 与 2 个活主 spec 的类型名已归零，但该 change 的 Non-Goals 明确把两处自然语言措辞登记为后续候选：① `BattleUnitMovementService:819` 注释把 `isDynamicBlockedAt` 归到契约名下——实测 `BattleContextView` 及 13 个窄接口均未声明该方法，真正实现在 `BattleSession:969` 与本 service 私有 `isDynamicBlockedAt`（:740）；② `BattleContextView.java:4`「战斗单位上下文」与 `BattleContextViewContractTest.java:22`「战斗上下文能力域契约」仍沿用旧名语义，与 View 不一致。此外批 8 还登记了 7 个 `VirtualThreadBattleMessageHandler*Test` 历史类名。

按 P2-6 本轮只收敛注释措辞：修 ① 的归属错误、把 ② 的中文描述对齐「能力视图」；不动其它合理「上下文」语义、不动测试类名。

## What Changes

- 3 处注释 / 3 个 Java 文件，纯自然语言措辞，零代码逻辑 / 签名 / 类名变更。
- 新增 capability `battle-naming-consistency`，用 ADDED requirement 固化「类型改名后 SHALL 同步注释措辞与类型归属、注释 SHALL NOT 指向不存在的成员」。
- 零语义变更按 `fix-battle-spec-purpose-sections` 先例不建 MODIFIED delta。

## Impact

- 仅 `BattleUnitMovementService.java` / `BattleContextView.java` / `BattleContextViewContractTest.java` 的注释行 + openspec change；production 行为零改动。
- 归档后新增主 spec `battle-naming-consistency`；7 个测试类名与全库其它「上下文」措辞按 design 边界保留，登记为剩余候选。
- 纯注释收敛、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

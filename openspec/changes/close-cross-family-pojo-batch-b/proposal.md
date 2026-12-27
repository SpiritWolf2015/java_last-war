# Proposal

## Why

M1-4 收口 X3 前 3 个大文件后，基线剩 18 条 X3 存量。按里程碑 A D3，
M1-5 处理「X3 7 个大文件的后 4 个」（`BattleUnitMovementService` /
`DamageService` / `AiBehaviorService` / `NpcService`），沿用 M1-4 已建立的
`ProcessXxxQueryDao` 具名入口与 `BattleValueFactoryDao` 工厂形态。

## What Changes

- 替换 4 个文件的跨族 pojo 调用 / `new` 为 dao 具名入口，补齐新出现的 dao 方法。
- 销对应 X3 基线条目；同步受影响的源码语义锁断言。
- 判据脚本不变（M1-4 口径），第 17 步仍为只减不增基线。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：无新增 Requirement，仅存量销项。

## Impact

- 代码：4 个 process service + 若干 dao 方法补充 + 语义锁；基线按实测销项。
- 门禁：第 18 步 201 条、第 14 步 refs=155 等既有基线不变。
- **BREAKING**：调用点形态变化属 P1 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

# Proposal

## Why

M1-4 / M1-5 已收口 X3 前 7 个大文件，基线剩 14 条 X3 存量（其余 14 文件）。
按里程碑 A D3，M1-6 一次性收口其余 14 文件，使 X3 存量清零，为 M1-7 转纯全量硬门禁做准备。

## What Changes

- 沿用 `ProcessXxxQueryDao` / `BattlePojoQueryDao` / `BattleValueFactoryDao` 具名入口，
  替换剩余 14 文件的跨族 pojo 调用与 `new` 异族 pojo，补齐新出现的 dao 方法。
- 销全部 X3 基线条目；同步受影响的源码语义锁断言。
- 判据脚本不变，第 17 步仍为只减不增基线形态（M1-7 转纯全量硬门禁）。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：无新增 Requirement，仅存量销项。

## Impact

- 代码：14 个 process service 与 dao 方法补充 + 语义锁；基线按实测销项。
- **BREAKING**：调用点形态变化属 P1 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

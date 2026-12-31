# Proposal

## Why

里程碑 `milestone-process-tcpsession-single-track-di` 归档后，第 14 步
`check_cross_scope_dependency.py` 仍是全库唯一保持较大只减不增基线的门禁：
`refs=159 targets=55 allowlist=45 violations=0`。45 条登记目标中
`process-shared` / `battle-owned` / `tcpsession-shared` 均标注「待逐批收口」，
与 `BattleSession拆分开发规则.md` 4.1.3（J10）「进程级只读快照 SHALL 结构上不可变、
非只读目标 SHALL 走 command 通道收口并逐批销项」的正向要求不一致。
本里程碑按 J10 把这三批存量逐批收口，使第 14 步最终只剩
`owner-thread-writable` 的合法登记（或转纯全量硬门禁）。

## What Changes

- **路径 A · 目标只读化**：对 `readonly_reasons()` 只差 `non-final-class` 的无状态
  service / 工厂补 `final`，达成发布后只读后由 `READONLY_TARGET_REGISTERED` 强制销项。
- **路径 B · 契约作用域对齐**：对 `declared != measured` 的 `battle-owned` 目标
  按规则 7 把契约声明 / 包路径对齐 `scope_of()`，跨族引用自然降为同族，
  同时销 `thread_ownership_contract_scope_allowlist.txt` 的对应条目。
- **路径 C · command 通道收口**：对确有运行态写入的 `process-shared` 目标
  把跨族写操作入队到 owner 线程，消除字段 / 构造参数跨族引用后同步下调计数或销项。
- 每个子 change 独立实证、独立跑第 14 步与其它 17 步、单独本地提交（不 push）。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「登记目标 SHALL 按 J10 三条路径逐批收口」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs=159 / targets=55` 保持不增，基线只减不增；
  `REFS_INCREASE` / `STALE_COUNTS` / `READONLY_TARGET_REGISTERED` 判据一字不改。
- 代码：按子批触及 scene-server / common 生产代码与测试夹具；
  5 个 `.proto` 与只读外部源码零改动。
- **BREAKING**：`final` 类、`implements` 变更、字段形态变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

# Proposal

## Why

`align-goods-contract-scope` 销项 2 条后，`thread_ownership_contract_scope_allowlist.txt`
剩 9 条错位。逐条量化显示：`VirtualThreadServerFramework.java`
（`declared=tcpsession measured=process`）若改契约为 `ProcessController`，
会新增 2 个 `UNDECLARED_CROSS_SCOPE_TARGET`（`SessionLifecycleService` / `SessionTable`）；
但 `scope_of()` 的 `SESSION_MARKERS` 含 `/tcpsession/`，因此**移包到
`common/tcpsession/` 使包路径判 tcpsession、契约族保持不变**，即可零连锁销项。

这是与 goods「成对改契约」互补的第二种样板：**移包对齐 `scope_of()` 口径**，
不改契约族也就不重判第 14/17 步的引用边。

## What Changes

- `VirtualThreadServerFramework` 从 `common/handler/` 移到 `common/tcpsession/`，
  补 14 个 `common.handler` 类型 import；4 个引用文件的 FQN import 同步；
  `VirtualThreadNettyServer` 补新包 import。
- 基线条目销项（`allowlist` 9 → 8，只减不增）。
- 同步 3 处门禁形态锁：`MessageHandlerManagerScopeContractTest` 计数锁 9 → 8、
  `FRAMEWORK` 路径常量与「条目不销项」断言改为「已销项」；
  `check_di_single_track.py` 的 `RUNTIME_OWNER_CREATIONS` 4 条路径改为新包
  （有限具名集合大小 22 不变，SHALL NOT 追加新例外）。

## Capabilities

无（纯移包与契约作用域对齐，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：1 个 Java 文件移包、5 个文件 import 调整；基线 1 个文件；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 3 步 `contract-scope: declared=407 allowlist=8 violations=0`；
  第 14/17/18/20 步计数零变化。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

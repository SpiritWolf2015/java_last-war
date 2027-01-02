# Proposal

## Why

D2（`audit-bulk-dao-scope-migration/design.md`）给出的前置顺序第一步是
「process/ 承载类的契约作用域对齐，逐批销项
`thread_ownership_contract_scope_allowlist.txt` 的错位条目」。
本轮先量化 11 条错位各自改契约后的连锁成本（临时改动逐字回退），
再选零连锁的最小闭环落地：

| 条目 | 契约变更 | 第 17 步 | 第 14 步 |
|---|---|---|---|
| `GoodsConfig.java` | `InBattlePojo` → `ProcessPojo` | 1 | 1 |
| `GoodsManager.java` | `InBattleDao` → `ProcessDao` | 1 | 1 |
| 两条**一起**改 | 同族化后互相抵消 | 0 | 0 |

其余条目单独改的连锁从 1~39 处不等（`GameUnit.java` 第 17 步 39 处、
`Position.java` 11 处），需先收口跨族调用与字段，留后续批次。

## What Changes

- `GoodsConfig` / `GoodsManager` 契约声明改为 `ProcessPojo` / `ProcessDao`，
  与 `scope_of()` 对 `scene-server/.../goods/` 判 process 的口径对齐；import 同步。
- `thread_ownership_contract_scope_allowlist.txt` 销掉这两条（`allowlist` 11 → 9），
  SHALL NOT 新增条目或抬高计数。
- 不改方法体、不改调用点、不改 DI 图、不改其它门禁与主 spec。

## Capabilities

无（纯契约标记接口对齐，`.openspec.yaml` 设 `skip_specs: true`）。

## Impact

- 代码：2 个 Java 文件；基线：1 个文件；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 3 步 `contract-scope: declared=407 allowlist=9 violations=0`；
  第 14 步 `refs=135 → 133`、`targets=39 → 38`、`allowlist=1` 不变；
  第 4 步 `changed=2 violations=0`；第 17/18/20 步计数零变化。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

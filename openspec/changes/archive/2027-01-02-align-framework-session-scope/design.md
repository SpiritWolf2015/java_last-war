# Design

## Context

动机见 `proposal.md`。口径：

- `scope_of()`（`check_thread_ownership_no_lock.py:85-95`）对 `common`：
  路径含 `/tcpsession/`、`/session/` 或特定类名标记时判 tcpsession，否则 process。
- `VirtualThreadServerFramework` 声明 `TcpSessionController`，原位于
  `common/handler/`，故 `declared=tcpsession measured=process`。
- 契约族变化会重判第 14 步 J10 与第 17 步 X1~X3 的全库引用边；
  **包路径变化只影响 `scope_of()` 与按路径登记的有限具名例外**。

## Goals / Non-Goals

**Goals**：落地第二种零连锁销项样板；基线只减不增；全 20 步与全库测试保持绿；
给出剩余 8 条的路径分类。

**Non-Goals**：不改契约声明；不销项其余 8 条；不改 `scope_of()` 口径；
不改 DI 图形态（仅同步例外集合路径）；不改消息 ID / 线格式 / 5 个 `.proto`；
不触碰只读外部源码。

## Decisions

### D1 移包优先于改契约

改契约虽能对齐 `scope_of()`，但会把 `SessionLifecycleService` / `SessionTable`
（TcpSession 族）的持有关系变成跨族，产生无法登记的新违规。移包保持
`TcpSessionController` 契约族不变，第 14/17 步的引用边判定不变，
是唯一零连锁路径。

### D2 按路径登记的门禁形态锁 SHALL 同步

| 锁 | 同步内容 |
|---|---|
| `MessageHandlerManagerScopeContractTest` | `FRAMEWORK` 路径常量、计数锁 9 → 8、「条目不销项」→「已销项」 |
| `check_di_single_track.py` | `RUNTIME_OWNER_CREATIONS` 4 条 `(rel, type)` 路径改为新包，集合大小 22 不变 |
| `thread_ownership_contract_scope_allowlist.txt` | 销掉 1 条，`STALE` 信号即销项依据 |

SHALL NOT 借移包追加新例外或抬高计数。

### D3 剩余 8 条路径分类

- 可继续用「移包」：`attribute/` / `gameobject/` 下的条目若契约语义确属 battle，
  可移入 `/sceneserver/battle/` 作用域包（但 `Position` / `GameUnit` 等被全库引用，
  移包面大，需先量化）。
- 只能用「改契约」：需先收口跨族调用与字段（`AttributeModifier` 18 处 X3 等），
  成本排序见 `align-goods-contract-scope/design.md` D2。

## Risks / Trade-offs

- [移包改变 `RUNTIME_OWNER_CREATIONS` 的路径键] → 已逐条同步并跑 `--self-test`，
  SHALL NOT 扩大集合。
- [包路径变化属 P6 结构变更] → 发布走停服更新、不作 hotfix patch。

## Migration Plan

量化 → 移包 + import 同步 → 销项基线 → 形态锁同步 → 全 20 步 + 全库测试 +
`openspec validate` → 归档。回滚按本地 commit 单独 revert（不 push）。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：不改职责与依赖方向，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1 / 10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
9. A2：实例仍由编译期 DI 图构造注入，无 Spring 注解 / `getInstance()`，满足。
11. A4 / 13. A6 / 16. A9：无静态兜底、无 C++ 语义改动、只读源码零改动，满足。
17. A10：一文件一主体形态不变，满足。
18. A10：包路径变化已在 Impact 标注，停服更新，满足。
19. A10 / 4.1.2：不改常量、后缀层次、`transient`、J6~J9，满足。

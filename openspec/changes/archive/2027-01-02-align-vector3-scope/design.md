# Design

## Context

动机与预检见 `proposal.md`。口径：

- `scope_of()` 的 `BATTLE_PKGS` 含 `/sceneserver/battle/`，
  `gameobject/base/` 判 process，`battle/model/` 判 battle。
- `readonly_reasons()`（`check_cross_scope_dependency.py:173-194`）把
  `non-final-class` / `non-final-field` / `public-void` 计入只读缺口；
  `Vector3` 是 `@Data` + public 非 final 字段，`Vector3WriteDao` 有 3 处
  setter 具名入口，故不能靠只读化消掉 `Vector3 refs=3`。
- 规则 7 判据由**契约声明**驱动：`CONTRACT_SCOPE_CHANGED` 对相对
  `origin/main` 有变更的基线条目阻断，`adapter` 标记允许仅适配性改动。

## Goals / Non-Goals

**Goals**：零连锁销项 `Vector3`；基线只减不增；全 20 步与全库测试保持绿；
沉淀「移包对齐 `scope_of()`」在 pojo 上的复用条件。

**Non-Goals**：不改契约声明；不碰 `UnitMovementState` / `GameUnit` 的契约；
不销项其余 4 条；不改 `scope_of()` 口径；不改消息 ID / 线格式 / 5 个 `.proto`；
不触碰只读外部源码。

## Decisions

### D1 选移包而非「预收口 + 整簇同族化」

上轮属性簇模式需要先预收口 X3、再把 pojo/service/dao 整簇改契约；
`Vector3` 的连锁 X1 来自两个**大载体**（`BattleValueFactoryDao` 有 20+ 处
`vector3` 工厂调用、`GameUnitQueryDao` 是核心 dao），J10 引用来自
`UnitMovementState` / `GameUnit`（后者是剩余最难的错位条目）。
改契约路径会牵连大范围；移包路径只改 `scope_of()` 判定与 import，
是唯一零连锁且可在本轮闭环的选择。

### D2 `adapter` 标记是规则 7 既定机制，不是扩基线

`GameUnit.java` 因 import 同步被 `CONTRACT_SCOPE_CHANGED` 阻断。
规则 7 文档明确「基线 reason 带 `adapter` 标记的调用方适配期条目允许仅适配性改动，
仍须命中错位判据且 SHALL NOT 借此销项」，由 `CS_ADAPTER_CHANGED_GREEN` 真红锁定。
本轮给该条目加标记（条目数 4 不变、不销项、仅 import 适配），
SHALL 在后续 `GameUnit` 销项批次一并移除标记。

### D3 剩余 4 条

`Position` / `GameUnit` / `Hero` / `NPC` 均在 `gameobject/` 下、
`declared=battle measured=process`，理论上可同样移包到 battle 作用域；
但 `GameUnit` 被全库大量引用且自身是最大连锁源（39 处 X3），
SHALL 先做单条量化再决定移包或同族化，禁止批量一刀切。

## Risks / Trade-offs

- [84 个 FQN import + 同包测试引用] → 全局替换 + `test-compile` 与全库测试兜底，
  SHALL NOT 留下同包无 import 的悬垂引用。
- [包路径变化属 P6 结构变更] → 发布走停服更新、不作 hotfix patch。

## Migration Plan

预检 → 移包 + import 同步 → 销项基线与计数锁 → `adapter` 适配期登记 →
全 20 步 + 全库测试 + `openspec validate` → 归档。
回滚按本地 commit 单独 revert（不 push）。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：不改职责与依赖方向，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1 / 10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
9. A2：实例仍由编译期 DI 图构造注入，无 Spring 注解 / `getInstance()`，满足。
11. A4 / 13. A6 / 16. A9：无静态兜底、无 C++ 语义改动、只读源码零改动，满足。
17. A10：一文件一主体形态不变，满足。
18. A10：包路径变化已在 Impact 标注，停服更新，满足。
19. A10 / 4.1.2：不改常量、后缀层次、`transient`、J6~J9，满足。

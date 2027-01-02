# Design

## Context

动机与量化表见 `proposal.md`。补充口径：

- `scope_of()` 对 `scene-server` 只在 `/sceneserver/battle|system|sight/...` 判 battle，
  `goods/` / `attribute/` / `gameobject/` 均判 process。
- 规则 7 的错位条目为 `declared=battle measured=process`（或
  `declared=tcpsession measured=process`），SHALL 对齐契约声明与包路径作用域，
  相对 `origin/main` 有变更的文件 `CHANGED` 阻断，对齐后 `STALE` 强制销项。
- 第 17 步 X1~X3 与第 14 步 J10 均按 `implements` 契约族判定，改契约会重判全库引用边。

## Goals / Non-Goals

**Goals**：落地零连锁的最小销项样板；规则 7 基线只减不增；第 14 步计数回落；
全 20 步与全库测试保持绿；给出剩余 9 条的成本排序与后续批次建议。

**Non-Goals**：不销项其余 9 条；不批量 dao 同族化；不改首参形态；不改 `scope_of()` 口径；
不改消息 ID / 线格式 / 5 个 `.proto`；不触碰只读外部源码。

## Decisions

### D1 先量化、后选型

对 11 条逐条临时改契约并跑第 17/14 步，得到连锁成本排序
（`audit-bulk-dao-scope-migration` 的 D2 序 1 实证延续）：
`GoodsConfig` / `GoodsManager` 单独改各 1+1 处，但两者是「dao 返回 pojo」的配对关系，
**一起改后同族化，连锁归零**。因此以「相关条目成对销项」为单位选批，
优先零连锁闭环，避免为单条销项引入无法登记的跨族引用。

### D2 剩余 9 条的成本排序与批次建议

| 成本 | 条目 | 备注 |
|---|---|---|
| 低 | `VirtualThreadServerFramework`(0,2)、`AttributeModifier`(2,0)、`AttributeValue`(3,1)、`Vector3`(2,1)、`HeroAttribute`(1,3) | 可组合试点，仍有 4 处 X3 + 1~3 处 J10 需收口 |
| 中 | `NPC`(5,2)、`Hero`(7,3)、`Position`(11,1) | 需先把跨族调用收口到 dao 具名入口 |
| 高 | `GameUnit`(39,3) | 核心实体，SHALL 单独里程碑 |

每批 SHALL 先做「成对一起改」的连锁预检，再按只减不增销项基线，
SHALL NOT 单条外推。

### D3 验收口径

改契约后第 3 步 SHALL `violations=0` 且 `stale=0`，第 14 步 `allowlist=1` 不变，
第 17 步 `violations=0 mode=full`，第 20 步 `violations=0 mode=full`。

## Risks / Trade-offs

- [契约标记接口变化属 P6 结构变更] → 发布走停服更新、不作 hotfix patch。
- [成对销项依赖条目间的配对关系] → 后续批次 SHALL 先量化再选型，禁止批量一刀切。

## Migration Plan

D1 量化 → 成对改契约 → 销项基线 → 全 20 步 + 全库测试 + `openspec validate` → 归档。
回滚按本地 commit 单独 revert（不 push）。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：不改职责与依赖方向，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1 / 10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
9. A2：实例仍由编译期 DI 图构造注入，无 Spring 注解 / `getInstance()`，满足。
11. A4 / 13. A6 / 16. A9：无静态兜底、无 C++ 语义改动、只读源码零改动，满足。
17. A10：无新增 Java 文件，一文件一主体形态不变，满足。
18. A10：`implements` 变化已在 Impact 标注，停服更新，满足。
19. A10 / 4.1.2：不改常量、后缀层次、`transient`、J6~J9，满足。

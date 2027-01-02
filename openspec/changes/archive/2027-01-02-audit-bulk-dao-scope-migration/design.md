# Design

## Context

动机见 `proposal.md`。试点口径（2027-01-02，临时改动逐字回退）：

| 项 | 实测 |
|---|---|
| 待迁移 dao | 19 个（`implements ProcessDao`），另 2 个窄接口 / 已存在 battle 类 |
| 命名冲突 | 3 个目标类名已存在于 `battle/world/`：`GameObjectCampQueryDao`、`GameUnitQueryDao`、`NavMapSnapshotQueryDao` |
| 试点迁移 | 17 个（跳过 2 个重复类；`ProcessGameUnitQueryDao` 改名 `GameUnitRuntimeQueryDao` 避冲突） |
| 首轮编译 | 5 个 `@Singleton` 组件 `IncompatiblyScopedBindings` + 1 处接口 import 缺失 |
| 去掉 `@BattleScope` 后 | `mvnw.cmd -pl scene-server -am test-compile -DskipTests` exit=0 |
| 第 14 步 | `refs=193 targets=47 allowlist=1 violations=7` |
| 第 17 步 | `violations=2 mode=full`（X1） |
| 其余 6 道门禁 | 全绿（第 3 步 `violations=0`、第 4 步 `points=410 ... violations=0`、第 18 步 `hits=0`、第 20 步 `violations=0`、第 15/19 步全绿） |

`readonly_reasons()`（`check_cross_scope_dependency.py:173-194`）把 `public void`
方法计入 `public-void` 缺口，因此「把 dao 改为 final + 无字段以达成发布后只读」
对含 `updateXxx` 的 dao 不成立。

## Goals / Non-Goals

**Goals**：记录批量推广不可达的量化证据与三条根因；给出真实前置条件与推荐顺序；
确认试点零残留、全 20 步与全库测试保持绿。

**Non-Goals**：不改生产代码 / 门禁脚本 / 基线 / 主 spec；不改已归档 change 文字；
不实施批量迁移或按主键化；不动 C++ 语义与只读外部源码。

## Decisions

### D1 三条不可行根因

1. **DI 作用域非单一**：`DaggerBattleRootComponent` 与
   `BattleServiceComponent` / `SceneMiscComponent` 等 `@Singleton` 组件都构造这些 dao；
   样板 `PositionQueryDao` 加 `@BattleScope` 成立是因其只被 `BattleComponent` 引用。
   批量迁移只能去掉 scope 注解、由 `@Inject` 构造在各自组件内实例化。
2. **J10 跨族字段**：`process/` 下 `ProcessService` 持有战斗族 dao 字段，
   按规则 7 与第 14 步基线均 SHALL NOT 新增条目；`readonly_reasons()` 又判定
   `public void` 为不可读缺口，无法靠只读化收口。
3. **X1 异族返回**：`AStarPathResult` / `WorldPoint` 是 `ProcessPojo`，
   dao 同族化后其 `create` 返回异族 pojo；要消除需同步把这批 pojo 契约也对齐，
   而 pojo 契约变更会连锁第 3 步规则 7 与第 17 步 X2/X3 判定。

### D2 真实前置条件（按主键化之前的依赖闭包）

| 序 | 前置里程碑 | 说明 |
|---|---|---|
| 1 | `process/` 承载类的契约作用域对齐 | 把 `scene-server/process/` 下承担战斗逻辑的 `ProcessService` / dao / pojo 契约族与 `scope_of()` 口径收敛，逐批销项 `thread_ownership_contract_scope_allowlist.txt` 的 10 条错位；SHALL NOT 扩基线 |
| 2 | J10 跨族字段收口 | 在 1 完成后跨族引用自然降为同族，`refs` 计数回落；`GameUnit|11|4|owner-thread-writable` 按只减不增销项 |
| 3 | 批量 dao 同族化 + 移包 | 此时才可按样板模式分批改契约 / 包 / import / `MIGRATED_QUERY_DAOS` / 语义锁计数锁 |
| 4 | 首参按主键化 | 最后才把 dao 具名入口首参从 pojo 改为主键，返回基本类型 / 不可变快照 |

### D3 样板结论的适用范围修订

`migrate-position-query-dao-scope` 的样板结论只对**单一被 `BattleComponent`
引用、不返回异族 pojo、不被 process 族 service 直接持有**的 dao 成立；
批量推广 SHALL NOT 由单点外推。该订正与本 change 并存，归档文字不改写。

## Risks / Trade-offs

- [试点只做临时改动并回退，未验证「完成前置条件后」的可达性] → 结论限定为
  「当前基线下批量迁移不可行」，D2 的顺序仍需后续里程碑实证。
- [归档 D4 原文与新结论并存] → 显式互相指向，遵守「只增不改留档」。

## Migration Plan

无生产迁移；后续按 D2 顺序另开里程碑与子 change 推进。

## Architecture Principles Compliance

1. SRP / 2. OCP / 4. DIP / 5. ISP / 6. LoD：本 change 只做审计与试点，满足。
3. LSP / 7. CARP：不新增继承，不适用。
8. A1 / 10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
9. A2：未引入业务单例、未出现手写 `new` 四层实例、无 Spring 注解，满足。
11. A4 / 13. A6 / 16. A9：无静态兜底、无 C++ 语义改动、只读源码零改动，满足。
17. A10 / 18. A10 / 19. A10 / 4.1.2：无 Java 文件改动，无结构变更，满足。

补充：第 15 步 P1-P4、第 17 步 X1-X3、第 18 步单轨、第 19 步禁 static 层方法、
第 20 步语句式命名、第 12 步规模规范均未改动，试点回退后计数一致。

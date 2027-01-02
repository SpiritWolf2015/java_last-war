# Design

## Context

动机与实证摘要见 `proposal.md` 的 Why。补充口径（2027-01-02 实测）：

| 项 | 实测 |
|---|---|
| `scope_of()`（`check_thread_ownership_no_lock.py:89-95`） | `scene-server` 仅 `/sceneserver/battle\|system\|sight/...` 判 battle，其余判 process |
| 规则 7 错位基线 | `thread_ownership_contract_scope_allowlist.txt` 剩 10 条（均 `declared=battle measured=process`） |
| 第 14 步基线 | `cross_scope_dependency_allowlist.txt` 剩 1 条 `GameUnit\|11\|4\|owner-thread-writable` |
| 第 3 步基线 | `thread_ownership_allowlist.txt` 16 条框架合法边界 |
| `Process*Dao` 规模 | 20 个 dao / 256 方法 / 1032 处调用点（已全部为语句式命名） |

**试点方法**：临时改写 `ProcessPositionQueryDao.java`（`queryX/queryY/queryZ`，
30 处调用点，最小的试点对象），跑 `spotless:apply` +
`mvnw.cmd -pl scene-server -am compile -DskipTests` 与 7 道门禁，随后逐字恢复；
`git status` 确认零残留。

| 试点 | 改动 | Dagger 编译 | 第 3 步 | 第 14 步 | 其余门禁 |
|---|---|---|---|---|---|
| A | 保持 `ProcessDao`，`@Inject` 注入 `UnitTable` | exit=0 | 绿 | `UNDECLARED_CROSS_SCOPE_TARGET UnitTable refs=2` | 全绿 |
| B | 契约改 `InBattleDao` + 注入 `UnitTable` | exit=0 | `CONTRACT_SCOPE_MISMATCH declared=battle measured=process` | `refs=135 targets=39 allowlist=1 violations=0` | 全绿 |
| 预检 | 单把 `Position` 改 `ProcessPojo` | 未编译 | 1 违规 | 1 违规（`refs=131`） | 第 17 步 11 违规 |

## Goals / Non-Goals

**Goals**：订正 D4 的错误论证并留痕；量化三条路径的连锁成本；给出可达路径与推荐顺序；
确认试点零残留、全 20 步与全库测试保持绿。

**Non-Goals**：不改生产代码 / 门禁脚本 / 基线 / 主 spec；不改已归档 change 的文字；
不实施契约同族化或按主键化；不动 C++ 语义与只读外部源码。

## Decisions

### D1 订正结论

`Process*QueryDao` 的「进程级」是契约标签与包路径口径，不是 DI 作用域：
它们由 `@BattleScope` 的 `BattleComponent` 构造并注入战斗级 service。
因此 `semanticize-process-query-daos/design.md` D4 的「Dagger 作用域不可达」结论有误，
留痕但不改写（归档文字冻结）。真正阻塞只有两条可判定门禁：

1. 第 14 步 J10：进程族 dao 持有战斗族 `UnitTable` 字段报
   `UNDECLARED_CROSS_SCOPE_TARGET`，基线只减不增，SHALL NOT 新增条目。
2. 第 3 步规则 7：契约同族化为 `InBattleDao` 后，`scope_of()` 仍按
   `process/dao/` 判 process，报 `CONTRACT_SCOPE_MISMATCH`，错位基线只减不增。

### D2 三条路径的连锁成本量化

| 路径 | 前提动作 | 连锁面 | 结论 |
|---|---|---|---|
| P1 保持现状 | 无 | 无 | 按主键化仍停留在「pojo 透传首参」；语句式命名与第 20 步已闭环 |
| P2 契约作用域对齐（销项 10 条错位） | 逐批把 `Position` / `GameUnit` / `Hero` 等声明改 `Process*` 或移包 | 单条预检即报第 3/14/17 步共 15 处违规；10 条预计百处级连锁；且第 14 步基线仍剩 `GameUnit` | 有独立治理价值，**不解锁按主键化**（dao 仍是 `ProcessDao`） |
| P3 契约同族化 + 移包（推荐） | 把 20 个 `Process*Dao` 契约改 `InBattleDao` 并移入 `/sceneserver/battle/` 作用域包 | 试点 B 显示第 14 步自动转绿；需同步：规则 7 错位基线销项、第 20 步判据面由 `/process/dao/` 改为新落点、第 4 步 DI 覆盖率作用域匹配、第 18 步单轨、第 17 步 X1~X3 重判、`BattleCapabilityModule` 的 `@Provides` 绑定与 1032 处调用点 import | **可达**；是大规模架构里程碑，需分多批并逐批跑全 20 步 |

### D3 推荐顺序与后续里程碑

1. 先做 P3 的**单 dao 完整样板**（含移包、DI 绑定、调用点 import、判据面与执行点调整），
   验证第 3/4/14/17/18/20 步与全库测试全绿后再批量推广。
2. 推广期按「只减不增」同步销项规则 7 与第 14 步基线，SHALL NOT 通过新增条目或
   抬高计数放行。
3. 契约同族化完成后，才把 dao 具名入口首参从 pojo 改为按主键定位，并让 dao 返回
   基本类型 / 不可变快照（规则 4.2.1 P2、4.2.2 T4、4.2.3 的目标态）。
4. 主 spec、六处执行点、规则文档与语义锁随每批同步，SHALL NOT 静默降阈值。

### D4 试点安全性

所有试点均为临时文件改写 + 逐字恢复，`git status` 零残留；未跑 `git push`。
诊断用脚本与日志不入库。

## Risks / Trade-offs

- [试点只覆盖 1 个最小 dao] → 结论限定为「Dagger 作用域可达、两条门禁是硬阻塞」，
  批量推广的连锁成本仍需在 P3 样板批实证，SHALL NOT 由单点外推全量。
- [归档 D4 原文与新结论并存会造成检索混淆] → 在本 change 的 proposal / design 与
  归档说明显式互相指向，遵守「只增不改留档」。
- [P3 改动 1032 处调用点 import] → 需按目录分批 + 每批编译 / 全 20 步 / 全库测试，
  禁止无审阅的整库 sed。

## Migration Plan

无生产迁移；本 change 归档后，后续按 D3 顺序另开里程碑与子 change 推进。

## Architecture Principles Compliance

1. SRP：本 change 只做论证与试点，满足。
2. OCP：不改既有门禁口径，满足。
3. LSP / 7. CARP：不新增继承，不适用。
4. DIP / 5. ISP / 6. LoD：不改依赖与接口，满足。
8. A1：不改 `BattleSession`，不适用。
9. A2：未引入业务单例、未出现手写 `new` 四层实例、未引入 Spring 注解，满足。
10. A3 / 12. A5 / 14. A7 / 15. A8：不适用。
11. A4：未加静态兜底或静默降级，满足。
13. A6：无 C++ 移植语义改动，满足。
16. A9：只读外部源码零改动，满足。
17. A10 / 18. A10：无 Java 文件改动，无结构变更，满足。
19. A10 / 4.1.2：不改常量、后缀、契约层次、`transient`、J6~J9，满足。

补充：第 15 步 P1-P4、第 17 步 X1-X3、第 18 步单轨、第 19 步禁 static 层方法、
第 20 步语句式命名、第 12 步规模规范均未改动，试点前后计数一致。

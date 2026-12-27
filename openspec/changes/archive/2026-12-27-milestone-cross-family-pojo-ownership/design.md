# Design

## Context

实测口径（2026-12-27，词法扫描三族 363 个实现类、1444 个 `src/main/java` 文件）：

| 判据 | 规模 | 说明 |
|---|---|---|
| X1 dao 方法返回 pojo | 28 处 / 17 文件 | `ServerConfigXml`、`GameUnitQueryDao`、`UnitTable`、`GuideAwardCfgManager` 等 |
| X2 上层同族写 pojo | 152 处 / 38 文件 | `InBattleService→InBattlePojo` 89、`new InBattleService→InBattlePojo` 52、`new Process*` 11 |
| X3 上层跨族碰 pojo | 841 处 / 22 文件 | `Process→InBattlePojo` 798、`new Process→InBattlePojo` 41、`InBattle→ProcessPojo` 2 |

X3 的 7 个 `scene-server/process/` 大文件占 779 处：
`BattleUnitCombatService` 152、`BattleUnitBehaviorService` 128、`BattleService` 127、
`BattleUnitMovementService` 87、`DamageService` 78、`AiBehaviorService` 74、`NpcService` 33。
这些类声明 `ProcessService`（`scope_of()` 对 `scene-server` 只在 `/sceneserver/battle/` 判 battle），
但承担战斗逻辑并直接读写 `InBattlePojo`，是历史契约族错配；
SHALL NOT 靠改契约声明 / 移包绕过（规则 7、第 14 步基线均不允许新增错位条目）。

## Goals / Non-Goals

**Goals**：三族交叉 pojo 所有权由 dao 独占；上层只经 dao 具名入口访问状态；
存量 X1/X2/X3 全部销项至零、判据转纯全量硬门禁；全 17 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改三族契约声明与包路径；
不改线程归属 16 条框架合法边界；不新增 `ThreadDispatchRoute` 枚举值；
不把同族 service 读本族 pojo（InBattleService → InBattlePojo getter）判为违规
（与 `check_layer_hygiene.py` J7 既有口径一致，否则改造面不可控且违背 D2 数据流裁定）。

## Decisions

### D1 判据按「族」与「读/写」分级

- **X3 跨族**：上层对异族 pojo 的**任何**方法调用与 `new` 均违规（用户指出的
  `battle.getPlayerInfos().get(userId)` 属此类）。
- **X2 同族**：上层对本族 pojo 只禁状态变更（`STATE_MUTATORS`）与 `new`，
  允许只读 getter 作为数据流。
- **X1**：仅约束 dao 方法**返回类型**，不约束 dao 内部构造 / 持有 / 更新 pojo
  （dao 拥有 pojo 是目标态，`SessionTable` 为范例）。
- 跨族字段 / 构造参数引用仍由第 14 步与规则 7 管，本判据 SHALL NOT 重复判定。

### D2 收口形态

dao SHALL 提供按主键定位的具名 `insert*` / `update*` / `delete*` / `query*` 入口；
需要向上层给数据时 SHALL 返回基本类型、枚举或不可变快照（`Map.copyOf` / `List.copyOf`），
SHALL NOT 返回 pojo 对象。service SHALL 只传主键与不可变值，
SHALL NOT 接受函数式参数 / lambda（A10）。

### D3 分批顺序（里程碑 → 子 change）

| 序 | 子 change | 内容 |
|---|---|---|
| M1-1 | `enforce-cross-family-pojo-access` | 判据脚本 X1/X2/X3 + 基线 + 第 17 步 + 语义锁 + 执行点 |
| M1-2 | `close-dao-pojo-return` | X1 17 文件 28 处 |
| M1-3 | `close-upper-layer-pojo-write` | X2 38 文件 152 处 |
| M1-3b | `close-upper-layer-pojo-field` | X2 剩余 19 处类级字段持有本族 pojo（13 文件，涉及 @BattleScope 运行态与 DI 图） |
| M1-3c | `close-battle-scope-state-field` | X2 最后 7 处：5 处 `BattleRuntimeState`、1 处 `BattleSeed`、1 处 `NavMapSnapshot`，需先论证 `BattleGraphInitializer` / `BattleSessionModule` 图入参形态 |
| M1-4 | `close-cross-family-pojo-batch-a` | X3 7 个大文件的前 3 个 |
| M1-5 | `close-cross-family-pojo-batch-b` | X3 7 个大文件的后 4 个 |
| M1-6 | `close-cross-family-pojo-batch-c` | X3 其余 15 文件 |
| M1-7 | `finalize-cross-family-pojo-access` | 基线清零、纯全量硬门禁、同步主 spec、归档本里程碑 |

每个子 change 独立跑第 17 步、定向测试、单独本地 commit（不 push）；
本里程碑 tasks 随子 change 归档逐项勾选，全部完成后同步 delta 到主 spec 并归档本 change。

### D4 Risks / Trade-offs

- 词法静态检测是保守的（非完整 Java 解析器），误报 SHALL 按规则补例外并同步脚本，
  SHALL NOT 放宽门禁。
- X3 大文件改造面大，SHALL 按文件分批并保持每批编译 / 测试 / 门禁全绿，
  禁止一次性批量 sed 无审阅改写。
- 不是「全库已零锁」：线程归属 16 条框架合法边界仍按规则 5 保留。

## Architecture Principles Compliance

1. A1 / A3：不动 owner 线程与异步，不适用。
2. A2 依赖方向：dao 独占状态、上层只经具名入口，满足。
3. A4 单一职责：pojo 贫血、dao 具名入口，满足。
4. A5 开闭：基线只减不增逐批销项，满足。
5. A6：禁函数式参数与自造兜底，满足。
6. A7 / A8 / A9：按契约族判定、不可变快照、删除零调用点访问，满足。
7. A10：新脚本为 Python；Java 侧改造 SHALL 遵守一文件一主体、禁 lambda / 匿名类 / switch。
8. 检查项一至二十三按 `openspec/architecture-principles.md` 走查：
   不新增 Spring 注解、不新增业务单例、不改 BattleSession、不改消息 ID / 线格式。
9. 执行点：config.yaml、change-review.js 维度、四个 agent、`check_all.py` 第 17 步
   与新增源码语义锁，满足「规范必须有强制执行点」。

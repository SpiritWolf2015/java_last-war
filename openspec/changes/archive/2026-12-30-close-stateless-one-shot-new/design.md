# Design（两处无状态规则服务静态化）

## Context（实证）

第十九批后剩余 13 条全为 runtime-owner。按第九批 design 的 C 类
「无状态服务 / 算法对象的一次性 new，SHALL 改注入或按 A9 判定」逐条复核，
其中两处的被构造类**无实例字段、无写入自身状态的语义**，属于
`禁止手写进程级单例.md` 例外中的「纯粹的无状态工具类」形态：

| 构造边 | 上下文 | 被构造类形态 |
|---|---|---|
| `GoodsSlotTable\|HeroGoodsSlotService` | 具名写入入口里 `new HeroGoodsSlotService().setGoodsSlot(...)` | 6 个 public + 3 个 private 方法，仅写 `Hero` 参数，无字段 |
| `BattleUnitMovementService\|AStarPathFinder` | `private static final AStarPathFinder A_STAR = new AStarPathFinder()` | `final` 类、3 个 `static final` 常量、8 个无 `this` 依赖的方法 |

`AStarPathFinder` 已在 `READONLY_SNAPSHOT_TARGETS` 中判为发布后只读；
`HeroGoodsSlotService` 因有 `public void setGoodsSlot` 不能只读化（第十六批
design 已实证），因此**不能**走 J10 只读化后注入的跨族路径。两者共同的正解是
把「一次性 `new` 后立刻调用一个方法」归一为静态调用，SHALL NOT 新增跨族
字段 / 构造参数，也 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

## Decisions

### D1 `HeroGoodsSlotService` 静态化

9 个方法（6 个 `setGoodsSlot` 重载 + `clearGoodsSlot` / 两个归一化 helper）
全部改为 `static`，类级 Javadoc 补记「以静态方法直接写入，调用方 SHALL NOT
持有本场 service 实例，更 SHALL NOT 手写 `new` 一次性构造」。
`ProcessService` 契约声明与 `Hero` 槽位写入逻辑逐字不变。

`GoodsSlotTable.setGoodsSlot(...)` 改为
`HeroGoodsSlotService.setGoodsSlot(...)`；6 个测试文件共 18 处
`new HeroGoodsSlotService().setGoodsSlot(...)` 同步改为静态调用，
`src/test` 不在第 18 步判定面，但 SHALL 与生产形态保持一致。

### D2 `AStarPathFinder` 静态化

`findPath` 与 7 个 private 辅助方法全部改为 `static`，类级 Javadoc 补记
「无状态只读算法对象，全部入口为静态方法，调用方 SHALL NOT 手写 `new`」。
方法体只依赖 3 个 `static final` 常量与入参，实测无 `this.` 引用。

`BattleUnitMovementService` 删掉 `static final A_STAR` 字段，
第 915 行改为 `AStarPathFinder.findPath(...)`，寻路参数与结果处理逐字不变。
`NavigationService` 在第十四批改由 `@Inject` 构造接收 `AStarPathFinder`，
本批保留该注入与实例调用形态（Java 允许经实例引用调用静态方法，
且 `AStarPathFinder` 仍是图内 `readonly-snapshot` binding），
SHALL NOT 为静态化再改它的构造签名与测试夹具。
`GameUnitQueryService|` 的兜底构造链因此零改动，本批不牵连 B 类调用链迁移。

### D3 门禁口径

- 第 18 步：hits 与 allowlist 同降 2 条（13 → 11），无 `UNDECLARED_DI_NEW` /
  `STALE`；`RUNTIME_OWNER_CREATIONS`（22）/ `NAMED_ASSEMBLY_FACTORIES`（4）
  与具名真红、S19 计数锁零改动。
- 第 4 步：无新增 `inject@` / `binds@` 锚点；第 14 步跨族引用零变化，
  两份跨族 / 单轨基线计数只减不增。
- 第 15 / 17 步对 `Hero` 的具名更新入口判据不因静态化改变（方法体位置未动）。

### D4 后续路径

剩余 11 条：`GameUnitQueryService` 6 条静态兜底（含
`BattleUnitMovementService` 兜底构造）需整条调用链迁移到
`BattleUnitAccessFallbackService` 的图注入能力域；`RobotBtUtil` 2 条需先改
行为树节点配置表获取链；`DamageEffect|DamageService` 需经访问回退服务逐级
下传；`SightSystem|SightNotifyService` 与
`BattlePlayerRuntimeService|PlayerRegistry` 是每战斗构造期子对象，
需按 `@BattleScope` 图或后置 bind 收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：无状态规则归一到静态入口、依赖方向不变、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
方法改 `static` 属 P1 结构变更，发布走停服更新，不作 hotfix patch。

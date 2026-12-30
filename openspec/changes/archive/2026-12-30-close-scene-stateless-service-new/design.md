# Design（场景侧寻路器图注入与测试专用工厂按 A9 迁出）

## Context（实证）

第 18 步基线剩 28 条时，按第九批 design 的 C 类清单（「无状态服务 / 算法对象的一次性
new，SHALL 改注入或按 A9 判定」）逐条读取构造点、被构造类契约声明与作用域注解：

| 构造边 | 上下文 | 判定 |
|---|---|---|
| `NavigationService\|AStarPathFinder` | 5 参 `@Inject` 构造委托 6 参包级构造时 `new AStarPathFinder()` | 无状态只读算法对象，补 `@Inject` 后把 6 参构造升为 `@Inject` |
| `SceneFunctionSwitchManager\|SceneFunctionSwitchManager` | 静态工厂 `allEnabled()` 直接 `new` 自身并逐字段赋私有值 | 类注释明确「生产链 SHALL NOT 调用本方法」，属测试专用工厂，按 A9 迁到单测夹具 |
| `HeroAutoAttackService\|HeroSkillChaseService` | tick 方法中 `new HeroSkillChaseService().canStartSkillNow(...)` | 注入尝试被第 14 步 J10 阻断（见 D3），留后续子批 |
| `GoodsSlotTable\|HeroGoodsSlotService` | 具名写入入口里 `new HeroGoodsSlotService().setGoodsSlot(...)` | 注入尝试被第 14 步 J10 阻断（见 D3），留后续子批 |

四条均违反第九批四条判据的第 1 条（不按主键创建）与第 3 条（图内已有同类型
binding），SHALL NOT 登记进 `RUNTIME_OWNER_CREATIONS`；`RUNTIME_OWNER_CREATIONS`
仍 21 条、`NAMED_ASSEMBLY_FACTORIES` 仍 4 条、计数锁与具名真红不变。

## Decisions

### D1 `NavigationService` 构造改图注入

`AStarPathFinder` 补 `@Inject` 无参构造成为图内 binding；`NavigationService`
删除「5 参 `@Inject` 委托 6 参」的双构造形态，把原包级 6 参构造升为唯一
`@Inject` 构造并直接接收 `AStarPathFinder`。测试夹具按新签名显式提供
`new AStarPathFinder()`，`src/test` 不在第 18 步判定面。

`AStarPathFinder` 是 `final` 类、全 `static final` 不可变常量、无写入方法，
第 14 步 `check_cross_scope_dependency.py` 判定为「发布后只读」目标
（`readonly_reasons` 为空），按 `evaluate()` 的合规形态豁免
`UNDECLARED_CROSS_SCOPE_TARGET`，SHALL NOT 登记进只减不增基线。这与
`GridNavMapFactory` 等只读快照经图注入的既有形态同源。

### D2 `allEnabled()` 按 A9 迁到单测夹具

`SceneFunctionSwitchManager` 是 `@Singleton @Inject` 的 `ProcessDao`，生产链只由
`update(CSToSS.SSGameFuncSwitch)` 驱动；`allEnabled()` 仅为直接
`new BattleSpawnSystem(...)` 的历史测试提供「CS 已下发开关」前提，生产类内
`new` 自身是第二套实例。本批删掉该静态方法，在
`src/test/.../config/SceneFunctionSwitchTestSupport` 提供同名夹具：
`new` 一个实例后经 `update(...)` 下发六字段全 1、周期 120000 的
`SSGameFuncSwitch`，逐字保持原六个开关状态与「等价 CS 下发」语义，
SHALL NOT 依赖私有字段或新增生产侧测试后门。5 个调用点按新夹具改名，
静态工厂的返回值类型不变。

### D3 J10 阻断的两条（本批不收口，实证留档）

先按 D1 同形态把 `HeroAutoAttackService` 与 `GoodsSlotTable` 改为构造器注入，
`HeroGoodsSlotService` 补 `@Inject` 后跑第 14 步，报出：

```
VIOLATION UNDECLARED_CROSS_SCOPE_TARGET HeroGoodsSlotService refs=2
VIOLATION REFS_INCREASE HeroSkillChaseService declared=4 measured=6
```

根因：两处持有者是 `InBattle*`（`InBattleService` / `InBattleDao`），被注入目标是
`Process*`；`check_cross_scope_dependency.py` 按「字段 + 构造参数」统计跨族引用，
每条注入新增 2 个引用。`HeroSkillChaseService` 已在
`cross_scope_dependency_allowlist.txt` 登记 refs=4，`HeroGoodsSlotService` 未登记且
非只读（有 public void 写入方法）。基线只减不增，SHALL NOT 追加条目或抬高计数，
SHALL NOT 为此给持有者加锁 / 换并发容器 / 改契约声明（会新增作用域错位）。

因此本批回退这两处注入及其调用点适配，基线保留 2 条；后续子批 SHALL 先论证
「静态化无状态规则服务」或「经已登记跨族承载者做调用链迁移」两种不新增跨族
字段 / 构造参数的形态，再逐批销项，SHALL NOT 靠扩有限具名例外绕过。

### D4 门禁口径

- 第 4 步：新增 `inject@AStarPathFinder` 构造点合规，`di_contract_allowlist.txt` 仍为空。
- 第 14 步：回退后 refs=155 / targets=54 / allowlist=46 / violations=0，保持绿。
- 第 18 步：hits 与 allowlist 同降 2 条（28 → 26），无 `UNDECLARED_DI_NEW` / `STALE`；
  两个有限具名例外集合与 `DiSingleTrackContractTest` S19 计数锁（21）、
  `RUNTIME_OWNER_LIMITED_GREEN` 真红均零改动。
- 编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 的 Dagger 注解处理器
  校验新构造参数可解析；相关定向测试类通过。

### D5 后续路径

剩余 26 条 = scene 25 + gate 1。B 类 `GameUnitQueryService` 的 6 条静态兜底分支与
`BattleUnitMovementService|AStarPathFinder` 互相牵连，SHALL 一并做调用链迁移；
`DamageEffect|DamageService` 需经 `BattleUnitAccessFallbackService` 逐级下传，
D 类 4 条与 assembly 8 条按既有子批形态收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读算法对象经构造器注入、工厂只承担测试夹具、
基线只减不增、无新文件主体。不新增 Spring 注解、不新增业务单例、
不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
`NavigationService` 构造签名变化属 P1 结构变更，发布走停服更新，不作 hotfix patch。

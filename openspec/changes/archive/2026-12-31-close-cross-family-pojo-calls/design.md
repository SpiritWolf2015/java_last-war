# Design（32 处异族调用预收口）

## Context（实证）

把 4 个待对齐类临时改 `ProcessPojo` 后复现第 17 步 8 文件 32 处违规：

| 文件 | 判据 | 处数 | 调用形态 |
|---|---|---|---|
| `attribute/HeroAttribute` | X3 | 5 | `type.getDisplayName()`（日志参数） |
| `battle/finish/BattleFinishRulesService` | X3 | 1 | `camp.getCode()` |
| `battle/move/NavigationService` | X3 | 1 | `result.getPath()` |
| `battle/system/CampRelationService` | X3 | 2 | `camp1/2.getCode()` |
| `battle/system/GameObjectService` | X3 | 18 | `obj/self/other.getPosX...getCamp` 等 |
| `battle/system/RobotPathRuntimeService` | X3 | 1 | `camp.getCode()` |
| `battle/system/SightSystem` | X3 | 3 | `camp.getCode()` |
| `battle/world/BattleValueFactoryDao` | X1 | 1 | `public static AStarPathResult aStarPathResult(...)` |

`check_cross_family_pojo_access.py` 的 X3 判定只看
`CALL_RE` 的 `var.method()` 且 `declared_vars[var]` 是 pojo 类型、
`has_pojo_method()` 为真；dao 静态方法的接收者不是 pojo，天然不命中。
项目已有一整套 `Process*QueryDao`（`ProcessDao`，`@Inject` 无参构造，
静态方法封装 getter）作为「跨族 pojo 访问的 dao 具名入口」，
`BattleUnitMovementService` 已用 `ProcessAStarPathResultQueryDao.getPath` 的先例。

X1 判据只检 `layer.endswith("Dao")` 的 public/protected 方法返回异族 pojo 类型，
因此工厂入口所属 dao 的契约族必须与 pojo 契约族一致：
- 当前 `AStarPathResult` = `InBattlePojo`，`BattleValueFactoryDao`(`InBattleDao`)
  返回它 → 同族，合法；
- 未来 `AStarPathResult` = `ProcessPojo`，`InBattleDao` 返回它 → X1 违规；
- 若本批先把工厂迁到 `ProcessDao` 而 pojo 仍是 `InBattlePojo` → 立刻新造 X1。

## Decisions

### D1 沿用 `Process*QueryDao` 模式收口 31 处 X3

- `ProcessGameObjectQueryDao`：`getPosX/Y/Z`、`getDirectionX/Y/Z`、
  `getObjectId`、`getObjectType`、`getCamp`、`isActive`、`isDestroyed`；
  `GameObjectService` 的 22 处 getter（含 2 处 `isActive`/`isDestroyed`
  未被保守判据统计但语义同源）全部改为 dao 静态入口。
- `ProcessGameObjectCampQueryDao.getCode` 承接 6 处；
  `ProcessAttributeTypeQueryDao.getDisplayName` 承接 5 处。
- `ProcessAStarPathResultQueryDao` 补 `isSuccess`；
  `NavigationService` 改用局部 `foundPath` + dao 入口，判空与缓存语义不变。

### D2 X1 与工厂 dao 同族切换

`AStarPathFinder`（`ProcessService`）的 7 处
`BattleValueFactoryDao.aStarPathResult(...)` 改为
`ProcessAStarPathResultWriteDao.create(...)`；
`BattleValueFactoryDao` 删除该工厂入口与 import；
`AStarPathResult` 同期由 `InBattlePojo` 对齐 `ProcessPojo`，
销第 3 步 1 条基线（17 → 16），
`MessageHandlerManagerScopeContractTest` 计数锁同步到 16。
这是消除 X1 的唯一合规路径，SHALL NOT 靠把 `create` 改成 `private`、
改返回类型或改判据绕过。

### D3 可达性实证（先可达、后删兜底）

收口完成后临时把其余 3 个类（`GameObject`、`GameObjectCamp`、
`AttributeType`）改 `ProcessPojo`，第 17 步实测
`scanned=1504 violations=0`；随后逐字回退，
证明 32 处调用点已具备契约对齐的可达路径，
下一批 SHALL 直接对齐这 3 个类并销 3 条第 3 步基线。

### D4 门禁口径

- 第 17 步 `violations=0`；第 3 步 `declared=402 allowlist=16`；
- 第 14 步 `refs=162 targets=55 allowlist=34 violations=0`
  （新 dao 只以静态方法被调用，方法参数不进 `cross_refs`）；
- 第 4 步 `points=360 compliant=298`、第 18 步 `hits=0`、
  第 15 / 16 步零违规，全 18 步 exit=0；
- `check_di_contract_coverage.py --enforce-no-new` 与 Spotless / Checkstyle 通过。

### D5 实施结论（实测）

- 第 17 步 `scanned=1504 violations=0`；第 3 步 `declared=402 allowlist=16`；
  第 14 步 `refs=162 targets=55 allowlist=34`、第 4 步 `points=360 compliant=298`、
  第 18 步 `hits=0`，全 18 步 exit=0。
- 可达性实证（D3）：临时对齐剩余 3 个类后第 17 步零违规，逐字回退后仍零违规；
  该实证不销基线、不改契约族，只证明调用点可达路径已就绪。
- 语义锁同步：`MessageHandlerManagerScopeContractTest` 计数锁 17 → 16；
  `BattleLayerContractTest.lombokPilotClassShallBeClean` 由
  「SHALL 仍被 InBattlePojo 扫描到」改为「SHALL 对齐 ProcessPojo」，
  锁强度不放宽；主 spec `cross-family-pojo-access-gate` 新增 S21。
- Spotless 首轮对 4 个新 dao 与 `BattleValueFactoryDao` 报 import 排序违规，
  `mvnw.cmd -q spotless:apply` 修复后编译通过；dao 具名入口替换使 6 行超过
  120 行宽，按 `, ` 之后折行清零，`mvnw.cmd -q checkstyle:check` exit=0。
  `mvnw.cmd -q -pl scene-server -am test-compile -DskipTests` exit=0，
  全库 `mvnw.cmd -q test` exit=0。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：pojo 访问收口到 dao、依赖单向、
新 dao 一文件一主体、无新文件主体之外的结构。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

# Design（WorldPoint record 对齐与 P3 例外）

## Context（实证）

`check_cross_scope_dependency.py` 的内存模拟（把 13 条逐一改为目标作用域）：
只有 `WorldPoint` 改契约后第 14 步零新增违规（`refs 171→172`），
其余 12 条均报 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE`。
`WorldPoint` 是 `public record WorldPoint(double x, double z) implements InBattlePojo`，
已有 `ProcessWorldPointQueryDao`（`x` / `z` 具名入口）与
`BattleValueFactoryDao.worldPoint(...)` 工厂。

临时把 `WorldPoint` 改 `ProcessPojo` 实测：
- 第 15 步 `VIOLATION ... WorldPoint.java P3 calls=1`：
  P3 判据 `CLASS_RE` 已能识别 `record`，但只排除 enum，
  record 仍走 `LOMBOK_RE` 检查；record 的 final 类、私有 final 字段、
  编译器生成访问器与「零手写方法」目标态等价，属判据误报；
- 第 17 步 `BattleValueFactoryDao {'X1': 1}`：
  InBattleDao 对外方法返回异族 pojo，与 J10-3 的 `AStarPathResult` 同形态；
- 第 3 步 `stale=1`；第 14 步 `refs=172 targets=58 allowlist=34 violations=0`。

`METHOD_DECL_RE` 未带 `re.M`，`finditer(clean)` 只从整段源码开头匹配；
原 P3 class 分支沿用既有形态（本批不扩大改动范围），
record 分支按行 `METHOD_DECL_RE.match(line)` 判定手写方法，
使 `P3_RECORD_HANDWRITTEN_TRUE_RED` 真红有效。

## Decisions

### D1 P3 补 record 形态例外

`check_process_layer_access.py`：
`kind = CLASS_RE` 的 group(1)，`enum` / `record` 都不要求 Lombok 注解；
`record` 分支仍逐行检出 `METHOD_DECL_RE` 且方法名 != 类名的手写方法，
命中即报 P3。头部 docstring、`--self-test` 的
`P3_RECORD_GREEN` / `P3_RECORD_HANDWRITTEN_TRUE_RED`、
`ProcessLayerAccessContractTest` 用例清单、
`BattleSession拆分开发规则.md` 4.2.1 P3 行、
`change-review.js` 的 process-layer-access 维度与
`openspec/config.yaml` 的 process-level layering rule 同步。
SHALL NOT 直接把 P3 判据删空或给枚举/类开口子。

### D2 X1 与工厂 dao 同族切换

新建 `ProcessWorldPointWriteDao`（`ProcessDao`，静态 `create`），
`NavigationService.toWaypoints` 改调具名入口并把实参折行，
`BattleValueFactoryDao.worldPoint` 与 import 退场；
`WorldPoint` 同期由 `InBattlePojo` 对齐 `ProcessPojo`。
与 J10-3 的 `AStarPathResult` 同形态：工厂 dao 所属契约族 SHALL 与 pojo 一致。

### D3 销项与口径

第 3 步基线 13 → 12、`MessageHandlerManagerScopeContractTest` 计数锁同步；
`BattleLayerContractTest` 无 `WorldPoint` 形态锁（实测无断言依赖）。
主 spec `process-layer-contract` 新增 S7。

### D4 门禁口径

第 15 步 `scanned=1505 violations=0` 且 `--self-test` 15 用例全绿；
第 3 步 `declared=403 allowlist=12`；第 14 步 `refs=172 targets=58 allowlist=34`；
第 4 步 `points=361 compliant=299`、第 18 步 `hits=0`、
第 17 步零违规，全 18 步 exit=0。

### D5 实施结论（实测）

- 第 15 步 `scanned=1505 violations=0`，`--self-test` 15 用例全绿；
  第 3 步 `declared=403 allowlist=12`；第 14 步
  `refs=172 targets=58 allowlist=34 violations=0`；
  第 4 步 `points=361 compliant=299`、第 18 步 `hits=0`、
  第 17 步零违规，全 18 步 exit=0。
- Spotless 首轮对新 dao 与 `NavigationService` 报格式违规，
  `mvnw.cmd -q spotless:apply` 修复后门禁复验；
  编译复验暴露 `BattleUnitBehaviorService` / `BattleUnitMovementService`
  另有 2 处 `BattleValueFactoryDao.worldPoint` 调用，同步迁到
  `ProcessWorldPointWriteDao.create` 后 `test-compile` exit=0；
  全库 `mvnw.cmd -q test` exit=0。
- 语义锁同步：`ProcessLayerAccessContractTest` 用例清单加两个具名真红；
  `MessageHandlerManagerScopeContractTest` 计数锁 13 → 12；
  主 spec `process-layer-contract` 新增 S7。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：判据例外精确且带真红、pojo 由 dao 独占、
新 dao 一文件一主体、无生产代码结构放宽。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

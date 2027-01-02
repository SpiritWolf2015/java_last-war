# Design（战斗信息注册表状态视图收口）

## Context（实证）

J10-20 后第 14 步 `refs=132 targets=42 allowlist=4 violations=0`。
`BattleInfo` 的唯一跨族引用来自 `BattleSessionRegistry.battleInfos`
（`HashMap<Long, BattleInfo>`）；该注册表生产侧仅做注册 / 解绑 / 查找，
`getBattleInfo` / `getUserBattleInfo` / `getAllBattleInfos` 只被 4 处测试断言使用，
`getActiveBattleCount` 经 `BattleInfoAccess.getStatus` 判 `IN_PROGRESS`。
`BattleInfo.java` 未登记在第 3 步契约作用域基线，追加无契约接口
不改变其 `InBattlePojo` 契约族。
内存模拟（字段类型改 `BattleInfoView`）：`refs=131 targets=41`，
只产 `STALE BattleInfo`。

## Decisions

### D1 无契约状态视图

新建 `BattleInfoView`（仅 `BattleState getBattleStatus()`），
`BattleInfo implements InBattlePojo, BattleInfoView`。
`BattleSessionRegistry` 以 `BattleInfoView` 存表并返回视图，
`getActiveBattleCount` 改读 `info.getBattleStatus()`，
删除不再需要的 `BattleInfoAccess` 字段与构造参数，
5 处测试构造点改无参。生产查询调用面与 `registerBattle` 签名不变。

### D2 销项与口径

`cross_scope_dependency_allowlist.txt` 4 → 3，
销项后 `refs=131 targets=41 allowlist=3 violations=0`；
第 3 步 11 条保持不变；主 spec 新增 S30，里程碑 tasks 进度同步。

### D3 门禁口径

第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D4 实施结论与语义锁同步（实测）

- 新增 `BattleInfoView` 与 `BattleInfo implements`，`BattleSessionRegistry`
  字段改 `HashMap<Long, BattleInfoView>`；getter 保持 `BattleInfo` /
  `List<BattleInfo>` 返回签名（内部安全转型，Map 只由 `registerBattle`
  写入 `BattleInfo`），生产调用面零改动。
- `BattleSessionRegistryDemotionContractTest` 三字段字面量锁同步为
  `HashMap<Long, BattleInfoView>`，5 处测试构造点改无参。
- 销项后 `refs=131 targets=41 allowlist=3 violations=0`，第 3 步 11 条不变；
  全 19 步 exit=0，全库测试 exit=0，`openspec validate` 通过。
- 主 spec `cross-scope-di-immutability` 归档后追加 S30，里程碑 tasks 同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖收窄到只读状态视图、注册表职责不变、
不改线程归属 / 判据 / 基线增量。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。

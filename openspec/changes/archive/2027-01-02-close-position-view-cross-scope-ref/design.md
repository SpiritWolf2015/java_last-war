# Design（坐标只读视图隔离跨族持有）

## Context（实证）

J10-19 后第 14 步 `refs=133 targets=43 allowlist=5 violations=0`。
`Position` 的第 14 步引用仅 1 条：`AltarBornNpcConfigManager.pathByMapAndWay`
（`Map<Integer, Map<Integer, List<Position>>>`）。
`Position.java` 同时登记在第 3 步
`thread_ownership_contract_scope_allowlist.txt`（`declared=battle measured=process`）：
- 改 `final` / 改 `InBattlePojo` 契约并销第 3 步条目 → `CONTRACT_SCOPE_CHANGED`；
- 改 `ProcessPojo` 对齐第 3 步 → 第 17 步 91 处 X1/X3（88 X3 + 3 X1）；
- 两者皆不可取，故 SHALL 保持 `Position.java` 零改动。

内存模拟（仅把 `pathByMapAndWay` 字段类型改无契约 `PositionView`）：
`refs=132 targets=42`，只产 `STALE Position`。

## Decisions

### D1 无契约坐标视图 + 边界还原

新建 `PositionView`（`getX/getY/getZ`，无三族契约）与
`PositionSnapshot`（`final` 类、构造期从 `Position` 复制三个坐标值）。
`AltarBornNpcConfigManager` 内部以 `PositionView` 存只读路径点：
`registerPath` 把 `List<Position>` 转为 `PositionSnapshot` 列表，
`getPathPoints` 与 `registerConfig` 边界处还原为 `List<Position>`，
`public List<Position> getPathPoints(int, int)` 签名与全部调用点零改动。

### D2 销项与口径

`cross_scope_dependency_allowlist.txt` 5 → 4，
销项后 `refs=132 targets=42 allowlist=4 violations=0`；
第 3 步 11 条保持不变；主 spec 新增 S29，里程碑 tasks 进度同步。

### D3 门禁口径

第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D4 实施结论（实测）

- 新增 `PositionView` / `PositionSnapshot`，`AltarBornNpcConfigManager` 内部
  以 `PositionView` 存路径点并在查询 / 配置边界还原 `Position`；
  `Position.java` 与全部调用点零改动，第 3 步 11 条保持不变。
- 首轮编译暴露 3 处局部容器 / 方法签名仍声明 `List<Position>`，
  统一换型后 `test-compile` exit=0；销项后
  `refs=132 targets=42 allowlist=4 violations=0`，与内存模拟一致。
- 全 19 步 exit=0；全库测试 exit=0；`openspec validate` 通过。
- 主 spec `cross-scope-di-immutability` 归档后追加 S29，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读视图结构上不可变、第 3 步契约作用域不改、
不改判据 / 不扩基线。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。

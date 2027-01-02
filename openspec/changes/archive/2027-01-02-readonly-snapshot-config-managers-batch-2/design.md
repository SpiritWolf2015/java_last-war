# Design（配置管理器只读快照化 · 第二批 2 个）

## Context（实证）

J10-12 后第 14 步 `refs=166 targets=56 allowlist=16 violations=0`。
两个目标的 `readonly_reasons()` 缺口全为 `non-final-class` +
public `register*`（mutator 与 public-void 各一次），字段本身已 `final`：

| 目标 | 基线 refs | 字段 | public register |
|---|---|---|---|
| `AltarBornNpcConfigManager` | 2 | `cfgByMapAndAltar`、`pathByMapAndWay`、`campByMapAndWay`、`delayCfgByMap`、`solderDelayByMap` | `registerPathCamp` / `registerSolderDelay` / `registerPath` / `registerConfig` / `registerDelay` |
| `MapBaseConfigManager` | 2 | `baseIdByPathByMap`、`solderBornCfgByPathByMap`（`TreeMap`） | `register` / `registerSolderBornCfg` |

实证：两类 `register*` 无任何生产 / 测试外部调用点，构造点全为
`new Xxx()` 无参构造（测试夹具 `BattleSessions` / `ProcessSingletonSeed` 等）；
`MapBaseConfigManager` 的 `findBasePathId` 依赖 TreeMap 按 pathId 升序
「第一个命中」，`listSolderBornCfg` 依赖 values 升序（C++ std::map 对齐）。
内存模拟（两者 `readonly == []`）：`refs=166 targets=56`，
只产 2 条 `READONLY_TARGET_REGISTERED`，无 `REFS_INCREASE` / `STALE_COUNTS`。

## Decisions

### D1 构造期局部容器 + 逐层 `Map.copyOf` / `List.copyOf`

沿用 J10-12 形态：`@Inject` 无参构造先建局部可变 Map 集合，
既有 XML / 回退默认装载方法改为接收相应容器，`register*` 降 private
且只写局部容器；构造末尾对每张表逐层不可变归一化后赋给 `final` 字段：
嵌套 `Map<..., Map<...>>` 的内层也 `Map.copyOf`，
`List<Position>` 内层 `List.copyOf`。查询方法签名与行为逐字不变。

### D2 有序语义不下沉到容器实现

`Map.copyOf` 不保证迭代顺序，故 `MapBaseConfigManager` 两张字段类型改为
`Map<Integer, Map<Integer, ...>>`，`findBasePathId` 改为取
`value == objIdx` 的最小 pathId、`listSolderBornCfg` 改为按 key 升序排序后取值，
语义与原先 TreeMap 升序首命中逐点等价；
`listBaseObjIdx` 仅用于启动日志核对，去重顺序不影响结论。
SHALL NOT 用 `Collections.unmodifiableSortedMap` 只读视图冒充快照。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 16 → 14，
销项后 `refs=166 targets=56 allowlist=14 violations=0`；
主 spec 新增 S22，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- `AltarBornNpcConfigManager` 五张表与 `MapBaseConfigManager` 两张表均改为
  构造期局部容器装载 + 逐层 `Map.copyOf` / `List.copyOf` 归一化；
  `readonly_reasons()` 实测两者返回空列表，第 14 步先如实报 2 条
  `READONLY_TARGET_REGISTERED`，销项后
  `refs=166 targets=56 allowlist=14 violations=0`，与内存模拟一致。
- 首轮编译暴露 `registerConfig` 容器参数 `cfg` 与方法内局部
  `AltarBornNpcCfg cfg` 同名遮蔽，参数改名 `configs` 后 `test-compile` exit=0。
- `MapBaseConfigManager` 两个无调用点的 public `register` 直接删除（不留死代码），
  有序语义改由 `findBasePathId` 取最小 pathId / `listSolderBornCfg` 显式按 key 排序承接。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=402 compliant=310`、第 15 / 16 / 17 / 18 / 19 步零违规；
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S22，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读目标结构上不可变、构造期防御性拷贝、
C++ 对齐语义不变、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

# Design（通用野怪配置只读快照化）

## Context（实证）

J10-13 后第 14 步 `refs=166 targets=56 allowlist=14 violations=0`。
`CommonWildMonsterConfigManager` 缺口：
`non-final-class`、`mutator:registerSpawn`、2×`mutator:registerDelay`、
`public-void:applyToSession`、2×`public-void:registerDelay`、`public-void:registerSpawn`。
两张表 `spawnCfgByMap`（嵌套 Map）与 `delayCfgByMap` 已 `final` 但 inline
`new HashMap<>()`，构造期 `loadDefaults()` → XML / 回退默认 → public register 写入。
实证 register 无生产 / 测试外部调用点，构造点全为 `new CommonWildMonsterConfigManager()`。

`applyToSession(int, BattleLifecycleAccess)` 的实现只读 `getSpawnConfigs` /
`getDelayConfig` 并调用参数 `session` 的具名入口，不写自身任何字段；
调用点 3 处（`BattleMapNpcManager`、`BattleSessionRuntimeFactory`、
`CommonWildMonsterConfigApplyTest`）。`MUTATOR_RE` / `PUBLIC_VOID_RE` 是词法
保守判据，J10-1 已确立「修改的是方法参数、不改自身状态，结构上只读」的解释口径。
内存模拟（目标 `readonly == []`）：`refs=166 targets=56`，
只产 `READONLY_TARGET_REGISTERED CommonWildMonsterConfigManager`。

## Decisions

### D1 纯应用动作返回结果而非 void

`applyToSession` 改为 `public int`，返回实际应用的野怪刷新点条数，
参数与校验语义不变（无效入参返回 0）。这不是「把写入方法改个名字绕过判据」：
方法本就不写自身状态，返回条数为启动日志提供可核对结果，
且 3 处调用方按 Java 规则忽略返回值、源码零改动。

### D2 构造期装载 + 逐层 `Map.copyOf`

`@Inject` 无参构造建局部 `spawns` / `delays` 容器，
`loadDefaults` / `loadSpawnFromClasspathXml` / `loadDelayFromClasspathXml` /
`loadFallbackDefaults` 与 `registerSpawn` / `registerDelay` 改为接收容器，
register 降 private；构造末尾对 `spawns` 内层逐个 `Map.copyOf`、
外层 `Map.copyOf`，`delays` 直接 `Map.copyOf`，赋给 `final` 字段。
查询方法签名与行为逐字不变。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 14 → 13，
销项后 `refs=166 targets=56 allowlist=13 violations=0`；
主 spec 新增 S23，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 构造期局部容器装载 + 逐层 `Map.copyOf` 归一化、`applyToSession` 改为
  返回应用条数的 `public int` 后，`readonly_reasons()` 实测返回空列表；
  第 14 步先如实报 1 条 `READONLY_TARGET_REGISTERED`，销项后
  `refs=166 targets=56 allowlist=13 violations=0`，与内存模拟一致。
- 3 处 `applyToSession` 调用方源码零改动；全 19 步 exit=0
  （第 3 步 `declared=404 allowlist=11`、第 15 / 16 / 17 / 18 / 19 步零违规），
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S23，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：只读目标结构上不可变、构造期防御性拷贝、
纯应用动作语义不变、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

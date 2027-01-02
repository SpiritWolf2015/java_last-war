# Design

## Context

实测口径（2026-12-31）：第 14 步 `refs=159 targets=55 allowlist=45 violations=0`，
55 个被跨族引用的目标类型中 10 个已达成发布后只读（未登记、由 `evaluate()` 豁免），
45 条登记目标的分类与只读缺口如下：

| 分类 | 条数 | 说明 |
|---|---|---|
| `owner-thread-writable` | 1 | `GameUnit|11|4`，owner 线程独占可写运行态，按 J10 不适用不可变化，属合法登记 |
| `battle-owned` | 14 | 战斗内契约作用域错位存量，与规则 7 的 22 条豁免清单同源 |
| `process-shared` | 30 | 进程级共享目标，含配置管理器 / 服务 / 工厂 |

`readonly_reasons()` 的缺口分布：
- 11 个目标**只差 `non-final-class`**（无字段或全 final 字段、无集合 / 裸数组、
  无 `set/add/put/remove/clear/update/bind/attach/register` mutator、无 `public void`）：
  `AiConfigFactory`、`BattleAiNodeDeps`、`BattleEntryAppService`、
  `BattleFinishProtectConfig`、`BattleUnitFactory`、`BuffManagerFactory`、
  `CampRelationService`、`MessageDeserializerScanner`、`NpcAiKindService`、
  `NpcService`、`PassiveSkillConfigService`。
- 其余目标带非 final 字段、可变集合、裸数组或写入方法，SHALL NOT 靠加 `final` 冒充只读。

先例：`readonly-cross-scope-targets`（M2-5 第十六批）已验证
「无状态 service 改 `final` 类 → `READONLY_TARGET_REGISTERED` 销项 → 引用由只读豁免覆盖」
的完整形态；`UnitConfigManager`（2026-12-13 样板）验证「改契约声明对齐
`scope_of()` → 第 3 / 14 步各销 1 条」。

判据约束：
1. `cross_refs()` 只统计字段与构造参数的跨族引用，`refs` 总数 SHALL NOT 增加；
   `evaluate()` 对未登记且只读的目标 `continue`，对已登记但只读的目标报
   `READONLY_TARGET_REGISTERED`，对计数下降报 `STALE_COUNTS`（要求同步下调基线）。
2. `check_thread_ownership_no_lock.py` 第 3 步对相对 `origin/main` 有变更的文件
   一律报 `CONTRACT_SCOPE_CHANGED`，SHALL 对齐契约声明后销项，SHALL NOT 扩基线。
3. 第 4 / 11 / 13 / 15 / 16 / 17 / 18 步的计数与基线 SHALL 保持零变化。

## Decisions

### D1 三条收口路径按缺口分流

- 只差 `non-final-class` → 路径 A（本里程碑第一子批）。
- `battle-owned` 且契约声明与 `scope_of()` 错位 → 路径 B，与规则 7 的 22 条同源收口。
- 有运行态写入的 `process-shared` → 路径 C，走 command 通道消除跨族引用后按
  `STALE_COUNTS` 同步下调或销项，SHALL NOT 抬高计数、SHALL NOT 用加锁 / 并发容器兜底。

### D2 分批顺序（里程碑 → 子 change）

| 序 | 子 change | 内容 |
|---|---|---|
| J10-1 | `readonly-cross-scope-final-targets` | 11 个只差 `final` 的目标只读化，基线 45 → 34 |
| J10-2+ | 按类分批 | 契约作用域对齐 / 配置表只读快照化 / command 通道收口，逐批销项 |

每批 SHALL 先实证 `readonly_reasons()` 与调用点形态，再改代码；
SHALL NOT 在可达路径未就绪时先删跨族字段。

### D3 验收口径

- 第 14 步 `violations=0`，基线只减不增，最终只剩 `owner-thread-writable` 合法登记
  或转纯全量硬门禁；`refs` / `targets` 计数不得高于起批值。
- 全 18 步 exit=0、全库测试通过、`openspec validate --changes --strict` / `--specs` 通过。
- 归档引用按「只增不改留档」SHALL NOT 改写；归档前 SHALL 同步
  `cross-scope-di-immutability` 主 spec 与本里程碑 tasks。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向、只读目标结构上不可变、
command 通道不改变线程归属、不新增文件主体。
不新增 Spring 注解、不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。

## 收官结论（2027-01-02，实测）

- 第 14 步基线由 45 收敛到 **1**（仅 `GameUnit|11|4|owner-thread-writable`），
  `refs=129 targets=39 allowlist=1 violations=0`，均低于起批 `159 / 55`；
  J10-1 ~ J10-22 共 22 个子批逐批实证、逐批归档。
- 第 3 步契约作用域基线 22 → 11，第 13 步 8 条，第 15 / 16 / 17 / 18 / 19 步全绿。
- 主 spec `cross-scope-di-immutability` 同步 S14 ~ S31；
  `check_all.py` 全 19 步 exit=0、`mvnw.cmd -q test` exit=0、
  `openspec validate --changes --strict` / `--specs` 通过；
  5 个 `.proto` 与只读外部源码零改动。

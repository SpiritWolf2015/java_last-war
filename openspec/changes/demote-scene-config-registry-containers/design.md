# Design

## Context

批 E 归档后 `thread_ownership_allowlist.txt` 剩 82 条（process 73 / battle 6 / tcpsession 3）。其中 `scene-server` 10 条 reason 均为「进程级配置表（多 actor 线程读、运行期刷新，待逐批销项）」：`config/` 下 8 个（`AltarBornNpc` / `CommonWildMonster` / `GuideBornNpc` / `GuideHurtBuild` / `MapBase` / `MapObj` / `Skill` / `UserHero`），`process/` 下 2 个（`RobotAiConfigManager` / `PassiveSkillConfigManager`）。实测分两类：

1. **7 个构造期加载表**：字段是 `private final ConcurrentHashMap`，写只在构造器 `loadDefaults()` / `loadFromClasspathXml()` 内（单线程、实例发布前），`register*` 公开方法在生产代码零调用点（仅测试与构造期内部使用），之后只读。`GuideHurtBuildConfigManager` 的 `Collections.synchronizedList(new ArrayList<>())` 同属构造期写。`AltarBornNpcConfigManager` 的 `Collections.unmodifiableList(copy)` 是不可变防御性拷贝，不在违规范畴、SHALL 保留。
2. **3 个 CS 分批下发表**：`SkillConfigManager`（3 字段、5 处 `clear()`、11 个 `loadSkillModel*CfgList` 经 `registerEffectConfig` 累加、`loadNewSkillCfgList` 经 `addSkillConfig` 累加、`reload()`）、`RobotAiConfigManager`（2 字段、`clear()`、2 个 load 已是「局部 Map + `clear()` + `putAll()`」）、`PassiveSkillConfigManager`（2 字段、4 个 load 经 `register` / `registerPassiveEffect` 累加、`clearAll()`）。由 `Notify*CfgListHandler` 在 CS→SS 连接会话线程分批调用，读侧是 battle actor 线程。`SkillConfigManager.getAllSkillConfigs()` 还返回 `new ConcurrentHashMap<>(skillConfigs)`。

`UnitConfigManager` 是既有销项样板：依 `CSBattleMgr_SSMsg.cpp` 的 `OnMsgFromSS_AskAllCfgList`（SS 注册握手后一次性下发全量配置）与 `SSCfgMgr.cpp` 普通 map 累加语义，把 4 个 `ConcurrentHashMap` 降级为「构造完整 `HashMap` 快照后整体替换字段」，字段去 `final`；配置加载 SHALL NOT 再原地 `clear()`，读侧只会看到旧快照或新快照。`config-single-source` / `cs-ss-config-sync` spec 已固化该语义。全库无对这 10 张表字段的并发写测试。

## Goals / Non-Goals

**Goals**：10 张表零并发保护 API；3 个 CS 下发表消除原地 `clear()` 半空表窗口，改局部快照 → 整体替换；基线销 10 条（82 → 72）；对外 API、日志键、`ok/bad` 统计、配置 payload 语义与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动其余 72 条登记文件（含 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag）；不改配置下发 handler 的线程归属（连接线程 → 全局 actor 命令化另开批次）；不改 `Notify*CfgListHandler` 分发顺序、消息 ID 与 msgpack 编解码；不改任何门禁脚本判据或基线计数口径（除本批销项）。

## Decisions

### D1 构造期加载表：直接换 HashMap，字段保持 final（主线）

7 个表写路径全在构造器内、实例发布给 battle 线程之前完成，无运行期写；直接把字段与嵌套表由 `ConcurrentHashMap` 改为 `HashMap`、`Collections.synchronizedList` 改为 `ArrayList`，`final` 保留。这比 `UnitConfigManager` 的「整体替换」更简单，且不引入新的装配窗口。`Collections.unmodifiableList(copy)` 保留：`check_thread_ownership_no_lock.py` 的 `API_PATTERN` 不枚举它，且它本来就是构造期不可变拷贝。

### D2 CS 下发表：局部快照 → 整体替换，公开写方法改 copy-on-write

3 个表字段去掉 `final`、改为普通 `HashMap`。每个 `load*CfgList` 以局部新 `HashMap`（或以当前字段快照的浅拷贝）承载本批配置，循环内写局部 Map，方法末尾整体替换字段；`clear()` / `clearAll()` / `reload()` 改为「字段整体替换为新空 `HashMap`」，不再原地清空。公开写方法（`addSkillConfig` / `registerEffectConfig` / `register` / `unregister` / `registerPassiveEffect`）签名保留，内部改为「以当前字段快照拷贝 → put/remove → 整体替换字段」，使任意时刻读侧只见旧或新完整快照。`getAllSkillConfigs()` 返回 `new HashMap<>(skillConfigs)`。日志键、`ok/bad` 统计与解码失败计数逐字保留；不做 lambda / 匿名类 / switch，不新增顶层类型（A10 一文件一主体）。

**为什么不引入新承载类**：这 10 个表都是既有 `ProcessService` / 进程级配置表，本批只改容器形态与写入方式，不新增 DI 构造点；新增类会抬高 `check_di_contract_coverage.py` 计数（283 点）并违反「本批门禁值不变」验收。

### D3 门禁与测试夹具

销项后第 3 步 `STALE` 判据自然满足（文件已无登记的 `ConcurrentHashMap` / `Collections.synchronizedList`）。既有 6+ 个源码语义锁断言「线程归属基线 82 条」SHALL 同步适配为 72；`check_all.py` 第 4/5/11/12/13/14 步判据与计数零变化。配置表相关定向测试桩若断言 `getAllSkillConfigs()` 的具体 Map 类型，SHALL 只做类型适配、不改断言语义。

### D4 路线图与回滚

按 3 个子批推进：① 7 个构造期加载表；② `RobotAiConfigManager` + `PassiveSkillConfigManager`；③ `SkillConfigManager`（改动面最大，单独验证）。每子批独立跑定向测试 + 全 14 步门禁 + 本地 commit。回滚按 `git revert` 单个子批 commit；字段形态回退会立即被第 3 步 `STALE` 与语义锁真红拦截。

## Risks / Trade-offs

- **非 volatile 字段整体替换的可见性**：项目既定口径（`UnitConfigManager` 样板）以「构造完整 HashMap 快照后整体替换字段」保证读侧不见半空表，不使用 `volatile` / `Atomic*` / 锁（规则 1 禁止）。本批沿用该口径，SHALL NOT 以可见性为由回添并发保护。
- **copy-on-write 的装配期开销**：`registerEffectConfig` 等公开写方法改为「拷贝当前快照 → 写入 → 整体替换」，CS 握手期一次性加载几百条配置会产生 O(N²) 浅拷贝。已在 D2 里让每个 `load*CfgList` 用局部 Map 一次替换，O(N²) 只发生在公开写方法被逐条调用的测试/装配路径，运行期读路径零开销。
- **配置下发线程未命令化**：`Notify*CfgListHandler` 仍在连接会话线程直接调用 `load*CfgList`，即写侧 owner 是连接线程、读侧是 battle actor 线程，尚未收敛到 `process-global-actor` spec 的「唯一 owner 线程」。本批只消除**容器级**并发保护与半空表窗口（快照整体替换），命令化 SHALL 留后续「配置下发命令化」批次，不写成已收口。
- **`SkillConfigManager` 规模**：1458 行、11 个 `loadSkillModel*CfgList`，改动点最多；单独子批验证，且 SHALL NOT 越过 `java_size` 的 2000 有效行 / 200 有效方法阈值。
- **`SceneCfgSyncService` / `DamageService`**：同为「进程级配置表」reason 但登记 API 是 `AtomicBoolean` once-flag，不属于容器降级，本批不动，SHALL 在 follow-up 登记。

## Architecture Principles Compliance

- **A1**：进程级配置表由唯一 owner 独占；跨线程以完整快照替换而非共享可变对象。
- **A6**：沿用 C++ `SSCfgMgr.cpp` 普通 map 累加语义，不引入 Java 自造的并发兜底。
- **A10**：一文件一主体、无 lambda / 匿名类 / switch；不新增类、不改 DI 图；`SkillConfigManager` 保持规模门禁内。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 步与本批新增语义锁。

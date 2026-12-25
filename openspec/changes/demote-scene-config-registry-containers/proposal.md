# Proposal

## Why

批 E（`2026-12-24-confine-gate-server-registry-and-demote`）已完成 `GateServerManager` 的命令化收口与容器降级（83 → 82）。实测剩余 82 条 `thread_ownership_allowlist.txt` 中，`scene-server` 的 10 条「进程级配置表（多 actor 线程读、运行期刷新，待逐批销项）」构成一整类：`config/` 下 8 个 + `process/RobotAiConfigManager` + `process/PassiveSkillConfigManager`。它们持有 `ConcurrentHashMap`（`GuideHurtBuildConfigManager` 另有 `Collections.synchronizedList`），读侧在 battle actor 线程，写侧在构造期 classpath XML 加载或 CS 注册握手后 `Notify*CfgList` 分发。`UnitConfigManager` 已给出销项样板：构造完整 `HashMap` 快照后整体替换字段，配置加载 SHALL NOT 再原地 `clear()`，读侧只会看到旧快照或新快照。本 change 按该样板收口这 10 张表并销 10 条基线（82 → 72）。

## What Changes

- **7 个构造期加载表降级**：`AltarBornNpcConfigManager` / `CommonWildMonsterConfigManager` / `GuideBornNpcConfigManager` / `GuideHurtBuildConfigManager` / `MapBaseConfigManager` / `MapObjConfigManager` / `UserHeroConfigManager` 的 `register*` 生产调用点实测为零，写只在构造器 `loadDefaults()` / `loadFromClasspathXml()` 内发生（单线程、发布前），之后只读。SHALL 把字段与嵌套表由 `ConcurrentHashMap` 改为普通 `HashMap`、`Collections.synchronizedList` 改为普通 `ArrayList`，`Collections.unmodifiableList` 防御性拷贝保留；字段保持 `final`，对外 API 与方法体逐字不变。
- **3 个 CS 分批下发表按表分组快照**：`SkillConfigManager` / `RobotAiConfigManager` / `PassiveSkillConfigManager` 由 `Notify*CfgListHandler` 在连接线程分批调用 `load*CfgList`，读侧是 battle actor 线程。字段 SHALL 去掉 `final`、改为普通 `HashMap`；每个 `load*CfgList` SHALL 以局部新 `HashMap`（或以当前快照浅拷贝）承载本批配置，末尾**整体替换字段**，SHALL NOT 再出现原地 `clear()` / `clear()` + `putAll()` 的半空表窗口；公开写方法（`addSkillConfig` / `registerEffectConfig` / `register` / `unregister` / `registerPassiveEffect` / `clear()` / `clearAll()` / `reload()`）签名与语义 SHALL 保持等价，内部改以局部快照写入；`getAllSkillConfigs()` 的 `new ConcurrentHashMap<>(...)` SHALL 改为 `new HashMap<>(...)`。日志键、解码失败计数、`ok/bad` 统计与 C++ 对齐注释逐字保留。
- **基线销 10 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 10 个文件的登记条目，82 → 72；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目，第 3 步 `STALE` 判据自然满足销项。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 82 → 72；新增批 F 语义锁，把「回添并发容器 / 回添基线条目」「恢复原地 `clear()` 半空表」「改空门禁判据」三类回退变成真红；既有配置表与战斗定向测试桩 SHALL 全绿。
- **本 change 不做**：不动其余 72 条基线登记文件（含 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag）；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改协议线格式、消息 ID、配置 payload 编解码、战斗数值与 C++ 对齐结论。配置下发的连接线程 → 全局 actor 命令化不在本批范围，SHALL 在 design Risks 如实登记为后续批次。

## Capabilities

### New Capabilities

- `scene-config-registry-container-demotion`：定义 10 张进程级配置表 SHALL 由普通 `HashMap` 持有、CS 分批下发 SHALL 经局部快照整体替换、线程归属基线 SHALL 只减不增销 10 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `config-single-source` / `cs-ss-config-sync` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 10 个配置表文件、`scripts/ci/thread_ownership_allowlist.txt`（销 10 条）、既有语义锁断言适配、新增 `SceneConfigRegistryDemotionContractTest` 语义锁；必要时适配配置表相关测试夹具（SHALL NOT 改变测试断言语义）。
- 门禁：第 3 步线程归属 `allowlist=72 used=72 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型与 `final` 修饰变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由唯一 owner 独占）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 容器形态与基线销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

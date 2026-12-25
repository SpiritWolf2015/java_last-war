# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证剩余基线 82 条（process 73 / battle 6 / tcpsession 3），其中 `scene-server` 10 条 reason 为「进程级配置表」；列出 10 个文件与其 `allowed_apis`。
- [x] 0.2 实证 7 个构造期加载表的 `register*` 生产调用点为零、写只在构造器 `loadDefaults()` / `loadFromClasspathXml()` 内；`GuideHurtBuildConfigManager` 有 `Collections.synchronizedList`，`AltarBornNpcConfigManager` 的 `Collections.unmodifiableList(copy)` 不在违规范畴。
- [x] 0.3 实证 3 个 CS 分批下发表的 `load*CfgList` 调用方为 `Notify*CfgListHandler`（连接会话线程），读侧 battle actor 线程；`SkillConfigManager` 有 5 处 `clear()`、11 个 `loadSkillModel*CfgList`、`getAllSkillConfigs()` 返回 `new ConcurrentHashMap<>(...)`。
- [x] 0.4 实证 `UnitConfigManager` 销项样板（构造完整 HashMap 快照后整体替换字段、字段去 final、不再原地 clear）与既有语义锁「线程归属基线 82 条」断言清单。
- [x] 0.5 实证 `check_all.py` 当前门禁值：DI 283 点、投递 8 条、J10 `refs=155` 与 `BattleService|6|0|`、线程归属 82 条。

## 1. 子阶段 1：7 个构造期加载表降级（S1）

- [x] 1.1 把 `AltarBornNpcConfigManager` / `CommonWildMonsterConfigManager` / `GuideBornNpcConfigManager` / `GuideHurtBuildConfigManager` / `MapBaseConfigManager` / `MapObjConfigManager` / `UserHeroConfigManager` 的字段与嵌套表由 `ConcurrentHashMap` 改为 `HashMap`、`Collections.synchronizedList` 改为普通 `ArrayList`，`import` 收敛，字段保持 `final`，对外 API 与方法体逐字不动；`Collections.unmodifiableList(copy)` 保留。
- [x] 1.2 从 `scripts/ci/thread_ownership_allowlist.txt` 销这 7 条（82 → 75），第 3 步 `STALE` 判据自然满足；验证 `mvn -q -pl scene-server -DskipTests compile` exit=0、配置表相关定向测试全绿、`check_thread_ownership_no_lock.py` 与 `check_java_size.py --all` 通过。
- [x] 1.3 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：RobotAiConfigManager 与 PassiveSkillConfigManager 快照替换（S2）

- [ ] 2.1 `RobotAiConfigManager` 两字段去 `final` 改 `HashMap`；2 个 load 的 `clear()` + `putAll(local)` 改为 `字段 = local` 整体替换；`clear()` 改为字段整体替换为新空 `HashMap`。
- [ ] 2.2 `PassiveSkillConfigManager` 两字段去 `final` 改 `HashMap`；4 个 `load*CfgList` 改局部快照 + 末尾整体替换；`register` / `unregister` / `registerPassiveEffect` 改 copy-on-write；`clearAll()` 改为字段整体替换。日志键与 `ok/bad` 统计逐字保留。
- [ ] 2.3 销这 2 条基线（75 → 73），适配既有语义锁基线计数断言；跑 `scene-server` 全量测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：SkillConfigManager 快照替换（S1 / S2）

- [ ] 3.1 三字段去 `final` 改 `HashMap`；`loadNewSkillCfgList` 改局部三 Map + 末尾整体替换；11 个 `loadSkillModel*CfgList` 改局部 effects 快照 + 末尾整体替换；`addSkillConfig` / `registerEffectConfig` / `indexEffectConfigList` 改以局部快照写入；`getAllSkillConfigs()` 返回 `new HashMap<>(...)`；`reload()` 改字段整体替换。
- [ ] 3.2 销最后 1 条基线（73 → 72），同步适配全部既有语义锁基线计数断言为 72；跑 `scene-server` 全量测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 4. 子阶段 4：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [ ] 4.1 新增 `SceneConfigRegistryDemotionContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_containersShallBePlainHashMaps` 断言 10 文件零 `ConcurrentHashMap` / `Collections.synchronizedList`、7 个构造期表字段 `final`、3 个 CS 表字段非 `final`；`#s2_loadsShallSwapSnapshotsAndBaselineShrunk` 断言 3 个 CS 表零字段 `clear()`、load 含局部快照与整体替换、基线 72 条且不含这 10 个文件条目；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 283 点。
- [ ] 4.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `ConcurrentHashMap` → `S1_TRUE_RED exit=1`；恢复任一原地 `clear()` 或回添基线条目 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 4.3 补证：`openspec validate demote-scene-config-registry-containers --strict` exit=0；`git status --short` 确认未触碰其余 72 个登记文件与任何门禁脚本判据。
- [ ] 4.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 72 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；`scene-server` 全量测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `scene-config-registry-container-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 4.5 归档说明注明「纯 Java 容器形态与基线销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / final 修饰变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-demote-scene-config-registry-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 配置下发的连接会话线程 → 全局 actor 命令化（`Notify*CfgListHandler` → 具名 `ProcessGlobalCommand`）另开批次。
- `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag 登记，以及其余 72 条基线按后续批次逐批销项。

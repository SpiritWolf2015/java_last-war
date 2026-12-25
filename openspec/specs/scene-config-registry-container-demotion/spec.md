# scene-config-registry-container-demotion Specification

## Purpose

把「10 张进程级配置表由普通 HashMap 持有、CS 分批下发经局部快照整体替换字段、线程归属基线只减不增销 10 条」固化为可判定的行为契约，并锁定收口后对外 API、配置语义与门禁判据等价。

## Requirements

### Requirement: 10 张进程级配置表 SHALL 由普通 HashMap 持有且零并发保护
10 张进程级配置表的字段与嵌套表 SHALL 为普通 `HashMap`，值容器 SHALL 为普通 `ArrayList` 或不可变防御性拷贝。文件 SHALL NOT 出现 `ConcurrentHashMap` / `Collections.synchronizedList` / 锁 / `volatile` / `Atomic*` 等并发保护 API，对外读 API 与方法体 SHALL 逐字保留。

#### Scenario: S1 容器形态与读侧等价 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 `AltarBornNpcConfigManager` / `CommonWildMonsterConfigManager` / `GuideBornNpcConfigManager` / `GuideHurtBuildConfigManager` / `MapBaseConfigManager` / `MapObjConfigManager` / `UserHeroConfigManager` / `SkillConfigManager` / `RobotAiConfigManager` / `PassiveSkillConfigManager` 的字段声明与 `import`，复核 7 个构造期加载表的 `register*` 零生产调用点，并跑配置表与战斗相关定向测试
- **THEN** 10 个文件 SHALL 零 `ConcurrentHashMap` / `Collections.synchronizedList`，7 个构造期加载表字段 SHALL 保持 `final`，3 个 CS 下发表字段 SHALL 去掉 `final`，读 API 数量与签名 SHALL 不变
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添 `Collections.synchronizedList` SHALL 令 `SceneConfigRegistryDemotionContractTest#s1_containersShallBePlainHashMaps` FAIL，字节级恢复后 GREEN

### Requirement: CS 分批下发 SHALL 经局部快照整体替换且基线 SHALL 销 10 条
`SkillConfigManager` / `RobotAiConfigManager` / `PassiveSkillConfigManager` 的每个 `load*CfgList` SHALL 以局部新 `HashMap`（或以当前字段快照的浅拷贝）承载本批配置，末尾整体替换字段；SHALL NOT 再出现原地 `clear()` 或 `clear()` + `putAll()` 造成的半空表窗口。公开写方法签名与语义 SHALL 保持等价，日志键、`ok/bad` 统计与解码失败计数 SHALL 逐字保留。`thread_ownership_allowlist.txt` 中这 10 个文件的登记条目 SHALL 销项，条目数 SHALL 由 82 降为 72 且 SHALL NOT 追加或抬高其它条目。

#### Scenario: S2 快照替换与销项 SHALL 可判定且回退为真红
- **WHEN** 扫描 3 个 CS 下发表的 `load*CfgList` 与公开写方法、复核基线 72 条与 10 个文件条目，并跑配置下发相关定向测试
- **THEN** 3 个文件 SHALL 零 `.clear()` 作用于字段、每个 `load*CfgList` SHALL 含局部快照与字段整体替换赋值，基线 SHALL 为 72 条且 SHALL NOT 含这 10 个文件的 `|process|` 条目
- **AND THEN** 恢复任一原地 `clear()` 或回添该基线条目 SHALL 令 `SceneConfigRegistryDemotionContractTest#s2_loadsShallSwapSnapshotsAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余 72 个登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 72 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `SceneConfigRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿

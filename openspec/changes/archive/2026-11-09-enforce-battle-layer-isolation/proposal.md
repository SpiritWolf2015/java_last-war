## Why

主 spec `battle-layer-contract` 的 requirement「层次契约 SHALL NOT 引入跨战斗共享状态」目前只有两条浅层验证：`contractsAreEmptyMarkersWithoutGlobalLookup` 只检查 4 个契约接口自身零方法零字段，`twoBattlesHaveIsolatedPojoState` 只 new 两个不可变的 `BattleSeed` 比 battleId/battleType，既未验证「一场战斗的写入不影响另一场」，也未检查四层实现类是否持有静态运行态或提供全局反查入口。按 P1-3 梳理结论补强 req3 的实证深度。

前置实测：四清单 247 类零反查形态 `public static` 方法、零 `static` 初始化块；仅 1 个 `static final AtomicBoolean`（进程级无状态告警开关，登记为合法豁免）；全库唯一 `static` 非 final 字段 `ApplicationContextProvider.context` 是进程级框架桥接、不在四清单，按规则不纳入。但反射实测另抓到 1 个真违规：`RobotSkillMemory.MEM`（进程级 `ConcurrentHashMap` 全局黑板，按 objGuid 存机器人行为树运行时状态，跨战斗共享），python 源码正则曾漏报。按「发现缺口 SHALL 另开 change 登记、不静默放过」，本轮以显式已知缺口登记闭环，并另建 change 承载修复。

## What Changes

- `BattleLayerContractTest` 新增 2 条断言：四层实现类 SHALL NOT 持有跨战斗共享运行态（静态可变字段，含唯一豁免登记）；SHALL NOT 暴露静态全局反查入口。
- 改造 `twoBattlesHaveIsolatedPojoState`：保留 `BattleSeed` 身份差异，新增 `BattleInfo` / `BattleUserInfo` 两个实例真实写入后互不影响。
- 新断言抓到的 `RobotSkillMemory.MEM` 真违规以 `KNOWN_CROSS_BATTLE_STATE_GAPS` 显式登记（登记项防腐化校验、SHALL NOT 新增登记），另建活动 change 承载修复，本轮不改生产代码。
- 新增 capability 固化 req3 的验证要求；生产代码零改动。

## Impact

- 仅 `scene-server/src/test/.../BattleLayerContractTest.java` 一个 Java 文件 + openspec change；production 零改动。
- 归档后新增主 spec `battle-layer-isolation-gate`；另建活动 change `remove-robot-skill-memory-global-map`（只定稿、保持活动，后续批次实施修复）。
- 纯 Java 测试门禁重构、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

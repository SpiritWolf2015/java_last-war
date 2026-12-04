## 1. 立项实测

- [x] 1.1 全库实测 `BattleSession`：3025 物理行（代码 1999 / 注释 536 / 空行 490）、
      14 implements、308 可识别方法（89 override / 219 plain）、8063 调用点（生产 3622 / 测试 4441）；
      零死代码方法。
- [x] 1.2 按能力域分类 6 组（GET/QUERY、SET、NOTIFY/SEND、MUTATE、LIFECYCLE、OTHER），
      量化每组方法数与调用点，作为分批依据。
- [x] 1.3 实证前一 change 的 Non-Goal 原文（`proposal.md:8`）：不拆分 `BattleSession` 自身体积，
      门面方法只增不减（2523 → 3007 行）；本 change 明确打破该承诺。
- [x] 1.4 识别关键复用：消费点静态声明已收窄为能力域窄接口，改造核心是「换注入源」而非「改声明」。
- [x] 1.5 建 change 产物 `.openspec.yaml` / `proposal.md` / `design.md` / `tasks.md` / spec delta。

## 2. B1：配置能力迁移（复用已有 BattleConfigLookupImpl）

开工前实测订正（2026-12-03）：34 个 setter 中 19 个与 getter/字段配对、7 个带线程门禁、
仅 8 个纯委托壳；按 SET 类别单独拆不自包含。改为**按能力域整体迁移配置能力**：
`BattleConfigLookupImpl` 已存在并已绑定 Dagger（`BattleContextModule:112`），
消费点声明 `BattleConfigLookup` 的已自动指向它，只需处理直接调用 `session.getXxx()` 的遗留点。

- [x] 2.1 开工前实测：14 个配置 setter 中 10 个为 `BattleConfigLookup` 接口方法
      （全部 plain 但实为接口实现），已由 `BattleConfigLookupImpl` 承载；其余 4 个为 per-battle
      service/sink，留待 B5。
- [x] 2.2 `BattleSession` 删除 10 个配置字段 + 10 setter + `implements BattleConfigLookup`，
      改为持有 `BattleConfigLookupImpl configLookup`，10 个 getter 保留但改单行委托
      （`BattleUnitContext extends BattleConfigLookup`，getter 须维持聚合契约对外集合）。
      物理行 3025 → 2924（-101）、方法 330 → 321、直接接口 14 → 13。
- [x] 2.3 `BattleAssembler` 新增 `configLookup` 字段与两处构造赋值；
      `BattleSessionRuntimeFactory` 删 10 行配置 setter 透传；`BattleConfigLookupImpl`
      升级 `@Getter @Setter`；45 处测试 setter 注入改走 `session.configLookup().setXxx(...)`（13 文件）。
- [x] 2.4 演进 3 处源码锁（接口集合 14→13、getter 读字段→委托），真红注入旧写法
      `RED=1`、恢复 `GREEN=0`。
- [x] 2.5 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；Checkstyle 15 条空行/Javadoc 违规清理至 0。
- [x] 2.6 写 design D2 批次结论，本地 commit（不 push）。

## 3. B2：通知发送壳迁移（首轮：9 个 notifyService 单行委托壳）

开工前实测订正（见 design D3）：47 个 NOTIFY/SEND 方法中 31 个被聚合契约锁定不可删，
16 个自由 plain（9 壳 + 4 私有内部 + 3 带门禁）。本轮按用户裁定只迁 9 个壳。

- [x] 3.1 开工前实测清单与调用点：递归解析 `BattleContextView` 188 方法，
      判定 9 个 delta 壳可迁、31 个契约方法不可删。
- [x] 3.2 `BattleSession` 删 9 个委托壳 + 新增 `notifyService()` accessor；
      3 个生产调用方 + 2 个 sight 测试改走 `session.notifyService().xxx(...)`；
      根对象内部自调用改走承载者；2 个 mock 测试补 `@Mock BattleNotifyService` + stub/verify。
      物理行 2924 → 2879（-45）。
- [x] 3.3 新增 `NotifyShellMigrationTest`（3 用例 `notifyShellMigrated`）；
      回添旧壳真红 RED=1、恢复 GREEN=0；清理 3 处悬空 Javadoc，Checkstyle 0 违规。
- [x] 3.4 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；本地 commit（不 push）。

## 4. B3：重连快照整组迁移（4 个私有快照 + rush timing 状态机）

开工前实测订正（见 design D4）：B2 遗留 7 个快照方法中 3 个 public 门禁方法门壳体须留根对象、
迁出收益极小；4 个私有方法构成内聚 rush timing 状态机组。用户裁定整组迁 4 个。

- [x] 4.1 开工前实测：4 私有方法零外部调用、依赖 4 rush 状态字段 + `refreshBattleRushTimingState`，
      状态写入点在 `startBattle` / `refreshBattleRushTimingState` / `setBattleRushDelayMillis`。
- [x] 4.2 新建 `BattleReconnectSnapshotService`（implements InBattleService，持有 rush 状态机），
      `BattleSession` 删 4 私有方法 + `refreshBattleRushTimingState` + 4 rush 字段，
      3 处状态写入与 2 处快照调用改单行委托；`BattleAssembler` 创建承载者。
      物理行 2879 → 2740（-139）、方法 313 → 308。
- [x] 4.3 新增 `ReconnectSnapshotMigrationTest`（4 用例），演进
      `BattleResidualFacadeDelegationOnlyTest`（装配器计数 37→38 / session 词数 17→18）；
      回添 rush 字段真红 RED=1、恢复 GREEN=0；清理 4 处悬空 Javadoc，Checkstyle 0 违规。
- [x] 4.4 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；本地 commit（不 push）。

## 5. B4：普通查询 getter 迁移（17 委托壳，排除 getPlayerRegistry）

开工前实测订正（见 design D5）：79 个 GET/QUERY 中 45 个被契约锁定，34 个自由 plain
（8 字段 getter + 17 委托壳 + 6 AI 链 + 3 根核心状态）；`getPlayerRegistry` 134 测试调用排除。

- [x] 5.1 开工前实测清单与调用点：精确统计 `session.<method>(` 形态，识别 5 个零调用点死代码
      与 4 个 mock 场景兼容壳。
- [x] 5.2 删 5 个零调用点 getter + 8 个委托 getter，新增 6 个承载者 accessor，
      调用方改 `session.<承载者>().<方法>()`；实例化订正：4 个 mock 场景 getter
      （getRandomSeed/getQueueSize/isRunning/getProcessingThread）保留兼容壳。
      物理行 2740 → 2728（-12）、方法 308 → 305。
- [x] 5.3 新增 `QueryGetterMigrationTest`（4 用例），回添 `isPlayerAi` 真红 RED=1 /
      恢复 GREEN=0；清理悬空 Javadoc 与 4 处 LineLength，Checkstyle 0 违规。
- [x] 5.4 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；本地 commit（不 push）。

## 6. B5：英雄 AI 查询链迁移（7 个方法）

开工前实测订正（见 design D6）：剩余 94 自由 plain 中多数是 A1 白名单核心职责不可迁，
可迁候选为 AI 查询链 + 4 字段 getter + 3 门禁快照壳；用户裁定迁 AI 查询链。

- [x] 6.1 开工前实测：94 自由 plain 按 A1 白名单过滤，识别 7 个 AI 查询方法为内聚可迁组。
- [x] 6.2 新建 `BattleHeroAiQueryService`（InBattleService，持有 playerRuntimeService +
      unitLookup），`BattleSession` 删 7 方法 + 新增 accessor，内部调用改走承载者，
      `BattleAssembler` 创建单实例。物理行 2728 → 2670（-58）、方法 305 → 299。
- [x] 6.3 新增 `HeroAiQueryMigrationTest`（4 用例），回添 getter 真红 RED=1 /
      恢复 GREEN=0；修复 accessor 插入位置错误、清理 4 处悬空 Javadoc，Checkstyle 0 违规。
- [x] 6.4 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；本地 commit（不 push）。

## 7. B6：契约终态（收敛直接 implements 至 BattleContextView）

开工前实测订正（见 design D7）：12/13 接口方法全由 BattleContextView 间接继承覆盖，
且已有承载者实现；真接口删除需改单位对象图（独立工程），用户裁定收敛直接声明面。

- [x] 7.1 开工前实测：逐接口验证 12 接口方法在 BattleContextView 中 missing=0；
      确认 85 个 unitCapabilityGateway 委托 + 9 个 configLookup 委托已有承载者。
- [x] 7.2 `BattleSession` 直接 implements 从 13 收敛为 1（`BattleContextView`），
      对外方法集合 188 逐字不变、行为零变化、编译期 0 环；物理行 2670 → 2655（-15）。
- [x] 7.3 演进 2 处源码锁（接口集合 13→1）；新增 `ContractTerminalStateTest`（3 用例），
      回添接口真红 RED=1 / 恢复 GREEN=0；修正源码锁初版断言口径错误。
- [x] 7.4 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED；
      `openspec validate --changes` 1 passed, 0 failed；本地 commit（不 push）。

## 8. B7：源码锁演进、验收与归档

- [x] 8.1 源码锁终态复核：9 个源码锁齐全（6 个既有 + 5 个新增，其中 2 个为契约终态演进），
      真红验证均 RED=1 / 恢复 GREEN=0。
- [x] 8.2 `BattleSession` 物理行 3025 → 2655（-370）、方法 330 → 299（-31）、
      直接 implements 13 → 1；剩余方法经实测均为 A1 白名单职责
      （构造器 / 装配 / phase 编排 / 线程门禁 / 聚合契约 facade），
      `check_java_size.py --all` violations=0 stale=0。
- [x] 8.3 全量 `mvn test` 8 模块 1730 用例 0 Failure/0 Error BUILD SUCCESS；
      `check_all.py` 12 步 ALL CHECKS PASSED；`openspec validate --changes` 1 passed, 0 failed。
- [x] 8.4 本 change 为纯 Java facade / 上下文解耦重构，**不涉及 C++ 语义变更**，
      按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库，归档说明中明确注明。
- [x] 8.5 `openspec archive` 并同步 delta spec（新建 `openspec/specs/battle-session-facade-slimming/spec.md`，
      +4 added），所有 commit 均注明「留在本地，未推送」。本 change 为纯 Java 重构、
      不涉及 C++ 语义，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。

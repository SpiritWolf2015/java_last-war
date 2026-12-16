# Tasks

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 无法编译本工程）。
> 本 change 分批推进：批 1 = 提案 + J9 门禁 + 基线 + 源码锁；批 2 子批 1 = 订正 + 后置 bind 单文件样板；
> 批 2 子批 2 = 消息句柄 + 5 个覆写测试同批改；
> 批 2 子批 3 = BattleNotifyGatewayHandle + outbound setter 契约同批改；
> 批 2 子批 4 = BattleCommandAccessImpl 13 个承载者一次性 bind；
> 批 2 子批 5 = BattleEffectChainAccessImpl 效果链直达 facade；
> 批 2 子批 6 = BattleUnitSpaceLookupImpl + navMap 状态归位；
> 批 2 子批 7 = BattlePlayerIntentLookupImpl；批 2 子批 8 = BattleLifecycleAccessImpl（批 2 完成）；
> 批 3 子批 1 = 承载者 provider 桥接入图 + BattleGoodsService 样板；
> 批 3 子批 2 = D14 方案 A：phase 编排归位到 BattleTickDispatcher；
> 批 3 子批 3 = D14 方案 B：特化钩子策略类 + 身份/时间依赖注入、销 coordinator 基线；
> 批 3 子批 4 = 窄接口桥接前置 + BattlePhaseAppService 样板；
> 批 3 子批 5 = BattleSpecialActionAppService 样板（含 Recovery 阻塞实测与回退）；
> 批 3 子批 6 = BattleCombatAppService 收口；
> 批 3 子批 7 = BattlePlayerStateMessageService 收口；
> 批 3 子批 8 = 按 D17 解开移动参数链路 + BattleMovementMessageService 收口；
> 批 3 子批 9 = BattleRecoveryAppService 收口、基线清零（本轮）；
> 批 4 = J9 转纯全量硬门禁 + 同步主规约归档（本轮，change 完成）。
> 每批独立回归、单独本地 commit（不 push），change 保持活动直到基线销项至 0 后再同步主 spec 并归档。
> Scenario 映射：S1 → 3.1 / 3.2 / 4.3；S2 → 3.3 / 4.3；S3 → 4.1 / 4.2 / 4.3 / 5.1。
> 对应测试方法 `LayerHygieneContractTest.s7_battleRootDependencyGate`（`@DisplayName` 带 `Scenario S1~S3` 引用）。

## 1. 全库实测与方案裁定（批 1）

- [x] 1.1 实测 `BattleGoodsService.java:18` 的 `battleSession` 字段 12 处使用全是「取子服务再调」或单行委托壳，无根域独有语义；`BattleSession.java:361/770/937` 为 accessor、`575` 为单行委托。
- [x] 1.2 实测装配双轨：`BattleSessionModule.java:53` 经 `BattleAssembler` + `attachServices` 手工 new 承载者；`BattleAssembler.java:266/279/236/306` 的四类承载者无 `@Inject` / `@Provides`，不在 `BattleComponent` 图里。
- [x] 1.3 实测 Dagger 循环约束：`BattleAssembler.java:200-207` 的 `new XxxImpl(session)` 与 `BattleContextModule.java:51-53` 的 `[Dagger/DependencyCycle]` 真红判据；确认代码收口须先解适配层反向构造依赖。
- [x] 1.4 全库按类体深度实测 16 个契约类持有 `BattleSession` 字段，全部 `InBattleService`；`check_layer_hygiene.py` 全量扫描 `scanned=1280` 命中同一 16 个文件。
- [x] 1.5 用户裁定三项：J9 判据 = 全 `InBattle*` 契约（含 8 个 `battle/world` 早构造句柄）、不开包路径豁免；存量 = 只减不增 `fields=N` 基线逐批销项；本轮（批 1）= 只做门禁 + 基线 + 源码锁，代码收口留后续批次。
- [x] 1.7（批 2 开工前补测）订正分组为 8 个 app/message/协调 service + 8 个 `battle/world` 早构造句柄（6 个 `*Impl` + 2 个 `*Handle`），实测 97 / 150 处根对象调用、双 `attachServices` 延迟解析与 `bundle ↔ 句柄 ↔ session` 双向委托；用户裁定解法 = 后置 bind，本轮范围 = 订正 + 单文件样板。
- [x] 1.6 复核既有产物：`enforce-cross-thread-dispatch-only/proposal.md` 已明确要求批 2「SHALL NOT 注入或传递 `BattleSession` 根对象」，与 `9faf3e31` 实际落地形态冲突，记为立项依据。

## 2. 变更提案与 spec（批 1）

- [x] 2.1 创建 change `2026-12-14-decouple-battle-services-from-root`，产出 proposal / design / `specs/layer-hygiene/spec.md` / tasks 四件产物；design 写清 D1 判据、D2 双轨与循环、D3 基线、D4 五处执行点与架构原则检查清单逐条结论。
- [x] 2.2 `openspec validate --changes` / `--specs` 与 `openspec status --change` 通过（见验证证据）。

## 3. CI 门禁脚本与基线（批 1，Scenario S1 / S2）

- [x] 3.1 `scripts/ci/check_layer_hygiene.py` 新增 J9：`INBATTLE_MARKER_RE` + `resolve_battle_contract` 沿继承链判契约族，`analyze` 检出 `BattleSession` 字段，`detail_lines` 输出字段名；复用 `parse_field` 口径，方法参数 / 局部变量不误判，不按包路径开豁免口。
- [x] 3.2 `--self-test` 新增 CASE 15 的 8 个具名真红（`J9_ROOT_FIELD_TRUE_RED` / `J9_SCOPE_AND_TYPE_GREEN` / `J9_INHERITED_CONTRACT_TRUE_RED` / `J9_UNDECLARED_TRUE_RED` / `J9_ALLOWLISTED_GREEN` / `J9_FIELD_COUNT_GROWTH_TRUE_RED` / `J9_STALE_TRUE_RED` / `J9_HARD_COMBO_TRUE_RED`），十四组三十七断言 → 十五组四十五断言。
- [x] 3.3 新增 `scripts/ci/layer_hygiene_j9_allowlist.txt` 登记 16 条 `fields=1` 存量；`load_j9_allowlist` + `evaluate` 的 `j9_allowlist` / `j9_field_counts` 实现只减不增放行、STALE 强制销项、硬判据叠加不放行；`main` 接线。
- [x] 3.4 脚本 SHALL 按「脚本优先跨平台语言」沿用既有 Python 实现与 `io.open(..., newline='')` 之外的现有约定，不新增 shell 步骤。

## 4. 执行点与语义锁（批 1，Scenario S3）

- [x] 4.1 `scripts/ci/check_all.py` 第 11 步注释由 J1~J8 更新为 J1~J9，写明 J9 基线形态与新自测规模；步骤数仍为 13。
- [x] 4.2 `openspec/config.yaml` 的 context 增补「J9 is new」口径与循环约束，design rules 增补 J9 依赖注入要求；`.codebuddy/workflows/change-review.js` 的 architecture-principles 维度增补 J9 检查；`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2 增补 J9 表格行、Why 第 5 条与 How to apply 收口前提。
- [x] 4.3 `common/.../layer/LayerHygieneContractTest.java` 新增 `s7_battleRootDependencyGate`（`@DisplayName` 带 `Scenario S1~S3`）：锁定 `resolve_battle_contract` / `violations[rel].add("J9")` / 基线常量与加载 / 四个具名真红 / 基线条目 `<=16` / 规则文档 / config.yaml / change-review.js 注入点。真红验证方式：删掉门禁里 `violations[rel].add("J9")` 一行，S7 与 `J9_ROOT_FIELD_TRUE_RED` SHALL FAIL，恢复后 GREEN。
- [x] 4.4 `architecture-reviewer` / `rule-compliance-reviewer` / `java-implementer` / `hotswap-reviewer` 四份 agent 检查表与 `openspec/architecture-principles.md` 检查项 19 同步 J9，保留 J8 纯全量硬门禁的既有源码锁断言。

## 5. 批 1 回归与提交

- [x] 5.1 `python scripts/ci/check_all.py` 13 步 → `ALL CHECKS PASSED`；定向 `-Dtest=LayerHygieneContractTest` 全绿；`openspec validate --changes` / `--specs` 通过。
- [x] 5.2 `git diff --check` CLEAN；新增文件 UTF-8 无 BOM、末尾单换行；既有 CRLF 文件行尾不变。
- [x] 5.3 本地 `git commit`（不 push），**change 保持活动**，批 2 另起 commit。

## 6. 批 2：解开早构造句柄对根对象的反向构造依赖（子批推进）

- [x] 6.0（子批 1，本轮）订正 8/8 分组表述；`BattleGuideAccessImpl` 改为后置 bind 样板：
  构造不再收 `BattleSession`，改持有 `BattleGuidePartialAccess` 无契约窄接口与
  `BattleCapabilityBundle`，提供 `bindPartialGateway` / `bindCapabilityBundle`；
  `BattleAssembler` 在 bundle 与 partialGateway 构造后分别 bind；新增
  `BattleGuidePartialAccess.java` 使 service 层 SHALL NOT 依赖 `InBattleController`；
  从基线销 1 条，独立回归 + 单独本地 commit。
- [x] 6.0a 实证冲突与裁定：先试 `BattleMessageGatewayHandle` 后置 bind，因 6 个测试文件
  （含 `TestCapabilitySource`）覆写 `BattleSession.submitMessage(4参)` 作消息录制契约，
  基线 `dfb4385e` 跑同组全绿、改动后 18 例失败，确认是绕开覆写所致；用户裁定换样板为
  `BattleGuideAccessImpl`，`BattleMessageGatewayHandle` 与这 6 个测试留专门批次一起改。
- [x] 6.0b 修上一轮遗留的 `LayerHygieneJ6J7Test` 源码锁（改为锁定
  `soft = rules & {"J5", "J9"}` 与 `hard = rules - soft`，强度不降）；
  把 `BattlePartialCapabilityGatewayParityTest` 的 spy 改经 `bindPartialGateway` 注入。
- [x] 6.0c（子批 2，本轮）`BattleMessageGatewayHandle` 改为后置 bind：构造不再收
  `BattleSession`，持有 `BattleMessageGateway` 窄接口并提供 `bindMessageGateway`，
  `BattleAssembler` 在 `messageGateway` 构造后 bind；5 个 robot 测试的 `RecordingSession`
  改为 `implements BattleMessageGateway`，补齐缺失的 3 参 / 4 参覆写，并在构造器里经
  `getCapabilityBundle().getMessageGateway()` 拿到句柄 bind(this)，26 处创建点零改动；
  `TestCapabilitySource` 经实测无需改动（4 参委托到 bundle 后仍落到 recording 句柄）；
  基线再销 1 条（15→14），独立回归 + 单独本地 commit。
- [x] 6.0d（子批 3，本轮）`BattleNotifyGatewayHandle` 38 处根对象调用全改后置 bind：
  字段为无契约 `BattleNotifyGateway` 窄接口，`bindNotifyGateway` 由 `BattleAssembler` 在
  `notifyGateway` 构造后调用；`BattleAssembler` 构造期取单播出口改直接用
  `seed.getBattleUnicastOutbound()`；把 `BattleSession.setBattleOutbound` /
  `setBattleUnicastOutbound` 的语义转发到 `BattleNotifyGatewayImpl`（字段去 final + setter），
  保住 60+ 处测试注入链；4 个覆写 `notifyXxx` 的测试改为 spy 承载者后 bind，
  `BattleNotifyGatewayParityTest` 的反射 spy 改经 bind 注入，
  `BattleFacadeBehaviorParityTest` 委托数源码锁 9→11；基线再销 1 条（14→13）。
- [x] 6.0e（子批 4，本轮）`BattleCommandAccessImpl` 52 处根对象调用全改后置 bind：
  13 个承载者字段（全部 `InBattleService` 同层依赖，不违反 `serviceDoesNotDependOnController`）
  + `bindDependencies` 一次性注入，由 `BattleAssembler` 在构造末尾调用；
  `addEffect(3参)` 复刻根对象的 null 校验、`bindBattleContext` 与 `effectManager.addEffect` 语义，
  并补 `bindEffectManager` 供效果录制注入；3 个源码锁断言同步为新字段形态，
  2 个覆写 `addEffect(3参)` 的测试改 spy `BattleEffectManager` + `doAnswer` 录制；
  基线再销 1 条（13→12）。
- [x] 6.0f（子批 5，本轮）`BattleEffectChainAccessImpl` 16 处根对象调用全改后置 bind：
  7 个承载者（`effectChainFacade` / `capabilityBundle` / `passiveSkillManager` /
  `sightSystem` / 3 个 factory）由 `bindDependencies` 一次性注入；`getPartialGateway()` 的
  4 个 getter 直接用装配同源对象，不需新窄接口；9 个效果链方法复刻根对象重载链的参数补全，
  直达 `BattleEffectChainFacade` 的 8 参入口（避开 bundle ↔ effectChain 回环与
  `isAddEffectsFromCfg4ArgsOverridden` 兼容判定）；补 `bindEffectChainFacade` 供录制注入；
  2 个源码锁、6 个覆写效果链方法的测试改 spy facade + `doAnswer` 录制；基线再销 1 条（12→11）。
- [x] 6.0g（子批 6，本轮）`BattleUnitSpaceLookupImpl` 16 处根对象调用全改后置 bind：
  新增无契约窄接口 `BattleUnitSpacePartialAccess`（7 个方法，由 `BattlePartialCapabilityGatewayImpl` 实现），
  4 个 lookup 方法走现有 `BattleUnitLookup` 窄接口、2 个注册/位置方法走 `BattleCommandAccess` 窄接口，
  `bindDependencies` 一次性注入 4 个承载者；导航网格状态（含默认地图单例与 null 兜底）从
  `BattleSession` 迁到句柄，`BattleSession.getNavMap/setNavMap` 改为单行委托，保住 setter 注入链；
  补 `bindPartialAccess` 供 parity 测试的反射 spy 注入；基线再销 1 条（11→10）。
- [x] 6.0h（子批 7，本轮）`BattlePlayerIntentLookupImpl` 12 处根对象调用全改后置 bind：
  5 个意图写入方法走 `BattleCommandAccess` 窄接口（避开 bundle ↔ playerIntent 回环），
  4 个映射查询走现有 `BattlePlayerLookup` 窄接口，`getHeroRuntime` 直达
  `BattlePlayerRuntimeService`，`isAutoAttacking` / `getLockedTarget` 复刻根对象对
  `BattleHeroAiQueryService` 的查询逻辑；`bindDependencies` 一次性注入 4 个承载者；
  基线再销 1 条（10→9），全量测试一次通过、零测试改动。
- [x] 6.0i（子批 8，本轮）`BattleLifecycleAccessImpl` 8 处根对象调用全改后置 bind：
  新增无契约窄接口 `BattleLifecyclePartialAccess`（`beginReliving` / `endReliving`），
  2 个野怪刷新方法走 `BattleCommandAccess`、`addHeroAssist` / `setBattleRushDelayMillis` 直达
  同层 service；`getFinishRules` 与 `requestBattleFinish` 的运行时 setter 注入语义由
  `BattleSession.setFinishRules` / `setBattleFinishSink` 转发到句柄的
  `bindFinishRules` / `bindBattleFinishSink`，`requestBattleFinish` 复刻 sink 回调与告警；
  原本在句柄内 `new BattleRecoveryAppService(session)` 提到 `BattleAssembler` 装配；
  `bindDependencies` 一次性注入 6 项；补 `bindPartialAccess` 供 parity 测试 spy 注入；
  基线再销 1 条（9→8）。
- [x] 6.1 批 2 完成：8 个 `battle/world` 早构造句柄全部改为后置 bind，
  `BattleAssembler.java:200-207` 的 `new XxxImpl(session)` 全部消除；J9 基线只剩
  8 个 app/message/协调 service（批 3 范围）。
- [x] 6.2 `BattleSessionModule` 新增 3 个 `@Provides @BattleScope` 桥接：
  `BattleCapabilityBundle` / `BattleGoodsRuleService` / `BattleNotifyService` 从本场
  `BattleSession` 取已装配承载者，保持与 `attachServices` 同一实例、跨战斗隔离；
  实测不构成 Dagger 循环（session 的 provider 不依赖桥接 provider）。
  后续批次按 service 需要继续补桥接，最终再把构造逻辑真正迁入图。
- [x] 6.3 每销一条 J9 基线条目独立回归（定向测试 + 全套 `check_all.py`）与单独本地 commit；基线条目只减不增（批 2 / 批 3 共 16 条逐条销项完成）。

## 7. 批 3：八个子域 service 收口（子批推进）

- [x] 7.0（子批 1，本轮）`BattleGoodsService` 11 处根对象调用全部改为 `@Inject` 注入
  `BattleGoodsRuleService` / `BattleCapabilityBundle` / `BattleNotifyService`：
  4 处规则调用、4 处能力查询、3 处通知（含 `notifyCurCp` 改走 notifyService 等价入口）；
  `GoodsAbsorbTest` 的 setUp 重排（规则服务 stub 后再构造 service）与 3 处
  `verify(battleSession).notifyCurCp` 改 `verify(notifyService)`，absorb 路径的第 4 处保留；
  基线再销 1 条（8→7），Dagger 编译期注入校验通过。


- [x] 7.5（子批 4，本轮）窄接口桥接前置 + `BattlePhaseAppService` 收口：
  `BattleSessionModule` 新增 3 个 `@Provides @BattleScope` 桥接
  （`BattleCommandAccess` / `BattleNotifyGateway` / `BattlePlayerIntentLookup`）；
  `battleState` 状态从 `BattleSession` 归位到 `BattleRuntimeState`（Lombok 纯 POJO，
  root getter/setter 与 `startBattle` 改单行委托）；`BattlePhaseAppService` 注入
  `BattleCommandAccess` + `BattleRuntimeState`，删 `battleSession` 字段；基线再销 1 条（6→5）。
  实测 `BattleMovementMessageService` 因 `BattleMovementAppService` 方法签名带
  `BattleSession` 参数暂不具备最简收口条件，留待裁定。
- [x] 7.6（子批 5，本轮）`BattleSpecialActionAppService` 16 处根对象调用全部改为
  `@Inject` 注入 7 个子域服务 / 窄接口（`BattleNotifyService` / `BattleUnitLookup` /
  `BattlePlayerLookup` / `BattleConfigLookup` / `BattleCommandAccess` /
  `BattleNotifyGateway` / `BattlePlayerIntentLookup`），全部落在已就绪桥接与图内 L0；
  `GoodsAbsorbTest` 构造点适配（bundle deep stub 复用为多个窄接口），14 处
  `getPlayerHeroObjGuid` stub 改 lenient 并补 `playerLookup` 的 lenient stub；
  基线再销 1 条（5→4）。中途试做 `BattleRecoveryAppService` 时因
  `BattleSession SHALL NOT implements 任何窄接口` 的 6 个源码锁整体回退，
  结论记入 design D18。
- [x] 7.7（子批 6，本轮）`BattleCombatAppService` 29 处根对象调用全改注入
  `BattleCapabilityBundle`（D13 已就绪的 `provideCapabilityBundle` 桥接）：
  27 处 `getCapabilityBundle()` 直接替换，其中 6 处把 bundle 作为窄接口实参传给
  `TargetSelectionService.resolveAttackTargetObjGuid` 与
  `HeroAutoAttackService.processAutoAttack`（两者参数本就是 `BattlePlayerIntentLookup` /
  `BattleUnitSpaceLookup` / `BattleIdentityAccess` / `BattleUnitLookup` / `BattleConfigLookup`
  窄接口），语义逐字不变；2 处 `getLockedTarget` 改走 `bundle.getLockedTarget`
  （`BattlePlayerIntentLookupImpl` 已复刻根对象的 `locked > 0 ? locked : null` 语义）；
  `BattleCombatAppServiceTargetingTest` 构造点传 `session.getCapabilityBundle()`；
  基线再销 1 条（4→3），全量测试一次通过、零失败迭代。
- [x] 7.8（子批 7，本轮）`BattlePlayerStateMessageService` 收口：删
  `battleSession` 字段与 10 处 `var session = battleSession` 局部守卫，构造器改为
  `@Inject` 注入 `BattleCapabilityBundle` / `BattleRuntimeState` /
  `BattleSpawnSystem` / `BattleGuideEventService`；`BattleSessionModule` 补
  `provideSpawnSystem` / `provideGuideEventService` 两个 `@Provides @BattleScope`
  桥接，`BattleSession` 补 `getGuideEventService()` 只读 accessor；
  `reportAltarStrawSolder` 直达 `spawnSystem`（其自身已具备同等参数校验），
  `handleGuideStepComp` 在入口层复刻根对象的 guide 特化门禁与 warn 后委托
  `guideEventService`；`getBattleState` 改 `runtimeState`，
  `sendReconnectWorldSnapshots` / `getPlayerHeroObjGuid` / `getUnit` 走 bundle；
  3 个定向测试（AltarTest / GuideStepTest / PhaseBridgeTest）构造点、stub 与
  verify 同步迁移；基线再销 1 条（3→2），全量测试一次通过。
- [x] 7.9（子批 8，本轮）按 D17 裁定解开移动参数链路并收口
  `BattleMovementMessageService`：
  `NavigationService` / `MoveRejectStateSyncService` 构造注入 `BattleCapabilityBundle`、
  删全部 `BattleSession` 参数（bundle 已发布 `getNavMap` / `getAllUnits` /
  `getSightSystem` / `getBattleId` / `getBattleOutboundInternal`）；
  `BattleMovementAppService` 10 个方法删根对象参数并补
  `setPlayerBattleStatsProvider` bind；`FreeStateSyncBridge` / `Impl`
  删 session 参数、改注入 rejectSync（连带解开 D18 的 Recovery 阻塞链），
  `BattleRecoveryMessageService` 注入该服务；`BattleSessionModule` 新增 3 个
  `@Provides @BattleScope` 把装配从 `BattleSessionRuntimeFactory:105` 上提到图内，
  `BattleSession.setPlayerBattleStatsProvider` 转发 bind；
  `BattleMovementMessageService` 删 `battleSession` 字段改注入
  `(BattleMovementAppService, BattleService)`，`resolveBattleSession` 改 `isUserInBattle`；
  4 个定向测试构造点 / stub / verify 同步；基线再销 1 条（2→1），全量测试一次通过。
- [x] 7.10（子批 9，本轮）`BattleRecoveryAppService` 收口：11 处根对象
  accessor 调用（7 处 `getCapabilityBundle()` + 4 处 `notifyService()`）全改
  `@Inject` 注入 `(BattleNotifyService, BattleCapabilityBundle)`，两者均为
  已就绪的 `provideNotifyService` / `provideCapabilityBundle` 桥接；
  `BattleAssembler` 的 `new BattleRecoveryAppService(session)` 移到
  `notifyService` 构造之后并改传同实例；`RebornTest` 构造点改传
  `(notifyService, battleSession.getCapabilityBundle())`，既有 stub / verify
  零改动；J9 基线销至 0，全量测试一次通过。
- [x] 7.1 8 个 app/message service（含 `BattleLifecycleCoordinator`）全部改为注入
  子域服务 / 只读窄接口，删 `battleSession` 字段与经 accessor 的转发调用，
  逐类销减基线（批 3 子批 1~9 完成）。
- [x] 7.2 `BattleGoodsService` 保持 `resolveHeroId` 只传主键、状态写经 dao 具名入口（J7）
  与 `InBattleService` 单一契约不变；`GoodsAbsorbTest` 定向回归通过。
- [x] 7.3（子批 2 / D14 方案 A，本轮）phase 编排归位：
  `BattleTickDispatcher` 新增 `dispatchAllPhaseTicks(nowMillis, deltaMillis)`，按
  `robot → unit → effect → passive → spawn → rushTiming → sight` 逐字保持原顺序与
  `(int) deltaMillis` 转换；`BattleLifecycleCoordinator` 注入 dispatcher 并一行替代 7 行
  facade 调用；删 `BattleSession` 7 个零调用点 phase facade 与 dispatcher 类注释中的
  facade 描述；`BattleOpeningEconomySyncTest` 两处源码锁同步；
  `BattleLifecycleCoordinatorTest` 改为 `spy(BattleTickDispatcher)` + `InOrder` 验证
  7 个 dispatch 顺序（含 PREPARING / PAUSED 不驱动），`RobotHighFreqNodesSemanticTest`
  的反射驱动改经 dispatcher。本子批不销基线（仍 7 条），specialized 钩子留子批 3。
- [x] 7.4（子批 3 / D14 方案 B，本轮）`BattleLifecycleCoordinator` 彻底解耦：
  新增无契约窄接口 `BattleSpecializedLifecycle` 与 `DefaultSpecializedLifecycle` /
  `GuideSpecializedLifecycle` 两个具名实现，`BattleAssembler` 按
  `seed.getBattleType() == SceneBattleType.GUIDE1` 选择；`GuideBattleSession` 删除 3 个
  覆写与 3 个状态字段，`BattleSession` 删除 3 个空钩子实现并新增只读 accessor；
  coordinator 删 `BattleSession` 字段，改由 `bindDependencies` 一次性注入
  `BattleTickDispatcher` / 特化钩子 / `BattleRuntimeState` / `BattleIdentityAccess` /
  `BattleThreadContext`，`setCurrentBattleTimeMillis` 复刻 `Math.max(0, v)` 语义；
  补 2 个定向测试（钩子经 bind 在生命周期节点被调用、按战斗类型选实现），
  `BattleLifecycleCoordinatorTest` 构造点适配；J9 基线再销 1 条（7→6）。

## 8. 批 4：基线清零与归档（本轮实施）

- [x] 8.1 `layer_hygiene_j9_allowlist.txt` 销项至 0（子批 9），J9 转为纯全量硬门禁：
  `check_layer_hygiene.py` 删 `J9_ALLOWLIST_NAME` / `load_j9_allowlist()` /
  `evaluate` 的 `j9_allowlist` / `j9_field_counts` 参数与 J9 软判据、STALE 销项分支，
  `soft` 收回 `{"J5"}`，`main()` 删基线读取与字段计数；`--self-test` CASE 15
  删 3 个基线真红、补 `J9_PURE_GATE_TRUE_RED` / `J9_NO_BASELINE_GATE_GREEN` /
  `J9_EVALUATE_HAS_NO_J9_BASELINE_PARAM` / `J9_GATE_HAS_NO_BASELINE_LOAD`
  （十五组四十六断言）；基线文件删除；`check_all.py` 第 11 步注释、
  `LayerHygieneContractTest` S7 与 `LayerHygieneJ6J7Test` G1S2 源码锁同步；
  规则文档 / config.yaml / change-review.js / 两个 agent / 架构原则检查项 19
  口径统一为「J9 纯全量硬门禁，无基线文件、无销项分支」。
- [x] 8.2 同步主 spec `layer-hygiene`（追加 J9 requirement 与 3 个 Scenario，
  Purpose 补根对象反向依赖口径），`openspec validate --changes` / `--specs` 通过后
  用 `openspec archive --skip-specs --yes` 归档 change。归档说明：**无 C++ 语义变更，
  不同步对应服务器知识库**（本 change 为纯重构 / 门禁工程化，`.codebuddy/rules/移植文档沉淀规则.md`
  第 4 节不适用时应明确注明理由）。

## 验证证据（批 1，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`9faf3e31`（提交前 HEAD，本批改动全部已在工作树）。

- `python scripts/ci/check_layer_hygiene.py --self-test` → EXIT=0，`cases=45 failed=0`（J9 CASE 15 共 8 个具名断言）。
- 真红实证：把 `violations[rel].add("J9")` 临时改成 `"J9_PROBE"` →
  `--self-test` EXIT=1、`cases=45 failed=3`（`J9_ROOT_FIELD_TRUE_RED` /
  `J9_INHERITED_CONTRACT_TRUE_RED` / `J9_ALLOWLISTED_GREEN` FAIL）；
  `./mvnw.cmd -q -pl common -Dtest=LayerHygieneContractTest#s7_battleRootDependencyGate test` →
  EXIT=1、`Tests run: 1, Failures: 1`（S7 第 106 行断言）；逐字恢复后
  `cmp` 与备份一致、`--self-test` EXIT=0、`--all` `violations=0`。
- `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1280 violations=0`，`ALLOWLISTED` 16 条（J9 1 → 1 fields）。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 11 步 J1~J9、第 12 步 `cases=10 failed=0`、第 13 步 `scanned=11 allowlist=9 violations=0`。
- `./mvnw.cmd -q -pl common -Dtest=LayerHygieneContractTest test` → EXIT=0（S1~S7 全绿）。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` Purpose 占位符 WARNING，与本 change 无关）；
  `openspec status --change` → `4/4 artifacts complete`。
- `git diff --check` CLEAN；既有 CRLF 文件保持 CRLF（`config.yaml` 275/275、
  `check_all.py` 217/217、`check_layer_hygiene.py` 863/863、
  `LayerHygieneContractTest.java` 308/308、规则文档 233/233）；
  新增基线文件与四件 change 产物 UTF-8 无 BOM、无 NUL、末尾单换行。

## 验证证据（批 2 子批 1，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`dfb4385e`（提交前 HEAD，已推送）。

- `python scripts/ci/check_layer_hygiene.py --self-test` → EXIT=0，`cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1281 violations=0`，`ALLOWLISTED` 15 条（销 `BattleGuideAccessImpl` 1 条）；
  `python scripts/ci/check_encoding.py` → `scanned=3360 violations=0`。
- 冲突实证：`git stash` 后基线 `dfb4385e` 跑 5 个 robot 类定向 → EXIT=0；
  恢复本轮 `BattleMessageGatewayHandle` 改动后同组 → EXIT=1、`Tests run: 62, Failures: 18`，
  单独跑与全量跑均复现；据此换样板并逐字回滚该文件（`git diff` 无输出）。
- 定向回归 `./mvnw.cmd -q -pl scene-server -Dtest=BattlePartialCapabilityGatewayParityTest,
  RobotSkillSelectionTest,RobotHighFreqNodesSemanticTest,LayerHygieneJ6J7Test,
  BattleMessageGatewayParityTest,BattleFacadeBehaviorParityTest,BattleDiSmokeTest test` → EXIT=0。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  中间三次失败均已定位修复：18 例 robot（换样板）、1 例
  `BattlePartialCapabilityGatewayParityTest`（spy 改经 bind 注入）、1 例
  `BattleLayerContractTest.serviceDoesNotDependOnController`（改用无契约窄接口）。
- 新增 `BattleGuidePartialAccess.java` 首次触发第 7 步 `spotless:check` 格式违规，
  `./mvnw.cmd -q spotless:apply` 修复后重跑通过（未改变判据与业务内容）。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1281 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）；
  `openspec status --change` → `4/4 artifacts complete`。
- `git diff --check` CLEAN；既有 CRLF 文件保持 CRLF，新增窄接口文件经 spotless 为 43/43 CRLF。

## 验证证据（批 2 子批 2，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`a3ee44f9`（提交前 HEAD，已推送）。

- `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1281 violations=0`，`ALLOWLISTED` 14 条（销 `BattleMessageGatewayHandle` 1 条）；
  `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`。
- 定向回归 `./mvnw.cmd -q -pl scene-server -Dtest=RobotBuyItemAbsorbPrepareSkillTest,
  RobotConfigDrivenBehaviorTreeTest,RobotHighFreqNodesSemanticTest,RobotSelfNoTargetSkillChainTest,
  RobotSkillSelectionTest,BattleMessageGatewayParityTest,BattlePartialCapabilityGatewayParityTest,
  BattleFacadeBehaviorParityTest,BattleDiSmokeTest,LayerHygieneJ6J7Test test` → EXIT=0
  （首次因 `RobotHighFreqNodesSemanticTest` 缺 `ChannelHandlerContext` import 编译失败，补齐后绿）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1281 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；10 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 3，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`22083901`（提交前 HEAD，已推送）。

- 实测开工前：6 个句柄共 142 处 `session.` 调用、13+ 个承载者；
  `BattleNotifyGatewayImpl` / `BattlePartialCapabilityGatewayImpl` 声明 `InBattleController`；
  `BattleNotifyGatewayParityTest:232` 与 `BattlePartialCapabilityGatewayParityTest:272` 反射替换根对象字段。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1281 violations=0`，`ALLOWLISTED` 13 条（销 `BattleNotifyGatewayHandle` 1 条）。
- 定向回归 `./mvnw.cmd -q -pl scene-server -Dtest=BattleNotifyGatewayParityTest,
  BattleMessageGatewayParityTest,BattlePartialCapabilityGatewayParityTest,BattleFacadeBehaviorParityTest,
  BattleDiSmokeTest,LayerHygieneJ6J7Test test` → EXIT=0
  （首次 11 例 NPE：`BattleAssembler` 构造期从未 bind 的句柄取单播出口，改直接用 seed 后绿）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  中间两轮失败均已定位修复：75 例（outbound setter 注入链，转发到 Impl 后降为 4 例）、
  4 例（3 个测试的 notify 覆写改 spy+bind、1 个委托数源码锁 9→11）。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1281 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；10 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 4，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`504b9b33`（提交前 HEAD，已推送）。

- 实测开工前：`BattleCommandAccessImpl` 52 处根对象调用、13 个承载者，全部声明 `InBattleService`；
  `BattleEffectChainServiceTest` / `SkillMasterRemapTest` 覆写根对象 `addEffect(3参)`，
  3 个迁移源码锁断言承载者持有 `session.getXxx()` 形态。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1281 violations=0`，`ALLOWLISTED` 12 条（销 `BattleCommandAccessImpl` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  首次 7 例失败已定位修复：4 例（2 个测试的 addEffect 覆写改 spy+bind）、
  3 例（源码锁断言同步为新字段形态）；两轮 import 顺序 / 未用 import 触发
  `spotless:check`，`./mvnw.cmd -q spotless:apply` 修复后重跑通过。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1281 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；8 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 5，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`cd0c2c87`（提交前 HEAD，已推送）。

- 实测开工前：16 处根对象调用（4 个 partialGateway getter、2 个 bundle、1 个 passiveSkillManager、
  9 个效果链方法）；7 个覆写测试类合计 13 个覆写方法；2 个源码锁断言旧形态。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1281 violations=0`，`ALLOWLISTED` 11 条（销 `BattleEffectChainAccessImpl` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  首次 21 例失败（19 例效果链覆写失效 + 2 例源码锁），同批适配后降为 8 例
  （漏录 `triggeredTargets`），补齐后全绿；import 顺序经 `./mvnw.cmd -q spotless:apply` 修复。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1281 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；11 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 6，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`98ffea38`（提交前 HEAD，已推送）。

- 实测开工前：16 处根对象调用 = 7 个 partialGateway + 4 个 lookupGateway + 2 个
  capabilityBundle + 3 个 navMap / mapNpcManager；`BattleLookupGatewayImpl` 与
  `BattlePartialCapabilityGatewayImpl` 均声明 `InBattleController`，需窄接口隔离。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1282 violations=0`，`ALLOWLISTED` 10 条（销 `BattleUnitSpaceLookupImpl` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  首次仅 1 例失败（`BattlePartialCapabilityGatewayParityTest.nextStaticNpcObjGuid` 的反射 spy
  不再经根对象反查），补 `bindPartialAccess` 注入后绿；新增窄接口经 `spotless:apply` 统一格式。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1282 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；6 个改动文件与 1 个新增文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 7，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`1b3890c3`（提交前 HEAD，已推送）。

- 实测开工前：12 处根对象调用 = 5 个 capabilityBundle + 4 个 lookupGateway +
  1 个 partialGateway + 2 个根对象查询方法；`BattleLookupGatewayParityTest` 反射替换
  `session.lookupGateway`，实测与句柄路径无交集。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1282 violations=0`，`ALLOWLISTED` 9 条（销 `BattlePlayerIntentLookupImpl` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例一次通过，零测试改动；
  import 顺序经 `./mvnw.cmd -q spotless:apply` 修复。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1282 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；3 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 2 子批 8 / 批 2 完成，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`b129b860`（提交前 HEAD，已推送）。

- 实测开工前：8 处根对象调用 = 2 个 partialGateway + 2 个 capabilityBundle + 2 个同层 service
  + 2 个运行时 setter 注入陷阱（`setFinishRules` / `setBattleFinishSink`）；
  句柄构造器还手工 `new BattleRecoveryAppService(session)`。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1283 violations=0`，`ALLOWLISTED` 8 条（销 `BattleLifecycleAccessImpl` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  首次仅 1 例失败（parity 测试的 `beginReliving` 反射 spy 不再经根对象反查），
  补 `bindPartialAccess` 注入后绿；新增窄接口与 import 经 `spotless:apply` 统一格式。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1283 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；6 个改动文件与 1 个新增文件均为纯 CRLF，行尾不变。
- 批 2 闭环：8 个 `battle/world` 早构造句柄全部销项，基线 16→8，
  `BattleAssembler` 构造期不再向任何 `*Impl` 句柄传 `session`。

## 验证证据（批 3 子批 1，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`73cca797`（提交前 HEAD，已推送）。

- 实测开工前：8 个 service 共 97 处根对象调用，`getCapabilityBundle()` 独占 60 处；
  7 个为 `@BattleScope @Inject` 图内 service、`BattleLifecycleCoordinator` 由 assembler new；
  承载者不在 `BattleComponent` 图里，10+ 处测试 `new Xxx(session, ...)` 构造点。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1283 violations=0`，`ALLOWLISTED` 7 条（销 `BattleGoodsService` 1 条）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿，Dagger 编译期注入校验通过。
  首次 9 例失败（`GoodsAbsorbTest` 的 deep stub 顺序陷阱），重排 setUp 与 3 处 verify 后降为
  1 例（absorb 路径 verify 误改），恢复后全绿；两轮格式问题经 `spotless:apply` 修复。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1283 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；4 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 2 / D14 方案 A，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`e4fa9707`（提交前 HEAD，已推送）。

- 裁定点实测：Mockito 5.18.0 默认 inline mock maker，spy 能记录 `final` 类
  `BattleTickDispatcher.dispatchAllPhaseTicks` 内部的 7 次自调用，`InOrder` 生效。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1283 violations=0`，`ALLOWLISTED` 7 条（本子批不销基线）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1364 例全绿。
  首次 1 例 `NoSuchMethodError`（`RobotHighFreqNodesSemanticTest` 反射调已删除的
  `BattleSession.processUnitTick`），改为反射取装配的 dispatcher 后绿；
  import / 格式经 `spotless:apply` 统一。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1283 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；7 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 3 / D14 方案 B，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`3dc1eaf1`（提交前 HEAD，已推送）。

- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0（含新增 2 个定向用例）；
  新增窄接口与 import 经 `spotless:apply` 统一格式。
- `python scripts/ci/check_all.py` → 首次 EXIT=1，1 条 Checkstyle warning
  （`BattleSessionGuideSpecializationTest` 连续两个空行），删多余空行后 EXIT=0，
  13 步 `===== ALL CHECKS PASSED =====`；第 12 步 `scanned=1286 allowlist=2 violations=0`，
  第 13 步 `scanned=11 allowlist=9 violations=0`。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1286 violations=0`，`ALLOWLISTED` 6 条（销 `BattleLifecycleCoordinator` 1 条）。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；7 个改动文件与 3 个新增文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 4，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`2fab0ff9`（提交前 HEAD，已推送）。

- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0（Dagger 编译期注入校验通过）；
  桥接与 import 经 `spotless:apply` 统一格式。
- `python scripts/ci/check_all.py` → 首次 EXIT=1，1 条 Checkstyle warning
  （删除 battleState 字段后留下的孤立 Javadoc），清理后 EXIT=0，
  13 步 `===== ALL CHECKS PASSED =====`；第 12 步 `scanned=1286 allowlist=2 violations=0`。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1286 violations=0`，`ALLOWLISTED` 5 条（销 `BattlePhaseAppService` 1 条）。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；5 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 5，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`4cc09ed9`（提交前 HEAD，已推送）。

- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1366 例全绿。
  首次 9 failures + 2 errors（`GoodsAbsorbTest` 的 `getPlayerHeroObjGuid` stub 迁到
  `playerLookup` 后 `BattleGoodsService` 路径失效），恢复 stub 并补 lenient 后降为
  3 个 `UnnecessaryStubbingException`，14 处 stub 改 `lenient()` 后全绿；
  import / 格式经 `spotless:apply` 统一。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1286 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1286 violations=0`，`ALLOWLISTED` 4 条（销 `BattleSpecialActionAppService` 1 条）。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；3 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 6，2026-12-14）

被验证树 = 本批 commit 的工作树，基线 commit hash=`640605e8`（提交前 HEAD，已推送）。

- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1366 例一次通过、零失败迭代；
  import / 格式经 `spotless:apply` 统一。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 12 步 `scanned=1286 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `python scripts/ci/check_layer_hygiene.py --self-test` → `cases=45 failed=0`；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1286 violations=0`，`ALLOWLISTED` 3 条（销 `BattleCombatAppService` 1 条）。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 `user-profile-completion` WARNING，与本 change 无关）。
- `git diff --check` CLEAN；3 个改动文件均为纯 CRLF，行尾不变。

## 验证证据（批 3 子批 7，2026-12-16）

被验证树 = 本批 commit 的工作树，基线 commit hash=`a6c3c60b`（提交前 HEAD，已推送）。

- 实测开工前：10 处 `var session = battleSession` 局部守卫（7 处同形）、
  6 处真实根对象调用；`AltarTest` / `GuideStepTest` / `PhaseBridgeTest`
  构造点均为 `(battleService, battleSession)`。
- 定向 `./mvnw.cmd -q -pl scene-server -Dtest=AltarTest,GuideStepTest,PhaseBridgeTest test`
  → EXIT=0；全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1366 例一次通过、
  零失败迭代（Dagger 编译期注入校验通过）。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 11 步 `mode=all scanned=1286 violations=0`、`cases=45 failed=0`，
  `ALLOWLISTED` 2 条（销 `BattlePlayerStateMessageService` 1 条）；
  第 12 步 `scanned=1286 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 Purpose 占位符 WARNING，与本 change 无关）。
- `git diff --check` CLEAN；7 个改动文件行尾不变（基线 txt 16/16 CRLF、
  两份 change 文档纯 CRLF）。

## 验证证据（批 3 子批 8，2026-12-16）

被验证树 = 本批 commit 的工作树，基线 commit hash=`226bfece`（提交前 HEAD，已推送）。

- 实测开工前：四层 `BattleSession` 参数透传（`BattleMovementMessageService` →
  `BattleMovementAppService` → `NavigationService` / `MoveRejectStateSyncService`），
  以及 `BattleSessionRuntimeFactory:105` 在 `component.create` 之后的运行时 setter
  装配；`BattleCapabilityBundle` 已发布 5 个所需能力方法，无新增窄接口。
- `./mvnw.cmd -q -pl scene-server -am compile -DskipTests` → 首次 EXIT=0 但带
  3 处 import 顺序 `spotless:check` 违规，`./mvnw.cmd -q spotless:apply` 后
  重跑 EXIT=0（Dagger 编译期注入与 3 个新 provider 校验通过）。
- 定向 `./mvnw.cmd -q -pl scene-server -Dtest=MoveGateTest,BattleMovementAppServiceTest,
  NavigationServiceTest,RebornTest,BattleSessionRuntimeFactoryTest,
  CreateBattleThreadStartOrderTest,BattleMoveSyncOutboundWiringTest test` →
  首次 `MoveGateTest:242` 的 `moveToPosition` verify 漏改签名导致 testCompile 失败，
  补改后 EXIT=0；全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1366 例全绿。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 11 步 `mode=all scanned=1286 violations=0`、`cases=45 failed=0`，
  `ALLOWLISTED` 1 条（销 `BattleMovementMessageService` 1 条）；
  第 12 步 `scanned=1286 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 Purpose 占位符 WARNING，与本 change 无关）。
- `git diff --check` CLEAN；16 个改动文件全部纯 CRLF、行尾不变
  （基线 txt 15/15 CRLF、两份 change 文档纯 CRLF）。

## 验证证据（批 3 子批 9，2026-12-16）

被验证树 = 本批 commit 的工作树，基线 commit hash=`075a222f`（提交前 HEAD，已推送）。

- 实测开工前：11 处根对象 accessor 调用（7 处 `getCapabilityBundle()`、
  4 处 `notifyService()`）；`BattleAssembler` 在构造早期 new 该 service，
  `notifyService` 彼时尚未构造，装配点须移到 290 行之后。
- `./mvnw.cmd -q spotless:apply` + `./mvnw.cmd -q -pl scene-server -am compile -DskipTests`
  → EXIT=0，Dagger 编译期注入校验通过（两个已就绪桥接直接解析）。
- 全量 `./mvnw.cmd -q -pl scene-server test` → EXIT=0，1366 例一次通过、零失败迭代；
  `RebornTest` 仅构造点改动，既有 stub / verify 继续生效。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 11 步 `mode=all scanned=1286 violations=0`、`cases=45 failed=0`、
  无 `ALLOWLISTED` 条目（J9 基线 1→0）；第 12 步
  `scanned=1286 allowlist=2 violations=0`，第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 Purpose 占位符 WARNING，与本 change 无关）。
- `git diff --check` CLEAN；改动文件行尾不变（基线 txt 14/14 CRLF、
  两份 change 文档纯 CRLF）。

## 验证证据（批 4，2026-12-16）

被验证树 = 本批 commit 的工作树，基线 commit hash=`32c6d74c`（提交前 HEAD，已推送）。

- `python scripts/ci/check_layer_hygiene.py --self-test` → EXIT=0，
  `cases=46 failed=0`（删 3 个基线真红、补 4 个无基线形态真红）；
  `python scripts/ci/check_layer_hygiene.py --root . --all` → EXIT=0，
  `mode=all scanned=1286 violations=0`，无 `ALLOWLISTED` / `STALE` 输出。
- `./mvnw.cmd -q -pl common -Dtest=LayerHygieneContractTest test` 与
  `./mvnw.cmd -q -pl scene-server -Dtest=LayerHygieneJ6J7Test test` → 均 EXIT=0
  （S7 与 G1S2 源码锁按无基线形态改写后全绿）。
- `python scripts/ci/check_all.py` → EXIT=0，13 步 `===== ALL CHECKS PASSED =====`；
  第 11 步 J1~J9 自测 46 断言全绿、第 12 步 `scanned=1286 allowlist=2 violations=0`、
  第 13 步 `scanned=11 allowlist=9 violations=0`。
- `openspec validate --changes` → `1 passed, 0 failed`；`openspec validate --specs` →
  `183 passed, 0 failed`（1 条存量 Purpose 占位符 WARNING，与本 change 无关）；
  `openspec archive --skip-specs --yes` 归档成功。
- `git diff --check` CLEAN；删除 `scripts/ci/layer_hygiene_j9_allowlist.txt`，
  其余改动文件行尾不变（change 文档 / 主 spec / 规则文档均为既有行尾形态）。

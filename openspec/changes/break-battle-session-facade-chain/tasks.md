# Tasks（v2 · 能力源换宿主）

> 连续执行模式（用户 2026-12-04 裁定）：一次做到底、可拆多个本地 commit、逐批验证、最后统一归档；
> 中途不再打断询问。仅本地 commit，**SHALL NOT `git push`**。
> 本版据 design v2 二次实测订正重写：v1 的 L1「统一收窄为 2-getter」已证伪，改为「能力源换宿主」。
> 每批固定 SOP：实测 → 建承载者/换注入源 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
> `python scripts/ci/check_all.py`（12 步）→ 本地 commit。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（规划产物 + 门禁基线）

- [ ] 0.1 全库实测：`BattleSession` 2571 物理行 / 290 public 方法 / 1697 有效行，
      `implements BattleContextView`；`BattleContextView extends BattleUnitContext, BattleGuideAccess`；
      `BattleUnitContext` 聚合 14 个窄接口；`BattleResidualCapabilityFacade` 568 行 / 101 public /
      99 委托 / 唯一字段 `BattleContextView session`；`BattleAssembler` 中 `residualFacade` 24 处、
      `session` 18 处。
- [ ] 0.2 **二次实测订正（design v2）**：`BattleOutboundGateway` 20 方法非 16；`BattleNotifyGatewayImpl`
      38 高层方法委托 `sightSystem`/`notifyService`/`actionStateSyncSystem`/`skillStateSyncSystem`；
      `SightNotifyService`/`BattleNotifyService`/`BattleSpawnSystem`/effect 类重依赖高层方法；
      `residualFacade` 是上一归档 change 刻意引入的构造环解环中介。证据见 design v2 Context。
- [ ] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md`(v2) / 2 个 spec delta / `tasks.md`(v2)；
      `openspec validate --changes` 通过。
- [ ] 0.4 报告文件规范化（用户裁定「纳入 docs 体系」）：新建
      `docs/topics/38-BattleSession断链重构实测报告.md`（NN- 前缀）、补四字段 front matter、
      登记 `docs/topics/00-索引.md`；删除原 `docs/topics/BattleSession-断链重构实测报告.md`；
      `python scripts/ci/check_docs.py` 零违规。
- [ ] 0.5 基线全量 `mvn test` 与 `python scripts/ci/check_all.py` 12 步 ALL CHECKS PASSED，
      记录基线用例数与 commit hash（`6f60335b` 基线 / `7a229320` 批次 0）。

## 1. L1 · 出站解环句柄（前置，打破构造环）

- [ ] 1.1 新建 `BattleNotifyGatewayHandle`（`battle/world/`，`implements BattleNotifyGateway,
      InBattleController`）：唯一字段 `BattleNotifyGateway delegate`，38 个方法逐字转发到 delegate，
      `bind(BattleNotifyGateway delegate)` 装配期一次性写入。单文件单顶层类型，A10 合规
      （无嵌套/lambda/switch/匿名类）；J1~J4 合规；in-battle 作用域，不引入并发原语。
- [ ] 1.2 `BattleAssembler` 在构造器**开头**构造 `notifyGatewayHandle`（早于所有 service），
      在 `notifyGateway = new BattleNotifyGatewayImpl(...)` **之后**调用
      `notifyGatewayHandle.bind(notifyGateway)`；保持 `session.attachServices(this)` 时序不变。
- [ ] 1.3 把需要 `BattleNotifyGateway` / `BattleOutboundGateway` 的注入点（SightSystem /
      SightNotifyService 链 / BattleNotifyService / BattleReconnectSnapshotService / BattleSpawnSystem /
      ActionStateSyncSystem / SkillStateSyncSystem / MovementSyncSystem / PassiveSkillManager /
      BattleUnitEventBridgeService / BattleWorldLifecycleService / MapNpcManager 等）的 facade 实参
      逐步改为 `notifyGatewayHandle`。参数类型逐字不变，行为逐字不变。
- [ ] 1.4 源码锁真红：演进 `SightSystemConstructorNarrowingTest` / `SightContextNarrowingTest` /
      `BattleFacadeBehaviorParityTest`，注入旧写法（`residualFacade` / `session` 实参）FAIL（RED=1），
      新写法 GREEN=0；测试名或短注释引用 ADDED「底层出站先解环」Scenario。
- [ ] 1.5 定向回归 + 全量 `mvn test` + `check_all.py` 12 步（第 3 步线程归属 / 第 4 步 DI 契约 /
      第 5 步热更形态 / 第 11 步 J1~J4 / 第 12 步 `check_java_size.py --all`）；
      单独复核 `check_hotswap_shape.py` 与 `check_java_size.py --all`；记录命令 / exit code / 用例数 / hash。
- [ ] 1.6 写 design L1 批次结论，本地 commit（不 push）。

## 2. L2 · 补 5 个 GAP 具名承载者

- [ ] 2.1 实测 5 个 GAP 窄接口完整方法清单与 `BattleSession` / `BattleResidualCapabilityFacade`
      中对应薄委托壳的委托目标：`BattleEffectChainAccess` / `BattleUnitSpaceLookup` /
      `BattleGuideAccess` / `BattleLifecycleAccess` / `BattlePlayerIntentLookup`。
      登记每个方法迁往哪个承载者、委托到哪个已装配 service。
- [ ] 2.2 逐个新建 5 个具名承载者（各 1 个 `.java`、1 顶层类型、恰好 1 个 `InBattle*` 契约、
      满足 J1~J4、in-battle 作用域、无并发原语 / lambda / switch）：`BattleEffectChainAccessImpl` /
      `BattleUnitSpaceLookupImpl` / `BattleGuideAccessImpl` / `BattleLifecycleAccessImpl` /
      `BattlePlayerIntentLookupImpl`（落 `battle/world/`，`*Impl` 后缀按既有先例）。
      方法体逐字迁移（参数校验 / 线程门禁 / 单行委托），SHALL NOT 改调用顺序或返回值。
- [ ] 2.3 源码锁真红：演进 `SkillEffectChainNarrowingTest` / `ContractTerminalStateTest`，验证
      「GAP 接口有具名承载者且注入源正确」，旧写法 FAIL（RED=1）/ 新写法 GREEN（0）。
- [ ] 2.4 定向回归 + 全量 `mvn test` + `check_all.py` 12 步（重点第 4 步 DI 契约覆盖 5 个新对象、
      第 11 步 J1~J4、第 12 步规模）+ 热更/规模脚本；记录证据。
- [ ] 2.5 写 design L2 批次结论，本地 commit（不 push）。

## 3. L3 · 换注入源（装配层按窄接口注入具名承载者）

- [ ] 3.1 建立「窄接口 → 承载者实例」对照表（design v2 Context 已列 11 个已存在 + 5 个新建 +
      `notifyGatewayHandle`），逐处登记 `BattleAssembler` 里 24 处 `residualFacade` 与 `session`
      能力源实参的替换目标；确认每个替换目标都已在该行之前构造（DAG）。
- [ ] 3.2 按对照表把 `BattleAssembler` 的 facade / session 能力源实参替换为具名承载者实例，
      构造参数类型逐字不变；`session` 仅保留 A1 白名单用途（生命周期 / GATE / 装配 / 多态）。
      编译期 DAG 零环，生产行为逐字不变。
- [ ] 3.3 源码锁真红：演进 `ConsumerSiteNarrowingTest` / `BattleResidualFacadeDelegationOnlyTest`
      （facade 计数收敛），验证「消费点注入源是具名承载者而非 `BattleResidualCapabilityFacade`」，
      旧写法 FAIL（RED=1）/ 新写法 GREEN（0）；测试名引用 ADDED「万能门面不再是能力源」Scenario。
- [ ] 3.4 定向回归 + 全量 `mvn test` + `check_all.py` 12 步 + 规模/热更脚本；记录证据与 commit hash。
- [ ] 3.5 写 design L3 批次结论，本地 commit（不 push）。

## 4. L4 · 单位侧换源 + 根对象脱身

- [ ] 4.1 新建 `BattleUnitCapabilitySource`（`battle/world/`，`implements BattleUnitContext,
      InBattleController`）：把 14 个窄接口的方法逐字委托到对应具名承载者（D5，自身无业务实现体），
      作为单位单字段句柄；满足 J1~J4 / A10 / 规模门禁。
- [ ] 4.2 `BattleUnitFactory` 注入源由 `session` 改为 `BattleUnitCapabilitySource`；
      `GameUnit` / `Hero` / `NPC` / `BattleNpc` 的 `BattleUnitContext` 字段与构造参数类型逐字不变；
      `GameUnitUtils` 12 个 typed getter 零改动；`NpcUtils` 的 `BattleConfigLookup` getter 零改动。
- [ ] 4.3 `BattleSession` 去掉 `implements BattleContextView`；删除 `BattleContextView.java`；
      清理全库 import 与 javadoc 引用（javadoc 引用改为指向 `BattleUnitContext` 或具名承载者）。
      `BattleUnitContext` 按 D7 保留并重新定位为单位能力源句柄接口。
- [ ] 4.4 测试桩同步：15 个源码锁中 `mock(BattleContextView.class)` 改 mock `BattleUnitContext`
      或对应窄接口（`BattleUnitEventBridgeServiceTest` 16 处、`RuntimeObjectContextNarrowingTest` 37 处、
      `MoveGateTest` / `NavigationServiceTest` / `BattleMovementAppServiceTest` /
      `BattleFacadeBehaviorParityTest` / `NpcTypeConfigStub` / `SkillManagerTest` 等），
      SHALL NOT 降低断言强度。
- [ ] 4.5 源码锁真红：演进 `BattleContextViewContractTest` / `RuntimeObjectContextNarrowingTest` /
      `SightContextNarrowingTest`，改为锁定「`BattleSession` 不声明聚合契约、单位侧由
      `BattleUnitCapabilitySource` 提供句柄」，注入旧写法（回添 `implements BattleContextView` 或单位侧
      注入 `session`）必须 FAIL（RED=1），恢复 GREEN=0；测试名引用 ADDED「根对象不再声明聚合契约」Scenario。
- [ ] 4.6 定向回归 + 全量 `mvn test` + `check_all.py` 12 步 + 规模/热更脚本；
      `BattleSession` 契约方法 209 → 0 的声明层收敛完成；记录证据与 commit hash。
- [ ] 4.7 写 design L4 批次结论，本地 commit（不 push）。

## 5. L5 · 删门面 + 收敛根对象

- [ ] 5.1 确认 `BattleAssembler` 中 `residualFacade` 引用归零、`BattleContextView` 删除完成、
      所有 facade 注入点已由具名承载者接管（全库 `grep -rn BattleResidualCapabilityFacade` 仅剩
      待删文件本身与待删源码锁）。
- [ ] 5.2 删除 `BattleResidualCapabilityFacade.java` 与 `BattleResidualFacadeDelegationOnlyTest.java`
      等仅绑定它的源码锁；`BattleAssembler` 删除 `residualFacade` 字段与构造行。
- [ ] 5.3 `BattleSession` 逐批删除换源后确无调用点的契约薄委托壳（每删一组先全库 grep 生产 +
      测试调用点实证），收敛为 DI 根 + 生命周期 + 34 GATE + 装配 + 少量多态；
      逐项核对 A1 白名单，不新增业务实现体。
- [ ] 5.4 源码锁真红：新增/演进终态锁，验证「全库无 `BattleResidualCapabilityFacade`、无
      `BattleContextView`、`BattleSession implements` 为空」，回添任一即 FAIL（RED=1），恢复 GREEN=0；
      测试名引用 ADDED「运行态无万能门面字段」/ MODIFIED「聚合契约退场」Scenario。
- [ ] 5.5 定向回归（`BattleActorRuntimeTest` / `BattleLifecycleCoordinatorTest` /
      `BattlePlayerMembershipServiceTest` / `BattleSession` 相关）+ 全量 `mvn test` +
      `check_all.py` 12 步 + 规模/热更脚本；`BattleSession` 有效行须显著下降；记录证据。
- [ ] 5.6 写 design L5 批次结论，本地 commit（不 push）。

## 6. 收尾、验证与归档

- [ ] 6.1 全库实证复核：`git status --short` 确认改动文件清单；
      `grep -rn "BattleResidualCapabilityFacade\|BattleContextView"` 在生产代码中零命中；
      每个新承载者都有生产构造点（非仅测试）；`BattleSession implements` 为空。
- [ ] 6.2 全量 `mvn test`（与定向同一 commit）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` 全部通过；记录命令 / exit code / 用例数 / commit hash。
- [ ] 6.3 逐条勾齐本 tasks.md（无法验证的条目保持未勾选并注明原因），核对
      scenario → 测试 → 验收项可追溯、无孤儿测试。
- [ ] 6.4 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由。
- [ ] 6.5 `openspec` 归档：同步 delta spec 到主 spec（`battle-session-capability-chain-decoupling`
      新建、`battle-context-residual-closure` 演进）、归档 change 目录、本地 commit（不 push）。

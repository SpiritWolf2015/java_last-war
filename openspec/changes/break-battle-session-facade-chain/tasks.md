# Tasks

> 连续执行模式（用户 2026-12-04 裁定）：5 层一次做到底，可拆多个本地 commit、逐批验证、
> 最后统一归档；中途不再打断询问。仅本地 commit，**SHALL NOT `git push`**。
> 每批固定 SOP：实测 → 改装配/建承载者 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
> `python scripts/ci/check_all.py`（12 步）→ 本地 commit。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（规划产物 + 门禁基线）

- [ ] 0.1 全库实测：`BattleSession` 2571 物理行 / 290 public 方法 / 1697 有效行，
      `implements BattleContextView`；`BattleContextView extends BattleUnitContext, BattleGuideAccess`；
      `BattleUnitContext` 聚合 14 个窄接口；`BattleResidualCapabilityFacade` 568 行 / 101 public /
      99 委托 / 唯一字段 `BattleContextView session`；`BattleAssembler` 中 `residualFacade` 39 处、
      `session` 18 处。证据：本轮开工前 grep/wc 全库实测。
- [ ] 0.2 实测订正报告三处偏差（写进 design D2）：`BattleOutboundGateway` 是 **20 方法**非 16；
      `BattleNotifyGatewayImpl` 的 18 个高层方法委托 `sightSystem`/`notifyService`，纯底层出口无法
      实现；`BattleNotifyService` 还调用高层 `sendMsgToAllWatcher`，须改走已持有的 `sightSystem`。
- [ ] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 2 个 spec delta / `tasks.md`；
      `openspec validate --changes` 通过。
- [ ] 0.4 报告文件规范化（用户裁定「纳入 docs 体系」）：新建
      `docs/topics/38-BattleSession断链重构实测报告.md`（NN- 前缀命名，符合 `check_naming`），
      补 front matter `status: current` / `owner` / `token` / `updated: 2026-12-04`，
      登记到 `docs/topics/00-索引.md`；删除原 `docs/topics/BattleSession-断链重构实测报告.md`。
      docs-information-architecture 契约：topics 类 / 四字段 front matter / 最近 `00-索引.md` 登记 /
      `python scripts/ci/check_docs.py`（`check_all.py` 第 10 步）零违规。
- [ ] 0.5 基线全量 `mvn test` 与 `python scripts/ci/check_all.py` 12 步 ALL CHECKS PASSED，
      记录基线用例数与 commit hash，作为后续每批对照。

## 1. L1 · 拆纯底层出口（前置，解环）

- [ ] 1.1 新建 `BattleRawOutboundAccess`（`battle/world/`，窄接口，仅 2 个 getter：
      `getBattleOutboundInternal()` / `getBattleUnicastOutboundInternal()`），单文件单顶层接口，
      A10 合规（无嵌套/lambda/switch）。
- [ ] 1.2 新建 `BattleRawOutboundAccessImpl`（`battle/world/`，`implements BattleRawOutboundAccess,
      InBattleService`，落 service 层；字段仅 `BattleOutbound` + `BattleUnicastOutbound`，
      in-battle 作用域、owner=`BattleActorRuntime`；满足 J1~J4：无 static final 常量、恰好一个契约、
      后缀 Service 与层次一致、无 transient）。单文件单顶层类型，A10 合规。
- [ ] 1.3 把 `SightSystem` / `SightNotifyService` / `BattleNotifyService` /
      `BattleReconnectSnapshotService` / `BattleSpawnSystem` 的 `outbound` 构造参数类型由
      `BattleOutboundGateway` 收窄为 `BattleRawOutboundAccess`（仅用两个 getter 的点）；
      `BattleNotifyService` 中 `outbound.sendMsgToAllWatcher(...)` 改走已持有 `sightSystem`
      （等价委托，`BattleNotifyGatewayImpl` 本就委托给它），不改战斗语义。
- [ ] 1.4 `BattleAssembler` 构造 `BattleRawOutboundAccessImpl`（依赖 `seed.getBattleOutbound()` /
      `seed.getBattleUnicastOutbound()`），注入上述底层消费点；`BattleNotifyGatewayImpl` 继续依赖
      service，保持高层 `BattleNotifyGateway`。编译期图保持 DAG。
- [ ] 1.5 源码锁真红：演进 `SightSystemConstructorNarrowingTest` / `SightContextNarrowingTest`，
      注入旧写法（`BattleOutboundGateway` 粗参数或 facade 实参）必须 FAIL（RED=1），恢复 GREEN=0；
      每个测试名或短注释引用对应 Scenario（L1「底层出口先解环」）。
- [ ] 1.6 定向回归：`mvn -pl scene-server -Dtest=SightSystemConstructorNarrowingTest,SightContextNarrowingTest,BattleFacadeBehaviorParityTest test`；
      全量 `mvn test`；`python scripts/ci/check_all.py`（12 步，含第 3 步线程归属、第 11 步 J1~J4、
      第 12 步 `check_java_size.py --all`、第 5 步 `check_hotswap_shape.py`）；
      `python scripts/ci/check_hotswap_shape.py` 与 `check_java_size.py --all` 单独复核新增文件。
      记录命令 / exit code / 用例数 / 被测树 commit hash。
- [ ] 1.7 写 design L1 批次结论，本地 commit（不 push）。

## 2. L2 · 已有承载者的直接替换

- [ ] 2.1 实测 `BattleContextModule` 现有 `@Provides` 与 `BattleAssembler` 的对应关系：
      `BattleConfigLookupImpl`（10 配置 getter）、`BattleMessageGatewayImpl`（2 提交）、
      `BattleNotifyGatewayImpl`（38 方法）、`BattleLookupGatewayImpl`、 `BattleIdentityAccessImpl`、
      `BattleRobotSkillMemoryAccessImpl`、`BattleUnitCapabilityGatewayImpl`。登记哪些 facade
      注入点可直接换、哪些须等 L1/L3。
- [ ] 2.2 把 `BattleConfigLookup`（8 处）、`BattleMessageGateway`（1 处）对应的 facade 实参
      换成已存在的承载者实例，不改任何对外方法签名。
- [ ] 2.3 `BattleNotifyGateway`（9 处）逐处评估环风险：仅对不反向依赖
      `SightSystem` / `BattleNotifyService` 的消费点直接替换为 `BattleNotifyGatewayImpl`；
      其余登记到 design，留待 L1 完成后按 DAG 复核。
- [ ] 2.4 源码锁真红：演进 `ConsumerSiteNarrowingTest`，验证「消费点注入源是具名承载者而非
      `BattleResidualCapabilityFacade`」，旧写法 FAIL（RED=1）/ 新写法 GREEN（0），测试名引用
      ADDED「万能门面不再是能力源」Scenario。
- [ ] 2.5 定向回归 + 全量 `mvn test` + `check_all.py` 12 步 + 规模/热更脚本；记录证据与 commit hash。
- [ ] 2.6 写 design L2 批次结论，本地 commit（不 push）。

## 3. L3 · 补 5 个 GAP 承载者

- [ ] 3.1 实测 5 个 GAP 窄接口的完整方法清单与 `BattleSession` 中对应方法体（薄委托目标）：
      `BattleEffectChainAccess`（8）、`BattleUnitSpaceLookup`（11）、`BattleGuideAccess`（7）、
      `BattleLifecycleAccess`（9）、`BattlePlayerIntentLookup`（8）。登记每个方法迁往哪个承载者。
- [ ] 3.2 逐个新建 5 个具名承载者（各 1 个 `.java`、1 个顶层类型、恰好 1 个 `InBattle*`
      契约、满足 J1~J4、in-battle 作用域、owner=`BattleActorRuntime`、无并发原语 / lambda / switch）：
      `BattleEffectChainAccessImpl` / `BattleUnitSpaceLookupImpl` / `BattleGuideAccessImpl` /
      `BattleLifecycleAccessImpl` / `BattlePlayerIntentLookupImpl`（落 `battle/world/`，
      `*Impl` 后缀按既有 `BattleConfigLookupImpl` 先例 + J3 以契约层次判定）。
      方法体逐字迁移（参数校验 / 线程门禁 / 单行委托），SHALL NOT 改调用顺序或返回值。
- [ ] 3.3 `BattleAssembler` 把这 5 个接口的 facade 实参换成新承载者实例；保持编译期 DAG。
- [ ] 3.4 源码锁真红：演进 `SkillEffectChainNarrowingTest` / `ContractTerminalStateTest`，
      验证「GAP 接口有具名承载者且注入源正确」，旧写法 FAIL（RED=1）/ 新写法 GREEN（0）；
      测试名引用 ADDED「万能门面不再是能力源」Scenario。
- [ ] 3.5 定向回归 + 全量 `mvn test` + `check_all.py` 12 步（第 4 步 DI 契约覆盖须覆盖 5 个新对象、
      第 11 步 J1~J4、第 12 步规模）+ 热更/规模脚本；`BattleSession` 契约方法计数须下降；记录证据。
- [ ] 3.6 写 design L3 批次结论，本地 commit（不 push）。

## 4. L4 · 拆聚合契约 + 单位侧收窄

- [ ] 4.1 实测单位侧与效果类对 `BattleUnitContext` / `BattleContextView` 的全部引用点：
      `GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` /
      `GameUnitUtils.getOutbound` / `FlyEffect` / `LeadingEffect` / `Skill` / `SkillEffect` /
      `SummonSkillEffect` / `UnitRegistry` / `BattleCombatAccess` / `BattleMovementAccess`。
      按各对象实际调用的方法列出所需窄接口组合。
- [ ] 4.2 把上述字段 / 构造参数改为所需窄接口（或窄接口组合），`getOutbound` 等改为取
      `BattleRawOutboundAccess`；保持 `GuideBattleSession` 继承链与 `getClass()` 多态自检测
      （报告 §7：反射自检测与引导步骤入口 SHALL 留在 `BattleSession`）。
- [ ] 4.3 测试桩同步：15 个源码锁中 `mock(BattleContextView.class)` 改 mock 对应窄接口
      （`BattleUnitEventBridgeServiceTest` 12+ 处、`MoveGateTest` / `NavigationServiceTest` /
      `BattleMovementAppServiceTest` / `BattleFacadeBehaviorParityTest` / `NpcTypeConfigStub` /
      `SkillManagerTest` 等），SHALL NOT 降低断言强度。
- [ ] 4.4 `BattleSession` 去掉 `implements BattleContextView`；删除 `BattleContextView.java` /
      `BattleUnitContext.java`；清理全库 import 与 javadoc 引用。
- [ ] 4.5 源码锁真红：演进 `BattleContextViewContractTest` / `RuntimeObjectContextNarrowingTest` /
      `SightContextNarrowingTest`，改为锁定「`BattleSession` 不声明聚合契约、单位侧只依赖窄接口」，
      注入旧写法（回添 `implements BattleContextView` 或单位侧声明聚合契约）必须 FAIL（RED=1），
      恢复 GREEN=0；测试名引用 ADDED「根对象不再声明聚合契约」/「单位侧收窄」Scenario。
- [ ] 4.6 定向回归 + 全量 `mvn test` + `check_all.py` 12 步 + 规模/热更脚本；
      `BattleSession` 契约方法 209 → 0、有效行须下降；记录证据与 commit hash。
- [ ] 4.7 写 design L4 批次结论，本地 commit（不 push）。

## 5. L5 · 删门面 + 收敛根对象

- [ ] 5.1 确认 `BattleAssembler` 中 `residualFacade` 引用归零、`BattleContextView` 删除完成、
      所有 facade 注入点已由具名承载者接管（全库 `grep -rn BattleResidualCapabilityFacade` 仅剩
      待删文件本身与待删源码锁）。
- [ ] 5.2 删除 `BattleResidualCapabilityFacade.java` 与 `BattleResidualFacadeDelegationOnlyTest.java`
      等仅绑定它的源码锁；`BattleAssembler` 删除字段与构造行。
- [ ] 5.3 `BattleSession` 收敛为 DI 根 + 生命周期 + 34 GATE + 装配 + 少量多态；
      逐项核对 A1 白名单（门禁 / 装配 / phase 编排 facade / 薄转发 / 兼容桥接），
      不新增业务实现体。
- [ ] 5.4 源码锁真红：新增/演进终态锁，验证「全库无 `BattleResidualCapabilityFacade`、
      无聚合契约、`BattleSession implements` 为空」，回添任一即 FAIL（RED=1），恢复 GREEN=0；
      测试名引用 ADDED「运行态无万能门面字段」/ MODIFIED「聚合契约退场」Scenario。
- [ ] 5.5 定向回归（`BattleActorRuntimeTest` / `BattleLifecycleCoordinatorTest` /
      `BattlePlayerMembershipServiceTest` / `BattleSession` 相关）+ 全量 `mvn test` +
      `check_all.py` 12 步 + 规模/热更脚本；`BattleSession` 有效行目标 500~700；记录证据。
- [ ] 5.6 写 design L5 批次结论，本地 commit（不 push）。

## 6. 收尾、验证与归档

- [ ] 6.1 全库实证复核：`git status --short` 确认改动文件清单；
      `grep -rn "BattleResidualCapabilityFacade\|BattleContextView\|BattleUnitContext"` 在生产代码中
      零命中（契约/门面已删）；每个新承载者都有生产构造点（非仅测试）。
- [ ] 6.2 全量 `mvn test`（与定向同一 commit）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` 全部通过；记录命令 / exit code / 用例数 / commit hash。
- [ ] 6.3 逐条勾齐本 tasks.md（无法验证的条目保持未勾选并注明原因），
      核对 scenario → 测试 → 验收项可追溯、无孤儿测试。
- [ ] 6.4 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由。
- [ ] 6.5 `openspec` 归档：同步 delta spec 到主 spec（`battle-session-capability-chain-decoupling`
      新建、`battle-context-residual-closure` 演进）、归档 change 目录、本地 commit（不 push）。

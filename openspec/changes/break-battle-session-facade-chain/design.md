# Design

## Context

见 `proposal.md` 的 Why。当前生产装配事实（2026-12-04 全库实测，全部为开工前实证，非报告转述）：

- `BattleSession.java` 2571 物理行 / 290 public 方法，`implements BattleContextView`（唯一直接接口）。
- `BattleContextView extends BattleUnitContext, BattleGuideAccess`；`BattleUnitContext` 聚合 14 个窄接口
  （`BattleCombatAccess` / `BattleConfigLookup` / `BattleEffectChainAccess` / `BattleIdentityAccess` /
  `BattleLifecycleAccess` / `BattleMessageGateway` / `BattleMovementAccess` / `BattleNotifyGateway` /
  `BattleOutboundGateway` / `BattlePlayerIntentLookup` / `BattleRobotSkillMemoryAccess` /
  `BattleUnitBehaviorAccess` / `BattleUnitLookup` / `BattleUnitSpaceLookup`），自身不声明方法。
- `BattleResidualCapabilityFacade` 568 行 / 101 public 方法，`implements BattleEffectChainAccess,
  BattleUnitSpaceLookup, BattlePlayerIntentLookup, BattleGuideAccess, BattleLifecycleAccess,
  BattleNotifyGateway, BattleMessageGateway, InBattleController`，**唯一字段** `BattleContextView session`，
  99 个方法逐字委托回根对象。
- `BattleAssembler`（手工装配、非 Dagger provider）中 `residualFacade` 出现 39 次、`session` 18 次；
  其中约 15 个 service/system 的构造实参以 facade 为能力源。facade 与 `BattleContextModule` 的
  `@Provides` 承载者（`BattleConfigLookupImpl` / `BattleIdentityAccessImpl` / `BattleLookupGatewayImpl` /
  `BattleNotifyGatewayImpl` / `BattleMessageGatewayImpl` 等）**并存**，这是断链可直接复用的基础。
- 源码锁测试 15 个（`BattleContextViewContractTest` / `BattleResidualFacadeDelegationOnlyTest` /
  `ConsumerSiteNarrowingTest` / `ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest` /
  `SightContextNarrowingTest` / `SightSystemConstructorNarrowingTest` / `SkillEffectChainNarrowingTest` /
  `BattleFacadeBehaviorParityTest` 等）大量 `mock(BattleContextView.class)`。

### 开工前实测订正（相对报告的三处偏差，必须据此实施）

1. **`BattleOutboundGateway` 是 20 个方法，不是 16**（`getBattleOutboundInternal` /
   `getBattleUnicastOutboundInternal` 2 个 getter + 18 个 send/notify），见 `BattleOutboundGateway.java:22-61`。
2. **「只包装两个底层出口即可实现纯承载者」不成立**：`BattleNotifyGatewayImpl`（已存在）实现这 20 个
   方法时，18 个高层方法是委托给 `sightSystem` / `notifyService` / `actionStateSyncSystem` /
   `skillStateSyncSystem`（见 `BattleNotifyGatewayImpl.java:88-177`），只有 2 个 getter 返回底层出口。
   `SightSystem` 只用 `outbound.getBattleUnicastOutboundInternal()` /
   `getBattleOutboundInternal()`（`SightSystem.java:490-2345`）；但 `BattleNotifyService` 还调用
   `outbound.sendMsgToAllWatcher(guid, msg, msgId)` 等高层方法（`BattleNotifyService.java:77-871`），
   这些是视野相关、最终落到 `sightSystem.sendMsgToAllWatcher(...)`。
3. 因此第 1 层的「纯出口承载者」**不是**替换整个 `BattleOutboundGateway`，而是：把 `SightSystem` /
   `BattleNotifyService` 等底层消费点的 `outbound` 参数收窄为一个**只含两个 getter 的更窄出口契约**
   （新建 `BattleRawOutboundAccess`），由只依赖 `BattleOutbound` + `BattleUnicastOutbound` 的承载者实现；
   高层 `BattleNotifyGatewayImpl` 继续 `implements BattleNotifyGateway` 并依赖 service。
   `BattleNotifyService` 里的 `outbound.sendMsgToAllWatcher(...)` 改走它**已持有**的 `sightSystem`
   （等价：`BattleNotifyGatewayImpl.sendMsgToAllWatcher` 本就单行委托给 `sightSystem`），不改战斗语义。

## Goals / Non-Goals

**Goals:**
- 断开 `BattleSession → BattleResidualCapabilityFacade → service` 万能适配器链：装配层改为注入具名承载者。
- `BattleSession` 去掉 `implements BattleContextView`；删除 `BattleContextView` / `BattleUnitContext` /
  `BattleResidualCapabilityFacade`；契约方法 209 → 0，有效行 1697 → 500~700。
- 每个窄接口有且仅有一个具名承载者，落到 `battle/world/`（控制器/服务类）或 `battle/system/`，
  恰好实现一个 `InBattle*` 契约、满足 J1~J4。
- 编译期 Dagger 图保持 DAG、零环；战斗语义/协议/数值/线程模型逐字不变。

**Non-Goals:**
- 不改 C++ 对齐语义、协议字段、线格式、战斗数值；不新增跨战斗全局反查表。
- 不迁 34 个 GATE 方法、生命周期、phase/tick 编排、少量多态逻辑（A1 白名单）。
- 不删除任何仍有生产或测试调用点的方法（借「死代码」名义减行是缺陷）。
- 不引入 Spring 注解 / 容器反查 / `getInstance()` / 裸虚拟线程 / lambda / 匿名类 / 任何 `switch`。
- 不执行 `git push`（仅本地 commit）。

## Decisions

### D1 · 五层顺序不可换
环的根因是 `BattleNotifyGatewayImpl → SightSystem → BattleOutboundGateway → (facade → session →
notifyGateway)`。万能 facade 当初就是打破此环的中立代理。因此必须先拆出**不依赖任何 service** 的
纯底层出口（第 1 层），再替换已有承载者（第 2 层），再补 GAP 承载者（第 3 层），
再删聚合契约（第 4 层），最后删 facade（第 5 层）。**SHALL NOT** 反向：先把某 service 的 facade
参数换成 `BattleNotifyGatewayImpl` 会立即成环，编译期 Dagger 直接失败。

### D2 · 第 1 层用「收窄出口契约」而非「整接口纯实现」
备选 A（报告原案）：新建 `BattleOutboundGatewayImpl` 实现 20 方法、只依赖两个底层出口 —— **否决**，
实测 18 个高层方法依赖 sight/notify service，纯实现只能抛异常或静默丢消息，属行为变更。
备选 B（采纳）：新建 `BattleRawOutboundAccess`（仅 2 个 getter）+ `BattleRawOutboundAccessImpl`
（`implements BattleRawOutboundAccess, InBattleService`，落 `battle/world/`），
`SightSystem` / `BattleNotifyService` / `BattleReconnectSnapshotService` / `BattleSpawnSystem` /
`SightNotifyService` / 效果类的底层出站需求统一收窄到它；高层 `BattleNotifyGateway` 保持不动。
`BattleNotifyService` 的高层 send 调用改走已持有的 `sightSystem`（等价委托链，行为不变）。
这样 DAG 变为：`rawOutbound → sightSystem → notifyGateway`，无回边。

### D3 · 第 2 层复用已有 `@Provides` 承载者
`BattleConfigLookupImpl` / `BattleMessageGatewayImpl` / `BattleNotifyGatewayImpl` 已存在且已绑定
`BattleContextModule`（`provideConfigLookup` 等）。装配层把对应 facade 注入点改为这些承载者实例，
不改任何对外方法签名。`BattleNotifyGateway` 的 9 处注入点须在 D2 之后逐处评估环风险，
仅对不反向依赖 `SightSystem` / `BattleNotifyService` 的消费点直接替换。

### D4 · 第 3 层补 5 个 GAP 承载者
报告 §4 实测 5 个窄接口无具名承载者：`BattleEffectChainAccess`（8，现最佳 2/8）、
`BattleUnitSpaceLookup`（11，3/11）、`BattleGuideAccess`（7，0/7）、`BattleLifecycleAccess`（9，0/9）、
`BattlePlayerIntentLookup`（8，0/8）。每个新建**一个**具名类、实现**恰好一个** `InBattle*`，
方法体从 `BattleSession` / facade 逐字迁入（薄委托到已装配的 service），不改签名与调用顺序。
落点：`battle/world/`（能力网关/查询类，`*Impl` + `InBattleService`/`InBattleController`），
受 J2/J3 约束：类名后缀与契约层次一致、不混排 `static final` 常量。

### D5 · 第 4 层先改单位侧、再删聚合契约
`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` /
`GameUnitUtils.getOutbound` / `FlyEffect` / `LeadingEffect` / `Skill` / `SkillEffect` /
`SummonSkillEffect` 持有 `BattleUnitContext`/`BattleContextView`。先按各对象实际调用的方法
把字段/构造参数收窄为对应窄接口组合，再删 `BattleContextView` / `BattleUnitContext`，
最后 `BattleSession` 去掉 `implements`。测试侧 15 个源码锁与 `mock(BattleContextView.class)`
必须先真红演进（见 tasks），否则删除契约即编译失败。

### D6 · 第 5 层最后删 facade
只有当 `BattleAssembler` 中 `residualFacade` 引用归零、`BattleContextView` 删除完成，才删除
`BattleResidualCapabilityFacade` 与 `BattleResidualFacadeDelegationOnlyTest` 等绑定它的源码锁。
`BattleSession` 收敛为 DI 根 + 生命周期 + 34 GATE + 装配 + 少量多态。

### D7 · 源码锁「真红」纪律
每批改装配前，先在对应源码锁注入旧写法使测试**FAIL（RED=1）**，完成装配后 **GREEN=0**。
只在新行为上也通过、旧行为上也通过的测试不算验收（参照
`fix-objguid-sign-bit-overflow` 任务 4.3 的既有先例）。

## Architecture Principles Compliance

逐条走 `openspec/architecture-principles.md` 检查清单 1~20：

| # | 检查项 | 是否触及 / 如何满足 |
|---|---|---|
| 1 | SRP 单一职责 | 触及。断链后 `BattleSession` 只做 DI 根 + 生命周期 + 线程边界 + 装配；5 个 GAP 承载者各只承接一个窄接口能力域。 |
| 2 | OCP 扩展而非修改 | 触及。新增能力通过新承载者类扩展，不改既有 service 的方法体；对外签名逐字保持。 |
| 3 | LSP 子类替换 | 触及。`GuideBattleSession extends BattleSession` 的覆写与 `getClass()` 多态自检测（报告 §7 订正项）保持；去掉 `implements` 不改变任何继承链行为。 |
| 4 | DIP 依赖接口 | 触及。装配层改为「按窄接口注入具名承载者」，消费点静态声明全是窄接口，不依赖 `BattleSession` 具体类型。 |
| 5 | ISP 接口精简 | 触及。聚合 `BattleContextView`/`BattleUnitContext` 被删除，新增 `BattleRawOutboundAccess` 仅 2 方法；GAP 接口按能力域各自独立。 |
| 6 | LoD 跨层访问 | 触及。收窄后单位侧不再经聚合契约跨层取得全部能力；依赖单向 controller→service→dao→pojo。 |
| 7 | CARP 组合优于继承 | 不触及。本轮不改继承关系，仅把能力源从继承式聚合契约改为组合式注入承载者。 |
| 8 | A1 BattleSession 边界 | 触及（核心）。本轮不改 `BattleSession` 业务实现，只去掉 `implements` 与聚合契约委托壳；门禁/装配/薄转发保持不变。 |
| 9 | A2 编译期 DI 单一入口 | 触及。承载者由 `BattleAssembler` 装配并登记 `BattleContextModule` `@Provides`；无 `getInstance()`、无容器反查、无 Spring 注解、无 Spring Boot 启动壳，XML 配置只在构造期读取。 |
| 10 | A3 VirtualExecutors | 不触及。本轮不创建任何线程或异步任务。 |
| 11 | A4 无静态兜底/静默降级 | 不触及。不新增服务发现或配置缺失的兜底。 |
| 12 | A5 路由唯一归属 | 不触及。不改消息路由。 |
| 13 | A6 完整复刻、无死代码 | 触及。报告 §1 实测 0 个零调用方法；本轮不借「删死代码」减行，所有迁出方法保留等价调用点。纯结构重构，不涉 C++ 语义。 |
| 14 | A7 battle ID 对齐 | 不触及。不改 ID 生成与下发。 |
| 15 | A8 线格式冻结 | 不触及。不改协议字段与两种线格式。 |
| 16 | A9 只读外部源码 | 不触及。不读写 `cpp_lastwar` / `unity_lastwar`。 |
| 17 | A10 一文件一主体 / 无语法糖 | 触及。每个新承载者一个 `.java` 一个顶层类型，无嵌套/匿名类/lambda/方法引用/任何 `switch`；由 `check_hotswap_shape.py --all` 验证。 |
| 18 | A10 P1/P5/P6 结构变更 | 触及。删除 `implements`/接口/类是结构变更：本次为**停服更新**语义（正常重启，非 patch 发布），在 Impact 显式登记；若后续走 patch 发布须拆分为停服 + 方法体两次发布。 |
| 19 | A10 J1~J4 四层卫生 | 触及。新承载者恰好一个 `InBattle*` 契约、常量放 `BattleWorldConsts`、无无序列化语义的 `transient`、类名后缀与层次一致；由 `check_layer_hygiene.py`（第 11 步）验证。 |
| 20 | 规模规范 ≤2000/200 | 触及。`BattleSession` 2571 物理 / 1697 有效行，本轮应下降而非上升；新承载者均远小于阈值；由 `check_java_size.py --all`（第 12 步）验证，不放进 `java_size_allowlist.txt`。 |

其余门禁：线程归属三作用域（`check_thread_ownership_no_lock.py` 第 3 步）——新增承载者是
in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程，不引入锁/并发容器/volatile/Atomic*；
docs-information-architecture（第 10 步）——报告文件按 NN- 前缀 + front matter + 索引登记规范化。

## Risks / Trade-offs

- **[环风险] 直接替换高层承载者会成环** → D1 五层顺序不可换；每批装配后 `mvn -pl scene-server -am
  clean compile -DskipTests` 验证编译期 DAG。
- **[报告数据偏差] 「16 方法纯实现」不成立** → D2 收窄为 2-getter `BattleRawOutboundAccess`，
  高层 `sendMsgToAllWatcher` 改走 `sightSystem`（等价委托）。
- **[调用点扩散] 49 注入点 / 约 8000 关联调用点 / 15 个源码锁** → 按层分批，每批独立
  `mvn -pl scene-server test` 定向 + 全量 `mvn test` + `check_all.py` 12 步 + 本地 commit，
  SHALL NOT 一次性全量改写。
- **[测试桩] 大量 `mock(BattleContextView.class)`** → 第 4 层同步改测试桩为窄接口 mock；
  删除契约前必须完成，否则编译失败。
- **[多态语义] `getClass()` 子类覆写自检测、引导步骤入口** → 保留在 `BattleSession`（报告 §7），
  不迁到承载者，避免丢失 `GuideBattleSession` 多态。
- **[CRLF/编码] 既有 Java 文件多为 CRLF** → 改动前用 Python 实测行尾，按原行尾构造追加内容；
  新文件 UTF-8 无 BOM + LF。

## Migration Plan

1. 第 1~5 层逐批：实测 → 改装配/建承载者 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
   `python scripts/ci/check_all.py`（12 步）→ 本地 commit（不 push）。
2. 每层独立可回滚（git revert 单个 commit）；任一环节 RED 即停在该批，不带病进入下一层。
3. 全部 5 层完成、`openspec validate --changes` 通过后再同步主 spec 并归档。
4. 部署为停服更新（结构变更，非 patch 热更）。

## Open Questions

无。报告已给出 5 层方案，本 design 的 D2 订正已按实测数据裁决；执行期若发现新的构造实参偏差，
在对应批次的 tasks 备注中据实登记，不改变本 design 的分层结构。

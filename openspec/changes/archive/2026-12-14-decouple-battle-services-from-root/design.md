# Design

## D1 · J9 判据形态（本轮批 1）

在既有 `scripts/ci/check_layer_hygiene.py`（`check_all.py` 第 11 步）里新增第九项判据，
复用现成的 `ClassInfo` / `collect_infos` / `analyze` / `detail_lines` / `evaluate` / `--self-test`
骨架，不新建门禁脚本、不新增 CI 步骤：

- 判定面：沿 `extends` 链解析直接声明的 `InBattle*` 契约（`INBATTLE_MARKER_RE` +
  `resolve_battle_contract`），只覆盖战斗内契约族；`Process*` / `TcpSession*` 作用域不纳入，
  不按包路径开可扩充豁免口。`battle/world/*Impl` 能力域适配层同样声明 `InBattleService`，
  按用户裁定纳入判据。
- 违规形态：类体字段类型为 `BattleSession`（`info.fields` 由 `parse_field` 解析，只认带修饰符
  的字段声明；方法参数与 `BattleSession session = ...` 局部变量不会被误判）。
- 明细行给出文件名与字段名，便于逐批销项；`evaluate` 把 J5 / J9 视为可基线放行的软判据，
  J1~J4 / J6 / J7 / J8 仍是纯全量硬判据，与软判据叠加时一律 `VIOLATION`。
- `--self-test` 新增 CASE 15（8 个具名真红）：契约类持有根对象、契约族边界与局部变量放行、
  继承链、未登记违规、基线放行、字段数回升、`STALE` 销项、与硬判据叠加。自测由十四组
  三十七断言扩为十五组四十五断言。

全量实测（批 1 开工前）：`scanned=1280`，J9 命中 16 个文件，与独立实测脚本按类体深度统计的
16 个完全一致；`InBattleDao` 零命中。

## D2 · 装配双轨与 Dagger 循环（后续批次的前置条件）

`BattleSessionModule.provideBattleSession`（`BattleSessionModule.java:53`）用
`new BattleAssembler(...)` + `attachServices` 装配根对象；`BattleAssembler` 手工 new 了
`BattleGoodsRuleService`（:266）、`BattleNotifyService`（:279）、`BattleCapabilityBundle`（:236）、
`notifyGateway`（:306）等承载者，它们没有 `@Inject` 构造器、也没有 `@BattleScope @Provides`，
因此不在 `BattleComponent` 图里。图内 `@BattleScope` 子域 service 唯一可达的 battle 级注入点
就是 `BattleSession`，这是 `session.getGoodsRuleService()` / `notifyService()` /
`getCapabilityBundle()` 转发的根因，不是设计意图。

后续批次 SHALL 先把所需承载者纳入编译期图，再改子域 service 注入实际依赖。但
`BattleCapabilityBundle` 的构造依赖一批 `new XxxImpl(session)`（`BattleAssembler.java:200-207`），
而 `provideBattleSession` 又依赖 `BattleAssembler`；直接搬会形成
`BattleContextModule.java:51-53` 明确写出的 `[Dagger/DependencyCycle]` 真红
（「若任一 provider 的参数里出现 `BattleSession` 或任何战斗级 service，图立即形成
`BattleSession → L0/service → BattleSession`」）。故 8 个 `battle/world` 早构造句柄
（6 个 `*Impl` + 2 个 `*Handle`）对根对象的反向构造依赖须先解掉；本轮只把这一约束写进
规则文档与 config 注入，不动 Java 源码。

补充实测（批 2 开工前）：这批句柄是**刻意的早构造设计**，类注释直写「早构造、只依赖战斗根
对象；运行期把能力方法委托回根对象」。`BattleAssembler` 的 `attachServices` 被调两次
（:247 中段、:317 末尾），句柄靠 session 在运行时反查后装配的承载者；`BattleCapabilityBundle`
实现 16 个窄接口并委托回这批句柄，构成 `bundle ↔ 句柄 ↔ session` 双向延迟解析。
8 个句柄共 150 处 `session.` 调用（`BattleCommandAccessImpl` 52、`BattleNotifyGatewayHandle` 38），
8 个 service 共 97 处，合计约 247 处；`BattleGoodsRuleService` / `BattleNotifyService` 的
构造参数含 `effectChainAccess` / `unitSpaceLookup` 两个句柄，故「先做 service」也绕不开句柄。
用户裁定解法为**后置 bind**：句柄构造不再收 session，装配末尾由 `BattleAssembler` 调用具名
`bindXxx(承载者)` 注入，沿用项目既有 `bindBundle` / `bindUnitTable` / `bindActorTickDelegate`
模式；SHALL NOT 用换字段类型绕过 J9。

目标形态的既有样板：`BattleGoodsMessageService.java:32` 注入 `BattleGoodsService` +
`BattleCombatAppService`；`BattleReconnectSnapshotService`（`shrink-battle-session-facade/design.md:207`）
注入 `BattleOutboundGateway` / `BattlePlayerRuntimeService` / `BattleUnitLookup` 且「不反向依赖根对象」。

## D3 · 基线形态

新增 `scripts/ci/layer_hygiene_j9_allowlist.txt`（独立文件，不污染已清零的 J5 基线
`layer_hygiene_allowlist.txt`）：16 条相对 POSIX 路径，每条注释带 `fields=1` 与理由。
`load_j9_allowlist` 复用 J5 基线解析格式；`evaluate` 增加 `j9_allowlist` / `j9_field_counts`
两个可选参数，按「当前 `BattleSession` 字段数 SHALL NOT 超过登记数」放行，已无 J9 命中的
条目报 `STALE`，未登记或字段数回升报 `VIOLATION`。基线条目只减不增，随后续批次销项至 0；
`LayerHygieneContractTest` 的 S7 断言 `fields=1;` 条目数 `<= 16`，新增第 17 条即 FAIL。

## D4 · 五处执行点

| 执行点 | 本轮改动 |
|---|---|
| CI 门禁 | `check_layer_hygiene.py` J9 判据 + `--self-test` + `layer_hygiene_j9_allowlist.txt`；`check_all.py` 第 11 步注释 |
| 产物注入 | `openspec/config.yaml` 的 context 与 design rules |
| 评审维度 | `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度 |
| agent 检查表 | `architecture-reviewer` / `rule-compliance-reviewer` / `java-implementer` / `hotswap-reviewer` |
| 规范与源码锁 | `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2、`openspec/architecture-principles.md` 检查项 19、`LayerHygieneContractTest` S7 |

## D5 · 批 2 子批 1 样板与冲突裁定

样板选 `BattleGuideAccessImpl`（6 处根对象调用）验证后置 bind：构造只收
`guideSpecialized` 标志，不再收 `BattleSession`；新增 `bindPartialGateway` /
`bindCapabilityBundle`，`BattleAssembler` 分别在 `bundle`（:236-239）与
`partialGateway`（:314-316）构造完成后调用。由于 `BattleCapabilityBundle` 构造时又把
`guideAccess` 作为参数，这一正是一处真实构造循环，用后置 bind 解开而非用 Provider/Lazy。

`BattlePartialCapabilityGatewayImpl` 声明 `InBattleController`，若直接作为
`BattleGuideAccessImpl` 的字段类型会违反 `BattleLayerContractTest.serviceDoesNotDependOnController`
的单向判据；故新增无契约窄接口 `BattleGuidePartialAccess`（4 个方法），由该网关实现，
service 层只依赖窄接口。这同时符合 4.1 节「层间能力方法由角色子接口承载」。

**冲突与换样板**：最初按计划选 `BattleMessageGatewayHandle`（2 个方法），但该句柄的
`submitMessage` 委托回 `BattleSession.submitMessage(4参)`，6 个测试文件
（`RobotBuyItemAbsorbPrepareSkillTest` 等 5 个 robot 类与 `TestCapabilitySource`）
通过 `extends BattleSession` 覆写该方法录制消息。改为 bind 直达
`BattleMessageGatewayImpl` 后绕开覆写，`scene-server` 全量出现 18 例失败；
用 `git stash` 在基线 `dfb4385e` 跑同组测试 EXIT=0，确认是本轮引入而非存量。
用户裁定换样板为 `BattleGuideAccessImpl`，把 `BattleMessageGatewayHandle` 与
6 个覆写测试留到专门批次一起改（最终删根对象委托时测试必须改为 bind recording gateway）。
该文件本轮已逐字回滚，无 diff。

同时修掉批 1 遗留的两处语义锁形态：`LayerHygieneJ6J7Test` 原锁
`if rules == {"J5"} and rel in allowlist`，改为锁 `soft = rules & {"J5", "J9"}` 与
`hard = rules - soft`（把 J6 加进软集合即 FAIL）；`BattlePartialCapabilityGatewayParityTest`
的 spy 改经 `bindPartialGateway` 注入，不再靠反射替换根对象字段生效。

## D6 · 批 2 子批 2：消息句柄与覆写测试同批改

`BattleMessageGatewayHandle` 改为后置 bind：构造不再收 `BattleSession`，持有
`BattleMessageGateway` 窄接口并提供 `bindMessageGateway`，`BattleAssembler` 在
`messageGateway`（`BattleMessageGatewayImpl`）构造完成后调用。运行期链路从
`bundle → messageHandle → session.submitMessage(4参) → Impl` 收敛为
`bundle → messageHandle → Impl`，少了根对象这一跳。

关键在可观测性契约的迁移：5 个 robot 测试原本靠 `extends BattleSession` 覆写
`submitMessage` 录制消息，句柄不再委托回根对象后该覆写失效。改法是让每个
`RecordingSession` 同时 `implements BattleMessageGateway`，补齐缺失的 3 参 / 4 参覆写
（两者互为转发，不回调默认实现以免递归），并在构造器里经
`getCapabilityBundle().getMessageGateway()` 拿到句柄后 `bindMessageGateway(this)`：
`super(...)` 已让 `BattleAssembler.forStandalone` 完成装配并 bind 到 Impl，此时再 bind
到 recording 会话即可覆盖。26 处 `new RecordingSession(...)` 创建点无需改动，断言字段与
录制语义逐字保持。`TestCapabilitySource` 是接口实现而非根对象覆写，其 4 参委托到 bundle
后仍落到 recording 句柄，实测无需改动。

这也验证了 D5 留下的问题可以收口：最终删根对象委托时，测试 SHALL 改为经 bind 注入
recording gateway，而不是保留覆写根对象方法。

## D7 · 批 2 子批 3：通知句柄与 outbound setter 契约同批改

`BattleNotifyGatewayHandle` 的 38 处根对象调用全部改为后置 bind：字段为无契约
`BattleNotifyGateway` 窄接口（`BattleNotifyGatewayImpl` 实现它且声明 `InBattleController`，
经窄接口依赖不违反 `serviceDoesNotDependOnController`），`BattleAssembler` 在
`notifyGateway` 构造完成后 `bindNotifyGateway(notifyGateway)`。原本的 9 个根对象委托方法
（`notifySkillModelRange` / `notifySkillModelRangeEnd` 两重载 / `notifySkillModelStartLink` /
`notifySkillInfoChanged` / `notifyCurCp` / `notifyPassitiveSkillRelease` 与两个 outbound getter）
在 `BattleNotifyGatewayImpl` 上都有等价实现，故直接委托即语义等价，少了 bundle 回环。

实测暴露两处可观测性契约，均同批迁移而非在生产代码留后门：

1. **构造期取值**：`BattleAssembler.java:293` 构造 `BattleHeroAssistService` 时经
   `notifyHandle.getBattleUnicastOutboundInternal()` 取值，此时句柄尚未 bind → NPE（11 例）。
   改为直接用 `seed.getBattleUnicastOutbound()`（与 `BattleNotifyGatewayImpl` 同源）。
2. **运行时 setter 注入**：60+ 处测试用 `BattleSession.setBattleOutbound(...)` /
   `setBattleUnicastOutbound(...)` 注入录制回调，`BattleNotifyGatewayParityTest` 的源码锁
   明确写明「避免破坏 60+ 处测试注入链」。改后句柄读 Impl 的 seed 值导致 75 例失败。
   解法是把根对象两个 setter 的语义转发到 `BattleNotifyGatewayImpl`（字段去 final + 两个
   setter），根对象 getter 仍返回注入实例，句柄经 bind 的 Impl 拿到同一实例。
   根对象因此多 2 处纯转发语句，`BattleFacadeBehaviorParityTest` 的委托数源码锁由 9 改 11，
   `PURE_DELEG` 单行转发断言强度不变。
3. **notify 覆写**：`RangeEffectTest` / `SkillEffectCooldownTimingTest` / `SkillManagerTest`
   覆写根对象 `notifyXxx` 录制，改后不再经根对象（剩 4 例失败）。改为在 `RecordingSession`
   构造器里 `spy(getNotifyGateway())` + `doAnswer` 录到原字段 + `bindNotifyGateway(spy)`，
   断言零改动；`PassiveSkillSystemTest` 走 `TestCapabilitySource` 路径，实测无需改动。
   `BattleNotifyGatewayParityTest` 的反射 spy 同样改经 bind 注入。

这轮确认了「后置 bind + 可观测性契约同批迁移」是可复用的收口模板：生产侧只依赖窄接口，
测试侧通过 bind/spy 注入录制实现，不保留根对象引用、不靠换字段类型绕过 J9。

## D8 · 批 2 子批 4：命令入口承载者 13 个依赖一次性后置 bind

`BattleCommandAccessImpl` 是 6 个句柄里最大的一个（52 处根对象调用、13 个不同承载者）：
`getCapabilityBundle` 11、`getHeroAiQueryService` 10、`getNotifyService` 9、
`getPlayerRuntimeService` 5、`getWorldLifecycleService` 4、`getSpawnSystem` 4、
`getSightSystem` 2、`getReconnectSnapshotService` 2，以及各 1 处的
`getUnitRegistry` / `getSightRegistrationService` / `getRobotSkillMemory` /
`getPlayerMembershipService`。实测这 13 个承载者全部声明 `InBattleService`（同层依赖），
没有 `InBattleController`，故不需像 D5 那样补窄接口，直接以具体类型作字段即可满足
`serviceDoesNotDependOnController`。

依赖多但装配顺序集中：`BattleAssembler` 在 :203 早构造句柄，13 个承载者从构造参数到
:285 陆续构造完毕，:320 之前已全部就绪。因此用单个 `bindDependencies(...)` 在构造末尾
一次性注入，而不是 13 个分散的 `bindXxx`；`commandAccess` 在 :239 已作为参数进入
`BattleCapabilityBundle` 构造，后置 bind 正好解开这处真实构造循环。

唯一带实现体的是 `addEffect(3参)`：根对象桥接里有 null 校验、
`effect.bindBattleContext(bundle×5)` 与 `getEffectManager().addEffect(...)`，
在承载者内逐字复刻；另补 `bindEffectManager` 供效果录制覆盖。
可观测性契约按 D7 模板同批迁移：`NotifyShellMigrationTest` /
`ReconnectSnapshotMigrationTest` / `ResidualBusinessMigrationTest` 三个源码锁断言改为
新字段形态（仍要求承载者持有实现体、根对象只委托）；
`BattleEffectChainServiceTest` / `SkillMasterRemapTest` 覆写 `addEffect(3参)` 的录制改为
`spy(getEffectManager())` + `doAnswer` + `bindEffectManager(spy)`，断言零改动。

## D9 · 批 2 子批 5：效果链句柄直达 facade

`BattleEffectChainAccessImpl` 的 16 处调用分三类：

1. 4 个 `session.getPartialGateway().getXxx()`（`getSightSystem` / `getUnitFactory` /
   `getAiFactory` / `getEffectFactory`）。这些 getter 返回的正是 `BattleAssembler` 里同源的
   `sightSystem` / `unitFactory` / `aiFactory` / `effectFactory`，故直接 bind 这 4 个对象即可，
   不必像 D5 那样为 `InBattleController` 的 partialGateway 新建窄接口。
2. `getPassiveSkillManager()`、2 处 `getCapabilityBundle()`（`addEffect(3参)` /
   `capabilityProvider()`）→ bind `PassiveSkillManager` 与 `BattleCapabilityBundle`。
3. 9 个效果链方法（`addEffect(2参)`、`addEffectsFromCfg` ×4、`addEffectsFromNextCfgs` ×4）
   原本经根对象重载链补全参数，最终落到 `BattleEffectChainFacade` 的 8 参方法。改后在承载者内
   逐字复刻参数补全、`addEffect(2参)` 补 `-1` 延迟覆盖，直接调用 facade。
   **关键约束**：`BattleCapabilityBundle.addEffectsFromNextCfgs` 的全部重载都委托回
   `effectChain`（即本句柄），故这些入口 SHALL NOT 再委托 bundle，否则无限递归；
   `BattleEffectChainFacade` 类注释写明「子类覆写 4 参 addEffectsFromCfg 的兼容判定由
   BattleSession 在对外入口完成」，因此 `isAddEffectsFromCfg4ArgsOverridden` 兼容逻辑留在
   根对象对外入口（`BuffInstance` / `SkillEffect` 仍直接调用它），句柄路径不承载该判定。

`BattleAssembler` 用 `bindDependencies` 在构造末尾一次性注入 7 个承载者（:309 的
`effectChainFacade` 与其余对象此时均就绪），并补 `bindEffectChainFacade` 供录制覆盖。

可观测性契约按 D7/D8 模板同批迁移：`SightSystemConstructorNarrowingTest` 的早构造形态锁与
`BattlePartialCapabilityGatewayParityTest` 的 `getSightSystem` 断言同步为新形态；
6 个覆写 `addEffectsFromCfg` / `addEffectsFromNextCfgs` 的测试改为
`spy(getEffectChainFacade())` + `doAnswer` 录制到原字段 + `bindEffectChainFacade(spy)`，
断言零改动；`FlyEffectTest` 走 `TestCapabilitySource` 路径，实测无需改动。
21 例首次失败 → 8 例（漏录 targets）→ 全绿，逐轮定位未放宽任何断言。

## D10 · 批 2 子批 6：空间落点句柄与 navMap 状态归位

`BattleUnitSpaceLookupImpl` 的 16 处调用按承载者层次分三类处理：

1. 7 个 `session.getPartialGateway().xxx()`（空间落点 / 可受伤判定 / 主人解析 / 静态 NPC ID）。
   `BattlePartialCapabilityGatewayImpl` 声明 `InBattleController`，故新增无契约窄接口
   `BattleUnitSpacePartialAccess` 并由它实现；句柄只依赖窄接口，不违反
   `serviceDoesNotDependOnController`。
2. 4 个 `session.getLookupGateway().xxx()` 直接复用现有 `BattleUnitLookup` 窄接口
   （`BattleLookupGatewayImpl` 已实现）。2 个 `session.getCapabilityBundle().xxx()`
   （`registerUnit` / `updateHeroPos`）改走 `BattleCommandAccess` 窄接口：
   `BattleCapabilityBundle` 自身也实现 `BattleUnitSpaceLookup` 且 `unitSpace` 就是本句柄，
   委托回 bundle 会形成回环；bundle 的这两个方法实际委托到 `commandAccess`，故直达等价。
3. `getMapNpcManager()` bind `BattleMapNpcManager`。`getNavMap()` / `setNavMap()` 涉及
   `BattleSession` 自身字段 `navMap` 与私有静态默认地图 `DEFAULT_NAV_MAP`（带 null 兜底）：
   把状态权威（含默认地图单例）迁到句柄，`BattleSession.getNavMap()` / `setNavMap()` 改为
   单行委托到 `attachServices` 注入的 `unitSpaceLookup`。这样 `ForceMoveStopOnBlockedTest`
   的 `session.setNavMap(map)` 注入链、`BattleSessionRuntimeFactory` 的读取、
   `BattleMapNpcManager` 经 `bundle.setNavMap(...)` 的写入三方看到同一份状态。

`BattleAssembler` 在构造末尾 `bindDependencies(partialGateway, lookupGateway, commandAccess,
mapNpcManager)` 一次性注入；补 `bindPartialAccess` 让
`BattlePartialCapabilityGatewayParityTest` 的反射 spy 也经具名入口注入（这是本轮唯一失败用例，
`nextStaticNpcObjGuid` 不再经根对象动态反查）。

## D11 · 批 2 子批 7：玩家意图句柄的窄接口直达

`BattlePlayerIntentLookupImpl` 的 12 处调用全部可用既有窄接口或同层 service 承接，
本轮无需新增窄接口：

1. 5 个 `session.getCapabilityBundle().xxx()`（`clearWantUseSkill` / `setMoveByPath` /
   `clearMoveByPath` / `setAutoAttack` / `clearAutoAttack`）改走 `BattleCommandAccess`。
   `BattleCapabilityBundle` 自身实现 `BattlePlayerIntentLookup` 且 `playerIntent` 就是本句柄，
   但 bundle 的这 5 个方法实际委托到 `commandAccess`，故直达等价且避开回环。
2. 4 个 `session.getLookupGateway().xxx()` 改走现有 `BattlePlayerLookup` 窄接口
   （`BattleLookupGatewayImpl` 已实现）。
3. `getHeroRuntime` 直达 `BattlePlayerRuntimeService`（`partialGateway.getHeroRuntime` 的
   最终承载者），避免为单个方法再建 `InBattleController` 窄接口。
4. `isAutoAttacking` / `getLockedTarget` 在根对象上是对 `BattleHeroAiQueryService` 的查询
   实现体（含 `getLockedTargetObjGuid() > 0` 的 null 口径），在句柄内逐字复刻。

`BattleAssembler` 在构造末尾 `bindDependencies(commandAccess, lookupGateway,
playerRuntimeService, heroAiQueryService)` 一次性注入。实测
`BattleLookupGatewayParityTest` 的 `lookupGateway` 反射替换与本句柄路径无交集，
本轮是全 change 里唯一零测试改动的子批。

## D12 · 批 2 子批 8：生命周期句柄与运行时 setter 转发（批 2 完成）

`BattleLifecycleAccessImpl` 的 8 处调用分四类：

1. 2 个 `session.getPartialGateway().xxx()`（`beginReliving` / `endReliving`）→
   新增无契约窄接口 `BattleLifecyclePartialAccess`，由 `BattlePartialCapabilityGatewayImpl`
   实现（至此该网关共实现 3 个角色窄接口，仍不向 service 层暴露 `InBattleController`）。
2. 2 个 `session.getCapabilityBundle().xxx()`（野怪刷新点 / 等级延迟）→
   `BattleCommandAccess` 窄接口（bundle 的这两个方法委托到 `commandAccess`，
   且 bundle 的 `lifecycle` 字段就是本句柄，直达避开回环）。
3. `addHeroAssist` / `setBattleRushDelayMillis` → 直达同层 `BattleHeroAssistService` /
   `BattleReconnectSnapshotService`。
4. `getFinishRules` / `requestBattleFinish` 是**运行时 setter 注入陷阱**：
   `BattleSessionRuntimeFactory` 在 `component.create(seed)` 之后才 `setFinishRules(...)`，
   `BattleService` 在战斗开局才 `setBattleFinishSink(...)`，装配期 bind 拿不到最终值。
   按 D7 的 outbound setter 迁移模板，把两个 setter 的语义转发到句柄的
   `bindFinishRules` / `bindBattleFinishSink`；`BattleSession.getFinishRules()` 保持
   `return finishRules;`（`BattlePartialCapabilityGatewayParityTest` 的源码锁明确要求保留），
   `requestBattleFinish` 在句柄内复刻 sink 回调、`battleId` 与 sink 缺失时的告警。
   `battleId` 由 `BattleAssembler` 在 `bindDependencies` 时从 `seed` 传入。

原构造器里的 `new BattleRecoveryAppService(session)` 上提到 `BattleAssembler`（装配器本就负责
装配），句柄改为 bind 该服务；源码锁要求的 `battleRecoveryAppService.autoRebornHero(heroObjGuid)`
调用逐字保留。唯一失败用例是 parity 测试的 `beginReliving` 反射 spy，补
`bindPartialAccess` 注入后绿。

**批 2 结论**：8 个 `battle/world` 早构造句柄全部改为后置 bind，
`BattleAssembler` 构造期不再把 `session` 传给任何 `*Impl` 句柄；J9 基线只剩
8 个 app/message/协调 service，进入批 3。

## D13 · 批 3 子批 1：承载者桥接入图与 BattleGoodsService 样板

批 3 与批 2 的形态不同：8 个剩余 service 是 `@BattleScope` + `@Inject` 的**图内 service**
（`BattleLifecycleCoordinator` 例外，由 `BattleAssembler` 手工 new），而它们依赖的
`BattleCapabilityBundle` / `BattleGoodsRuleService` / `BattleNotifyService` 等承载者仍由
`BattleAssembler` 手工 new、`attachServices` 塞进根对象，不在 `BattleComponent` 图里。
实测 97 处调用里 `getCapabilityBundle()` 独占 60 处，直接改 `@Inject` 具体类型会编译失败。

按用户裁定的「provider 桥接过渡」，`BattleSessionModule` 加 3 个
`@Provides @BattleScope` 从本场 `BattleSession` 取已装配承载者。这不构成
`[Dagger/DependencyCycle]`：`provideBattleSession` 只依赖 `BattleSeed` 与 L0 叶子，
不依赖桥接 provider；而桥接 provider 依赖 `BattleSession`，方向单向，且 Dagger 编译期
校验通过。同一实例、跨战斗隔离由 `@BattleScope` 与根对象装配结果共同保证。
后续批次按 service 需要继续补桥接，最终再把承载者构造逻辑真正迁入图。

`BattleGoodsService`（正是本 change 立项时被质疑的类）作为样板：11 处调用改为 `@Inject`
注入 `BattleGoodsRuleService`（4 处规则）、`BattleCapabilityBundle`（4 处能力查询）、
`BattleNotifyService`（2 处 `notifyService()` + 1 处 `notifyCurCp`）。
`BattleSession.notifyCurCp` 是委托到 `notifyGateway` → `notifyService.notifyCurCp` 的
单行壳，故直接调 `notifyService.notifyCurCp(...)` 语义等价。

测试适配要点在 `GoodsAbsorbTest`：`battleSession` 是 `RETURNS_DEEP_STUBS` mock，
原 setUp 在构造 `BattleGoodsService` **之后**才 `when(battleSession.getGoodsRuleService())`
换成真实规则服务；改注入后必须把规则服务实例显式构造并传给 service，故重排 setUp
为「stub → 构造 service → 构造 handler」。3 处 buy/sell 路径的
`verify(battleSession).notifyCurCp` 改为 `verify(notifyService)`，而 absorb 路径仍由
`BattleSpecialActionAppService`（尚未收口）经根对象调用，第 4 处 verify 保留原形态。

## D14 · 批 3 后续设计：processXxxTick 编排归位（待实施）

### 现状实证

`BattleLifecycleCoordinator`（`battle/manager/BattleLifecycleCoordinator.java`）是 J9 基线里唯一
由 `BattleAssembler:316` 手工 new 的 service（其余 7 个是 `@BattleScope @Inject` 图内 service），
持有 `BattleSession` 字段，18 处调用分四类：

| 类别 | 处数 | 根对象实现 |
|---|---|---|
| 7 个 phase tick（robot/unit/effect/passive/spawn/rushTiming/sight） | 7 | `BattleSession:675-701` 全部单行委托到 `tickDispatcher.dispatchXxxTick` |
| 2 个 specialized 钩子 + `onBattleFinished` | 3 | `BattleSession:662-672` 空实现，`GuideBattleSession` 覆写记录 3 个状态字段 |
| `setCurrentBattleTimeMillis` | 2 | `BattleSession:629-631` → `runtimeState.setCurrentBattleTimeMillis(Math.max(0, v))` |
| 身份与日志（`getCapabilityBundle().getBattleId()` / `getBattleName()`） | 8 | 日志与 debug 节流 |

关键接线：`ActorTickDelegate`（`battle/di/ActorTickDelegate.java`，具名 `LongConsumer`）把
`coordinator.processActorTick` 接到 `BattleTickDispatcher.accept`，由
`BattleActorRuntime.drainOneFrame:128` 每帧驱动；心跳另走 `SessionHeartbeatDelegate`。
`BattleTickDispatcher` 类注释明确写「BattleSession 的 6 个 phase facade 委托到本对象，
使 phase 系统只有一处持有者，且子类仍可经 facade 覆写扩展」——即 facade 是**刻意的可覆写
扩展点**：`BattleLifecycleCoordinatorTest.RecordingBattleSession:113-143` 覆写 6 个方法记录
phase 顺序，`BattleSessionGuideSpecializationTest:70-72` 直接调 3 个 guide 钩子。
实测 `BattleSession` 的 7 个 phase facade **只被 coordinator 调用**（其它同名调用是
`*TickSystem` 自身方法）；`BattleOpeningEconomySyncTest:135` 有源码锁断言
`coordinator.contains("session.processRushTimingTick(nowMillis)")`。
装配顺序：`BattleAssembler` 中 `tickDispatcher`（:305）早于 `lifecycleCoordinator`（:316），
`runtimeState` / `threadContext` / `lookupGateway` 等在构造期均已可用。

### 目标与约束

1. coordinator 不再以字段持有 `BattleSession`，18 处调用改为注入实际承载者。
2. 逐字保持 `updateBattleState`（:98-121）的顺序与参数：`state.beginTick` →
   `setCurrentBattleTimeMillis` → specialized 心跳/超时 → 7 个 phase（含 `(int) deltaMillis`
   转换）→ debug 节流。C++ 侧 phase 顺序不可变。
3. 引导战 3 个钩子的可观测行为（3 个状态字段）保持不变，测试强度不降。
4. 遵守 A10 热更形态：不引入 lambda / 匿名类 / switch，新类型一律独立顶层文件；
   按 `seed.getBattleType() == SceneBattleType.GUIDE1` 的既有机制（`BattleSessionModule:60`）
   选择实现，不用枚举 switch。
5. `BattleTickDispatcher` 是 `final`，测试若用 Mockito spy 须先实测 inline mock maker 可用。

### 推荐方案：编排权归位到 BattleTickDispatcher + 钩子策略类（3 个子批）

**子批 A · phase 编排归位**
- `BattleTickDispatcher` 新增 `dispatchAllPhaseTicks(long nowMillis, long deltaMillis)`，
  按 :104-110 固定顺序调用 7 个 `dispatchXxxTick`（`effect`/`passive` 用 `(int) deltaMillis`，
  `rushTiming`/`sight` 单参）。phase 系统仍只有一处持有者，且顺序内聚在 dispatcher。
- coordinator 注入 `BattleTickDispatcher`（assembler 构造期直接传，无需 @Provides 桥接），
  `updateBattleState` 用 1 行 `dispatchAllPhaseTicks` 替代 7 行 facade 调用。
- 删除 `BattleSession` 的 7 个 `processXxxTick` facade（改后零生产调用点），同步
  `BattleTickDispatcher` 类注释；`BattleOpeningEconomySyncTest:135` 源码锁改断言
  `tickDispatcher.dispatchAllPhaseTicks(nowMillis, deltaMillis)`。
- `BattleLifecycleCoordinatorTest` 的 `RecordingBattleSession` 改为 spy `BattleTickDispatcher`
  + `InOrder` 验证 7 个 dispatch 顺序（若 final 类不可 spy，则给 dispatcher 加一个无契约
  `BattlePhaseRecorder` 窄接口字段并在 `dispatchAllPhaseTicks` 内逐 phase 上报，测试注入
  recording 实现）。

**子批 B · specialized 钩子策略化 + 身份/时间依赖**
- 新增无契约窄接口 `BattleSpecializedLifecycle`（`onSpecializedHeartbeat(now, delta)` /
  `onSpecializedTimeout(now)` / `onBattleFinished()`）与 2 个具名顶层实现：
  `DefaultSpecializedLifecycle`（空实现，逐字对应 `BattleSession:662-672` 注释语义）与
  `GuideSpecializedLifecycle`（承接 `GuideBattleSession` 的 3 个状态字段及 getter）。
  `BattleAssembler` 按 `seed.getBattleType()` 构造实现并注入 coordinator。
- `GuideBattleSession` 删除 3 个覆写与 3 个状态字段；`BattleSessionGuideSpecializationTest`
  改为经 `BattleComponent` 新出口（或 `BattleSession` 的只读 accessor）取 hooks 承载者验证，
  断言的 3 个状态值不变。
- `setCurrentBattleTimeMillis` → 注入 `BattleRuntimeState`（`BattleContextModule` 已提供，
  assembler 构造期可传）；`getBattleId()` → `BattleIdentityAccess`（`BattleContextModule` 已提供）；
  `getBattleName()` → `BattleThreadContext.getBattleName()`（:36）。
- 这 3 项与 `BattleTickDispatcher` 一并经 `bindDependencies(...)` 一次性注入（沿用批 2 的
  后置 bind 模板，避免 10 参数构造器），`BattleLifecycleCoordinatorTest` 的 2 处构造点适配。

**子批 C · 销项与回归**
- 从 J9 基线销 `BattleLifecycleCoordinator`（7→6）；全套 `check_all.py` 13 步、
  `mvnw.cmd -q -pl scene-server test`（1364 例）、`openspec validate` 验证；
  定向回归 `BattleLifecycleCoordinatorTest` / `BattleSessionGuideSpecializationTest` /
  `BattleOpeningEconomySyncTest` / `BattleFacadeBehaviorParityTest` 的委托数源码锁。

### 备选方案与取舍

- **保留 facade + 窄接口注入**：新增 `BattlePhaseTickAccess`（由 `BattleSession` 实现，
  含 7+3+1 方法），coordinator 经 provider 桥接注入。改动最小、零测试改动，但根对象仍被
  子域间接持有，只是把 `BattleSession` 换成窄接口类型，与 change「子域不依赖根域」目标
  有张力，且违反用户此前对「换类型绕过 J9」的裁定方向，不推荐。
- **只注入 dispatcher、钩子留在根对象**：phase 归位但 specialized 钩子仍需根对象窄接口，
  是推荐方案的不完整版本，可作为子批 A 的过渡形态。

### 裁定结果（2026-12-14，用户确认）

1. specialized 钩子采用**独立策略类**：`BattleSpecializedLifecycle` 窄接口 +
   `DefaultSpecializedLifecycle` / `GuideSpecializedLifecycle` 两个具名顶层实现，
   由 `BattleAssembler` 按 `seed.getBattleType()` 构造；`GuideBattleSession` 删除覆写与
   3 个状态字段，`BattleSessionGuideSpecializationTest` 改验证 hooks 承载者。
2. phase 顺序验证采用 **Mockito spy + `InOrder`**，不新增生产侧 recorder 注入点；
   子批 A 开工前先实测 `final` 类 `BattleTickDispatcher` 能否被 spy
   （项目用 Mockito 5 + inline mock maker），不可用则退到 `BattlePhaseRecorder` 窄接口。

本轮只产出设计（D14），不改 Java 代码、不销基线；按裁定结果分 A / B / C 三个子批实施。

## D15 · 方案 A 实施记录：phase 编排归位

**裁定点实测**：`mockito-core` 5.18.0 默认启用 inline mock maker，
`BattleActorRuntimeTest:50/73` 已在 `mock(BattleTickDispatcher.class)`（`final` 类）；
本轮用 `spy(new BattleTickDispatcher(7 个 mock system))` 验证
`dispatchAllPhaseTicks` 内部的 7 次 `dispatchXxxTick` 自调用**会被 spy 记录**，
`InOrder` 顺序断言生效，故无需 D14 备选的 `BattlePhaseRecorder` 窄接口。

**改动**：
- `BattleTickDispatcher.dispatchAllPhaseTicks(long nowMillis, long deltaMillis)` 按
  `BattleLifecycleCoordinator:104-110` 的原顺序调用 7 个 dispatch，逐字保留
  `dispatchUnitTick(long, long)` 与 `dispatchEffectTick/dispatchPassiveTick` 的
  `(int) deltaMillis` 转换；`dispatchRushTimingTick` / `dispatchSightTick` 为单参。
- `BattleLifecycleCoordinator` 新增 `BattleTickDispatcher` 注入（由 `BattleAssembler`
  在 :316 构造时直接传，`tickDispatcher` 于 :305 已就绪，无需 @Provides 桥接），
  `updateBattleState` 用一次 `dispatchAllPhaseTicks` 替代 7 行 facade 调用；
  specialized 心跳/超时、`setCurrentBattleTimeMillis`、身份与日志仍走根对象，留子批 B。
- 删除 `BattleSession:674-701` 的 7 个 phase facade（改后零生产调用点），同步
  `BattleTickDispatcher` 类注释（不再声称「子类可经 facade 覆写扩展」）。
- 测试可观测性契约同批迁移：`BattleLifecycleCoordinatorTest` 用 spy + `InOrder`
  验证 7 个 phase 顺序（比原 `RecordingBattleSession` 的 6 项多覆盖 rushTiming），
  并保留 PREPARING / PAUSED 不驱动的断言；`robotPhaseShouldExposeSameTickInputsToUnitPhase`
  改为验证 `dispatchRobotAiTick` 先于 `dispatchUnitTick`（与「同帧输入被看见」等价）。
  `OpeningEconomySyncTest` 两处源码锁改为断言 dispatcher 承载与 coordinator 一次驱动；
  `RobotHighFreqNodesSemanticTest` 的反射 `processUnitTick` 改经
  `BattleSession.tickDispatcher` 字段反射取 dispatcher 后 `dispatchUnitTick`。

本子批**不销基线**（`BattleLifecycleCoordinator` 仍持有 `BattleSession` 用于
specialized 钩子 / 时间 / 身份，J9 基线仍 7 条），按 D14 子批 B / C 继续。

## D16 · 方案 B 实施记录：特化钩子策略化与 coordinator 彻底解耦

按 D14 裁定结果落地：

1. 新增无契约窄接口 `BattleSpecializedLifecycle`（`onSpecializedHeartbeat` /
   `onSpecializedTimeout` / `onBattleFinished`）+ `DefaultSpecializedLifecycle`
   （逐字对应原 `BattleSession:662-672` 的空实现语义）与 `GuideSpecializedLifecycle`
   （承接原 `GuideBattleSession` 的 3 个状态字段及 getter），两者均声明 `InBattleService`
   单一契约。`BattleAssembler` 按 `seed.getBattleType() == SceneBattleType.GUIDE1`
   用三元表达式选实现（不引入 switch，符合 A10），实例进 `attachServices` 供
   `BattleSession.specializedLifecycle()` 只读暴露。
2. `GuideBattleSession` 删除 3 个覆写、3 个字段与 3 个 getter；`BattleSession` 删除
   3 个空钩子实现。引导战特化不再依赖「子类覆写根对象包级方法」这一隐式契约。
3. `BattleLifecycleCoordinator` 删除 `BattleSession` 字段，构造器回到 5 个业务依赖；
   `tickDispatcher` 与 4 个新依赖一并经 `bindDependencies` 后置注入（沿用批 2 模板，
   避免 10 参数构造器）。13 处根对象调用逐一替换：
   `setCurrentBattleTimeMillis(x)` → `runtimeState.setCurrentBattleTimeMillis(Math.max(0L, x))`
   （复刻原根对象语义）；`getCapabilityBundle().getBattleId()` →
   `identityAccess.getBattleId()`（bind 目标 `lookupGateway`，其 `battleId` 来自 seed）；
   `getBattleName()` → `threadContext.getBattleName()`；3 个钩子 → `specializedLifecycle`。
   `updateBattleState` 的 `state.beginTick` → 时间 → 特化心跳/超时 →
   `dispatchAllPhaseTicks` → debug 节流顺序逐字不变。

**销项提前**：coordinator 不再命中 J9，基线条目会报 STALE，故本子批同批销
`BattleLifecycleCoordinator`（7→6），D14 方案 C 的销项动作并入本批；剩余 6 个均为
`@BattleScope @Inject` 的 app/message service，可按 D13 的 provider 桥接模板逐类收口。

**补测试**（用户明确要求）：
- `BattleLifecycleCoordinatorTest.specializedLifecycleShouldBeDrivenThroughBinding`：
  用 `spy(GuideSpecializedLifecycle)` 经 `bindDependencies` 注入，验证
  `processActorTick` 触发心跳/超时钩子、`stopInBattleThread` 触发结束钩子。
- `BattleSessionGuideSpecializationTest.specializedLifecycleShouldBeSelectedByBattleType`：
  经 `BattleSessions.create` / `createGuide` 验证普通战与 GUIDE1 拿到不同具名实现；
  原 `guideLifecycleHooksShouldKeepBattleStateContract` 改为直接驱动 hooks 承载者，
  3 个状态断言与「hook 不引入 guide-only state」断言强度不变。

## D17 · 批 3 子批 4：窄接口桥接前置与 BattlePhaseAppService 样板

剩余 6 个 `@BattleScope @Inject` service 的 `getCapabilityBundle().xxx()` 调用，
实测最终都委托到 3 个无契约窄接口：`BattleCommandAccess`（28 方法，承接
registerUnit / updateHeroPos / sendReconnectWorldSnapshots / unregisterUnit）、
`BattleNotifyGateway`（notifyHeroInfoChanged / notifySkillInfoChanged /
notifyFuryStateChanged）、`BattlePlayerIntentLookup`（getHeroRuntime / getLockedTarget）。
图内另有 `BattleUnitLookup` / `BattlePlayerLookup` / `BattleIdentityAccess` /
`BattleConfigLookup` 等 L0 出口。因此按 D13 的 provider 桥接模板，
`BattleSessionModule` 补 3 个 `@Provides @BattleScope` 从
`session.getCapabilityBundle()` 的对应 getter 取实例；这 3 个句柄在 bundle 构造时
即已注入，装配期无 null 风险，也不构成 Dagger 循环。

`BattlePhaseAppService` 的两处调用分别落到 `getBattleState()` 与
`getCapabilityBundle().sendReconnectWorldSnapshots(uid)`。前者是 `BattleSession`
自有字段 `battleState`（`BattleState` 枚举，由 `startBattle` 与
`EnhancedBattleSessionManager` 写入，读取方还有 `BattlePlayerStateMessageService`），
属于 D7/D10 的「运行时 setter 注入陷阱」。按 D10 模板把状态归位到
`BattleRuntimeState`（Lombok `@Getter/@Setter` 纯 POJO，新增字段不破坏贫血判据），
`BattleSession.getBattleState()/setBattleState()` 改单行委托；后者走
`BattleCommandAccess` 窄接口。service 构造器改为注入
`(BattleService, BattleCommandAccess, BattleRuntimeState)`，Dagger 编译期解析通过。

**实测新冲突**：裁定的第二个样板 `BattleMovementMessageService` 并非最简——
它的 6 处 `session.getMovementAppService().xxx()` 最终要调用
`BattleMovementAppService.handlePlayerMove/moveTo/stopMove`，这 3 个方法签名都带
`BattleSession session` 参数，并继续透传给 `NavigationService.moveToPosition(session,...)`
与 `syncRejectedMoveState(session,...)`；且 `movementAppService` 由
`BattleSessionRuntimeFactory:105` 在 `component.create` 之后运行时 setter 注入，
装配期桥接会拿到 null。要收口必须连带改 `BattleMovementAppService` 及其下游链路的
签名，或让根对象实现窄接口（与既有裁定方向相悖）。故本子批只落地桥接前置与
`BattlePhaseAppService`，把该选择留给用户裁定。

## D18 · 批 3 子批 5：BattleSpecialActionAppService 样板与两次阻塞实测

按用户对 D17 阻塞的裁定，第二个样板改为 `BattleSpecialActionAppService`（16 处调用，
实测无 `BattleSession` 参数透传）。构造器改为 `@Inject` 注入 7 个子域服务 / 窄接口，
16 处逐一映射：

| 原调用 | 注入项 |
|---|---|
| `getPlayerHeroObjGuid` ×2 | `BattlePlayerLookup` |
| `getUnit` ×2 | `BattleUnitLookup` |
| `getUnitConfig` ×4 | `BattleConfigLookup.getUnitConfig()` |
| `unregisterUnit` | `BattleCommandAccess` |
| `notifyHeroInfoChanged` ×2 / `notifyFuryStateChanged` / `notifySkillInfoChanged` | `BattleNotifyGateway`（继承 `BattleOutboundGateway`） |
| `getLockedTarget` | `BattlePlayerIntentLookup` |
| `notifyCurCp` / `notifyService().notifyFuryValueChanged` | `BattleNotifyService` |

7 项全部落在 D13/D17 已就绪的 `@Provides` 桥接或 `BattleContextModule` 的 L0 出口，
Dagger 编译期解析通过。`GoodsAbsorbTest` 的 `battleSession` 是 deep stub mock，
其 `getCapabilityBundle()` 返回的 `BattleCapabilityBundle` mock 本身实现了
`BattleUnitLookup` / `BattleConfigLookup` / `BattleCommandAccess` /
`BattleNotifyGateway` / `BattlePlayerIntentLookup`，故构造 service 时复用同一实例作
5 个窄接口入参，既有 stub 与 verify 继续生效；仅 `BattlePlayerLookup` 需新增
`@Mock` 与 lenient stub，14 处 `getPlayerHeroObjGuid` stub 改 `lenient()` 避免
`UnnecessaryStubbingException`（部分用例只走 `BattleGoodsService` 路径）。

**中途试做 `BattleRecoveryAppService` 的阻塞与回退**：该 service 唯一带根对象的
透传点是 `freeStateSyncBridge.syncFreeState(battleSession, ...)` →
`MoveRejectStateSyncService.sendFreeStateSnapshotNow(session, ...)`，后者深度使用
`session.getCapabilityBundle()` / `getBattleOutboundInternal()`。试图让
`BattleSession implements BattleFreeStateSyncAccess` 显式化时触发 6 个源码锁
（`BattleFacadeBehaviorParityTest` / `BattleContextViewContractTest` /
`ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest`）——项目硬性规定
`BattleSession SHALL NOT implements` 任何窄接口。合规收口须连带改
`MoveRejectStateSyncService` 的签名链路，超出样板范围，故整体回退、不留下绕过门禁的
适配类。同样，D17 记录的 `BattleMovementMessageService` 签名链路阻塞依然成立。

**剩余 4 个 service 的收口难度分类**：`BattleCombatAppService`（29 处，无透传、
可沿用本样板）；`BattlePlayerStateMessageService`（6 处，需迁 2 个根对象方法与
8 处 `var session = battleSession` 局部转发）；`BattleMovementMessageService` 与
`BattleRecoveryAppService` 均需先解开各自的 `BattleSession` 参数链路。

## D19 · 批 3 子批 6：BattleCombatAppService 收口

`BattleCombatAppService` 是剩余 service 里调用最多（29 处）但形态最规整的一个：
无 `BattleSession` 参数透传、无运行时 setter 陷阱、无自有状态。实测 27 处
`getCapabilityBundle()` 的细分是 `getBattleId` ×9（日志）、`getUnit` ×5、
`getSkillManager` ×2、`getPlayerHeroObjGuid` ×2、`getCurrentBattleTimeMillis` ×1，
以及 **6 处把 bundle 实例作为方法实参传递**；另有 2 处 `battleSession.getLockedTarget(userId)`。

关键实证：这 6 处实参的目标方法签名本来就收窄接口——
`TargetSelectionService.resolveAttackTargetObjGuid(BattlePlayerIntentLookup,
BattleUnitSpaceLookup, BattleIdentityAccess, GameUnit, long)` 与
`HeroAutoAttackService.processAutoAttack(BattleUnitLookup, BattleConfigLookup, ...)`。
`BattleCapabilityBundle` 自身 implements 上述全部窄接口，因此原代码是「同一实例满足
多个窄接口参数位」。若拆成多个注入项，反而要新增 `BattleUnitSpaceLookup` 桥接并
承担实例不一致风险；直接注入 `BattleCapabilityBundle`（D13 的
`provideCapabilityBundle` 已就绪，且 `BattleGoodsService` 已有注入 bundle 的先例）
是语义最稳、改动最小的方案：bundle 是 16 个窄接口的聚合，本身声明 `InBattleService`，
属合法同层依赖。

2 处 `getLockedTarget` 改走 `bundle.getLockedTarget`，其委托到
`BattlePlayerIntentLookupImpl.getLockedTarget`——该实现在子批 7（D11）已逐字复刻
根对象的 `heroAiQueryService.resolveHeroUnit` 与 `locked > 0 ? locked : null` 口径，
故等价。`BattleCombatAppServiceTargetingTest` 用真实 `ImmediateBattleSession`，
构造点改传 `session.getCapabilityBundle()` 后，所有基于真实 bundle 的 stub/verify
继续生效，全量测试一次通过。

**剩余 3 个 service**（D18 分类）：`BattlePlayerStateMessageService`（6 处，需迁
2 个根对象方法与 8 处 `var session = battleSession` 局部转发）；
`BattleMovementMessageService` 与 `BattleRecoveryAppService` 需先解开各自的
`BattleSession` 参数链路（D17 / D18 已记录阻塞）。

## D20 · 批 3 子批 7：BattlePlayerStateMessageService 收口

`BattlePlayerStateMessageService` 是 D18 分类里"需迁 2 个根对象方法与 8 处局部转发"
的一个：实测 10 处 `var session = battleSession` 局部守卫中，7 处形态完全一致
（取字段后仅判 null 即 return，注入项由编译期图保证非 null，语义等价于放行），
另 3 处分别带 warn 日志 / `return 0` / 嵌套 if，逐一按等价语义删除；
真正的根对象调用只有 6 处：`reportAltarStrawSolder`、`handleGuideStepComp`、
`getCapabilityBundle().getPlayerHeroObjGuid` / `getUnit`、`getBattleState()`、
`getCapabilityBundle().sendReconnectWorldSnapshots`。

按 D13 的 provider 桥接模板与 D19 的 bundle 聚合先例，构造器改为 `@Inject` 注入
`(BattleService, BattleCapabilityBundle, BattleRuntimeState, BattleSpawnSystem,
BattleGuideEventService)`：后 4 项全部是同层 `InBattleService` / 图内 L0 纯 POJO，
`BattleSessionModule` 新增 `provideSpawnSystem` / `provideGuideEventService`
两个 `@Provides @BattleScope` 桥接（分别取 `session.getSpawnSystem()` 与新增的
`getGuideEventService()` 只读 accessor），与 `attachServices` 同一实例、不构成循环。
`getBattleState` 与 `sendReconnectWorldSnapshots` 沿用 D17 的 `BattleRuntimeState`
归位与 `BattleCommandAccess` 等价入口（bundle 已发布同名委托），
`resolveHeroCamp` 的两处查询走 bundle 的 `getPlayerHeroObjGuid` / `getUnit`。

**2 个根对象方法的迁移**：`BattleSession.reportAltarStrawSolder` 的
`playerGuid <= 0 || altarId <= 0 || monsterTypeId <= 0` 校验与委托语义
`BattleSpawnSystem` 自身已逐字具备，service 直接调注入的 `spawnSystem` 即可；
`BattleSession.handleGuideStepComp` 的 guide 特化门禁（`getBattleInfo()` 判
`battleType == GUIDE1`、`supportsGuideBattleSpecialization()`、拒绝时 warn
`battleId/playerId/battleType/guideSpecialized`）复刻到 service 入口层，再委托
`BattleGuideEventService.handleGuideStepComp`。根对象两个方法保留为兼容历史单测
的 façade（`AltarBornSoldierSpawnTest` / `BattleSessionGuideSpecializationTest`
直接调用），但已无生产调用点；SHALL NOT 让根对象 implements 任何窄接口（D18 结论）。

3 个定向测试同批改：`AltarTest` / `GuideStepTest` / `PhaseBridgeTest` 构造点改新签名，
verify 由根对象改到 `spawnSystem` / `guideEventService` / `capabilityBundle`，
`GuideStepTest` 补 `getBattleInfo` / `getBattleType` / `supports...` 三个 stub
以通过复刻的特化门禁，`PhaseBridgeTest` 的 `getBattleState` stub 改到 `runtimeState`、
`sendReconnectWorldSnapshots` verify 改到 bundle。全量 1366 例一次通过，
J9 基线再销 1 条（3→2）。

**剩余 2 个 service**（D17 / D18 已记录阻塞）：`BattleMovementMessageService` 与
`BattleRecoveryAppService` 均需先解开各自的 `BattleSession` 参数链路。

## D21 · 批 3 子批 8：按 D17 解开移动参数链路并收口 BattleMovementMessageService

D17 记录的阻塞不是单一 service 的注入问题，而是四层 `BattleSession` 参数透传：
`BattleMovementMessageService` → `BattleMovementAppService.handlePlayerMove/moveTo/stopMove`
→ `NavigationService.moveToPosition(session,...)` 与
`MoveRejectStateSyncService.syncRejectedMoveStateIfNeeded/sendFreeStateSnapshotNow(session,...)`，
另有 `BattleSessionRuntimeFactory:105` 在 `component.create` 之后运行时 setter 装配
`movementAppService`，使装配期 `@Provides` 桥接必然拿到 null。按用户裁定走「连带改签名」，
不采用「让根对象实现窄接口」（D18 已实证触发 6 个源码锁）。

**能力来源实证**：`BattleCapabilityBundle` 已发布 `getNavMap()`（672）、`getAllUnits()`（609）、
`getSightSystem()`（862）、`getBattleId()`（757）、`getBattleOutboundInternal()`（1104），
恰好覆盖两个下游服务经 `session.getCapabilityBundle()` / `session.getNavMap()` /
`session.getBattleOutboundInternal()` 取的全部能力。因此把根对象参数整体替换为
**构造期注入 bundle**：`NavigationService` / `MoveRejectStateSyncService` 各加一个
`BattleCapabilityBundle` 字段，方法签名删 `BattleSession`，原 `session == null` 兜底改写为
`capabilityBundle == null` 兜底，业务分支与日志字段逐字保留；`BattleMovementAppService`
10 个方法（含 4 个 `runXxx` 与 3 个私有同步方法）全部删 `BattleSession` 参数。

**连带解开 `FreeStateSyncBridge`**：`syncFreeState(BattleSession, ...)` 是 D18 记录的
`BattleRecoveryAppService` 阻塞链，其实现只经 `session.getMoveRejectStateSyncService()`
调 `sendFreeStateSnapshotNow`。改为 `FreeStateSyncBridgeImpl` 构造注入
`MoveRejectStateSyncService`、接口方法删根对象参数；`BattleRecoveryMessageService`
改 `@Inject` 注入该服务后构造具名桥接（替代每次 `new FreeStateSyncBridgeImpl()`），
`BattleRecoveryAppService.runBuyRebornHero` 调用点同步。本子批不销
`BattleRecoveryAppService` 基线（它还有 6 处其它根对象调用），但阻塞已解除。

**装配上提消除时序陷阱**：`BattleSessionModule` 新增 3 个 `@Provides @BattleScope`
（`MoveRejectStateSyncService` / `NavigationService` / `BattleMovementAppService`），
后者在装配期构造并 `session.setMovementAppService(...)`；`BattleSessionRuntimeFactory`
删除 102-110 行的运行时 new 与 setter 装配。玩家战绩查询入口仍由工厂在
`setPlayerBattleStatsProvider` 时注入，故 `BattleMovementAppService` 新增
`setPlayerBattleStatsProvider` bind，由 `BattleSession.setPlayerBattleStatsProvider`
与既有 3 个同款转发并列转发，保住 `markUserActive` 的运行时 provider 语义。
三个 provider 都只依赖 `BattleSession` / `BattleCapabilityBundle` / 进程级
`EnhancedBattleSessionManager`（`ProcessSingletonModule` 的 `@Singleton` 绑定），
Dagger 编译期校验通过、无环。

**service 收口**：`BattleMovementMessageService` 删 `battleSession` 字段，
`@Inject` 注入 `(BattleMovementAppService, BattleService)`；`resolveBattleSession`
改为 `isUserInBattle`（只判 `getUserBattle` 有效性，注入项由图保证非 null），
3 个入口方法的空会话兜底与委托语义逐字等价。J9 基线再销 1 条（2→1）。
4 个定向测试（MoveGateTest / NavigationServiceTest / BattleMovementAppServiceTest /
RebornTest）同批改构造点、stub 与 verify；`MoveGateTest` 的 setUp 重排为先构造
app service 再构造 handler，删 `getMovementAppService()` stub。
全量 1366 例一次通过（除一处 `moveToPosition` verify 签名漏改的编译错误外）。

## D22 · 批 3 子批 9：BattleRecoveryAppService 收口与基线清零

D21 已解开 `FreeStateSyncBridge` 的 `BattleSession` 参数链路，本子批处理该 service
剩余的根对象 accessor 转发。实测 11 处调用分两类：7 处
`getCapabilityBundle().xxx()`（`getPlayerHeroObjGuid` / `getHeroRuntime` / `getUnit` /
`updateHeroPos` ×2 / `notifyHeroInfoChanged` ×2）与 4 处 `notifyService().xxx()`
（`notifyHeroReborn` ×2 / `notifyHeroRebornTimes` / `notifyBuyRebornSuccess`）。
两者都是 D13 已就绪的 `@Provides @BattleScope` 桥接（`provideCapabilityBundle` /
`provideNotifyService`），且 `BattleCapabilityBundle` 与 `BattleNotifyService` 均声明
`InBattleService`，属合法同层依赖；按 D19 的 bundle 聚合先例直接注入这两项，
不拆成 8 个窄接口、不新增桥接。

构造器改为 `@Inject (BattleNotifyService, BattleCapabilityBundle)`，11 处调用逐字
替换为注入项；`BattleAssembler` 原在构造早期（212 行）`new BattleRecoveryAppService(session)`，
彼时 `notifyService` 尚未构造，故把该装配移到 `notifyService` 之后的
`lifecycleAccess.bindDependencies` 前，改传同实例 `(notifyService, bundle)`，
`BattleLifecycleAccessImpl` 的 `autoRebornHero` 承载者语义不变。
`RebornTest` 构造点改传 `(notifyService, battleSession.getCapabilityBundle())`，
其既有 `verify(battleSession.getCapabilityBundle())` 与 `verify(notifyService)`
恰好指向这两个注入实例，stub / verify 零改动。

`layer_hygiene_j9_allowlist.txt` 最后 1 条销项，基线由 16 条清零（1→0），
全库 J9 判据下 `scanned=1286 violations=0`、无 `ALLOWLISTED` 条目。
批 4 待办：删除基线读取与销项分支，把 J9 转为 J8 同形态的纯全量硬门禁，
同步 `--self-test` 与源码锁，最后同步主 spec 并归档 change。

## D23 · 批 4：J9 转纯全量硬门禁、同步主规约与归档

子批 9 把 J9 基线销至 0 后，按 J8 的既有形态收口门禁：`check_layer_hygiene.py` 删除
`J9_ALLOWLIST_NAME` 常量、`load_j9_allowlist()` 与 `evaluate` 的 `j9_allowlist` /
`j9_field_counts` 参数，`soft` 集合由 `{"J5", "J9"}` 收回 `{"J5"}`，删除 J9 的
`ALLOWLISTED` 放行分支与 J9 `STALE` 销项分支，`main()` 不再读基线、不再统计
`BattleSession` 字段数。`layer_hygiene_j9_allowlist.txt` 删除。至此
J1~J4 / J6 / J7 / J8 / J9 全为纯全量硬门禁，仅 J5 保留只减不增的存量基线
（存量已清零、仅剩格式说明）。

`--self-test` CASE 15 由「基线只减不增 / STALE」改为「纯全量硬门禁无基线」：
删 `J9_ALLOWLISTED_GREEN` / `J9_FIELD_COUNT_GROWTH_TRUE_RED` / `J9_STALE_TRUE_RED`，
补 `J9_PURE_GATE_TRUE_RED`（即使 J5 基线登记也不放行 J9）、
`J9_NO_BASELINE_GATE_GREEN` / `J9_EVALUATE_HAS_NO_J9_BASELINE_PARAM` /
`J9_GATE_HAS_NO_BASELINE_LOAD`（锁定 evaluate 签名与 globals 无基线读取），
`J9_HARD_COMBO_TRUE_RED` 去掉基线参数；十五组四十六断言。
`LayerHygieneContractTest` S7 删 `J9_ALLOWLIST` 常量与基线文件存在 / 条目数断言，
改断言 4 个新真红、`load_j9_allowlist` 不出现、基线文件不存在；
`LayerHygieneJ6J7Test` G1S2 的 `soft` 源码锁同步为 `{"J5"}`。
执行点口径（规则文档 4.1.2 / `openspec/config.yaml` / `change-review.js` /
`architecture-reviewer` / `java-implementer` / 架构原则检查项 19）统一改为
「J9 纯全量硬门禁，无基线文件、无基线读取、无销项分支」；历史 tasks 验证证据
与 delta spec 按「只增不改留档」冻结不改。

主 spec `openspec/specs/layer-hygiene/spec.md` 追加 J9 requirement
（首行含 SHALL）与 S1 / 纯全量硬门禁无豁免 / 注入点缺失三个 Scenario，
Purpose 补「战斗内子域对根对象反向依赖」口径；`openspec validate --specs`
183 passed、`--changes` 1 passed 后用 `openspec archive --skip-specs --yes`
归档（主 spec 已手工同步，跳过 CLI 的确定性 delta 合并）。

**归档说明**：本 change 为纯重构 / 门禁工程化，**无 C++ 语义变更，
不同步对应服务器知识库**（`.codebuddy/rules/移植文档沉淀规则.md` 第 4 节）。

## Architecture Principles Compliance

| 检查项 | 结论 |
|---|---|
| 1 SRP | 触及：门禁脚本仍只做架构卫生扫描，J9 是同一职责下的新判据，未把业务逻辑塞进脚本之外的新主体。 |
| 2 OCP | 满足：以新增 J9 判据 / 基线 / 真红扩展门禁，未修改 J1~J8 的既有判定语义。 |
| 3 LSP | 不适用：本轮无继承体系变更。 |
| 4 DIP | 触及（正是本 change 的目标）：J9 要求子域依赖编译期图里的子域服务 / 只读窄接口，而非根对象具体类型；本轮只落门禁，代码收口留后续批次。 |
| 5 ISP | 不适用：未新增接口；后续批次复用既有 `BattleUnitLookup` / `BattlePlayerLookup` 等窄接口。 |
| 6 LoD | 触及：J9 直接禁止「经根对象 accessor 再取子服务」的跨层链式访问。 |
| 7 CARP | 不适用：无继承 / 组合关系调整。 |
| 8 A1 | 满足：`BattleSession` 本轮零改动，不新增业务实现或门禁模板。 |
| 9 A2 | 满足：无 Spring 容器注解、无 `getInstance()`、无手写单例；`config.yaml` 注入不引入运行时容器。 |
| 10 A3 | 不适用：无异步 / 虚拟线程代码。 |
| 11 A4 | 不适用：不触碰服务发现。 |
| 12 A5 | 不适用：不触碰消息路由。 |
| 13 A6 | 不适用：无 C++ 语义变更，不移植任何逻辑。 |
| 14 A7 | 不适用：不触碰 ID 生成。 |
| 15 A8 | 不适用：不触碰线格式。 |
| 16 A9 | 满足：只写 `java_last-war`，`cpp_lastwar` / `unity_lastwar` 只读参考。 |
| 17 A10（形态） | 满足：本轮只改 1 个 Java 测试类（`LayerHygieneContractTest` 加一个 `@Test` 方法），无嵌套类型 / 匿名类 / lambda / 方法引用 / switch；Python 脚本按跨平台约定实现。 |
| 18 A10（结构变更） | 满足：本轮零 Java 生产源码改动；新增测试方法属 `src/test`，不进线上 JVM。 |
| 19 A10 / 4.1.2 | 触及：新增 J9 判据、基线、真红、源码锁与检查项 19 描述；J8 无基线形态保持不变（`LayerHygieneContractTest` 的 J8 源码锁仍绿）。 |
| 20 规模规范 | 满足：改动文件均远低于 2000 / 200 有效行；`check_java_size.py --all` 由 `check_all.py` 第 12 步验证。 |

新增类落点：本轮无新增 Java 类；新增的 `scripts/ci/layer_hygiene_j9_allowlist.txt` 是 CI 基线，
按 `scripts/ci/` 既有门禁基线惯例与 `layer_hygiene_allowlist.txt` 同目录存放。

## 验证口径

`python scripts/ci/check_all.py`（13 步，含第 11 步 J9 与 `--self-test`）、
`mvnw.cmd -pl common -Dtest=LayerHygieneContractTest test`、
`openspec validate --changes` / `--specs`，以及 `python scripts/ci/check_layer_hygiene.py --self-test`
的真红复核（临时删掉 `violations[rel].add("J9")` 后 S7 与 J9 具名真红 SHALL FAIL，恢复后 GREEN）。

# Tasks

> 本 change 保持 ACTIVE，按阶段分批本地 commit（不 push）。阶段 A 未完成前 SHALL NOT
> 开始阶段 B（design D4 硬顺序）。每批独立跑定向回归与全套 `python scripts/ci/check_all.py`。
> 第 1 章为本轮已完成的**实测调研**，不含代码改动；第 2 章起为待实施任务。

## 1. 实测与产物（本轮已完成，非代码改动）

- [x] 1.1 实测 `BattleSession` 规模：3047 行 / 2015 有效行 / 69 字段 / 326 方法 /
      14 个窄接口 / 236 个未标 `@Override` 的 facade 方法，落 design D1
- [x] 1.2 实测依赖结构：30 个 service 构造器以窄接口为参数、7 个运行时动态对象依赖
      `BattleContextView`、45 个 `@Override` 全部薄转发到 service，落 design D1 / D2
- [x] 1.3 实测调用点：`BattleSession` 具体类型 102 文件 / 259 处（54 import + 205 真实使用），
      17 个窄接口约 590 处引用，落 design D1
- [x] 1.4 复核 `2026-11-05-refactor-battle-object-graph-composition` 的消环结论与
      `BattleContextView.java:11-15` 的聚合契约形态，落 design Context / D3
- [x] 1.5 新建 change 产物 `.openspec.yaml` / proposal.md / design.md / tasks.md /
      specs/battle-context-implementation-segregation/spec.md
- [x] 1.6 同步把「单类 2000 / 单方法 200 有效行」规模规范接入五处强制执行点
      （`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表、
      `openspec/architecture-principles.md` 检查项 20、`.codebuddy/rules/Java源文件规模规范.md`）

## 2. 阶段 A：先解环并建立 L0 能力底座

> 本阶段 SHALL NOT 修改 `BattleSession` 的任何方法体。目标只有一个：编译期图为 DAG。
> 第一批（本轮）已完成 `BattleUnitLookup` 这一组的入图与编译期零环验证；
> 其余 12 个窄接口与 30 个 service 按批次继续，见 design D7。

- [x] 2.0 **前置实证订正**：实测 `BattleComponent` 只暴露 `BattleSession` /
      `BattleMessageRouter`，`BattleAssembler` 手工 new 36 个 service，14 个窄接口在
      `battle/di/` 零绑定 → 原 D2 的「Dagger 编译期报环」前提是错的（service 不在图里）。
      结论落 design D7，据此把阶段 A 改为「先让环的两端真实入图」。
- [x] 2.1 **第一批 L0 入图**：解开 `BattleIdSupplier → BattleSession`（改依赖 `BattleSeed`）；
      新建 `battle/di/BattleContextModule.java`，`@Provides` 提供 `BattleEffectFactory` /
      `BattleSkillFactory` / `UnitRegistry`，并把 `BattleUnitLookup` 绑定到 `UnitRegistry`
      （14 个窄接口里仅 2 个有现成权威实现者）；`BattleComponent` 增加该 module 与
      `BattleUnitLookup unitLookup()` 出口；`BattleSessionModule.provideBattleSession` 显式
      接收 `UnitRegistry` 并传给 `BattleAssembler`，运行时不再自行 new。全程未改 `BattleSession` 方法体。
- [x] 2.1a **第二批入图**：`BattlePlayerRuntimeService`（30 个 service 之一）由图提供；
      `BattlePlayerLookup` 绑定到 `service.getPlayerRegistry()`（同时保证与运行时同一实例）；
      `BattleComponent` 增加 `playerLookup()` 出口；`BattleSessionModule.provideBattleSession`
      显式接收该 service 并传给 `BattleAssembler`。0 环编译通过；真红：给
      `providePlayerRuntimeService` 加 `BattleSession session` 参数，编译以
      `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession →
      BattlePlayerRuntimeService → BattleSession` 失败（exit=1），恢复后通过。
      `BattleContextGraphAcyclicTest` 扩展第二批断言（provider 无反向依赖、
      service 跨场隔离、窄接口绑定与运行时同一 PlayerRegistry）。
- [x] 2.1b **第三批入图**：`BattleConfigLookup` 绑定到新建的 L0 承载者
      `BattleConfigLookupImpl`（Lombok `@Getter`、零手写方法、`implements InBattleService`），
      只依赖 10 个已在图里的进程级配置管理器，无运行态分裂；`BattleComponent` 增加
      `configLookup()` 出口；`BattleSessionModule.provideBattleSession` 的 10 个配置参数
      收敛为 `BattleConfigLookup` 一个窄接口，`BattleAssembler` 从该接口取配置。
      0 环编译通过；真红：给 `provideConfigLookup` 加 `BattleSession session` 参数，编译以
      `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession →
      BattleConfigLookup → BattleSession` 失败（exit=1），恢复后通过。
      `BattleContextGraphAcyclicTest` 扩展第三批断言（provider 无反向依赖、
      只依赖进程级配置、根对象经窄接口拿到配置）。
- [x] 2.1c **第四批：抽取运行态共享容器并验证等价性**：新建
      `battle/model/BattleRuntimeState.java`（`implements InBattlePojo`、Lombok
      `@Getter` / `@Setter`、零手写方法），承接 `BattleSession` 的 `battleInfo` / `mapId` /
      `creationTime` / `currentBattleTimeMillis` 四个运行态字段；
      `BattleContextModule.provideRuntimeState()` 以 `@BattleScope` 提供，
      `BattleComponent` 增加 `runtimeState()` 出口，`BattleSessionModule.provideBattleSession`
      显式接收并传入 `BattleAssembler`（`forStandalone` 传 `new BattleRuntimeState()`，
      构造器在首次 `attachServices` 前赋值）。`BattleSession` 删除四个字段、改持
      `runtimeState`，全部 getter/setter 单行委托，`setCurrentBattleTimeMillis` 保留
      `Math.max(0L, ...)` 归一化、双创建时间 getter 仍返回同一值。
      新增 `BattleRuntimeStateEquivalenceTest.java`（5 用例：默认值、setter 往返、
      负数归一化、跨场隔离、源码锁），`BattleContextGraphAcyclicTest` 扩展第四批
      provider 无反向依赖断言。0 环编译通过；真红：给 `provideRuntimeState` 加
      `BattleSession session` 参数，编译以 `[Dagger/DependencyCycle]
      Found a dependency cycle` 失败（exit=1），恢复后通过。
      定向回归 8 suites / 31 用例全绿（0 failure / 0 error）。
      至此 `BattleIdentityAccess` 等依赖运行态字段的接口，「先抽共享状态容器」前置条件解除。
- [x] 2.1d **第五批：BattleIdentityAccess 与 BattleRuntimeContext 入图**：新建
      `battle/world/BattleIdentityAccessImpl.java`（实现 `BattleIdentityAccess` 与
      `InBattleService`），9 个方法委托 `BattleRuntimeState`（4 个）与
      `BattleRuntimeContext`（5 个）；`BattleRuntimeContext` 由图提供并补
      `implements InBattleDao`（满足第 4 步 DI 契约覆盖率），`BattleAssembler`
      不再自行 new。`BattleContextModule` 新增 `provideRuntimeContext(BattleSeed)` /
      `provideIdentityAccess(BattleRuntimeContext, BattleRuntimeState)`；
      `BattleComponent` 新增 `runtimeContext()` / `identityAccess()` 出口；
      `BattleSessionModule.provideBattleSession` 显式接收 `BattleRuntimeContext`
      并传入 `BattleAssembler`，`forStandalone` 传独立实例。
      阶段 A 不动 `BattleSession` 的 9 个方法体，根对象与 L0 持有同一份运行态、
      ID 序列与随机源，SHALL NOT 出现两份状态。
      新增 `BattleIdentityAccessGraphTest`（4 用例：写入互见、ID 序列共用、
      跨场隔离、源码锁），`BattleContextGraphAcyclicTest` 扩展两个 provider 断言；
      `BattleSessions` 新增 `createComponent(...)` 供测试同时取根对象与 L0 出口。
      0 环编译通过；真红：给 `provideRuntimeContext` 加 `BattleSession session`
      参数，编译以 `[Dagger/DependencyCycle] Found a dependency cycle` 失败（exit=1），
      恢复后通过。定向回归 11 suites / 46 用例全绿（0 failure / 0 error）。
- [x] 2.1e **第六批：BattleRobotSkillMemoryAccess 入图与 RobotSkillMemory 由图提供**：
      新建 `battle/world/BattleRobotSkillMemoryAccessImpl.java`（实现
      `BattleRobotSkillMemoryAccess` 与 `InBattleService`），唯一方法返回 per-battle
      的 `RobotSkillMemory`。把 `BattleSession` 上 `new RobotSkillMemory()` 字段初始化器
      改为由图注入：`BattleContextModule` 新增 `provideRobotSkillMemory()` /
      `provideRobotSkillMemoryAccess(RobotSkillMemory)`，`BattleComponent` 新增
      `robotSkillMemoryAccess()` 出口，`BattleSessionModule.provideBattleSession`
      显式接收并传入 `BattleAssembler`，`attachServices` 赋给根对象字段，
      `robotSkillMemoryStore()` 方法体逐字不变。根对象与 L0 持有同一容器，
      SHALL NOT 出现两份技能态。
      新增 `BattleRobotSkillMemoryAccessGraphTest`（3 用例：同一容器 / 同一 Memory
      实例 / clear 互见、跨场隔离、源码锁），`BattleContextGraphAcyclicTest`
      扩展两个 provider 断言。0 环编译通过；真红：给 `provideRobotSkillMemory`
      加 `BattleSession session` 参数，编译以 `[Dagger/DependencyCycle]
      Found a dependency cycle` 失败（exit=1），恢复后通过。
      定向回归 16 suites / 106 用例全绿（含 4 个机器人技能态测试共 57 用例）。
- [x] 2.2 **阶段 A 收尾实证（本轮）**：全库实测剩余 9 个窄接口的方法集合与
      `BattleSession` 实现体，确认其全部依赖 L1 service、线程门禁模板、根对象私有
      方法或 guide 继承链，纯「入图不动方法体」的空间已耗尽 → 逐批推进 SHALL 转入
      阶段 B（搬实现）。逐接口依赖面落 design D8；用户已确认「转阶段 B」。
      阶段 A 至此收尾：五组窄接口 + 三份共享 L0 底座入图，六批各自独立 commit、
      各自的 0 环编译与真红、定向回归与全套 12 步门禁均通过。
- [x] 2.3 **验收（对应 spec scenario「直接搬实现会产生环」）**：新增
      `scene-server/src/test/.../battle/di/BattleContextGraphAcyclicTest.java`，
      测试方法名带 `directMoveCreatesCycle` 场景引用；断言图可构建、L0 provider 不含
      `BattleSession` 与任何战斗级 service。真红实测：临时给
      `BattleContextModule.provideUnitRegistry` 加 `BattleSession session` 参数，
      `mvn -pl scene-server -am clean compile -DskipTests` 以
      `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession → provideUnitRegistry →
      UnitRegistry → provideBattleSession → BattleSession` 失败（exit=1）；恢复后编译通过。
- [x] 2.4 **验收（对应 spec scenario「聚合契约不构成第二个环源」）**：
      `BattleContextGraphAcyclicTest.aggregateContextNoCycleKeepsL0Isolated` 断言 L0 底座
      同场复用同一 `@BattleScope` 实例、跨场互不共享；既有 `BattleConcurrentLifecycleTest`
      的 4 并发 / 8 场隔离断言保持通过。
- [x] 2.5 验证：前置 JDK21，`mvn -pl scene-server -am clean compile -DskipTests` 成功
      （0 环证据；真红注入前 / 恢复后各一次），定向回归见第 7 章；
      命令 / 退出码 / 用例数 / 被测 commit hash 在归档时补齐。
- [x] 2.6 **阶段 A 收尾验收（本轮）**：全量 `mvn test`（8 模块 / 用例数见归档记录）
      + 全套 `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`
      + `openspec validate --changes` 通过；确认六批改动整体无回归。
      **全量测试暴露并修复一处第四批遗漏**：`BattleCombatAppServiceTargetingTest`
      仍用 `ReflectionTestUtils.setField(session, "currentBattleTimeMillis", ...)`，
      而第四批已把该字段移到 `BattleRuntimeState` → 反射找不到字段、9 个用例 error。
      改为经 `getField(session, "runtimeState", BattleRuntimeState.class)` 取共享容器
      再调容器 public setter，语义与抽取前一致；全库复扫确认无其它遗留反射点。
      教训：运行态字段抽取 SHALL 全库 grep 反射字段名，SHALL NOT 只 grep 生产调用点；
      每批定向回归之外，归档前 SHALL 跑全量 `mvn test`（见 7.2）。

## 3. 阶段 B：按能力域分批搬实现

> 每批只迁 1-2 个窄接口，`BattleSession` 对应方法改为单行委托；禁止一次性全量迁移。
> 阶段 B 的承载者由 `BattleAssembler` 装配（持有 L1 service，不入 Dagger 图），
> 验证三件套见 design D8：编译期 0 环 + 真红证明门禁未失效 + 行为等价性测试。

- [x] 3.1 **第 1 批（`BattleMessageGateway`，本轮完成）**：新建
      `battle/world/BattleMessageGatewayImpl.java`（实现 `BattleMessageGateway` 与
      `InBattleController`），把 4 参 `submitMessage` 与 `processBattleMessage` 的
      实现体从 `BattleSession` 迁入；承载者由 `BattleAssembler` 装配，持有
      `BattleActorRuntime` / `BattleMessageRouter`（运行时 setter 注入）/
      `BattlePlayerMembershipService`（诊断日志）/ `battleId`（日志）。
      **实证订正 3 处**（落 design D9）：① 3 参 `submitMessage` SHALL 保持自调用
      `return submitMessage(..., null)`，否则绕过测试子类覆写的动态分派（首版定向
      回归报 11 处失败）；② `BattleMessageRouter` 是 `InBattleController`，承载者
      SHALL 声明 `InBattleController` 而非 `InBattleService`；③ `BattleActorRuntime
      .isInBattleThread()` 放宽为 public 供跨包承载者调用。
      `BattleSession` 删除 `battleMessageRouter` 字段，4 参入口与路由实现体改为单行
      委托，`processBattleMessage` 保留为兼容桥接壳（`BattleMessageConsumer` 依赖）。
      新增 `BattleMessageGatewayParityTest`（6 用例：3/4 参委托、同步路由、异步入队、
      router 空值丢弃、异常兜底、源码锁）。0 环编译通过；真红给 `provideRuntimeState`
      注入 `BattleSession` 报 `[Dagger/DependencyCycle]`（证明门禁未失效）；
      定向 110 用例、全量 1627 用例全绿；`BattleSession` 降到 1990 有效行。
- [x] 3.2 **出站 / 通知类（本轮一次做完，见 design D11）**：
      开工前实测复核订正 D10 的 3.2a / 3.2b 拆分（归属漏洞 + 出站引用来源 +
      继承接口无法按委托目标拆批），用户选择「一次做完整个 3.2」。新建
      `battle/world/BattleNotifyGatewayImpl.java`（`implements BattleNotifyGateway,
      InBattleController`），一次实现全部 38 个签名；`BattleSession` 34 个方法
      改单行委托，2 个出站 getter 保留返回根对象字段（60+ 处测试经 setter 注入），
      2 处自调用重载保持自调用，出站字段与 setter 一律保留。
      承载者由 `BattleAssembler` 装配（委托到 `sightSystem` / `notifyService` /
      2 个 snapshot system / `unitEventBridgeService`），SHALL NOT 入编译期图。
      新增 `BattleNotifyGatewayParityTest`（10 用例含源码锁）；按 D9 三件套验证
      （编译期 0 环 + 真红 `[Dagger/DependencyCycle]` + 行为等价性 + 全量 `mvn test`）。
- [x] 3.3 **余下窄接口（3.3a~3.3e 已完成，见 design D13/D14/D15/D16）**：
      - [x] 3.3a `BattleMovementAccess`（12 方法，纯委托 `movementService`，最小最干净）；
      - [x] 3.3b `BattleCombatAccess`（43 方法，纯委托 `combatService`）；
      - [x] 3.3c `BattleUnitBehaviorAccess`（39 方法，纯委托 `behaviorService`）；
      - [x] 3.3d 阶段 A 已入图且无 setter 的 4 个接口收敛（本轮完成，见 design D14；18 方法，委托到已有
            L0 承载者）；`BattleConfigLookup` 的 10 个 getter SHALL 保留根对象字段
            （8 个 config setter 在测试里注入，改委托会破坏等价性）；
      - [x] 3.3e 带 `gateHelper` / 测试子类覆写 / `GuideBattleSession` 覆写的 5 个接口
            （space / intent / effectChain / guide / lifecycle）：**已完成，见 design D15/D16**。
            51 个方法里 18 个纯委托可迁方法一次迁出（`getFinishRules()` 因 `setFinishRules`
            运行时注入陷阱从 19 订正剔除，见 D16），其余 33 个受规则级硬约束 SHALL 保留在根对象
            （11 个线程门禁按 `BattleSession拆分开发规则.md` 第 5 节由 facade 收口、
            12 个覆写按 LSP / 阶段 D 继承链保留、9 个传 this / 调根对象私有 / 写字段 /
            静态常量、1 个 `getFinishRules()`）；5 个接口都含保留方法，故承载者 SHALL NOT
            整体 implements，只做部分能力委托类（`BattlePartialCapabilityGatewayImpl`）。
            新增 `BattlePartialCapabilityGatewayParityTest`（8 用例），并演进 3.3 源码锁。
      三个纯委托 service 域实测 `impure=0`、零门禁、零覆写；每批沿用 D9 三件套
      并跑全量 `mvn test`，独立 commit。
- [x] 3.4 **验收（对应 spec scenario「拆分前后行为等价」）**：新增
      `scene-server/src/test/.../battle/manager/BattleFacadeBehaviorParityTest.java`，
      测试方法名或注释 SHALL 带 `facadeBehaviorParity` 场景引用；逐批断言迁移前后方法签名、
      返回值、异常路径与广播时机不变，且 `BattleSession` 对应方法体只剩委托。
      **本轮完成，见 design D17**：8 用例覆盖四类不变量（14 直接接口 + 13 聚合父接口
      集合、17 接口 213 方法签名、167 处纯转发委托、门禁与委托互斥、端到端返回值 /
      参数 / 异常路径 / 双 system 广播顺序、5 承载者装配完整性与跨场隔离）；
      仅新增 `src/test` 验收测试，未触及生产代码。
- [x] 3.5 **验收（对应 spec scenario「线程门禁不扩散」）**：新增
      `scene-server/src/test/.../battle/util/BattleThreadGateNoDuplicationTest.java`，
      测试方法名或注释 SHALL 带 `threadGateNotDuplicated` 场景引用；断言 L0 承载者不含
      `shouldEnqueueToBattleThread()` / `submitCommand(...)` 样板；
      真红验证方式：临时在 L0 里复制一段门禁模板，该测试 SHALL FAIL。
      **本轮完成，见 design D18**：6 用例覆盖 11 个 L0 载体 + `battle/world/` 全目录零门禁
      模板（13 关键字）、不持有线程上下文 / 不构造命令、helper 与根对象门禁仍集中
      （对称断言防假绿）、28 处 `guardVoid` 仍由 facade 独占；真红以类内注释注入门禁模板
      验证测试 SHALL FAIL，恢复后绿。仅新增 `src/test`，未触及生产代码。
- [x] 3.6 每批验证：前置 JDK21，
      `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,BattleFacadeBehaviorParityTest" test`，
      `python scripts/ci/check_thread_ownership_no_lock.py`（第 3 步）、
      `python scripts/ci/check_hotswap_shape.py --all`（第 5 步）。
      各批已随 commit 执行（见 design D20~D36）；最终全量复核见 7.1~7.4。

## 4. 阶段 C：收窄聚合契约与运行时对象

- [x] 4.0 **前置结构批次（D19 订正 4；4.0a~4.0g 已全部完成，见 design D20~D26）**：确认阶段 C
      终态为「路径 A 分别注入」或「路径 B 无状态门面」，据此先解决聚合引用单一来源
      （`BattleUnitFactory` / `SkillEffectFactory` / `SightContext` 注入点，或
      `BattleContextViewFacade` + 3.4 / 2.x 源码锁演进）。未完成前 4.1a~4.1c 均有硬阻断：
      C1 被 `SightSystem` 三字段赋值反制，C2 被 `FlyEffect` 子类 4 字段复用 `resolveBattleSession()`
      反制。本轮用户确认的 C2 已按实证暂停，SHALL NOT 强行扩大范围实施。
      **订正（D28/D36）**：C2 已于 4.1a' 按分别注入完成（非永久暂停），4.0 前置到此收口。
      - [x] 4.0a **第一子批（本轮完成，见 design D20）**：`SightContext` 按能力域收窄为
            4 个窄接口字段、删 `getSession()`、2 个 sight object 改用窄接口 getter、
            4 处测试构造点适配；新增 `SightContextNarrowingTest`（5 用例）与源码锁真红；
            编译期 0 环 / 定向回归 / 全量 `mvn test` / `check_all.py` / openspec validate 通过。
            注意：`SightSystem` 构造参数仍为 `BattleContextView`，4.0 未整体完成。
      - [x] 4.0b **第二子批（本轮完成，见 design D21）**：`SightSystem` 构造参数从
            `BattleContextView` 拆为 5 个窄接口 + 原有 2 参（共 7 参），
            `BattleAssembler` 分别注入、21 处测试构造点适配；演进
            `SightContextNarrowingTest` 并新增 `SightSystemConstructorNarrowingTest`
            （4 用例）与源码锁真红；编译期 0 环 / 定向 15 类 101 用例 /
            全量 `mvn test` / `check_all.py` / openspec validate 通过。
            注意：`BattleAssembler` 仍有 4 个能力域参数传 `session`，4.0 未整体完成。
      - [x] 4.0c **第三子批（本轮完成，见 design D22）**：`BattleAssembler` 对
            `SightSystem` 的 `BattleIdentityAccess` / `BattlePlayerLookup` 两参从 `session`
            换成独立承载者 `lookupGateway`（行为等价经 `BattleSession` 单行委托实证）；
            演进 `SightSystemConstructorNarrowingTest` 第 4 用例并新增第 5 用例；
            源码锁真红、编译期 0 环 / 定向 / 全量 / `check_all.py` / openspec validate 通过。
            注意：`outbound`（`notifyGateway` 有环）与 `effectChain`（无承载者）仍传
            `session`，4.0 未整体完成。
      - [x] 4.0d **方案已确认：A 剩余能力门面（见 design D23 / D24）**：全库实测 14 个接口的
            方法数 / 实现者矩阵、装配顺序环、5 个「零实现者」接口的 51 方法（= 3.3e 的
            18 可迁 + 33 硬约束保留）、3.4 / 2.x 源码锁与规模 / 热更 / 编译期图约束；
            产出 A 剩余能力门面 / B 全量聚合门面 / C 分组承载者改 service 签名 /
            D 仅解顺序环 四方案对比，用户经 AskUserQuestion 确认推荐方案 A。
      - [x] 4.0e **批 1（本轮完成，见 design D24）**：新建 `BattleResidualCapabilityFacade`
            （implements 7 个零实现者 / 顺序受限接口 + `InBattleController`，99 个单行委托方法）；
            字段静态类型按 `BattleLayerContractTest` 判据收窄为 `BattleContextView`（构造器仍接收
            `BattleSession`，运行时同一根对象）；编译期 0 环 / 全量 `mvn test` /
            `check_all.py` 12 步 / openspec validate 通过。本批门面尚无调用点，属批 2 接线前中间态。
      - [x] 4.0f **批 2（本轮完成，见 design D25）**：`BattleAssembler` 25 行构造调用 /
            61 个 `session` 实参按参数静态类型分流：35 处改传 `residualFacade`、
            14 处改传 `lookupGateway`、12 处保留（8 处 `BattleConfigLookup` 因全库 55 处 config
            setter 注入陷阱硬保留、4 处具体类型）；新增门面字段与 :163 前创建，4 行超长按
            逗号后断行折行。同步演进 `SightSystemConstructorNarrowingTest` 第 4 用例（源码锁 MUST
            与改参同批，否则验证即红）。`session` 65 → 17 处，D23「约 5 处」目标按实证订正。
            编译期 0 环 / 全量 `mvn test` / `check_all.py` 12 步 / openspec validate 通过。
      - [x] 4.0g **批 3（本轮完成，见 design D26）**：新建 `BattleResidualFacadeDelegationOnlyTest`
            （6 用例，锁定 99 方法单行委托 / 1 个不可变契约视图字段 / 零门禁与热更形态 /
            不入编译期图 / 装配器接线形态）；源码锁真红（注入额外字段与非委托语句 →
            2 用例 FAIL，恢复后绿）；修正门面类 Javadoc 按规则 29 同步字段类型。
            定向 5 类 64 用例 / 全量 `mvn test` / `check_all.py` 12 步 / openspec validate 通过。
            订正：`RuntimeObjectContextNarrowingTest`（4.3 完整 7 对象断言）依赖 4.1a~4.1c
            未完成、本批不做，tasks 4.3 / 4.4 保持未勾选；`SightSystemConstructorNarrowingTest`
            已在批 2 同步演进（源码锁 MUST 与改参同批）。
            单位链（4.1c / 路径 B）与 4.2 聚合契约退化另开批次。
- [x] 4.1 按 D19 / D27 子批收窄运行时对象与消费端的 `BattleContextView` 静态类型
      （D27 订正：4.0 后由 7 对象 + 5 消费端收敛为 **6 对象 + 4 消费端**；
      `SightContext` / `SightSystem` 已由 4.0 收窄；4.3 断言按订正后清单）。
      **收口（D36）**：4.1.0 / 4.1a / 4.1a' / 4.1c.1~4.1c.5 全部完成，
      6 个运行时对象零聚合契约声明，typed getter 层为唯一动态上下文入口：
      - [x] 4.1.0 **开工前全库实测（本轮完成，见 design D27）**：重扫 17 个生产文件的
            `BattleContextView` 静态类型残留，按 6 组归类；订正 C2 硬阻断仍成立且
            `BattleResidualCapabilityFacade` 不能替代；定位装配器 `:191` 为唯一聚合注入入口；
            实证 `GameUnitUtils` 3 处 fallback 与 `BattleUnitFactory` 注入非对称；登记
            spec 4.2 / 4.4 口径冲突。本轮仅文档、不改 Java 代码。
      - [x] 4.1a **C2 分别注入已完成（见 design D28）**：`SkillEffect.boundSession` →
            `effectChain`（`BattleEffectChainAccess`）、`bindBattleSession` →
            `bindBattleContext`（5 个窄接口参数）、`resolveBattleSession` →
            `resolveEffectChain`（回退 `GameUnitUtils.getSession(caster)` 逐字保留），
            4 处局部变量类型收窄；`FlyEffect` 覆写绑定方法一次接收 4 个窄接口字段，
            删 `onBegin` / `onUpdate` / `triggerHit` 的 9 处 `resolveBattleSession()` 赋值与兜底；
            `BattleSession:2562` 与 `FlyEffectTest.RecordingSession` 2 处改 5 参绑定。
            **实证订正**：`BattleEffectFactory` 有 13 处无参创建点（含
            `BattleContextModule:59` 的 Dagger `@Provides @BattleScope`、`forStandalone`），
            改工厂构造签名会撞编译期图 ⇒ 该路径作废，工厂链 / `BattleAssembler` /
            `BattleEffectManager` / 13 处 `new FlyEffect(...)` 测试构造点全部零改动。
            新增 `SkillEffectChainNarrowingTest`（7 用例源码锁 + 注释注入真红
            `Failures: 1` / 恢复无残留）。编译期 0 环、定向 8 类 55 用例、全量 `mvn test`、
            `check_all.py` 12 步、openspec validate 均通过。
      - [x] 4.1b **C1 已由 4.0 完成（见 D20/D21/D22/D25）**：`SightSystem` 构造参数拆为
            7 窄接口、`SightContext` 改 4 窄接口字段并删 `getSession()`、`sight/object/` 全目录
            `getSession()` 生产零残留、`BattleAssembler` 按能力域注入；本轮实证复核通过。
            尾项「`BattleUnitFactory` 分别注入」实属单位链，归并到 4.1c。
      - [ ] 4.1c **C3（最后做）**：`BattleAssembler:191 new BattleUnitFactory(session)` 是
            聚合引用进入运行时对象图的唯一入口；收窄 `BattleUnitFactory` →
            `BattleNpc`/`NPC`/`Hero`/`GameUnit` 双构造器链 → `GameUnitUtils.getSession()` 与
            3 个 `getXxxAccess` fallback → `BattleUnitCombatService` / `BattleUnitMovementService` /
            `RobotBtUtil` 消费端。SHALL 保持 `session != null ? session : new XxxService()` 的
            null 兜底（依赖 `BattleContextView extends` 3 个 access 父接口）、`createHero` 走 null
            变体而 `createNpc` 注入的非对称行为（D27 订正 6/7）；不改 `GameUnitUtils.getSession()`
            的对外语义（D4）；同步 `mock(BattleContextView.class)` 2 个测试文件。
      - [x] 4.1c.0 **开工前全库实测（本轮完成，见 design D29）**：实测 `BattleContextView`
            实为 13 直接父接口 + 3 间接父契约 = 16 接口 / 213 方法；`GameUnit` 自身只调
            `BattleEffectChainAccess.getEffectFactory()`（D19 表格误归 `BattleConfigLookup`），
            但 `GameUnitUtils.getSession()` 是 60+ 消费方的单一反查入口且绝大多数已赋给窄
            接口变量；构造链约 180 处测试构造点带 session（157 处 9 参 `new Hero(` + 20 处
            10 参 `new NPC(`）；3 处 `getXxxAccess` fallback 依赖聚合契约的 3 个 access
            父接口。⇒ D19 / D27 的「按对象逐个收窄」在 `getSession()` 单点返回上不成立，
            产出 A 真分别注入 / B 小聚合替代 / C 仅收窄消费端 / D 门面补全 四方案对比，
            终态待用户确认后开工。本轮仅文档、不改 Java 代码。
      - [x] 4.1c.1 **方案 A 分批计划 + A-1 第一子批（本轮完成，见 design D30）**：用户经
            AskUserQuestion 确认「A 完整方案（拆多批）」。D30 把方案 A 拆为 A-0 规划 /
            A-1 消费端单能力域收窄 / A-2 `GameUnitUtils` typed getter 层与跨能力域拆分 /
            A-3 60+ 消费点改名与拆 `RobotBtUtil.sessionOf` / A-4 `GameUnit` 字段拆分与
            构造链 / A-5 源码锁演进与 4.3 完整验收。**A-1 已实施**：3 消费端 12 处单能力域
            声明收窄（`BattleNotifyGateway` / `BattleEffectChainAccess` /
            `BattleUnitSpaceLookup` / `BattleUnitLookup`），保留 4 处跨能力域声明与
            `RobotBtUtil.sessionOf` 入口到 A-2 / A-3；`GameUnit` / `GameUnitUtils` /
            `BattleAssembler` / 工厂链零改动。新增 `ConsumerSiteNarrowingTest`（6 用例
            源码锁 + 真红）。编译期 0 环、定向 13 类 93 用例、全量 `mvn test`、
            `check_all.py` 12 步、openspec validate 均通过。
      - [x] 4.1c.2 **A-2 已完成（见 design D31）**：全库实测
            `getSession(unit)` / `sessionOf(unit)` 赋值目标 95 处、去重 11 个窄接口；
            `GameUnitUtils` 新增 11 个具名 typed getter（纯
            `return unit.getBattleSession();` 向上转型），3 个 `getXxxAccess`
            fallback 局部变量类型收窄为各自返回窄接口、`session != null ? session :
            new XxxService()` 逐字保持（D4）；COMBAT 1 处 + MOVE 3 处跨能力域声明
            拆成 `BattleUnitLookup` + `BattleIdentityAccess` / `BattleEffectChainAccess`
            两个窄接口变量；改完 COMBAT / MOVE 两文件零 `BattleContextView`。
            演进 `ConsumerSiteNarrowingTest`（8 用例，源码锁与改参同批）+ 真红。
            编译期 0 环、定向 13 类 95 用例、全量 `mvn test`、`check_all.py`
            12 步、openspec validate 均通过。11 个 getter 已就位，A-3 不再需要新建。
      - [x] 4.1c.3 **A-3 已完成（见 design D33）**：按 D32 订正后的完整范围一次做完。
            脚本按赋值目标类型 / 字段声明 / 链式方法 / 被调方法签名 / 返回类型逐处
            推断，144 处自动替换 + 3 处 special + 0 unresolved；**65 文件**的
            147 处 `getSession` / `sessionOf` 调用全部改为 `GameUnitUtils.getXxx(...)`，
            全库生产代码零残留；删 `RobotBtUtil.sessionOf` 定义与 `BattleContextView`
            import，24 个 robot 文件补 `GameUnitUtils` import；
            `RobotHeroBehaviorTreeUtils` 的 `var session` 拆为 `BattleIdentityAccess`
            + `BattleConfigLookup` 两个窄接口变量。
            **判空订正**：11 个 typed getter 补 `unit == null ? null : ...`，
            `getSession` 保持原样（D4）。            同批演进 `ConsumerSiteNarrowingTest`
            （8 用例，用例 3 改为全库零调用扫描 + 判空计数）与
            `SkillEffectChainNarrowingTest`（4 处 `getSession` 断言改 `getEffectChain`）。
            编译期 0 环、定向 22 类 208 用例、全量 `mvn test`、`check_all.py`
            12 步、openspec validate 均通过。A-4 时 `getSession` 已零调用点。
      - [x] 4.1c.3.0 **开工前全库实测（本轮完成，见 design D32）**：实测调用面为
            **147 处 / 65 文件**（D29/D30 的「60+」估计偏低），`ai/robot` 40 /
            `skill` 9 / `effect` 6 / 其余 10；形态为赋值型 104、字段/变量重新赋值 20、
            `nowMillis` 参数 8、判空 5、链式 4、参数传递 3、`return` 2、定义 1。
            **新增消费面**：`effect/` 5 个 `SkillEffect` 子类、`passive/`、`skill/`
            （共 20 文件）此前未纳入范围，4.1a' 未覆盖；**判空订正**：
            `sessionOf` 对 `unit == null` 返回 null，typed getter 会 NPE，
            推荐给 11 个 getter 补判空；43 处非赋值型需逐处判定，SHALL NOT 整库 sed。
            产出 A-3a / A-3b / A-3c 分批建议，范围待用户确认。本轮仅文档、不改 Java。
      - [x] 4.1c.4 **A-4 已完成（方案 Z，见 design D35）**：用户经 AskUserQuestion
            确认「按能力域收窄类型」而非彻底拆 14 字段。新建
            `BattleUnitContext`（14 窄接口 / 0 方法），`BattleContextView` 父接口
            13→2（`BattleUnitContext` + `BattleGuideAccess`，213 方法逐字不变）；
            5 个运行时对象的字段/参数/import/Javadoc 共 14 处 `BattleContextView`
            → `BattleUnitContext`；`GameUnitUtils` 删 `getSession()` 与 import，
            11 个 typed getter 与 3 个 fallback 零改动；`BattleAssembler:191` /
            测试构造点 / 测试 mock 注入**零改动**（`BattleSession` 与
            `mock(BattleContextView.class)` 均 IS-A `BattleUnitContext`）。
            **实证订正**：A-3 零残留断言只扫生产侧，测试侧还有 3 处
            `GameUnitUtils.getSession(...)` 由本批改 `getUnitLookup` 收口。
            演进 `BattleFacadeBehaviorParityTest`（VIEW_PARENTS 13→2、
            接口总数 17→18、DECLARED_METHOD_COUNTS 加 `BattleUnitContext:0`）、
            `BattleLayerContractTest`（方法清单 getSession→getUnitLookup）、
            `ConsumerSiteNarrowingTest`（getSession 已删除、GameUnit 字段断言）；
            `BattleContextViewContractTest` / `SkillEffectChainNarrowingTest` 零改动。
            编译期 0 环（含 test-compile）、定向 12 类 112 用例、真红、
            全量 `mvn test`、`check_all.py` 12 步、openspec validate 均通过。
      - [x] 4.1c.4.0 **开工前全库实测（本轮完成，见 design D34）**：实测
            `getBattleSession()` 是 Lombok 生成，删除会牵动生产 16 处 +
            测试 18 个文件（多为 `when(unit.getBattleSession()).thenReturn(...)`）；
            构造链 5 个文件全声明 `BattleContextView`；改 `BattleContextView`
            父接口集合会撞 `BattleFacadeBehaviorParityTest.VIEW_PARENTS` 与
            `BattleContextViewContractTest` 两处源码锁。产出 Y 彻底拆 14 字段
            （~200 处测试改动）/ Z 按能力域收窄类型（新建 `BattleUnitContext`、
            测试零改动、父接口 13→2 但 213 方法不变）/ W 混合 三方案对比，
            终态待用户确认。本轮仅文档、不改 Java 代码。
      - [x] 4.1c.5 **A-5（本轮完成，见 design D36）**：六处源码锁终态复核全部到位
            （4 处已随 A-1~A-4 演进、2 处零改动）；`RuntimeObjectContextNarrowingTest`
            已于 A-4 交付（4.3 完整 6 对象断言）；按 D27 订正 8 重定 4.2 / 4.4 口径，
            4.4 验收归并到 D26 已有 `BattleResidualFacadeDelegationOnlyTest`。
            本轮 Java 源码零改动，仅 design / tasks 口径收口。
- [x] 4.2 **C4 口径已按 D27 订正 8 重定（本轮完成，见 design D36）**：
      A-4 方案 Z 已把 `BattleContextView` 重组为纯继承组合接口
      （`BattleUnitContext` + `BattleGuideAccess`，自身 0 方法 / 零运行态字段），
      「退化为无运行态字段、无委托体的聚合视图」实质达成；SHALL NOT 删除
      （会撞 3.4 / 2.x 源码锁与门面字段类型）。唯一实现者仍是根对象 `BattleSession`；
      真正满足「零运行态字段 + 99 单行委托 + 不被反向依赖」的是
      `BattleResidualCapabilityFacade`（刻意不 implements 聚合契约，避免第二个实现者）。
- [x] 4.3 **验收已完成（见 design D35）**：新增
      `scene-server/src/test/.../battle/world/RuntimeObjectContextNarrowingTest.java`
      （6 用例，方法名带 `runtimeObjectNarrowed`）：① 6 个运行时对象
      （`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SkillEffect`）
      零 `BattleContextView` 声明；② `BattleUnitContext` 14 父接口 / 0 方法；
      ③ `BattleContextView` 2 父接口；④ 向上转型合法性；⑤ 根对象 14 直接
      接口集合对称断言；⑥ `getSession` 已删除、11 个 typed getter 与 3 个
      fallback 完好。真红以注释注入验证 SHALL FAIL，恢复无残留。
      `SightContextNarrowingTest` / `SkillEffectChainNarrowingTest` 为部分交付，
      本测试补齐 6 对象完整验收。
- [x] 4.4 **验收已按 D27 订正 8 归并（本轮完成，见 design D36）**：
      spec scenario「聚合契约退化为纯委托门面」的验收归并到 D26 已有的
      `scene-server/src/test/.../battle/world/BattleResidualFacadeDelegationOnlyTest.java`
      （6 用例，方法名前缀 `contextViewDelegationOnly`），SHALL NOT 新建同义 `ContextViewDelegationOnlyTest`；
      断言门面零运行态字段（1 个 private final 契约视图字段）、99 方法体仅单行委托、
      不入编译期图且无反向依赖（DAG）；「无运行时对象依赖聚合契约」由 4.3 的
      `RuntimeObjectContextNarrowingTest` 承担。

## 5. 阶段 D：`GuideBattleSession` 继承链

- [x] 5.1 `battle/manager/GuideBattleSession.java`：逐批复核全部 override，确保父类方法
      改为委托后子类语义不漂移；`supportsGuideBattleSpecialization()` /
      `enableGuideBattleEventRule()` 行为不变（本轮完成，见 design D37；4 个 override
      语义未漂移，无需改 Java 代码）
- [x] 5.2 `battle/di/BattleSessionModule.java`：确认 GUIDE1 分支的 `attachServices()` 与
      guide rule 重触发时序不因 L0 装配顺序改变（本轮完成，见 design D37；
      构造器 standalone 装配保证 `partialGateway` 非空，重复启用规则幂等）
- [x] 5.3 验证：`mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,AltarBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,BattleFacadeBehaviorParityTest" test`
      （本轮完成，见 design D37：原命令缺 `-am`，实测用
      `mvn -pl scene-server -am "-Dtest=..." -Dsurefire.failIfNoSpecifiedTests=false test`；
      定向 7 类 25 用例全绿）

## 6. 阶段 E：facade 收敛与规模销项

- [x] 6.1 `battle/manager/BattleSession.java`：核对删除全部已迁出的实现体后，只剩线程边界、
      系统装配、phase 编排 facade 与对外 API facade（A1）；
      用 `python scripts/ci/check_java_size.py --all` 复核有效行数
      （本轮完成，见 design D38：「已迁出」限定本 change 的 167 处上下文委托，
      已由 `BattleFacadeBehaviorParityTest` 锁定纯转发；规模门禁 violations=0 stale=0；
      不依赖聚合契约的历史业务方法不在本 change 范围，不顺手迁出）
- [x] 6.2 **提前达成（本轮）**：阶段 B 第一批迁出 33 行实现体后，`BattleSession`
      实测 1990 有效行（< 2000），`JavaSizeContractTest` 以 `STALE` 强制销项 →
      已删除 `java_size_allowlist.txt` 的 `class:` 条目，基线从 3 条降到 2 条；
      `check_java_size.py --all` 复核 `violations=0 stale=0`。
      SHALL NOT 通过加新条目放行其它违规（剩余 2 条仍是存量方法违规）。
      注意：6.1「全部实现体迁出后只剩 facade」仍未完成，规模达标不等于阶段 E 完成。
- [x] 6.3 复核 17 个窄接口的方法集合逐字未变（调用方零改动承诺，design Non-Goal）
      （本轮完成，见 design D38：`BattleContextViewContractTest` 锁 213 方法签名、
      `BattleFacadeBehaviorParityTest` 锁 14 直接接口 + 2 聚合父接口）

## 7. 验证与归档

- [x] 7.1 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`，
      每批命令均前置 JDK21 覆盖
- [x] 7.2 全量 `mvn test`（与定向回归同一 commit），记录退出码与各模块用例数
      （本轮完成：退出码 0 / BUILD SUCCESS；common 152、scene-server 1267、
      gate-server 20、login-server 15、central-server 211、balance-server 13、
      robot-client 18、all-in-one 16，合计 1712 用例，0 Failure / 0 Error）
- [x] 7.3 `python scripts/ci/check_all.py` 全套 12 步 `ALL CHECKS PASSED`
      （含第 3 步线程归属、第 5 步热更形态、第 11 步四层卫生、第 12 步规模门禁）
- [x] 7.4 `openspec validate --changes` 通过（1 passed, 0 failed）
- [x] 7.5 归档前确认：本 change 为 Java 侧 facade/上下文解耦重构，
      **不涉及 C++ 语义变更**，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，在归档说明中明确注明
- [x] 7.6 `openspec archive` 并同步 delta spec 到 `openspec/specs/`；每个本地 commit 注明
      「留在本地，未推送」（本轮完成：归档为 2026-11-29-decouple-battle-context-implementations，
      新 spec `openspec/specs/battle-context-implementation-segregation/spec.md` +3 added；
      本 change 全部本地 commit 均注明「留在本地，未推送」）

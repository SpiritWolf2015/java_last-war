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

- [ ] 2.1 `battle/world/`：按 design D3 的 L0 / L1 / L2 分层，逐个新建能力承载者
      （每个独立 `.java`、恰好一个顶层类型、按职责声明恰好一个 `InBattle*` 契约），
      每个类只依赖叶子对象（`UnitRegistry` / `PlayerRegistry` / `BattleRuntimeContext` /
      各 `*ConfigManager` / `BattleOutbound` / `BattleUnicastOutbound` / `BattleThreadContext`），
      SHALL NOT 依赖任何 `battle/system/*Service`、`*TickSystem`、`*AppService`、工厂或其它底座
- [ ] 2.2 `battle/di/`：在 `BattleSessionModule` / 新增 `*Module` 中把 14 个窄接口绑定到
      对应 L0 承载者，`BattleAssembler.attachServices()` 在构造顺序里先建 L0 再建 L1；
      `@BattleScope` 保证同场复用、跨场隔离；不改 `BattleSeed` 与 `BattleComponent` 暴露面
- [ ] 2.3 **验收（对应 spec scenario「直接搬实现会产生环」）**：新增
      `scene-server/src/test/.../battle/di/BattleContextGraphAcyclicTest.java`，
      测试方法名或注释 SHALL 带 `directMoveCreatesCycle` 场景引用；断言编译期图构建成功且
      L0 承载者的依赖边不指向任何以窄接口为构造参数的 service。
      真红验证方式：临时把任一 L0 方法体改为转发 `BattleUnitCombatService`（即 design D2 环 A 形态），
      `mvn -pl scene-server -am clean compile -DskipTests` SHALL 以 `[Dagger/DependencyCycle]` 失败；
      恢复后编译通过。不能复现该失败则本任务不得勾选
- [ ] 2.4 **验收（对应 spec scenario「聚合契约不构成第二个环源」）**：扩展
      `BattleConcurrentLifecycleTest`，测试方法名或注释 SHALL 带 `aggregateContextNoCycle` 场景引用；
      在 4 并发 / 8 场断言里补 L0 承载者跨场互不共享、同场复用同一 `@BattleScope` 实例
- [ ] 2.5 验证：前置 JDK21，`mvn -pl scene-server -am clean compile -DskipTests` 成功（0 环证据）、
      `mvn -pl scene-server "-Dtest=BattleDiSmokeTest,BattleConcurrentLifecycleTest" test`；
      逐条记录命令 / 退出码 / 用例数 / 被测 commit hash

## 3. 阶段 B：按能力域分批搬实现

> 每批只迁 1-2 个窄接口，`BattleSession` 对应方法改为单行委托；禁止一次性全量迁移。

- [ ] 3.1 第 1 批（配置 / 身份 / 单位表类窄接口）：把 `BattleConfigLookup` /
      `BattleIdentityAccess` / `BattleUnitLookup` / `BattlePlayerLookup` 的实现体迁到 L0，
      `BattleSession` 只留参数校验 + 线程门禁 + 单行委托（A1）
- [ ] 3.2 第 2 批（出站 / 通知类）：`BattleOutboundGateway` / `BattleNotifyGateway` /
      `BattleMessageGateway`，同步复核 `BattleNotifyService` / `SightNotifyService` 的构造依赖
- [ ] 3.3 第 3 批（空间 / 效果链 / 生命周期 / 引导 / 机器人技能态 / 战斗 / 移动 / 行为）：
      余下窄接口按 design D1 的能力域顺序分批迁移，每批独立 commit
- [ ] 3.4 **验收（对应 spec scenario「拆分前后行为等价」）**：新增
      `scene-server/src/test/.../battle/manager/BattleFacadeBehaviorParityTest.java`，
      测试方法名或注释 SHALL 带 `facadeBehaviorParity` 场景引用；逐批断言迁移前后方法签名、
      返回值、异常路径与广播时机不变，且 `BattleSession` 对应方法体只剩委托
- [ ] 3.5 **验收（对应 spec scenario「线程门禁不扩散」）**：新增
      `scene-server/src/test/.../battle/util/BattleThreadGateNoDuplicationTest.java`，
      测试方法名或注释 SHALL 带 `threadGateNotDuplicated` 场景引用；断言 L0 承载者不含
      `shouldEnqueueToBattleThread()` / `submitCommand(...)` 样板；
      真红验证方式：临时在 L0 里复制一段门禁模板，该测试 SHALL FAIL
- [ ] 3.6 每批验证：前置 JDK21，
      `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,BattleFacadeBehaviorParityTest" test`，
      `python scripts/ci/check_thread_ownership_no_lock.py`（第 3 步）、
      `python scripts/ci/check_hotswap_shape.py --all`（第 5 步）

## 4. 阶段 C：收窄聚合契约与运行时对象

- [ ] 4.1 `gameobject/unit/`、`gameobject/factory/`、`sight/`：把 7 个运行时动态对象的
      字段 / 构造参数从 `BattleContextView` 收窄为其实际用到的 1-2 个窄接口，
      `BattleUnitFactory` 分别注入；不改 `GameUnit.getSession()` 的对外语义
- [ ] 4.2 `battle/world/BattleContextView.java`：若仍需要一次性取得全部能力的调用方，
      把聚合契约退化为无运行态字段、只做单行委托的门面，且 L0 实现者 SHALL NOT 反向依赖它；
      否则删除该聚合契约并清理残留引用
- [ ] 4.3 **验收（对应 spec scenario「运行时对象按能力收窄」）**：新增
      `scene-server/src/test/.../battle/world/RuntimeObjectContextNarrowingTest.java`，
      测试方法名或注释 SHALL 带 `runtimeObjectNarrowed` 场景引用；断言 7 个运行时对象
      SHALL NOT 声明 `BattleContextView` 类型字段 / 参数
- [ ] 4.4 **验收（对应 spec scenario「聚合契约退化为纯委托门面」）**：新增
      `scene-server/src/test/.../battle/world/ContextViewDelegationOnlyTest.java`，
      测试方法名或注释 SHALL 带 `contextViewDelegationOnly` 场景引用；断言聚合门面零运行态字段、
      方法体仅单行委托、编译期图仍为 DAG

## 5. 阶段 D：`GuideBattleSession` 继承链

- [ ] 5.1 `battle/manager/GuideBattleSession.java`：逐批复核全部 override，确保父类方法
      改为委托后子类语义不漂移；`supportsGuideBattleSpecialization()` /
      `enableGuideBattleEventRule()` 行为不变
- [ ] 5.2 `battle/di/BattleSessionModule.java`：确认 GUIDE1 分支的 `attachServices()` 与
      guide rule 重触发时序不因 L0 装配顺序改变
- [ ] 5.3 验证：`mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,AltarBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,BattleFacadeBehaviorParityTest" test`

## 6. 阶段 E：facade 收敛与规模销项

- [ ] 6.1 `battle/manager/BattleSession.java`：核对删除全部已迁出的实现体后，只剩线程边界、
      系统装配、phase 编排 facade 与对外 API facade（A1）；
      用 `python scripts/ci/check_java_size.py --all` 复核有效行数
- [ ] 6.2 `scripts/ci/java_size_allowlist.txt`：若 `BattleSession` 已降到 2000 有效行以内，
      删除对应 `class:` 条目（由门禁 `STALE` 强制销项），SHALL NOT 通过加新条目放行其它违规
- [ ] 6.3 复核 17 个窄接口的方法集合逐字未变（调用方零改动承诺，design Non-Goal）

## 7. 验证与归档

- [ ] 7.1 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`，
      每批命令均前置 JDK21 覆盖
- [ ] 7.2 全量 `mvn test`（与定向回归同一 commit），记录退出码与各模块用例数
- [ ] 7.3 `python scripts/ci/check_all.py` 全套 12 步 `ALL CHECKS PASSED`
      （含第 3 步线程归属、第 5 步热更形态、第 11 步四层卫生、第 12 步规模门禁）
- [ ] 7.4 `openspec validate --changes` 通过
- [ ] 7.5 归档前确认：不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，在归档说明中明确注明
- [ ] 7.6 `openspec archive` 并同步 delta spec 到 `openspec/specs/`；每个本地 commit 注明
      「留在本地，未推送」

# 补 battle-hero-variety 的接入点回归测试

## Context

`battle-hero-variety` 的业务价值发生在 `BattleService` 的接入点：

- `BattleService.java:817-818`：`heroTypeAssigner != null` 时调用 `assign(...)`，seed 取
  `session != null ? session.getRandomSeed() : battleId`
- `BattleService.java:840`：`resolveAssignedHeroTypeId` 用分配结果替换原 `? : 10001` 兜底
- `BattleService.java:867`：`setObjTypeId(heroTypeId)` 落到 `GOAppear.AppearInfo`

但 `scene-server/src/test` 下唯一提到 `HeroTypeAssigner` 的只有 `BattleHeroTypeAssignerTest`
（分配器自身单测）。`BattleServiceHeroAppearNotifyTest` 直接 `new BattleService()`，
`heroTypeAssigner` 字段保持 null，因此**整条接入链路的覆盖为 0**。

风险不在“覆盖率为 0”，而在“看起来已覆盖”：分配器单测全绿、CI 全绿，但真正对外可见的行为
（6 个英雄互不相同）从未被断言。接入点回归（注入失败 / seed 传错 / OB 下标错位）不会让测试变红。

## Goals / Non-Goals

**Goals：**

- 在 `heroTypeAssigner` 非 null 的前提下跑通 bootstrap，断言 6 个 `obj_type_id` 两两不同
- 锁住三条接入点语义：assigner 缺失时的静默降级、session 为 null 时的 seed 取值、OB 位不占座位

**Non-Goals：**

- 不改生产代码（本次只新增测试）
- 不改分配器自身的分配规则（已在 `BattleHeroTypeAssignerTest` 覆盖）
- 不引入 Spring 测试上下文（代价高，见下）

## Decisions

### 决策 1：直接 `new BattleService()` + 反射注入字段，复用 `BattleServiceHeroAppearNotifyTest` 的装配方式

备选方案是把 `heroTypeAssigner` 提升为构造器参数，或起 Spring 上下文做集成测试。

选反射装配的理由：

- 与同包既有的 `BattleServiceHeroAppearNotifyTest` 完全一致，不引入第二套装配范式
- Spring 上下文会连带拉起 Nacos / Netty（`NacosAwareConnector` 在 discovery 关闭时直接抛
  `IllegalStateException`），代价远高于收益
- 改构造器参数是**生产代码改动**，与本 change“只补测试”的定位冲突

代价是私有字段名变更时测试会红——这恰好是我们想要的效果：接入点被破坏时立刻可见。

### 决策 2：注入**真实的** `BattleHeroTypeAssigner`，只替换英雄池

用替身 `UnitConfigManager`（沿用 `BattleHeroTypeAssignerTest.StubUnitConfigManager` 的写法，
只覆写 `getRobotChooseHeroList()`）构造真实 assigner。

理由：本 change 要验的是“接入点有没有把分配结果落到 GOAppear”。若 assigner 也 mock 成
`thenReturn(new int[]{...})`，测的只是“数组有没有被读出来”，seed / OB 下标 / 池区间这些
真实语义就全被跳过了。真实 assigner + 替身池，才能覆盖“接入链路整体”。

### 决策 3：seed 断言用「记录型 assigner 子类」而不是验 GOAppear 的间接结果

`bootstrap_sessionNull_usesBattleIdAsSeed` 要断言的是**传给 assign 的 seed**，而不是分配结果。
让一个 `BattleHeroTypeAssigner` 子类覆写 `assign(seed, users)` 记录入参后 `super.assign(...)`，
即可直接断言 `capturedSeed == battleId`，同时不破坏后续真实分配。

### 决策 4：断言 GOAppear 而不是日志

bootstrap 整体包在 `try/catch` 里（`BattleService.java:955`，异常只 `log.error` 不抛出），
所以“没抛异常”不能证明成功。所有用例都断言 `GOAppear` 的条数与 `obj_type_id`，
把“静默失败”变成可见的红。

## Risks / Trade-offs

- **[反射装配较脆]** → 字段名变了测试会红，这正是接入点回归要的信号；红的时候同步改字段名即可，
  不需要改断言逻辑
- **[bootstrap 吞异常会掩盖失败]** → 每条用例都从 `gateServerManager.sendToGateServer` 捕获真实
  `GOAppear` 并断言条数，避免“没断言到东西也算过”
- **[与父 change `battle-hero-variety` 的 delta spec 同目录]** → 两条 requirement 名称不同，
  archive 时合并进同一 capability 不冲突

## Open Questions

无。

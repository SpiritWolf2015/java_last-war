## Why

`battle-hero-variety` 的核心业务价值——**6 个座位的 heroTypeId 互不相同并落到出场**——
发生在 `BattleService` 的接入点（`BattleService.java:817-818` 取分配结果、`:840` 替换原 10001 兜底、
`:867 setObjTypeId` 落到 GOAppear），但**没有任何测试在 `heroTypeAssigner` 非 null 的前提下跑过 bootstrap**。

实测确认：`scene-server/src/test` 下提到 `HeroTypeAssigner` 的文件只有 1 个
（`BattleHeroTypeAssignerTest.java`，即分配器自身的单测）。接入链路覆盖为 0。

更危险的是它会给出**已覆盖的错觉**：分配器单测全绿、CI 全绿，但"6 个英雄互不相同"这个
真正对外可见的行为从没被断言过。一旦接入点回归（例如 assigner 注入失败、seed 传错、
OB 位下标错位），测试不会红。

（来源：WF-3 评审确认的唯一 high 级 finding，已过对抗验证。）

## What Changes

- 新增 `BattleServiceHeroVarietyBootstrapTest`（放 `battle/service`），复用
  `BattleServiceHeroAppearNotifyTest` 的反射装配方式，把 `heroTypeAssigner` 注入后再跑 bootstrap
- 覆盖四条语义：
  1. `bootstrap_withAssigner_goAppearObjTypeIdsAreDistinct`：6 个 `AppearInfo.obj_type_id` 两两不同且在池区间内
  2. `bootstrap_assignerAbsent_keepsLegacyFallback10001`：字段为 null 时仍全部 10001
     （锁住 `@Autowired(required=false)` 的静默降级语义，避免它悄悄失效）
  3. `bootstrap_sessionNull_usesBattleIdAsSeed`：session 为 null 时传入的 seed 是 battleId
  4. `bootstrap_observerSeat_skipped`：OB 位不占用分配座位

## Capabilities

### New Capabilities

（无。本 change 只补测试，不新增需求语义。）

### Modified Capabilities

（无。若实施时认为需要把"接入后 6 个 obj_type_id 互不相同"写成可验收的 Requirement，
再在 `battle-hero-assignment` 上补 delta spec。）

## Impact

- 只新增测试文件，不改生产代码
- 风险：反射装配 `BattleService` 可能较脆（私有字段注入）；若代价过高，改为把 assigner
  提升为构造器参数或用 Spring 测试上下文，需在实施阶段评估
- 收益：把本次改动真正对外的行为锁进回归，避免"单测全绿但功能没生效"

> **状态：已实施（2026-10-26）。** 本 change 由 `change-review`（WF-3）评审发现并登记；
> 现已补齐 `design.md` / `specs/` / `tasks.md`，新增
> `BattleServiceHeroVarietyBootstrapTest`（4 个用例），`mvn test` 全量 BUILD SUCCESS。
> 变异验证：把 assigner 注入去掉后 `bootstrap_withAssigner_goAppearObjTypeIdsAreDistinct` 立刻变红，
> 证明该用例不是空断言。
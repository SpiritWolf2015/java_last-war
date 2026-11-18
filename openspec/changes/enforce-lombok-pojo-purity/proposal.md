## Why

用户拍板 POJO 判据为**严格零手写方法**：「POJO 用 Lombok，代码可读判断简单，POJO 能有写函数就不对，必须移走」。
即 `InBattlePojo` 源码只允许字段、构造器与 Lombok 注解，任何手写方法（getter/setter、
值查询、值对象原语）都不应留在 POJO 里，要么交给 Lombok 生成、要么迁到 service/dao。
这样 POJO 是否贫血可以**一眼看出**，不必依赖方法体特征扫描。

实测范围：44 个 `InBattlePojo` 实现类，仅 2 个用了 Lombok；按严格判据
36 个类有手写方法、8 个（枚举/常量类）已合规。
手写方法规模：`GameUnit` 228、`BattleUserInfo` 63、`BattleInfo` 46、`Hero` 43、
`PassiveSkillConfig` 41、`DamageResult` 38……全量改造是巨型工程，必须分批。

`BattleLayerContractTest` 现有 `hasBusinessFeature` 按方法体特征判定，是「哪些方法算业务」的
判据；用户要的 Lombok 化是**结构判据**（源码里有没有手写方法），两者互补而非替代：
门禁继续保留，本轮新增一条结构门禁。

## What Changes

- 新增契约静态断言 `pojoClassesHoldNoHandwrittenMethods`：扫描 `InBattlePojo` 源码，
  断言未登记类 SHALL 零手写方法（构造器与 `record`/`enum` 声明除外）；
  36 个存量类按类显式登记为已知缺口，后续批次每完成一个类的 Lombok 化 SHALL 同步销项。
- 试点 `AStarPathResult`：3 个纯 getter 交给 Lombok `@Getter`，源码只剩字段 + 构造器 +
  注解 + 嵌套 `record`，零手写方法；从登记清单销项，由门禁锁住。
- 新增 capability requirement 固化「pojo SHALL 由 Lombok 生成访问器、SHALL NOT 声明手写方法」。
- 同步 `BattleSession拆分开发规则.md` 4.1 节，把严格判据写成规则。

## Impact

- **加约束**：今后新增任何未登记的 `InBattlePojo` 手写方法都会被门禁拦下。
- 不改 `AStarPathResult` 的对外 API（`@Getter` 生成的 `isSuccess()` / `getPath()` /
  `getExpandedNodes()` 与原手写签名一致），调用点零改动。
- 不删除 44 个类里其余 35 个的手写方法（登记为已知缺口，留后续批次）。
- 不引入新的 service/dao：`AStarPathResult` 没有带逻辑的方法可迁；
  `UserNetInfo.isValid()`、`GameUnit.setSummonTotalLife` 等「逻辑方法迁出」的示范列为下一批。

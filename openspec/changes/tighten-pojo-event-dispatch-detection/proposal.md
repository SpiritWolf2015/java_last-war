## Why

用户观察到 `GameUnit#setSummonTotalLife` 一类方法仍在 POJO 里，提议用 Lombok 生成
get/set 来「强制」把业务方法挤到 service/dao。实证结论分两层：

- `setSummonTotalLife` **不是遗漏**：`2026-11-11-pojo-anemia-gap-audit/design.md:422` 记录它
  属于「1b summon 组」，已去掉内部 `System.currentTimeMillis()` 回退、改由调用方传
  `nowMillis`，标注「已完成」；当前方法体（`GameUnit.java:577-588`）是 `Math.max` + 两个字段写入，
  无时间源、无跨对象协作、控制流仅 1 个 if，按门禁不命中业务特征。
- **Lombok 无法产生约束**：`@Data` / `@Getter` / `@Setter` 只生成访问器，不禁止手写业务方法；
  且 `@Slf4j` 生成的 `log` 违反 `Java代码格式规范.md` 规则 19（必须 `LOGGER`），生成的
  `equals/hashCode/toString` 还会进入按方法体扫描的 `getDeclaredMethods()`。
  `GameUnit` 是 1664 行 / 222 个 public 方法的继承体系根类，全量 Lombok 化是巨型重构且不解决问题。

项目已有**比 Lombok 更严的机制**：`openspec/specs/battle-pojo-anemia/spec.md` req1 +
`BattleLayerContractTest.hasBusinessFeature`（按方法体特征：时间/随机源、`synchronized`、
读方法写自身字段、控制流阈值、`*Access().` 跨对象调用）。该门禁匹配 `*ContractTest`，
已在 `scripts/ci/check_all.py` 第 4 步的 CI 门禁里跑。

但实证发现一处**判定灰色地带**：`hasBusinessFeature` 的 `cross` 只匹配
`getBehaviorAccess().` / `getCombatAccess().` / `getImpactAccess().` 三种前缀，
而 `GameUnit` 的 7 个 `notifyXxx`（`:1112-1144`）方法体是
`listeners.forEach(listener -> listener.onXxx(this, ...))` —— lambda `forEach` 既不匹配
`cross`、也不计入 `control`，因此这些跨对象事件派发方法不受门禁约束。

## What Changes

- 给 `hasBusinessFeature` 的 `cross` 补 `.forEach(` 特征，让 lambda 事件派发被识别为跨对象协作。
  实测该特征**精确命中 7 个 notify、零误伤**。
- 按 `battle-pojo-anemia` req1「事件通知 SHALL 视为访问器等价形态，但须按类显式登记且由契约
  静态断言守卫」，把 7 个 `notifyXxx` 逐方法论证后登记进 `D1_ALLOWED_METHODS`；
  同步修订该名单的 Javadoc（保留「SHALL NOT 用于放行时间/随机源、重控制流、状态机」的约束）。
- 补 2 个语义锁定测试：未登记的 lambda 事件派发 SHALL 被判定为业务特征；
  7 个 notify SHALL 在登记名单中。
- 新增 capability requirement 固化「未登记的事件派发 SHALL 被拦下」。

## Impact

- **门禁收紧**：今后新增任何未登记的 `.forEach(` 事件派发方法都会被
  `pojoClassesHaveNoBusinessMethods` 拦下；这是加约束，不是放宽。
- 不改 `GameUnit` 生产代码、不删除任何方法、不引入 Lombok、不改 `battle-pojo-anemia` req1 文本。
- `BattleLayerContractTest` 用例数 14 → 16；`D1_ALLOWED_METHODS` 1 项 → 8 项（每项经论证）。

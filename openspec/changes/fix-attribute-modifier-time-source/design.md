# Design

## Context

动机与实测数据见 `proposal.md` § Why。当前状态与约束：

- `AttributeModifier implements InBattlePojo`，3 个构造器（5 / 6 / 6 参）各含
  `this.startTime = System.currentTimeMillis();` 与 `endTime = duration < 0 ? Long.MAX_VALUE : startTime + duration;`。
- `startTime` 经 `getStartTime()` / `getEndTime()` 暴露；`update(long currentTime)` 用 `currentTime >= endTime` 判过期，
  由 `HeroAttribute.updateModifiers(long)`（service 层）调用；`HeroAttribute.isModifierExpired` 用
  `System.currentTimeMillis() >= modifier.getEndTime()`（service 层，合规）。
- 门禁 `methodBodies` 不解析构造器，故时间源未被 `pojoClassesHaveNoBusinessMethods` 报出；门禁另有
  `pojoDoesNotDependOnUpperLayers` / `assertNoUpperLayerTypes` 检查构造参数类型，`long` 基础类型不受影响。
- 生产侧 pojo 类零构造调用点；测试 11 处 `duration` 全为 `-1`，`endTime` 恒为 `Long.MAX_VALUE`。
- 外部源只读（A9）；本次不读取 C++ 源码，无 C++ 语义变更。

## Goals / Non-Goals

**Goals:** 让 pojo 构造器不再触达系统时间源，时间由调用方传入；行为不变；同步 spec 与回归。

**Non-Goals:** 不改 `EffectConfig.AttributeModifier` / `BuffEffect.AttributeModifier` / `AttributeCalculator.AttributeModifier`
三个同名内部类；不改 `update()` / `deactivate()` / `getStartTime()` / `getEndTime()` 签名；不改
`HeroAttribute.updateModifiers` 与 `isModifierExpired` 的 service 层判定；不处理其它开放项。

## Decisions

### D1 · 构造器增加 `long nowMillis`，参数置于末尾

3 个构造器统一加末尾 `long nowMillis` 参数，`startTime = nowMillis`；`endTime` 计算式不变。
按批 1b（summon 去系统时间回退）先例：时间由调用方掌控，pojo 只做字段赋值。

- 备选「构造器不设 startTime，首次 update(currentTime) 时刷新」：否决，`getEndTime()` 初值 0 会让
  `HeroAttribute.isModifierExpired` 立即判过期，行为变化风险大。
- 备选「保留原签名 + 重载新构造器」：否决，兼容桥接会留下双入口（A2 / 避免冗余入口原则）。

### D2 · 11 处测试调用点传固定 `0L`

`duration=-1` 时 `endTime = Long.MAX_VALUE`，与 `nowMillis` 取值无关；测试断言只验属性数值，不读
`startTime` / `endTime`。传 `0L` 比传 `System.currentTimeMillis()` 更干净（测试侧也不触达时间源）；
若后续新增有限时长用例，SHALL 显式传入预期时间基准。

### D3 · 门禁与 spec 同步

门禁构造器检查只拒上层契约类型，`long` 安全，无需改门禁；`battle-pojo-anemia` 主 spec 补一条 requirement
（delta spec 的 ADDED Requirements），归档时同步。Javadoc 按规则 29 同步新增 `@param nowMillis`。

## Risks / Trade-offs

- [构造器签名变化影响遗漏调用点] → 全库 `grep -rn "new AttributeModifier("` 复核：生产 3 处均属同名内部类、
  测试 11 处全部同步，不切片下结论。
- [测试传 0L 与迁移前系统时间不等] → `duration=-1` 时 `endTime=MAX` 与 `startTime` 无关；已实测测试断言不依赖
  `startTime`；全量回归验证。
- [门禁构造器检查误报] → D3 说明 `long` 是基础类型；D6 / 门禁定向验证。

## Migration Plan

1. 构造器参数化（D1）与 Javadoc 同步。
2. 11 处测试调用点传 `0L`（D2）。
3. delta spec 与主 spec 同步（D3）。
4. 三级回归 + 静态校验 + 门禁定向；tasks 全勾选；单独本地 commit（不 push）。
5. 归档留后续（用户触发）。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | Touched / Satisfied：`AttributeModifier` 仍只承载字段与访问器，构造器只做字段赋值，不新增职责。 |
| 2 | OCP | N/A：构造器签名调整，不新增扩展点。 |
| 3 | LSP | N/A：无继承变化。 |
| 4 | DIP | N/A：`long` 基础类型参数，不引入上层依赖。 |
| 5 | ISP | N/A：无接口变化。 |
| 6 | LoD | Satisfied：时间由调用方传入，不跨层取时钟。 |
| 7 | CARP | N/A。 |
| 8 | A1 `BattleSession` | N/A：不触碰。 |
| 9 | A2 单例 | N/A：不新增 `getInstance()`。 |
| 10 | A3 异步 | N/A：不引入异步。 |
| 11 | A4 Nacos | N/A：不涉及服务发现。 |
| 12 | A5 路由 | N/A。 |
| 13 | A6 完整复刻 C++ 语义 | 间接相关：时间基准由调用方掌控，与批 1b 先例一致；无 C++ 语义变更。 |
| 14 | A7 GUID | N/A。 |
| 15 | A8 线格式 | N/A：不触及。 |
| 16 | A9 外部源码只读 | N/A：本 change 不读取外部源。 |

**无原则偏离**；A4 / A5 / A9 绝对红线均不放宽。生产行为零变化，不新增类，不触碰 `BattleSession`。

## 实施与回归记录（2026-11-11）

- 按 D1/D2 落地：3 构造器参数化、11 处测试传 `0L`、Javadoc 同步（规则 29）；三个同名内部类调用点未动。
- 残留复核：`AttributeModifier.java` 时间源归零；全库 14 处构造点归类正确（pojo 11 + 内部类 3）。
- 回归：D6 BUILD SUCCESS；模块全量 **1093 / 0 / 0 / 0**；全模块 `mvn test` BUILD SUCCESS；spotless / checkstyle /
  `git diff --check` / `openspec validate --strict` 全通过；`--changes --specs` 110 passed / 1 failed（既有历史 change）。
- 2 个改动 Java 文件纯 CRLF，4 个 artifacts 纯 LF；生产行为零变化。

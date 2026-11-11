# Proposal

## Why

`scene-server/.../attribute/AttributeModifier.java`（`implements InBattlePojo`）的 3 个构造器各有一处
`this.startTime = System.currentTimeMillis()`，令 pojo 层触达系统时间源，与 `battle-pojo-anemia` req1
「SHALL NOT 承载…触达时间或随机源…的逻辑」冲突。门禁 `methodBodies` 只解析方法体、不解析构造器，故此前未报。
归档 change `pojo-anemia-gap-audit` 把此项登记为「构造器时间源后续收敛」开放项。

实测：pojo 类生产侧 **零构造调用点**，仅 `HeroAttributeTest` 11 处（同包，5/6 参）；归档 design 登记的
「15 个调用点（4 生产 + 11 测试）」是同名内部类噪声（`EffectConfig.AttributeModifier` / `BuffEffect.AttributeModifier` /
`AttributeCalculator.AttributeModifier` 三个静态内部类），pojo 类本身生产零构造。
11 处测试的 `duration` 全为 `-1`（永久，`endTime = Long.MAX_VALUE`），断言只验属性数值，不依赖 `startTime` 绝对值。

## What Changes

- 给 `AttributeModifier` 3 个构造器增加 `long nowMillis` 参数，`this.startTime = nowMillis;` 替换
  `System.currentTimeMillis()`；`endTime = duration < 0 ? Long.MAX_VALUE : startTime + duration` 保持不变。
- `HeroAttributeTest` 11 处构造调用末尾传入固定 `0L`（duration=-1 时 `endTime` 恒为 MAX，行为不变）。
- 同步 3 个构造器的 Javadoc（新增 `@param nowMillis`），不改其它方法、字段与访问器。
- 同步 `battle-pojo-anemia` 主 spec：补一条「pojo 构造器 SHALL NOT 触达系统时间源」requirement（delta spec）。

## Capabilities

### New Capabilities

（无。复用既有 capability 路径。）

### Modified Capabilities

- `battle-pojo-anemia`: 补充「pojo 构造器 SHALL NOT 触达系统时间或随机源，状态时间戳 SHALL 由调用方传入」的
  requirement 与验收场景；既有 requirement 与 scenario 判定结论不变。

## Impact

- **代码**：`scene-server/.../attribute/AttributeModifier.java`（3 个构造器）、
  `scene-server/.../attribute/HeroAttributeTest.java`（11 处调用点）。
- 不改协议 / 线格式、线程模型、单例、Nacos、消息路由、battle 内 ID、外部源码；生产行为零变化
  （生产零构造调用点，测试 `duration=-1` 时 `endTime` 与 `nowMillis` 无关）。
- **架构原则 / 项目约束**：与 A6（完整复刻 C++ 语义）间接相关（时间基准由调用方掌控，与批 1b summon 先例一致）；
  不触及 A1-A5 / A7-A9 红线，无原则偏离。
- **C++ 语义**：纯 Java 时间源收敛、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写（归档说明注明）。

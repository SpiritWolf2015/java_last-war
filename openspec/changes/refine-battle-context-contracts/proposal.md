## Why

`split-battle-unit-context` 归档时登记了 4 个遗留项：跨组消费方仍依赖聚合契约、
`BattleEffectManager` 因 `SkillEffect` 继承体系回退、`getSkillFactory` 疑似零调用死代码、
`submitMessage` 是否独立成第 9 组未拍板。这些是能力域收窄的最后一公里；
现在闭环，是因为聚合契约已退化为 8 个窄接口的空组合、赋值链已打通，
具备了处理继承体系与交集依赖的条件。

## What Changes

- 跨组消费方：调研 46 个跨 ≥2 组的文件，评估并落地「按所需窄接口拆分为多个字段 / 构造参数」的收窄方案
- `BattleEffectManager` 回补：连同 `SkillEffect` 继承体系（`boundSession` /
  `resolveBattleSession()` / `bindBattleSession()`）一起处理，解除 3.2 的回退
- `getSkillFactory` 零调用复核：全库（含测试）确认后，按项目「不照抄无调用点死代码」原则
  从契约与实现移除
- `submitMessage` 独立成第 9 组：基于 20 处调用点（ai 13 / battle 7）评估，
  定稿后新增窄接口并收窄调用方
- 不改任何战斗语义、协议、数值与 C++ 对齐结论；不引入新的进程级单例或全局反查表

## Capabilities

### New Capabilities

- `battle-context-residual-refinement`：能力域收窄的遗留闭环——跨组调用方收窄、
  继承体系回补、零调用方法清理、消息边界能力独立成组

### Modified Capabilities

（无。原 `battle-unit-context-segregation` 的 requirement 描述「按能力域分组、不重复声明」，
本 change 不推翻它，只补充落地细节与清理项。）

## Impact

- 主要落在 `scene-server`：`battle/world/` 的 8 个窄接口与聚合契约、
  `battle/manager/BattleSession.java`、`skill/SkillEffect.java` 及其 8 个子类、
  `battle/effect/BattleEffectManager.java`、约 46 个跨组消费方文件及其定向测试
- 架构原则：触及并改善 ISP / SRP / DIP / LoD；不触及 A1（战斗根对象仍只保留门禁与单行委托）、
  A2（不引入 `getInstance()` / 手写单例）、A3（不新建虚拟线程）、A4-A9
  （Nacos / 路由 / C++ 语义 / ID / 线格式 / 外部源码只读均不涉及）
- 与已归档 `split-battle-unit-context` 的装配拓扑不冲突：只改接口类型与字段 / 构造参数
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节不同步 SceneServerAnalysis
- 回归：`mvn -pl scene-server test` 与全模块 `mvn test`

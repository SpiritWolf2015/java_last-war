## Why

C++ `SSBattle.h` 的核心战斗类并非只有单一 `CSSBattle`：引导战斗通过 `CSSGuideBattle : CSSBattle` 承载子类化逻辑，创建路径、受击规则、出兵/英雄出生、结束处理等行为均依赖该分派。Java 侧当前主要以单一 `BattleSession` 加若干策略服务承接，缺少明确的“按战斗类型装配特化 runtime”的契约，后续迁移 C++ 子类逻辑时容易把差异散落到通用会话中。

## What Changes

- 建立 Java 侧对齐 C++ `CSSBattle` / `CSSGuideBattle` 子类语义的战斗 runtime 装配能力。
- 明确 `BattleSessionRuntimeFactory` 按 `BattleInfo.BattleType` 选择普通战斗或引导战斗特化路径。
- 对齐 C++ `OnMsgFromCS_CreateBattle` 中 `Guide1/Guide2` 与普通战斗的创建分派语义。
- 将引导战斗特有逻辑集中到可识别的专用组件/子类/策略装配中，包括：
  - 引导步骤消息入口校验与分派；
  - `CheckObjCanBeHurt` 受击规则；
  - 引导英雄/士兵/NPC 出生配置驱动；
  - 引导战斗结束处理；
  - 引导战斗超时/心跳差异。
- 保留普通 `FREE/ROOM/MATCH` 战斗的通用 `BattleSession` 行为，避免把引导分支污染到普通战斗路径。
- 不引入协议枚举变更；沿用已对齐的 `BattleInfo.BattleType` 枚举。

## Capabilities

### New Capabilities
- `battle-session-specialization`: 定义 Java battle runtime 必须按 C++ `CSSBattle` 子类语义进行创建、装配和行为隔离，尤其覆盖普通战斗与引导战斗的分派和特化行为。

### Modified Capabilities
- `battle-state-management`: 明确子类化/特化 runtime 不改变已对齐的战斗状态枚举和状态流转契约，仅在特定战斗类型下补充专用心跳、超时和结束处理语义。

## Impact

- C++ 参考：`SceneServer/SSBattleMgr/SSBattle.h`、`SSBattle.cpp`、`SSGuideBattle.h`、`SSGuideBattle.cpp`、`SSBattleMgr_CSMsg.cpp`、`SSBattleMgr_GCGuideMsg.cpp`。
- Java 影响范围：
  - `scene-server/.../battle/manager/BattleSession.java`
  - `scene-server/.../battle/manager/BattleSessionRuntimeFactory.java`
  - `scene-server/.../battle/manager/EnhancedBattleSessionManager.java`
  - `scene-server/.../service/BattleMessageService.java`
  - `scene-server/.../battle/system/GuideBattleEventRule.java`
  - `scene-server/.../battle/system/BattleGuideEventService.java`
  - `scene-server/.../battle/system/BattleHurtRuleService.java`
  - 引导步骤消息处理相关 handler/service
- 测试影响：需要新增/补充普通战斗与引导战斗 runtime 装配测试、引导特化行为回归测试、协议建战分派集成测试。

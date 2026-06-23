## Context

C++ SceneServer 的 `SSBattle.h` 以 `CSSBattle` 作为普通战斗基类，并通过 `CSSGuideBattle : public CSSBattle` 承载引导战斗专用逻辑。`CSSBattleMgr::OnMsgFromCS_CreateBattle` 在收到 `CSToSS::CreateBattle` 后，会在 `battletype == eBattleType_Guide1` 时创建 `CSSGuideBattle`，其余类型创建 `CSSBattle`。引导步骤消息入口 `OnMsgFromGC_AskSSGuideStepComp` 还会 `dynamic_cast<CSSGuideBattle*>` 并校验 `eBattleType_Guide1` 后才调用 `CheckBornSolderOrHero`。

Java 侧已完成 `BattleInfo.BattleType` 与 C++ `EBattleType` 对齐，但 runtime 装配仍固定为 `new BattleSession(...)`。部分引导语义已通过 `GuideBattleEventRule`、`BattleGuideEventService`、`BattleHurtRuleService`、`BattleSpawnSystem` 等策略/服务落地，但缺少一个明确的创建分派与特化装配边界，导致后续继续迁移 C++ `CSSGuideBattle` 时容易把分支逻辑散落进通用 `BattleSession`。

## Goals / Non-Goals

**Goals:**
- 对齐 C++ `CSSBattle` / `CSSGuideBattle` 的创建分派语义。
- 在 Java 侧建立“普通战斗 runtime”和“引导战斗 runtime”的可识别边界。
- 将引导战斗专用行为集中到专用子类或特化装配策略中，避免污染普通战斗路径。
- 保持 `BattleState`、`BattleType`、现有协议字段和值不变。
- 为后续迁移 `CSSGuideBattle` 的 `CheckObjCanBeHurt`、`CheckBornSolderOrHero`、`OnBattleFinish`、`CheckPlayTimeout` 等逻辑提供稳定落点。

**Non-Goals:**
- 不修改 C++ 代码。
- 不新增或修改 `CSToSS` / `GCToSS` / `GSToGC` 协议枚举值。
- 不重做整个 battle actor / virtual-thread 架构。
- 不在本变更中一次性补齐所有引导脚本长尾配置；仅建立子类/特化装配边界并迁移必要主链。

## Decisions

### 决策 1：Java 侧使用“特化 runtime 装配”对齐 C++ 子类语义

**决策**：`BattleSessionRuntimeFactory` 负责根据 `BattleInfo.BattleType` 创建普通或引导特化 runtime。实现形态优先采用以下之一：
1. `GuideBattleSession extends BattleSession`；或
2. `BattleSession` 保持单类，但通过 `BattleSessionSpecialization` / `GuideBattleSpecialization` 策略对象集中装配。

无论采用哪种实现，外部调用方都必须只依赖 `BattleSession` 抽象和现有 registry，不直接感知实现细节。

**理由**：
- C++ 通过继承实现差异，Java 需要同等清晰的行为边界。
- 直接把所有 `if (battleType == GUIDE1)` 写入通用 `BattleSession` 会增加回归风险。
- 统一由 factory 分派，能保证建战入口、刷新入口和测试入口一致。

**备选方案**：
- 在各 handler/service 内部分散判断 battle type：实现快，但长期会形成分支散落。
- 立即大规模拆分 `BattleSession`：风险高，与当前重构后的 facade 边界冲突。

### 决策 2：仅 `GUIDE1` 默认进入引导特化 runtime，`GUIDE2` 保持显式评估

**决策**：首轮对齐 C++ SceneServer 行为，`BattleType.GUIDE1` 创建引导特化 runtime；`GUIDE2` 暂不默认创建引导特化 runtime，除非 C++ 源码链路确认该类型也进入 `CSSGuideBattle`。

**理由**：
- `SSBattleMgr_CSMsg.cpp` 中明确只有 `eBattleType_Guide1` 创建 `CSSGuideBattle`。
- `OnMsgFromGC_AskSSGuideStepComp` 明确校验 `GetBattleType() == eBattleType_Guide1`。
- 之前 `BattleType` 枚举已包含 `GUIDE2`，但子类化行为需要以 C++ 实际创建路径为准。

**备选方案**：
- 将 `GUIDE1/GUIDE2` 都视为引导 runtime：更直观，但可能偏离 C++ 当前主链。

### 决策 3：引导消息入口必须校验 runtime 类型和 battle type

**决策**：Java 处理 guide step 消息时必须满足两个条件：
- 当前 session 支持引导特化能力；
- `BattleInfo.BattleType == GUIDE1`。

不满足时应拒绝处理，并记录诊断日志。

**理由**：
- 对齐 C++ `dynamic_cast<CSSGuideBattle*>` 与 `eBattleType_Guide1` 双重校验。
- 防止普通战斗误触发引导出生、受击规则或脚本状态。

### 决策 4：引导专用行为通过专用 façade 统一收口

**决策**：将以下行为统一收口到引导特化 façade / subclass 中：
- 引导步骤完成消息驱动的 `CheckBornSolderOrHero` 语义；
- `CheckObjCanBeHurt` 对应的 `GuideBattleEventRule` 装配与状态切换；
- guide hero / guide npc / born soldier / altar born monster 相关配置驱动入口；
- 引导战斗结束时的清理与回调；
- 引导战斗心跳/超时差异。

**理由**：
- Java 当前已有多个承接点，但需要一个更上层的组织边界。
- 后续补齐 C++ `CSSGuideBattle.cpp` 长尾函数时，不应继续扩散到通用 battle manager。

### 决策 5：状态流转仍复用 `BattleState` 主状态机

**决策**：普通 runtime 与引导特化 runtime 必须使用同一套 `BattleState` 枚举和主状态流转，不新增 guide-only 状态枚举。引导特化只能扩展状态内的行为、超时检查和结束钩子。

**理由**：
- C++ `CSSGuideBattle` 继承 `CSSBattle`，不是另起一套状态枚举。
- 之前已完成 `BattleState` 与 C++ `ESSBattleState` 对齐，应避免状态模型再次分叉。

## Risks / Trade-offs

- **风险：引入子类导致 BattleSession 依赖访问受限** → 通过受保护扩展点或 strategy façade 暴露最小必要能力，不直接放宽大量字段可见性。
- **风险：GUIDE2 语义判断错误** → 首轮严格按 C++ SceneServer 创建路径处理；把 GUIDE2 行为作为任务中的确认项。
- **风险：已有引导策略与新特化边界重复** → 采用“迁移收口”而非重复实现，保留 `GuideBattleEventRule` 等已有组件，只调整装配归属。
- **风险：普通战斗回归** → 增加 `FREE/ROOM/MATCH` 创建普通 runtime 的回归测试，确保不启用 guide rule。
- **风险：过度继承增加维护成本** → 若继承会导致访问面过大，优先使用 specialization strategy 保持组合式扩展。

## Migration Plan

1. 梳理 C++ `CSSBattle` 与 `CSSGuideBattle` 的继承、重写和调用链，形成 Java 对照表。
2. 在 Java 中引入 runtime 特化边界（子类或 strategy），并由 `BattleSessionRuntimeFactory` 统一分派。
3. 将 guide step 入口调整为显式校验 guide runtime 能力与 `BattleType.GUIDE1`。
4. 将已有 `GuideBattleEventRule`、`BattleGuideEventService`、born soldier / hurt build 等逻辑挂入 guide 特化装配。
5. 补充普通战斗和引导战斗的 runtime 创建、消息入口、受击规则、出生规则测试。
6. 运行 `mvn clean install`，确认全量回归。

**Rollback Strategy:**
- 保留 factory 分派开关；如特化 runtime 出现严重问题，可暂时回退为统一创建 `BattleSession`，并禁用 guide-only 装配。
- 所有变更不修改协议和持久化结构，回滚不需要数据迁移。

## Open Questions

- `BattleType.GUIDE2` 在当前 Java 侧是否应保持普通 runtime，还是存在其他 C++/CS 链路要求其进入 guide runtime？
- `CSSGuideBattle::CheckPlayTimeout` 与普通 `CSSBattle::CheckPlayTimeout` 的完整差异是否需要在本轮全部补齐？
- 引导战斗结束处理是否需要补齐 C++ `OnBattleFinish` 的全部日志/奖励/通知语义，还是仅迁移清理主链？

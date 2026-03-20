## `BattleSession` 拆分实施方案

### 目标
- 把 `BattleSession` 从“超级协调器”收敛为 **battle 线程边界 + 系统装配 + tick 编排 + 对外 facade**。
- 本次拆分聚焦于 **3 个可独立验证、且已有测试基线的职责块**，避免一次性大改影响战斗主链路。
- 所有外部调用方保持不变；battle 单线程写入边界继续由 `BattleSession` 统一收口。

### 当前拆分范围
1. **出生/刷新系统**：Guide 出兵、祭坛出兵、通用野怪刷新、死亡回写。
2. **空间放置服务**：动态碰撞、静态阻挡、`resetPos`、`resetPosByPath`、`getAroundFreePos`。
3. **世界生命周期服务**：`registerUnit` / `unregisterUnit`、child sight 绑定、召唤物自动移除判定。

### 设计原则
- **对外 API 不改**：外部仍通过 `BattleSession` 调用。
- **线程边界不扩散**：`shouldEnqueueToBattleThread()` / `submitCommand()` 只保留在 `BattleSession` facade。
- **实现下沉**：真正逻辑迁移到新类，`BattleSession` 仅做参数校验、线程切换和转发。
- **每步必测**：每个阶段结束后执行对应单测，确保语义未漂移。

### 阶段一：提取 `BattleSpawnSystem`
#### 迁移内容
- 迁出 `GuideBornSoldierState`、`AltarBornSoldierState`、`WildMonsterBornInfo`、`CommonWildMonsterSpawnPoint`。
- 迁出以下逻辑：
  - `registerCommonWildMonsterSpawnPoint`
  - `setCommonWildMonsterLevelDelay`
  - `processCommonWildMonsterBorn`
  - `reportAltarStrawSolder`
  - `processAltarBornSoldier`
  - `enableGuideBornSoldierByStep`
  - `disableGuideBornSoldierByCloseStep`
  - `processGuideBornSoldier`
  - `onWildMonsterDead`
  - `onAltarBornSoldierDead`
  - `removeAltarBornSoldierState`
  - 相关 runtime 查询方法
- `UnitBroadcastListener.onDead()` 改为委托给出生系统回写状态。

#### 验证测试
- `GuideBornSoldierSpawnTest`
- `AltarBornSoldierSpawnTest`
- `CommonWildMonsterConfigApplyTest`

### 阶段二：提取 `BattleSpaceService`
#### 迁移内容
- 迁出以下逻辑：
  - `isStaticBlockedAt`
  - `isDynamicBlockedAt`
  - `ifPosImpact`
  - `resetPos`
  - `resetPosByPath`
  - `getAroundFreePos`
  - `pickFreePosInCell`
  - `tryPickCandidate`
  - `clamp`
- `BattleSession` 仅保留同名 facade 方法，继续兼容 `GameUnit` / `Hero` / 测试对 `session.resetPos(...)` 的依赖。

#### 验证测试
- `DynamicCollisionConfigDrivenTest`
- `GameUnitMovementStabilityTest`
- `TeleportResetPosTest`
- `TriBlockResetPosPrecisionTest`

### 阶段三：提取 `BattleWorldLifecycleService`
#### 迁移内容
- 迁出以下逻辑：
  - `registerUnit`
  - `unregisterUnit`
  - `bindChildSightObject`
  - `unbindChildSightObject`
  - `shouldAutoRemoveUnit`
  - `isSummonUnit`
- `BattleSession` 保留 battle 线程 facade，内部改为委托给生命周期服务。
- `UnitBroadcastListener` 保留在 `BattleSession`，通过 package-private 工厂交给生命周期服务注册，避免监听器实现散落到外部类。

#### 验证测试
- 新增 `BattleWorldLifecycleServiceTest`
- 回归 `DynamicCollisionConfigDrivenTest`（覆盖 register/unregister 基线）

### 阶段四：提取 `BattleEffectChainService`
#### 迁移内容
- 迁出以下逻辑：
  - `addEffectsFromCfg` 的 effectId 展开、依赖挂接、chainPos/chainDir 固化
  - `addEffectsFromNextCfgs` 的结构化 nextCfg 展开、delay 透传、依赖挂接
  - `resolveMasterAsHero` / `resolveMasterAsHeroForEffects` 的父英雄重映射
- `BattleSession` 保留：
  - 对外 facade 方法签名不变
  - `shouldEnqueueToBattleThread()` / `submitCommand()` 的线程边界
  - 对单测 `RecordingSession` 覆写 `addEffectsFromCfg(...)` 的兼容逻辑

#### 验证测试
- 新增 `BattleEffectChainServiceTest`
- 回归 `EffectChainExpansionTest`
- 回归 `EffectDependentStopOrderTest`
- 回归 `EffectDependentStopNoCascadeTest`
- 回归 `RangeEffectTest`
- 回归 `CxxDamageConsistencyTest` 中 effects 依赖顺序相关用例

### 阶段五：收口 `BattleNotifyService` 剩余通知职责
#### 迁移内容
- 迁出以下逻辑到 `BattleNotifyService`：
  - `updateAltarHeldNpcIcon`
  - `sendAltarIconSnapshotToWatcher`
  - `notifyBuffEffect` / `notifyBlastHurt` / `notifyBornSoler` 的协议构包与 AOI 路由
  - `broadcastHpChange` / `broadcastMpChange` 的协议构包与 AOI 路由
- `BattleSession` 保留：
  - 对外 facade 方法签名不变
  - `notifyBuffEffect` / `updateAltarHeldNpcIcon` 的 battle 线程边界
  - `UnitBroadcastListener` 的死亡回写、引导事件处理与监听器工厂
- `UnitBroadcastListener` 内的 HP/MP 广播改为委托 `BattleNotifyService`，避免通知实现与死亡回写耦合在一起。

#### 验证测试
- 新增 `BattleNotifyServiceTest`
- 回归 `SightHpChangeSyncTest`
- 回归 `SightBlastHurtSyncTest`
- 回归 `SightBuffSyncTest`
- 回归 `SightNewWatcherSnapshotTest`
- 回归 `AltarBornSoldierSpawnTest`

### 阶段六：提取 `BattlePlayerRuntimeService`
#### 迁移内容
- 迁出以下运行态归属到 `BattlePlayerRuntimeService`：
  - `PlayerRegistry` 字段持有
  - `heroRuntimes` 容器持有
  - `bindPlayerHeroObjGuid`
  - `getPlayerHeroObjGuid`
  - `resolvePlayerGuidByHeroObjGuid`
  - `setLockedTarget` / `getLockedTarget`
  - `setPlayerObserver` / `isPlayerObserver`
  - `initHeroRuntime`
  - `updateHeroPos`
  - `getHeroRuntime` / `getAllHeroRuntimes`
- `BattleSession` 保留：
  - 对外 facade 方法签名不变
  - 相关写操作的 battle 线程边界
  - `getPlayerRegistry()` 兼容返回值
- `BattleWorldLifecycleService`、`SightSystem` 等现有依赖继续通过 `BattleSession` facade 或 `PlayerRegistry` 访问，不扩大线程边界。

#### 验证测试
- 新增 `BattlePlayerRuntimeServiceTest`
- 回归 `SightObserverFullMapTest`
- 回归 `SightNewWatcherSnapshotTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`
- 回归 `RobotHighFreqNodesSemanticTest`
- 回归 `RobotBuyItemAbsorbPrepareSkillTest`

### 阶段七：收口 spawn tick phase
#### 迁移内容
- 将 `updateBattleState(...)` 中的出生/刷新子阶段统一收口为单一 phase：
  - `processCommonWildMonsterBorn`
  - `processGuideBornSoldier`
  - `processAltarBornSoldier`
- `BattleSpawnSystem` 新增 `tick(long nowMillis)`：
  - 内部固定顺序执行 `通用野怪 -> Guide 出兵 -> 祭坛出兵`
  - 在系统内完成阶段级异常隔离与日志记录
- `BattleSession` 保留：
  - battle 主循环的总编排顺序
  - `processSpawnTick(...)` 这一层 phase facade
  - 现有对外出生/刷新 API 与 battle 线程边界

#### 验证测试
- 新增 `BattleSpawnSystemTickTest`
- 回归 `GuideBornSoldierSpawnTest`
- 回归 `AltarBornSoldierSpawnTest`
- 回归 `CommonWildMonsterConfigApplyTest`
- 回归 `VirtualThreadBattleMessageHandlerGuideStepTest`
- 回归 `VirtualThreadBattleMessageHandlerAltarTest`

### 阶段八：收口 passive tick phase
#### 迁移内容
- 将 `updateBattleState(...)` 中这段被动编排统一收口为单一 phase：
  - `passiveSkillManager.tick(nowMillis, deltaMillis)`
  - 被动后 `actionStateSyncSystem.syncIfNeeded(unit)` 全量补同步
- `BattlePassiveTickSystem` 新增 `tick(long nowMillis, int deltaMillis)`：
  - 内部固定顺序执行 `被动心跳 -> 动作态补同步`
  - 在系统内完成阶段级异常隔离，并保留 unit 级动作态补同步隔离
- `BattleSession` 保留：
  - battle 主循环的总编排顺序
  - `processPassiveTick(...)` 这一层 phase facade
  - 现有 `PassiveSkillManager` / `ActionStateSyncSystem` 的对外能力与 battle 线程边界

#### 验证测试
- 新增 `BattlePassiveTickSystemTickTest`
- 回归 `PassiveSkillSystemTest`
- 回归 `SightReliveStateSyncTest`

### 阶段九：收口 unit tick phase
#### 迁移内容
- 将 `updateBattleState(...)` 中按单位遍历的主流水线统一收口为单一 phase：
  - `unit.processHeartbeat(...)`
  - `unit.heartBeat(...)` + `StatusEffectManager.updateEffects(...)`
  - `SkillManager.heartBeat(...)` + `skillStateSyncSystem.syncIfNeeded(...)`
  - `actionStateSyncSystem.syncIfNeeded(...)` + `movementSyncSystem.syncIfNeeded(...)`
  - `shouldAutoRemoveUnit` 收集与 loop 后统一 `unregisterUnit`
- `BattleUnitTickSystem` 新增 `tick(long nowMillis, long deltaMillis)`：
  - 内部保持单位主流水线的固定顺序 `heartbeat -> skill -> state/movement -> lifecycle`
  - 保留现有 unit 级异常隔离语义：单个 unit 失败不影响后续 unit
  - 保留 loop 结束后再统一 auto-remove 的时序，避免边遍历边删除
- `BattleSession` 保留：
  - battle 主循环的总编排顺序
  - `processUnitTick(...)` 这一层 phase facade
  - `registerUnit/unregisterUnit` 等对外生命周期 facade 与 battle 线程边界

#### 验证测试
- 新增 `BattleUnitTickSystemTickTest`
- 回归 `BattleWorldLifecycleServiceTest`
- 回归 `GameUnitMovementStabilityTest`
- 回归 `SightSkillStateSyncTest`
- 回归 `SightReliveStateSyncTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`

### 阶段十：收口剩余 battle 总编排 phase
#### 迁移内容
- 将 `updateBattleState(...)` 中剩余的 battle 级阶段编排统一收口为独立 phase：
  - `effectManager.tick(nowMillis, deltaMillis)` -> `BattleEffectTickSystem.tick(...)`
  - `sightSystem.tick(nowMillis, playerToHeroObjGuidMap, unitsMap)` -> `BattleSightTickSystem.tick(...)`
  - `robotAiSystem.tick(nowMillis)` -> `BattleRobotAiTickSystem.tick(...)`
- 三个新系统都只负责 battle 主循环内的 phase 编排与阶段级异常隔离：
  - `BattleEffectTickSystem`：effect 心跳 facade
  - `BattleSightTickSystem`：AOI/视野增量 facade
  - `BattleRobotAiTickSystem`：机器人行为树心跳 facade
- `BattleSession` 保留：
  - battle 主循环的总顺序
  - `processEffectTick(...) / processSightTick(...) / processRobotAiTick(...)` 三层 facade
  - `SightSystem` / `RobotAiSystem` 现有对外能力、快照回调与 battle 线程边界

#### 验证测试
- 新增 `BattleEffectTickSystemTickTest`
- 新增 `BattleSightTickSystemTickTest`
- 新增 `BattleRobotAiTickSystemTickTest`
- 回归 `BattleEffectManagerTest`
- 回归 `SightNewWatcherSnapshotTest`
- 回归 `SightObserverFullMapTest`
- 回归 `SightRangeEffectVisibilityTest`
- 回归 `RobotHighFreqNodesSemanticTest`
- 回归 `RobotBuyItemAbsorbPrepareSkillTest`

### 阶段十一：收口非 tick 的玩家运行态 facade
#### 迁移内容
- 将 `BattleSession` 中“玩家成员表 + 离场联动清理 + AI 标记入口”统一收口到 `BattlePlayerMembershipService`：
  - `players` 容器持有
  - `addPlayer` / `removePlayer`
  - `getPlayers` / `getPlayerCount`
  - `setPlayerIsAi` / `isPlayerAi`
- `BattlePlayerMembershipService` 负责玩家离场时的联动清理：
  - `BattlePlayerRuntimeService.removePlayer(...)`
  - `SightSystem.onPlayerRemoved(...)`
  - `RobotAiSystem.onPlayerRemoved(...)`
- `BattlePlayerRuntimeService.removePlayer(...)` 同步补齐 `HeroRuntime` 回收，避免玩家离场后残留 hero 位置快照。
- `BattleSession` 保留：
  - `addPlayer/removePlayer/setPlayerIsAi` 的 battle 线程边界
  - `submitMessage(...)` 中对玩家成员异步生效的诊断日志
  - `getPlayers/getPlayerCount` 对外 facade 签名不变

#### 验证测试
- 新增 `BattlePlayerMembershipServiceTest`
- 回归 `BattlePlayerRuntimeServiceTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`
- 回归 `RobotBuyItemAbsorbPrepareSkillTest`

### 阶段十二：收口 battle actor 壳层与 inbox-message-command 边界
#### 迁移内容
- 新增 `BattleActorRuntime`，统一承接 `BattleSession` 原本内联的 actor 壳层：
  - `BattleInbox` 持有
  - `start` / `stop`
  - `submitMessage` / `submitCommand`
  - `command -> message -> tick` 的单帧 drain 顺序
  - 虚拟线程循环、固定 50ms 步长、停机 `finally` 清箱
- `BattleSession` 保留：
  - `processBattleMessage(...)`：协议处理 callback
  - `processActorTick(...)`：battle 世界 tick callback
  - `shouldEnqueueToBattleThread()`：对外 facade 仍通过 session 暴露，但实现委托 `BattleActorRuntime`
  - 既有业务 facade 与 battleState/运行态服务持有不变
- `BattleSession` 对外 API 签名保持不变：
  - `start/stop/isRunning/getProcessingThread/getQueueSize`
  - `submitMessage/submitCommand`
- 新增 `BattleActorRuntime.drainOneFrame(...)`，把 command/message 上限与顺序规则收口成可单测的 actor 运行时语义。

#### 验证测试
- 新增 `BattleActorRuntimeTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`
- 回归 `BattlePlayerMembershipServiceTest`
- 回归 `RobotBuyItemAbsorbPrepareSkillTest`

### 验收标准
- `BattleSession` 对外行为不变，测试通过。
- 新增类职责单一，字段和运行态归属清晰。
- `BattleSession` 已只保留 battle 主循环总顺序、业务线程边界与对外 facade；`BattleInbox` / actor loop / message-command drain 已收口到 `BattleActorRuntime`，后续继续拆 battle 事件桥接时不会破坏当前运行态边界。

### 阶段十三：收口 UnitBroadcastListener / 死亡回写 / guide 事件桥
#### 迁移内容
- 新增 `BattleUnitEventBridgeService`，统一承接原 `BattleSession.UnitBroadcastListener` 的 battle 单位事件桥：
  - `onDamageTaken/onHealthRestored/onManaRestored/onRevived` 的 HP/MP 广播
  - `onDead` 的英雄引导规则回写
  - `onDead` 的祭坛兵 / 祭坛建筑 / 野怪死亡后 spawn 运行态回写
- `BattleSession.createUnitBroadcastListener(...)` 改为 facade 委托 `BattleUnitEventBridgeService.createListener(...)`，不再内嵌 `UnitBroadcastListener` 实现。
- 新增 `BattleGuideEventService`，统一承接 `AskSSGuideStepComp` 进入 battle 线程后的事件编排：
  - `ebornhero` -> 英雄无敌
  - `ebornsolder` -> Guide 出兵启用
  - `nextstep/ecomptask` -> 关闭无敌 + closeborn 停兵
  - `ecomptask` -> 建筑类型受击开关放开
- `VirtualThreadBattleMessageHandler.handleGuideStepComp(...)` 改为仅做 battle 查找 + command 投递；真正的 guide step 分支收口到 `BattleSession.handleGuideStepComp(...) -> BattleGuideEventService`。
- 本阶段先不把 `BattleUserInfo` 击杀/死亡统计回写反向注入 `BattleSession`，避免把 battle 运行时直接重新耦回 Spring `BattleService`。

#### 验证测试
- 新增 `BattleUnitEventBridgeServiceTest`
- 新增 `BattleGuideEventServiceTest`
- 回归 `VirtualThreadBattleMessageHandlerGuideStepTest`
- 回归 `GuideBattleEventRuleTest`
- 回归 `GuideBornSoldierSpawnTest`

### 验收标准
- `BattleSession` 不再内嵌 `UnitBroadcastListener` 与 guide step switch 分支。
- 单位事件桥与 guide 事件编排已有独立测试承载点。
- battle 线程边界、消息对外行为与既有出生/引导/死亡回写语义保持不变。

### 阶段十四：收口 BattleUserInfo 击杀/死亡统计回写
#### 迁移内容
- `BattleUnitEventBridgeService` 继续承接 `BattleUserInfo` 的运行态统计回写：
  - `onDamageTaken/onHealthRestored` -> `currentHealth` / `isAlive`
  - `onDead` -> `currentHealth=0` / `isAlive=false` / `addDeath()`
  - `onRevived` -> `currentHealth` / `isAlive=true`
  - `onKillAchieved` -> `addKill()`
- `BattleSession` 新增 `setPlayerBattleStatsProvider(...)` facade，仅暴露 battle user 视图绑定入口，不直接持有 Spring `BattleService`。
- `EnhancedBattleSessionManager.createBattleWithId(...)` 在建战时注入 `battle::getUserBattleInfo`，让 battle 线程可直接写回当前 battle 的 `BattleUserInfo`。
- `VirtualThreadBattleMessageHandler.handlePlayerAttack(...)` 删除手工 `victim/killer` 统计同步与 `attacker.addKill(target)` 外层补刀，只保留伤害执行与日志。
- `GameUnit.takeFinalDamage(...) / takeFinalDamageWithPassive(...)` 新增统一的 lethal kill helper，在 battle 运行时内部完成击杀归属判定；自损致死（`attacker == victim`）不记自杀 kill。


#### 验证测试
- 扩展 `BattleUnitEventBridgeServiceTest`，覆盖 `currentHealth` / `isAlive` / `kills` / `deaths` 同步
- 回归 Guide / 出生 / 死亡回写相关定向测试

### 验收标准
- `handlePlayerAttack(...)` 不再直接写 `BattleUserInfo`。
- `BattleUserInfo` 的击杀/死亡/血量统计来源统一到 `BattleUnitEventBridgeService`。
- battle 运行时仍未反向依赖 Spring `BattleService`。

### 阶段十五：收口 guide/受击规则运行态
#### 迁移内容
- 新增 `BattleHurtRuleService`，统一承接原本仍留在 `BattleSession` 的 guide/受击规则运行态：
  - `objCanBeHurtChecker` 持有
  - `guideBattleEventRule` 持有
  - `setObjCanBeHurtChecker(...)`
  - `enableGuideBattleEventRule()`
  - `getGuideBattleEventRuleIfPresent()`
  - `checkObjCanBeHurt(...)`
- `BattleSession` 保留：
  - 对外 facade 方法签名不变
  - 受击规则相关写入口的 facade（`setGuideHeroInvincible/onGuideHeroDead/allowGuideBuildingBeHurt/allowGuideBuildingTypeBeHurt`）
  - battle 主循环、线程边界与其余系统装配职责不变
- `BattleGuideEventService`、`BattleUnitEventBridgeService`、`EnhancedBattleSessionManager` 不再直接改 `GuideBattleEventRule`，统一改走 `BattleSession` facade -> `BattleHurtRuleService`。

#### 验证测试
- 新增 `BattleHurtRuleServiceTest`
- 回归 `BattleGuideEventServiceTest`
- 回归 `BattleUnitEventBridgeServiceTest`
- 回归 `GuideBattleEventRuleTest`
- 回归 `VirtualThreadBattleMessageHandlerGuideStepTest`
- 回归 `GuideBornSoldierSpawnTest`

### 验收标准
- `BattleSession` 不再直接持有 `objCanBeHurtChecker` / `guideBattleEventRule` 运行态字段。
- guide 事件编排、英雄死亡清理与 manager 辅助入口都不再直接改 `GuideBattleEventRule`。
- 受击判定与 guide 规则 lazy-init 已有独立服务与独立测试承载点。

### 阶段十六：收口 battle 生命周期总编排壳层
#### 迁移内容
- 新增 `BattleLifecycleCoordinator`，统一承接原本仍留在 `BattleSession` 的生命周期总编排：
  - `battleState` 持有
  - `startBattle()` / `pauseBattle()` / `resumeBattle()` 状态机
  - `processActorTick(...)` 的 IN_PROGRESS gate
  - battle 主 tick 总顺序与 `deltaMillis` 计算
  - stop cleanup（`markStoppedInBattleThread + clearUnitToSessionBindings`）
- `BattleSession` 保留：
  - `start()/stop()` 的 actor runtime facade
  - `processBattleMessage(...)` 的协议处理 callback
  - phase facade（`processUnitTick/processPassiveTick/processEffectTick/processSpawnTick/processSightTick/processRobotAiTick`）
  - 线程边界、上下文持有与既有对外 API 签名不变
- `BattleActorRuntime.start(...)` 现改为直接接 `lifecycleCoordinator::processActorTick`；`stop(...)` 的 battle 线程内收尾也改为委托 coordinator。

#### 验证测试
- 新增 `BattleLifecycleCoordinatorTest`
- 回归 `BattleActorRuntimeTest`
- 回归 `BattlePlayerMembershipServiceTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`

### 验收标准
- `BattleSession` 不再直接持有 `battleState`、tick 统计字段与总 tick 顺序实现。
- battle 生命周期状态机、IN_PROGRESS gate、stop cleanup 已有独立 coordinator 承载点。
- actor runtime、玩家入场门禁与 battle 消息链路定向回归通过。

### 阶段十七：收口 manager 的 create/end/registry 壳层
#### 迁移内容
- 新增 `BattleSessionRuntimeFactory`：统一承接 `BattleInfo + BattleSession` 的创建/装配/启动，以及已存在 runtime 的刷新。
- 新增 `BattleSessionRegistry`：统一承接 `battleId->session`、`battleId->battleInfo`、`userId->battleId` 三类索引操作。
- `EnhancedBattleSessionManager.createBattleWithId(...)` 改为通过 factory + registry 组装 runtime，支持“占位 battle -> 实际 CreateBattle”覆盖刷新路径。
- manager 对外 API 保持不变（`create/add/remove/get/submit/end` 签名不变），现阶段优先完成内部壳层收口，避免调用方扩散改动。

#### 验证测试
- 新增 `BattleSessionRuntimeFactoryTest`
- 新增 `BattleSessionRegistryTest`
- 回归 `BattleActorRuntimeTest`
- 回归 `BattleLifecycleCoordinatorTest`
- 回归 `VirtualThreadBattleMessageHandlerMoveGateTest`

### 验收标准
- `EnhancedBattleSessionManager` 不再内联 battle runtime 的创建装配细节。
- create/end/user-battle 相关核心索引具备独立承载点（registry），并通过定向回归验证。

### 阶段十八：后续瘦身与去耦（增量拆分）
#### 拆分目标
- 在阶段十七验收通过的基础上，继续把 `BattleSession` 从“薄壳 + 少量残留逻辑”推进到“更纯粹的线程边界 facade”。
- 仍坚持 **外部 API 不变、battle 线程边界不扩散、每步可独立回归**。

#### 子项 A：效果链残留逻辑继续下沉
- 当前残留点：
  - `addEffectsFromCfgInternal(...)`
  - `addEffectsFromNextCfgsInternal(...)`
  - `isAddEffectsFromCfg4ArgsOverridden()`（4 参覆写兼容反射）
- 目标：
  - 抽出独立 facade/adapter（建议 `BattleEffectChainFacade`），由其统一承接深度控制、线程门禁与兼容反射判断。
  - `BattleSession` 仅保留对外签名和单行委托。

#### 子项 B：类型耦合残留外提
- 当前残留点：
  - `BattleSession.BattlePlayer`
  - `BattleSession.BattleState`
- 目标：
  - 外提为独立模型/枚举（例如 `battle/model/BattlePlayer`、`battle/model/BattleState`），
  - 清理 `BattlePlayerMembershipService`、`BattleLifecycleCoordinator` 对 `BattleSession` 内部类型的反向依赖。

#### 子项 C：线程门禁样板代码收口
- 当前残留点：大量 `shouldEnqueueToBattleThread() + submitCommand(...)` 的重复模板。
- 目标：
  - 在 `BattleSession` 内引入统一 gate helper（必要时演进为独立 `BattleThreadGateHelper`），
  - 保持行为不变前提下减少重复样板，提高可维护性。

#### 子项 D：运行时上下文残留抽离
- 当前残留点：
  - `rng/randomSeed`
  - `summonObjGuidSeq`
  - `uniqueEffectIdSeq`
- 目标：
  - 抽取 `BattleRuntimeContext`（或 `BattleIdSeedService`）统一托管随机与序列生成，
  - `BattleSession` 仅保留 facade 访问入口。

#### 建议执行顺序
1. 子项 C（低风险、快速减脂）
2. 子项 D（上下文归拢）
3. 子项 A（效果链 facade/adapter）
4. 子项 B（跨类签名变更面最大，最后做）

#### 阶段十八定向验证建议
- 编译/静态检查：`BattleSession`、`BattleLifecycleCoordinator`、`BattlePlayerMembershipService`、`BattleEffectChainService`。
- 回归用例：
  - `BattleActorRuntimeTest`
  - `BattleLifecycleCoordinatorTest`
  - `BattlePlayerMembershipServiceTest`
  - `EffectChainExpansionTest`
  - `EffectDependentStopOrderTest`
  - `VirtualThreadBattleMessageHandlerMoveGateTest`
















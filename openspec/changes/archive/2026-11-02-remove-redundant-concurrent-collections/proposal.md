## Why

2026-11-01 的 volatile 清理（归档 change `2026-11-01-audit-battle-thread-ownership`）已经确立口径：
battle 域可变状态 SHALL 有唯一 owner 线程，跨线程可见性 SHALL 由显式发布边或 command 通道保证，
volatile SHALL NOT 用作“不确定有没有并发就先加上”的防御性写法。
同一批代码里还有一类同源的防御性写法没有处理：**per-battle / per-unit 运行态容器上的并发集合**。

C++ 原件是 N+1 线程模型（每场战斗固定归属一个 actor 线程），battle 逻辑层**零锁**、零并发容器；
Java 侧把这些容器写成 `ConcurrentHashMap` / `ConcurrentHashMap.newKeySet()` / `CopyOnWriteArrayList`
属于同类防御性写法，并且比 volatile 更有害：

1. **掩盖越界写入**：容器本身线程安全，读者会误以为“可以跨线程写”，
   越界写入（心跳线程阶段推进、连接线程直写）因此更难被发现——与 volatile 清理要解决的问题一致。
2. **与已建立的 owner 线程口径冲突**：battle 域既然只允许 owner 线程读写，并发容器就是死重量。
3. **掩盖遍历顺序问题**：`BuffManager` 的注释就写着“allBuffs 是 ConcurrentHashMap，遍历顺序不稳定”，
   换成 HashMap 后顺序同样不稳定，真正的修法是确定性选择，而不是靠容器类型暗示。

实测基线（本次改动前）：`scene-server/src/main` 有 47 个文件、193 处并发结构使用。
逐类判定后：**22 个文件**是 per-battle / per-unit 运行态容器（挂在 `BattleSession` / `GameUnit` 上，
实例随战斗创建销毁），判定为冗余待删；**其余为全局跨 battle 线程共享结构**，判定为保留。

## What Changes

### 删除（per-battle / per-unit 运行态容器，22 个文件）

| 分组 | 文件 | 内容 |
|---|---|---|
| world 层 | `UnitRegistry`、`PlayerRegistry`、`BattlePlayerRuntimeService`、`BattlePlayerMembershipService` | 单位/玩家/英雄运行时索引，3+4+5+1 个 ConcurrentHashMap；getter 返回类型收敛为 `Map` |
| system 层 | `SightSystem`（36 处）、`BattleSpawnSystem`（8 处）、`MovementSyncSystem`、`SkillStateSyncSystem`、`ActionStateSyncSystem`、`RobotAiSystem`、`GuideBattleEventRule` | 视野增量、刷兵状态、同步快照、AI 行为树；`newKeySet()` 改 `new HashSet<>()`；方法形参类型由 `ConcurrentHashMap` 收敛为 `Map` |
| manager / model | `BattleMapNpcManager`、`BattleInfo` | 静态 NPC 与基地索引、玩家信息表 |
| 单位与效果 | `BuffManager`、`SkillManager`、`StatusEffectManager`、`GameUnit`、`HeroAttribute`、`GoodsUseSystem`、`MoveManager`、`NPCBehavior` | buff/debuff 表与监听器表；`CopyOnWriteArrayList` 改 `ArrayList` |
| 视野注册表 | `sight/registry/DefaultSightRegistryCenter` | 由 `SightSystem` 内 new，per-battle |

同时同步 31 个测试文件（构造实参、反射强转从 `ConcurrentHashMap` 改为 `Map`）。

### 保留（全局跨 battle 线程共享，15 类）

| 保留对象 | 理由 |
|---|---|
| `BattleSessionRegistry`、`UserNetRegistry`、`GateServerManager` | 进程级注册表，被多个 battle actor 线程与连接线程并发读写 |
| `BattleInbox`（`ConcurrentLinkedQueue`）、`BattleActorRuntime`（`AtomicBoolean`） | command 通道与生命周期标志，本就是跨线程发布点，属框架层例外 |
| `BattleFinishRulesService`、`BattleMovementAppService`、`MoveRejectStateSyncService`、`BattlePathCacheService` | Spring 单例，按 battleId / 玩家 guid 索引，多场战斗并发访问 |
| `config/*ConfigManager`（9 个）、`NavMapManager`、`PassiveSkillConfigManager`、`RobotAiConfigManager`、`SceneCfgSyncService` | 进程级配置表，容器线程共享且存在运行期刷新 |
| `RobotSkillMemory` 的 static map、`DamageCalculator` 的 static `AtomicBoolean` | static 全局，跨 battle 共享 |
| `BattleRuntimeContext` 与 `SightSystem` 的 `AtomicLong` ID 序列 | ID 唯一性是硬约束；在越界写入缺口 2（心跳线程创建单位）收口前，去掉原子性会直接产生重复 objGuid。**登记为后续收口项，不在本轮删除** |

## Impact

- 行为不变：删除的是“没有并发写入方时的并发保护”，battle 域稳态逻辑仍在 owner 线程串行执行。
- 风险对齐 volatile 清理：已登记的越界写入缺口（心跳线程阶段推进、连接线程生命周期写入）不再被并发容器掩盖，
  收口方向不变——走 command 通道，而不是恢复并发容器。
- 回归：`mvn -pl scene-server test` 全量 1033 个测试通过；`mvn -pl scene-server spotless:apply` 后 `spotless:check` 通过。
- 规范侧：为 `battle-thread-ownership` spec 增加两条需求（并发集合准则），
  并在 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 追加并发集合分类清单。

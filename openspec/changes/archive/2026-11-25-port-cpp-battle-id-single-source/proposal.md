> 2026-11-25 收尾说明：本文件 Why / Java 现状段落是 2026-10-30 的考古快照；其中描述的「两个 AtomicLong 发号器」「对账通道零命中」「两处本地兜底建战」均已由本 change 阶段 1-3 与归档 change `2026-10-31-remove-dead-battle-id-generator` / `2026-10-31-align-cpp-reject-duplicate-create-battle` 收敛删除。本轮为收尾（回归 / 文档 / 归档），逐项实证与归属见 tasks.md。

## Why

C++ 的 `battleId` 是**跨进程主键**：CS 用它索引 `m_cAllBattleMap`、SS 用它做 actor 路由与战斗表键、
GS/GC 进战斗/选英雄/结算都带它。因此 C++ 把它收敛成**单点分配**——只有 `CCSBattleMgr::GenerateBattleID()`
（`++m_un64MaxBattleID`，`CentralServer/CSBattleMgr/CSBattleMgr.h:41`，初值 0 见 `CSBattleMgr.cpp:21`），
匹配 / 房间 / 引导三个建战入口共用这一计数器；SS 侧**从不产号**，只消费 CS 下发的
`battleid()`（`SSBattleMgr_CSMsg.cpp:38-40/46-52`，重复即 ELOG 返回）；CS 计数只存在于内存，
靠 `SSToCS::SyncAllBattleInfo` 在 SS（重）连时做「续号 + 清孤儿」（`SSBattleMgr_MsgPoster.cpp:17-36`
→ `CSBattleMgr_SSMsg.cpp:35-45`）。

Java 现状与之偏离，且已经产出实际风险：

1. **两个互不相干的发号器**：`central-server` 的 `BattleManager.java:52`（`AtomicLong(1000)`，房战）
   与 `MatchmakingService.java:69`（`AtomicLong(System.currentTimeMillis())`，匹配）。
   两者值域分离只靠起点取值的巧合，任一处改起点即撞号；将来若合并 battle 表会直接冲突。
2. **对账通道完全没有**：`SSToCS::SyncAllBattleInfo`（msgId 8229）在 `common/src/main/proto/SSToCS.proto:257`
   已有定义，但 Java 全库既无生产者也无消费者 ⇒ CS 重启后号段不续，SS 重启后孤儿战斗无人清理。
3. **由此催生两处 C++ 没有的本地兜底建战**：`BattleService.java:168-175` 与
   `EnhancedBattleSessionManager.java:517-520`，造出 CS 侧不存在的战斗，结算/统计可能对不上账。
4. `scene-server` 还留了一个只做 `updateAndGet(max)` 的 `battleIdGenerator`
   （`EnhancedBattleSessionManager.java:41/69`），容易被人误读成「SS 也能产号」。

若不收敛，后续任何「按 battleId 对账 / 持久化 / 多 SS 部署」的工作都要先绕开这两套号段。
本轮按 A6（完整复刻 C++ 语义）把 C++ 的单点分配 + 对账一次性移植到位。

## What Changes

- **新增 CS 侧唯一 battleId 发号器**：由 `CentralBattleConfiguration` 显式工厂构造、编译期 DI 图持有的进程级单例
  （对齐 `CCSBattleMgr::GenerateBattleID()` 的单计数器语义；去 Spring Boot 目标态，SHALL NOT 引入
  `@Component` / `@Autowired`），替代 `BattleManager` 与 `MatchmakingService` 里各自的那一个 `AtomicLong`。
- **匹配 / 房间 / 引导三条建战入口统一走该发号器**（对齐 C++ `CSBattleMgr_AskHandler.cpp:33/:280` 与
  `CSUserMgr_GCGuideMsg.cpp:87` 三入口共用一计数器的语义）。
- **补齐 `SSToCS::SyncAllBattleInfo` 对账**：SS 在（重）连后上报 `{playbattle[], maxbattleid}`
  （只报 `eSSBS_Playing` 的战斗，`maxbattleid` 取 SS 上见过的最大 battleId）；CS 侧按 C++ 做两步——
  用 `playbattle` 差集清理孤儿战斗（`OnFinish(NULL)` 语义），再用 `maxbattleid` 拉高发号器计数。
  协议与 msgId（8229）已存在，**不新增/不修改 proto**。
- **删除 `scene-server` 的发号能力**：`EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator`
  与 `:69` 的 `updateAndGet`。
- **删除两处自造兜底建战**：`BattleService#ensureBattleForEnter` 与 EnterBattle 早于 CreateBattle 的
  占位 session 创建。**BREAKING（内部行为）**：此前依赖兜底才能走通的时序（EnterBattle 先到）将改为
  由「建战时序保证 + 对账」兜住；删除前必须先落地对账与时序保障，否则表现为 `TrySelectHero` 永久超时。
- **行为变更（非协议变更）**：battleId 取值序列从「1000 起 / 时间戳起」变为单一计数器的连续序号；
  对外线格式、消息 ID、字段含义一律不变。

## Capabilities

### New Capabilities

- `battle-id-allocation`：跨进程 `battleId` 的单点分配规则（谁产号、起点、三入口共用）、
  SS 侧「只消费不产号」的约束、`SSToCS::SyncAllBattleInfo` 的续号与孤儿战斗清理语义，
  以及对「SS 不得本地建战」的禁止性要求。

### Modified Capabilities

（无。`match-battle-creation` 的既有需求「匹配达成后 SHALL 建战并下发 `CSToSS.CreateBattle`」
不受影响；`battle-object-id-allocation` 只约束 battle **内** objguid/effectId，与跨进程 battleId 正交。）

## Impact

- **代码**：`central-server`（新增发号器与 `SyncAllBattleInfo` 处理，改 `BattleManager` /
  `MatchmakingService` 两处产号点）、`scene-server`（删除 `battleIdGenerator` 与两处兜底建战，
  新增 SS 侧对账上报）、`common`（反序列化器注册与 handler 注册，复用既有 proto 消息）。
- **架构原则**：触及 **A2**（发号器由显式工厂 / 编译期 DI 图构造并持有，SHALL NOT 引入 Spring 容器注解或 `getInstance()` 桥接）、
  **A6**（完整复刻 C++ 语义，且**不**移植 `SceneServer/SSBattleMgr.cpp:25` 的 `m_un64MaxBattleID`
  死字段）、**A8**（沿用既有 `SSToCS::SyncAllBattleInfo` 契约，不自行改字段/改线格式）、
  **A5**（新增 8229 这条 CS↔SS 消息的路由必须按 `(namespace, msgId)` 唯一归属，不得与既有 handler 抢）。
- **无刻意偏离原则之处**；唯一需要评审关注的风险是「删除兜底建战」会改变 EnterBattle/CreateBattle
  乱序时的行为，实施顺序（先对账、后删兜底）将写进 tasks 作为硬约束。
- **测试**：需补发号器单点/续号、孤儿清理、删兜底后建战时序三组定向回归；
  `central-server` 与 `scene-server` 各自 `mvn test`。

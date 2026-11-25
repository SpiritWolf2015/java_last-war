> 2026-11-25 收尾说明：本文件 Context / Decisions / Risks 是 2026-10-30 的设计快照。D1 与架构原则表第 9 行的「Spring bean / @Component」口径已按去 Spring Boot 目标态订正为「显式工厂 + 编译期 DI 图」；D7 的「联调通过后才删兜底」时序已被归档 change 提前完成（兜底已删），本轮以定向测试 + 全量回归 + 运行日志实证承接，真机复验留待人工联调。逐项实证见 tasks.md。

## Context

C++ 里 `battleId` 是跨进程主键：CS 用它索引 `m_cAllBattleMap`、SS 用它做 actor 路由与战斗表键
（`BattleLogicThreadActor.cpp:54/80` 的 `m_BattleID2ActorIDMap`）、GS/GC 在进战斗 / 选英雄 / 结算里都带它。
因此 C++ 把它设计成**单点分配**：

- 唯一发号器 `CCSBattleMgr::GenerateBattleID()` = `++m_un64MaxBattleID`
  （`CentralServer/CSBattleMgr/CSBattleMgr.h:41`，初值 0 见 `CSBattleMgr.cpp:21`）
- 匹配 / 房间 / 引导三入口共用（`CSBattleMgr_AskHandler.cpp:33`、`:280`、`CSUserMgr_GCGuideMsg.cpp:87`）
- SS **不产号**，只消费下发值（`SSBattleMgr_CSMsg.cpp:38-40/46-52`）
- 计数只在内存，靠 `SSToCS::SyncAllBattleInfo`（`SSBattleMgr_MsgPoster.cpp:17-36` ←
  `SSBattleMgr.cpp:121-122`）在 SS（重）连时续号 + 清孤儿（`CSBattleMgr_SSMsg.cpp:31-45`）

Java 现状（2026-10-30 考古，见 `docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-battleId来源与CS-SS对账.md`）：

- `central-server`：`BattleManager.java:52`(`AtomicLong(1000)`) 与
  `MatchmakingService.java:69`(`AtomicLong(System.currentTimeMillis())`) **各发各的号**
- `scene-server`：`EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator` 只做
  `updateAndGet(max)`（`:69`），不产号但容易被误读成第二条来源
- `SSToCS.SyncAllBattleInfo`（8229）在 `common/src/main/proto/SSToCS.proto:257` **已有定义**，
  但 Java 全库既无生产者也无消费者
- 因为没有对账，才长出两处 C++ 不存在的兜底建战：`BattleService.java:168-175` 与
  `EnhancedBattleSessionManager.java:517-520`

## Goals / Non-Goals

**Goals:**

1. Java 侧 `battleId` 只有一个发号点（CS），对齐 C++ 单点分配语义。
2. 补齐 `SSToCS.SyncAllBattleInfo` 对账：续号 + 孤儿战斗清理。
3. 删除 `scene-server` 的发号能力与两处自造兜底建战。
4. 保持对外线格式、消息 ID、字段语义不变（复用既有 8229 契约）。

**Non-Goals:**

- **不做持久化发号**（DB / Redis 序列）。C++ 计数只在内存，靠对账续号；持久化会引入新依赖，
  与本轮「复刻 C++」目标不符。
- **不解决多 CS 实例并存**。C++ 同样假设单 CS 发号；多活部署需要另一套发号方案，另行开 change。
- **不改 `CSToSS.CreateBattle` / `SSToCS.CreateBattleResponse` / `FinishBattle` 的字段或 ID**。
- **不动 battle 内 objguid / effectId**（属 `battle-object-id-allocation`）。
- **不移植 `SceneServer/SSBattleMgr.cpp:25` 的 `m_un64MaxBattleID`（初值 1）——该字段在 C++ 全仓
  除初始化外无任何使用点，是死字段**（A6）。

## Decisions

### D1 · 新增唯一发号器 Bean，删除两个 AtomicLong

**选择**：`central-server` 新增由 `CentralBattleConfiguration` 显式工厂构造、编译期 DI 图持有的进程级单例发号器（SHALL NOT 引入 Spring 容器注解），`BattleManager` 与
`MatchmakingService` 持有同一实例，各自删除 `AtomicLong` 字段。

**备选**：(a) 保留两个 `AtomicLong` 但共享同一个 `AtomicLong` 引用；(b) 把发号塞进
`MatchmakingService` 再让 `BattleManager` 调它。

**理由**：(a) 仍留下「两个入口各自持有」的误解空间；(b) 让房战依赖匹配服务，违反 SRP 且形成
不必要的跨模块耦合（`BattleManager` 是 `CCSBattleMgr` 的对位，房战/匹配/引导都该向它要号）。
单一实例同时满足 A2（由图 / 显式工厂持有进程级单例、SHALL NOT 静态反查）与 A6（一一对应 C++ 的 `GenerateBattleID()`）。

### D2 · 计数器初值 0、首个 battleId = 1，不新增配置项

**选择**：硬编码初值 0，前自增，首个发出值为 1；不新增任何配置项（去 Spring Boot 目标态下配置由 XML 提供，本发号器无需配置）。

**备选**：沿用 Java 现有的 1000 起点，或做成可配置。

**理由**：C++ 是硬编码 0（`CSBattleMgr.cpp:21`），A6 要求复刻语义；battleId 不持久化，
进程重启即归零并由对账拉高，起点取多少没有工程价值。加配置项只会多出「配置缺失兜底」面，
与项目「不为缺失加兜底」的一贯取向相悖。

### D3 · 对账触发点复用建链/重连回调，不做周期重发

**选择**：在 `scene-server` 注册 CS 连接的 `onConnected` 回调处触发一次上报
（`ServerConnectionManager.registerServerConfig(serverType, config, onConnected)`，
`common/.../connection/ServerConnectionManager.java:364`）。

**备选**：起一个定时任务周期性上报。

**理由**：C++ 正是由 `EVT_SS2CS_SyncAllGameInfo`（即建链/重连事件）触发
（`SSBattleMgr.cpp:121-122`），没有周期重发。周期上报会凭空增加消息量，且 C++ 无此语义。

### D4 · 上报内容严格照抄 C++ 的两个口径

`playbattle` 只放**进行中**的战斗；`maxbattleid` 取本进程**见过的最大 battleId**（遍历全部战斗取
最大值，不只看进行中的），对齐 `SSBattleMgr_MsgPoster.cpp:20-34`。

**理由**：`maxbattleid` 的用途是让 CS 计数越过已发出的号，若只统计进行中的战斗，
已结束但号更大的战斗会漏掉，续号保护失效。

### D5 · 孤儿清理只做「结束 + 从 CS 战斗表移除」，不触发玩家结算

**选择**：CS 收到对账后，把差集战斗按 `OnFinish(NULL)` 语义结束并移除，不重复走奖励/成就/
战绩结算。

**理由**：C++ 的 `OnFinish(NULL)`（`CSBattleMgr_SSMsg.cpp:37`）是清理动作，不带结算语义；
若 Java 复用 `FinishBattle` 结算链，可能与 SS 已上报过的结算双算。该点需与既有
`battle-finish-rules` spec 复核（见 Open Questions）。

### D6 · 复用既有 8229 契约与两条既有线格式

SS→CS 走服务器间 `ServerMessage(msgId, payload)`（`sendServerMessage`），客户端线格式不涉及；
`SSToCS.SyncAllBattleInfo` 字段与 msgId 已存在，**不改 proto**（A8）。

### D7 · 删除兜底建战放在最后一步，且以联调通过为前置

**选择**：先落地发号器与对账（阶段 1/2），确认 `robot-client` 全流程不再出现
`TrySelectHero` 超时后，才删除 `BattleService#ensureBattleForEnter` 与
`EnhancedBattleSessionManager` 的占位 session 创建。

**理由**：兜底是对账缺失的止血，提前删会把「建战消息乱序」从「静默降级」变成「流程挂死」。

> 2026-11-25 实证：本条「先联调、后删兜底」时序已被后续 change 倒置——`2026-10-31-align-cpp-reject-duplicate-create-battle` 已删除两处兜底并归档、`2026-10-31-remove-dead-battle-id-generator` 已删除 SS 侧水位。本轮不再恢复兜底，改以「定向测试 + 全量回归 + 8229 对账运行日志实证」承接；真机全链路复验留待人工联调（见 tasks.md 4.1/4.2）。

## Risks / Trade-offs

- **[删兜底后建战消息乱序会挂死]** → 阶段 2 完成后用 `robot-client` 跑完整链路验证；
  未通过则保留兜底并另开 change 处理时序，不强行删。
- **[孤儿清理可能与既有结算冲突]** → D5 只做内存清理；实施时复核 `battle-finish-rules` spec，
  有冲突以既有 spec 为准并回写本 change。
- **[CS 重启而 SS 先连、或 SS 上无战斗时拿不到高位号]** → 与 C++ 同弱点
  （`maxbattleid` 为 0 时无续号）。本轮不额外发明兜底；如需更强保证另行开 change。
- **[8229 handler / 反序列化器归属]** → 按 A5 必须唯一归属：只在 `central-server` 注册
  peer=SS 的 handler 与反序列化器；若已存在同 msgId 注册 SHALL 视为错误而非静默覆盖。
- **[battleId 取值序列变化]** → 从「1000 起 / 时间戳起」变为单一连续序号；
  无持久化依赖，风险限于日志与人工对照，回滚成本低。

## Migration Plan

分三次提交，每步可独立回滚：

1. **阶段 1（发号收敛）**：新增发号器 bean；`BattleManager` / `MatchmakingService` 改为注入，
   删除各自 `AtomicLong`。此步对外可观测变化只有 battleId 取值序列。
2. **阶段 2（对账）**：`central-server` 注册 8229 的反序列化器与 peer=SS handler；
   新增对账服务做续号 + 孤儿清理；`scene-server` 新增上报服务并挂到 CS 建链/重连回调。
3. **阶段 3（删自造逻辑）**：删除 `EnhancedBattleSessionManager` 的 `battleIdGenerator` 与
   `:69` 的 `updateAndGet`；删除两处兜底建战，改为「未知 battleId 拒绝 + 告警」。

**回滚**：阶段 3 单独 commit，出问题直接 revert 即可恢复兜底；阶段 1/2 回滚只需恢复 `AtomicLong`
或摘掉 handler 注册，均不改协议。

## Open Questions

1. **引导建战入口**（2026-10-30 已决策：**不在本 change 范围，记为后续 change**）：
   `central-server` 未检索到 `GUIDE1` 相关建战代码，`scene-server` 只在
   `BattleSessionRuntimeFactory:153` 按 `GUIDE1` 选 runtime；而 C++ 引导战由 CS 发号并下发
   `CreateBattle`（`CSUserMgr_GCGuideMsg.cpp:87`）。
   本 change 只把发号器开放成唯一来源（引导入口一旦补上即走同一个 `BattleIdGenerator`），
   「补 CS 侧引导建战入口」另开 change 处理。
2. **孤儿清理是否可复用既有 finish 路径**：需复核 `openspec/specs/battle-finish-rules/spec.md`；
   本设计暂按「只清理、不结算」实施。
3. **是否需要对账重发**：若联调发现 SS 重连事件在 all-in-one 起步阶段早于 CS handler 就绪，
   需评估补一次延迟重试（C++ 无此语义，倾向不加）。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | 只做一件事（SRP） | 满足：发号器只发号；对账服务只做续号+清孤儿；上报服务只组装消息；handler 只做反序列化 + 单行委托 |
| 2 | 扩展而非修改（OCP） | 满足：新增三个类承接新能力；对既有类的改动是「换发号来源」与「删除自造逻辑」，不塞新分支 |
| 3 | 子类可替换（LSP） | 不涉及继承 |
| 4 | 依赖接口/抽象（DIP） | 满足：`BattleManager` / `MatchmakingService` 依赖注入的发号器，不 new、不取静态实例 |
| 5 | 接口精简（ISP） | 满足：发号器只暴露 `next()` 与 `raiseTo(max)` 两个方法 |
| 6 | 不必要的跨层访问（LoD） | 满足：handler 只依赖对账服务；对账服务只依赖战斗表持有者与发号器 |
| 7 | 继承 vs 组合（CARP） | 不涉及继承 |
| 8 | `BattleSession` 只做门禁 + 单行委托（A1） | 不涉及 `BattleSession` 新增逻辑；本轮只删除 `EnhancedBattleSessionManager` 里的自造兜底，`BattleSession` 本身不改 |
| 9 | 无 `static INSTANCE` / `getInstance()`（A2） | 满足：发号器由 `CentralBattleConfiguration` 显式工厂构造并注入，SHALL NOT 引入 Spring 容器注解；不新增任何静态单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不涉及新起线程；对账上报在既有建链回调线程内同步发送（与 `GateServerConnector.onConnected` 既有做法一致） |
| 11 | 不为服务发现/配置缺失加兜底（A4） | 满足：不新增配置项；对账拿不到高位号时不做「猜一个更大值」的兜底，与 C++ 同行为 |
| 12 | 路由唯一归属 `(namespace, msgId)`（A5） | 满足：8229 只在 `central-server` 注册一次；实施前 SHALL 校验无同 msgId 既有注册，冲突则报错 |
| 13 | 完整复刻 C++、不照抄死代码（A6） | 满足：发号/只消费/对账三步均按 C++ 行号对齐；明示**不**移植 `SSBattleMgr.cpp:25` 的死字段 |
| 14 | battle 内 ID 对齐 C++（A7） | 不涉及：本轮只动跨进程 `battleId`；battle 内 objguid 仍由 `battle-object-id-allocation` 约束，不含 battleId 前缀 |
| 15 | 线格式/序列化按既有契约（A8） | 满足：复用 `SSToCS.proto:257` 既有消息与 msgId 8229，走服务器间线格式；不改 proto、不引入 msgpack |
| 16 | 不触碰只读外部源码（A9） | 满足：只改 `java_last-war`；`cpp_lastwar` 仅 Read/Grep 引用 |

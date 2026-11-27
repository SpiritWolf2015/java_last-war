# Design：建战全链路激活（实施阶段）

## 定位

本 change 是前序归档 change `2026-11-26-wire-central-battlemanager-dependencies`
「越界登记」的落点，按 `移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际
有缺口的，SHALL 另开 change 登记，不静默放过」建立。

2026-11-26 用户裁定：**本轮只建登记态 change**，不写 Java 代码，保持 ACTIVE 待后续排期；
实施阶段口径为「删除死工厂 + C++ 语义纳入本 change」。登记态 `skip_specs: true` 不改变
任何 spec 契约。2026-11-27 用户裁定进入实施阶段：`skip_specs: true` 已移除，按
`tasks.md` 分阶段落地，每阶段独立验证、独立本地 commit（不 push）。

## 依赖与前序状态

- 已完成（已归档）：`BattleManager` → `MatchmakingService` / 三个 battle handler /
  `BattleReconciliationService` 的显式注入；三个 handler 写入经具名顶层 command
  收口到全局 actor；`di_contract_allowlist.txt` 销项至 57 条。
- 本 change 只登记剩余缺口，SHALL NOT 回退或重复前序 change 的接线结果。

## 实证证据（2026-11-26）

### 缺口 A：`MatchmakingService` 上游依赖

| 字段 | 声明 | 关键使用点 | 后果 |
|---|---|---|---|
| `battleIdGenerator` | `:60` | `:514` `battleIdGenerator.next()` | `createBattle` 首句 NPE |
| `matchMgr` | `:71` | `:95` `matchMgr.setMatchedHandler(this)` | `init()` 不注册回调，`onBattleMatched` 永不触发 |
| `userStatusService` | `:70` | `:107` / `:113` / `:610` | 建队 / 金币查询恒失败 |
| `mapLogicCfgManager` | `:72` | `:127` | `handleCreateMatchTeam` 恒拒 |
| `centralServerConnector` | `:434` | `:487` / `:699` / `:771` | `createBattle` 入口 `getConnectionManager()` NPE |
| `sceneServerRegistry` | `:436` | `:686` / `:690` / `:730` / `:761` | 恒走 legacy `trySendMsg` 分支 |
| `heroOwnershipService` | `:438` | `:649` | 可选英雄列表恒空 |
| `defaultGateServerId` | `:47` | `:644` / `:675` | 默认 0；真值 `ServerConfig.xml:25 <gate.server.id>1</gate.server.id>` |

`MatchmakingService` 的写入（`createBattle` / `registerBattleSnapshot`）跑在
`CentralProcessGraphEntry` 注册的 `ProcessMatchingTask` / `UpdateMatchMgrTask`
（globalActor periodicTask）owner 线程上，注入即可，SHALL NOT 再包一层 command。

### 缺口 B：`BattleManager` 业务依赖

`BattleManager.java:28-49` 的 `config` / `userService` / `battleSettlementService` /
`battleIdGenerator` / `sceneServerRegistry` / `matchMgr` 全零注入：
`markPlayersInBattle` / `rollbackPlayersToLobby`（`userService`）、
`completeBattleFromSceneResult`（`battleSettlementService`）、
`releaseBattleSlot`（`sceneServerRegistry`）、`recycleMatchPlayers`（`matchMgr`）
即使被调用也空转。

### 缺口 C：构造链断裂

- `CentralMiscConfiguration` 全库零调用（死工厂）：`sceneServerRegistry()` `:49`、
  `heroOwnershipService(...)` `:77`、`matchMgr(...)` `:90` 等工厂从未被
  `CentralRuntimeBootstrap` 调用。
- `SsAskRegisteHandler.java:27` 的 `sceneServerRegistry` 零注入，`:61` 注册分支恒跳过，
  `SceneServerRegistry.hasInstances()` 恒 false。
- `JdbcUserHeroRepository(JdbcTemplate)`、`MatchAiFillWaitConfig`、
  `BattleSettlementService`、`BattleRewardProperties` 生产装配零构造。
- `BattleSettlementService.java:64-70` 的 4 个业务依赖全零注入。

### 缺口 D：battleId 单点发号

`CentralRuntimeBootstrap.java:214` 只 `new BattleIdGenerator()` 一次并注入对账服务；
`MatchmakingService.java:60` 与 `BattleManager.java:43` 的同名字段仍为 null。
C++ `CCSBattleMgr::GenerateBattleID()` 是 CS 侧唯一发号点，三处 SHALL 共享同一实例。

### C++ 语义实证结论（2026-11-27 只读考古，token=cs）

只读考古 `cpp_lastwar/CentralServer/`，结论如下（引用一律绝对路径，C++ 目录 SHALL NOT 写入）：

- **匹配节拍**：`CSBattleMgr/CSUserDBDataStruct.h:604` 定义
  `const UINT16 c_matcherDelay = 100`；`CSBattleMgr/CSBattleMgr.cpp:34-36` 的
  `CCSBattleMgr::Initialize()` 只注册**一个**周期定时器
  `std::bind(&CCSMatchMgr::Update, m_pMatchMgr, ...)`，周期即 `c_matcherDelay`；
  `CSBattleMgr/BattleMatcher/src/CMatchMgr.cpp:141-150` 的
  `Update(int64_t tUTCMilsec, int64_t tTickSpan)` 接收毫秒参数并遍历全部匹配列表触发判定。
  即 C++ 只有单个 100ms 匹配判定定时器，不存在第二个匹配定时器；Java 现存的
  1000ms / 2000ms 是 10 倍偏差。Java 的 `ProcessMatchingTask`（`waitingPlayers` 队列）
  在 C++ 全库无对应调用点，属 Java 自造并行路径；本轮只收敛节拍数值，按 A6
  「禁止照抄 C++ 无调用点的死代码」应另开 change 清理，SHALL NOT 在本 change 静默删除。
- **GSID 基准**：`CSBattleMgr/CSKernel.cpp:62` 从
  `cpp_lastwar/conf/CSConfig/CSKernelCfg.xml` 的 `<GSBaseIndex>`（值 **30000**）读取
  `m_sCSKernelCfg.un32GSBaseIdx`；`CSBattleMgr/Net/SceneSession.cpp:34` 把它下发为
  `CSToSS.AskRegisteRet.basegsid`；`CSKernel.cpp:314` 用 `GSID - un32GSBaseIdx` 换算
  `m_pcGSInfoList` 索引，`Net/GateSession.cpp:69` 同理。即 GSID 基准在 C++ **只有一个
  配置来源**（`GSBaseIndex`），不是硬编码常量。Java 单 Gate 部署下的对应单一真值是
  `common/src/main/resources/ServerConfig.xml:25` 的 `gate.server.id`（值 1）：
  `GateRuntimeBootstrap.java:113` 读它并经 `GateServerConnector.java:85` `.setGsid(...)`
  向 Scene 注册，全链路自洽。C++ 的 30000 与 Java 的 1 是部署形态差异，
  SHALL NOT 把 30000 硬塞进 Java。
- **【待确认】**：`scene-server` 全库 Grep `basegsid` 零命中，即 Java 的
  `AskRegisteRet.basegsid` 目前无消费方；三处同源后是否需补 SS 侧消费，留真机联调
  （tasks 8.1）实证，SHALL NOT 写成确定结论。

## 决策

**D1 · 分阶段实施顺序**。SHALL 按「进程级对象构造 → 字段注入 → 单点发号与 GSID
配置 → C++ 语义对齐与 spec delta → 定向测试 / 真红 / 全量回归 → 真机联调」推进，
每阶段独立验证、独立本地 commit（不 push）。SHALL NOT 在缺口 0 章实证复核前动代码。

**D2 · 删除零调用死工厂**（用户 2026-11-26 裁定）。`CentralMiscConfiguration` 全库
零调用，按 A6「无死代码」SHALL 删除该类，由 `CentralRuntimeBootstrap` 直接构造
`SceneServerRegistry` / `MatchMgr` / `HeroOwnershipService`；SHALL NOT 保留死工厂
做「接线复用」，SHALL NOT 用 `getInstance()` / 容器反查 / 反射字段注入（A2 / D3 约束）。
2026-11-27 用户裁定：实测发现的 `CentralBattleConfiguration`（同类零调用死工厂）
SHALL NOT 在本轮一并删除，另开 change 登记，不静默扩本轮范围。

**D3 · C++ 语义对齐纳入本 change**（用户 2026-11-26 裁定）。匹配节拍与 GSID 基准
的 C++ 考古 / 对齐 SHALL 在本 change 内完成，SHALL NOT 另开 change；实施阶段 SHALL
移除 `skip_specs: true` 并补对应 spec delta（见「实施阶段前置动作」）。
2026-11-27 考古已完成：`skip_specs: true` 已移除，两条 spec delta
（`specs/match-cadence-alignment/`、`specs/gsid-single-source/`）已落盘；
节拍按 C++ 结论收敛到 100ms，GSID 按「单一配置来源」收敛到 `gate.server.id`。

**D4 · battleId 全局单实例**（A7）。`BattleIdGenerator` SHALL 由
`CentralRuntimeBootstrap` 构造一次，注入 `MatchmakingService` / `BattleManager` /
`BattleReconciliationService` 三处；SHALL NOT 各自 `new`。

**D5 · GSID 单一来源**（A8 / 配置单一来源）。`defaultGateServerId` SHALL 从
`ServerConfig.xml` 的 `gate.server.id` 读取；`SsAskRegisteHandler.BASE_GS_ID`
硬编码 SHALL 收敛到同一配置键，SHALL NOT 维护第二套常量。C++ 实证（见
「C++ 语义实证结论」）表明 GSID 基准在 C++ 也是单一配置来源 `GSBaseIndex`（30000），
Java 的 1 是单 Gate 部署形态下的同一角色值；本 change 治理的是「第二套常量 / 默认 0」，
SHALL NOT 改动协议里的 GSID 数值。

**D6 · 不新增跨线程写入**。`MatchmakingService` 写入已在 globalActor owner 线程；
`BattleManager` 的写入经前序 change 的 command 收口。本 change SHALL NOT
恢复 `ConcurrentHashMap` / `AtomicLong`，SHALL NOT 引入新的连接线程直写（对齐
`战斗内线程安全与零额外加锁规则.md` §10.4）。

**D7 · 单独真机验证**。激活的是从未跑过的建战 / 结算 / 回滚 / 超时兜底流程，
属重大行为变更，SHALL 单独跑 robot-client 全流程联调并抓 `BATTLE_FLOW` /
`BATTLE_FINISH` 运行日志实证，SHALL NOT 与契约治理混在同一批次。

## 实施阶段前置动作（进入编码前 SHALL 先完成）

1. 重做 0 章实证复核（防止其它 change 已顺手接线）—— **2026-11-27 已完成**，
   5 项全部确认零注入，见 `tasks.md` 0.1–0.5。
2. 删除 `.openspec.yaml` 的 `skip_specs: true`，补 `specs/` delta：
   匹配节拍对齐 requirement（含 `#### Scenario:`）与 GSID 单一来源 requirement；
   每个 Scenario SHALL 在 `tasks.md` 有对应命名验收项 / 测试任务（openspec config.yaml
   tasks rules）—— **已完成**，两条 delta 含 S1–S4，映射见 `tasks.md`。
3. 按 D3 完成 C++ 考古（`cpp_lastwar/CentralServer/`，只读），结论按
   `移植文档沉淀规则.md` 以 token=`cs` 回写 `docs/cppToJava/servers/central/` ——
   考古已完成，结论见本文件「C++ 语义实证结论」；知识库回写由 tasks 7.2 派
   `doc-syncer` 执行。

## Risks

- 激活后可能暴露结算 / 回滚 / 匹配状态机的历史缺陷（此前被 null 短路掩盖），
  需按真机日志逐条排查。
- 消息处理由「恒短路」改为真实流转，下行时序与现有单测断言可能需同步调整。
- `BattleManager` 集合已降级为 `HashMap`，接线 SHALL 严格保证单 actor 线程写，
  否则有 `ConcurrentModificationException` 风险。
- C++ 匹配节拍与 Java 现存 1000ms 的偏差若一并收敛，属行为变更，SHALL 单独评估。
  2026-11-27 用户裁定按 C++ 结论收敛（100ms），行为变更已单独评估并经 spec delta
  的 S1 / S2 锁定。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 待实施核对：装配只改构造与注入，SHALL NOT 往 `MatchmakingService` / `BattleManager` 加业务算法。 |
| 2 | OCP | 待实施核对：新增具名配置读取 / 工厂调用，不改 `SimpleMessageHandler` 契约。 |
| 3 | LSP | 不适用，无继承体系新增。 |
| 4 | DIP | 满足：依赖构造注入与窄接口，SHALL NOT 传全局 actor 本体给业务 Manager。 |
| 5 | ISP | 满足：沿用既有 `BattleMatchedHandler` 等窄接口。 |
| 6 | LoD | 满足：启动壳显式装配，业务类不与图入口互相反查。 |
| 7 | CARP | 满足：组合复用，无继承。 |
| 8 | A1 BattleSession 边界 | 不涉及，改动限于 central-server。 |
| 9 | A2 单例 / 无 Spring | 满足：SHALL NOT 引入 `getInstance()` / 容器反查 / Spring 注解；SHALL 删除零调用死工厂。 |
| 10 | A3 虚拟线程 | 满足：不新起线程，复用既有全局 actor；SHALL NOT 用 `Thread.ofVirtual()`。 |
| 11 | A4 无静默降级 | 满足：null 短路 SHALL 被真实接线取代，不保留静默返回。 |
| 12 | A5 路由唯一归属 | 涉及：`SceneServerRegistry` 注入后 SHALL 按 (ssid, channel) 唯一归属，歧义报错不误投。 |
| 13 | A6 完整移植 / 无死代码 | 满足：D2 删除 `CentralMiscConfiguration` 死工厂；接线后 SHALL 复核 `createBattle` 等零调用点方法是否属死代码。新增：`ProcessMatchingTask`（C++ 无对应）与 `CentralBattleConfiguration`（零调用）两处按 A6 另开 change 登记，SHALL NOT 静默扩本轮范围。 |
| 14 | A7 battle 内 ID | 满足：D4 三处共享单发号器，对齐 C++ 单点发号。 |
| 15 | A8 线格式 / msgpack | 涉及：D5 GSID 单一来源，SHALL NOT 维护第二套常量、SHALL NOT 改动协议 GSID 数值。 |
| 16 | A9 外部源码只读 | 满足：C++ 考古只读 `cpp_lastwar`，SHALL NOT 写入。 |
| 17 | A10 一文件一主体 / 禁 lambda | 满足：新增类各自独立文件，SHALL NOT 用 lambda / 匿名类 / enum-switch。 |
| 18 | A10 P1/P5/P6 结构变更 | 登记：接线涉及新增字段与方法（P1），SHALL 按停服更新发布，SHALL NOT 走热更 patch。 |

## 【待确认】

- ~~C++ `c_matcherDelay` 与 Java 匹配节拍的最终对齐口径~~ **已实证定稿**：C++ 单个
  100ms 定时器，Java 两个匹配任务均收敛为 100ms（见「C++ 语义实证结论」）。
- ~~GSID 基准是否只有 `gate.server.id` 一个来源~~ **已实证定稿**：C++ 侧是
  `CSKernelCfg.xml` 的 `GSBaseIndex`（30000）单一来源；Java 侧对应 `gate.server.id`（1）
  单一来源，数值差异属部署形态差异（见「C++ 语义实证结论」）。
- `AskRegisteRet.basegsid` 在 `scene-server` 全库零消费点，三处同源后是否补 SS 侧消费
  留【待确认】，须真机联调实证，SHALL NOT 写成确定结论。
- 真机 robot-client 全流程联调与 `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志实证，
  AI 无法代跑，留待人工；SHALL NOT 写成「全链路已激活」。

## 文档沉淀声明

登记态不产生 C++ 语义结论，本轮不派 doc-syncer。实施阶段已产生 C++ 语义结论，
SHALL 按 `移植文档沉淀规则.md` 以 token=`cs` 回写 `docs/cppToJava/servers/central/`
（tasks 7.2）；无 C++ 语义变更的部分 SHALL 在归档说明里注明。

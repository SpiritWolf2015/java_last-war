## Context

C++ `CCSBattleMgr::OnMsgFromSS_AllBattleInfo`（`CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`）四步：

1. `:19-26` 只收集 `pBattle->GetSSID() == piSSInfo->GetSSID()` 的战斗（**归属过滤**）；
2. `:28-33` 按 `playbattle` 从集合里 erase 仍在进行中的；
3. `:35-40` 剩下的判为孤儿 → `OnFinish(NULL)` + `erase` + `delete`；
4. `:42-45` `if (pRecvMsg->maxbattleid() > m_un64MaxBattleID)` 抬发号器（**无归属条件**）。

Java 现状：

- `BattleReconciliationService.reconcile(List<Long> playBattle, long maxBattleId)`（`:44-56`）
  遍历 `battleManager.getBattleIds()`（全部战斗），只做「不在 playbattle 就清」，**没有第 1 步**。
- `Battle`（`centralserver/battle/model/Battle.java`）没有 SS 归属字段。
- `SsAskRegisteHandler:50` 拿到了 `ssid`（`request.getSsid()`），但只用于日志，没有落到连接上，
  因此 `SyncAllBattleInfoHandler` 无从知道「谁在报」。
- `MatchmakingService.sendCreateBattleToScene`（`:649-727`）用
  `trySendMsg(ServerType.SCENE_SERVER, ...)` 下发建战，也未记录目标 SS。
- 前提：`ServerConnectionManager` 目前是「每种服务一条连接」（`getConnection(ServerType)` → `pool.getConnection()`），
  所以真正的多 SS 尚未落地；本 change 先让归属数据就位。

## Goals / Non-Goals

**Goals:**

- 补上 C++ 第 1 步的归属过滤，消除多 SS 下的误清。
- 在归属不可判定时采取「跳过 + warn」的保守策略（漏删优于误删）。
- 保持续号动作与清理动作的边界：续号仍全局生效。

**Non-Goals:**

- **不支持多 SS 建连/按实例路由**（`ConnectionPool` 改为多实例是独立的基础设施议题，本 change 只把归属字段与过滤条件就位）。
- 不实现 C++ `OnFinish(NULL)` 仍会执行的 `FinishBattleResponse` 与 `ReCreateRoom()/ReCreateMatch()`
  （已在 `SceneServerAnalysis` §13.4 登记为未对齐副作用，另议）。
- 不改协议与消息 ID，不改 `removeOrphanBattle` 的清理语义。

## Decisions

**决策 1：归属字段落在 `Battle`，用 `Integer`（`null` = 未登记）而不是默认 0。**
0 无法区分「SS ID 就是 0」与「尚未登记」；用 `null` 才能表达第三种状态，
从而支撑「归属未知 → 跳过」的保守策略。

**决策 2：归属未知时跳过清理，而不是退回「清全部」。**
误清正在进行的对局（玩家被踢出战绩）比漏掉一个孤儿严重得多；
漏掉的孤儿还有后续对账与其它清理路径兜底。因此选跳过 + warn，并把这一条写进 spec。

**决策 3：上报方身份走 channel 属性，不新增全局注册表。**
与既有 `ServerSession.REGISTERED_PEER` 的做法一致（按连接记身份），
也符合「不得自造 C++ 没有的全局反查表」。新增一个小类持有 `AttributeKey<Integer>` 与读写方法即可。

**决策 4：续号不加归属条件。**
C++ 第 4 步本来就是无条件的，且发号器是全局单例；加过滤会让高位 battleId 丢失。

## Risks / Trade-offs

- **[风险] 单 SS 部署下若 SS 未发 `AskRegiste`，孤儿清理会整体停摆**：
  → 缓解：跳过时打 warn（含上报方地址与战斗数），可观测；且 `AskRegiste` 是 SS 启动必经步骤。
- **[风险] 建战下发与归属写入之间存在窗口**（下发成功但归属未写入时收到对账）：
  → 缓解：归属写入在 `sendCreateBattleToScene` 成功后同步完成，与 `registerSceneBattle` 同路径；
  窗口内该战斗会被跳过清理（保守方向）。
- **[权衡] 本次不修多 SS 建连**：过滤条件就位但尚无场景可验证多 SS，需靠单测覆盖。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「对账孤儿清理的 SS 归属过滤」 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `battle-reconciliation` spec 与 `SceneServerIdentity` 小类，不改既有 spec |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 依赖既有 `ServerConnectionManager` / `BattleManager` |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 触及 | handler 只取身份并单行委托，过滤逻辑收在对账服务 |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | 本 change 在 central-server，不触碰 `BattleSession` |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | 新增类只持有 `AttributeKey` 常量与静态读写方法，无进程级单例状态 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | 不新建线程 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 触及 | 孤儿清理的归属判定显式化：只清上报方 SS 名下的战斗 |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 补上 C++ `CSBattleMgr_SSMsg.cpp:19-26` 的 `GetSSID()` 归属过滤；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议与字段不变（只是用上了已有的 `ssid`/`maxbattleid`） |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. 新增 `SceneServerIdentity`（channel 属性读写）。
2. `SsAskRegisteHandler` 写入、`SyncAllBattleInfoHandler` 读取并传给对账服务。
3. `Battle` 加 `ssId`；`BattleManager.registerSceneBattle` 增加归属入参；`MatchmakingService` 在
   `sendCreateBattleToScene` 成功后取目标 SS 的 `ssid` 并写入。
4. `BattleReconciliationService.reconcile` 增加上报方身份入参并按归属过滤；未知则跳过 + warn。
5. 更新并补充测试；跑 central-server 与全模块回归。
6. 回写 `SceneServerAnalysis`；归档。
7. 回滚：纯逻辑变更，回退 commit 即可；无数据迁移（`ssId` 为可空字段，旧数据按「未登记」处理 → 跳过清理）。

## Open Questions

- 多 SS 建连（`ConnectionPool` 支持多实例 + 按实例下发建战）何时落地？落地前归属恒为同一台 SS，
  过滤条件虽就位但无场景可验证。
- 若将来 SS 重连后 `ssid` 变化（同一 SS 换 ID），旧战斗的归属会失配 → 会被跳过清理。
  是否需要「归属失配超过 N 次对账后仍清理」的策略？本 change 不实现。
- C++ `OnFinish(NULL)` 仍发 `FinishBattleResponse` 与 `ReCreateRoom()/ReCreateMatch()`，
  Java 未对齐（已登记 §13.4），是否在后续 change 补齐？

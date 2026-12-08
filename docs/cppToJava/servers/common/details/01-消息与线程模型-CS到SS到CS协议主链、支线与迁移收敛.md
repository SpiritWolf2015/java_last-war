## 背景与范围

这篇文档专门解释 **C++ `CentralServer -> SceneServer -> CentralServer` 这条完整服务间协议闭环**：`SS` 如何注册与拉配置、`CS` 如何下发建战快照、`SS` 如何回报战斗结果，以及在线状态、异常恢复、全量对账这些支线为什么能把整条链补完整。

它重点覆盖：

- `CSceneSession / CCSBattleMgr / CCSBattle` 与 `CCentralSession / CSSWorkThreadMgr / CSSBattleMgr / CSSBattle` 在协议边界上的职责切分
- `CreateBattle -> CreateBattleResponse -> FinishBattle -> FinishBattleResponse` 这条主链的真实语义
- `AskRegiste / AskAllCfgList / GameLogSwitch / SyncAllBattleInfo / NotifyUserOnline / NotifyUserOffline` 这些支线消息的真实定位
- Java 迁移时哪些消息应该继续保留为跨服务协议，哪些更适合收敛成服务接口或基础设施能力

本文不展开：

- `GC -> GS -> SS` 进入战斗后的所有战斗内输入矩阵（移动、技能、物品、AI 等）
- `AskEnterBattle / LoadBattleComplete` 之后的 AOI/world snapshot 恢复细节（这部分已在 `01.1.1-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md` 与 `02.2.2-Battle主循环-重连世界快照与AOI恢复细节.md` 细讲）
- 伤害、移动、技能、Buff、视野等 battle 内部系统的运行细节

---

## 结论摘要

- **这条链的本质不是“SS 自己查库、自己落库”，而是“CS 一次性下发运行时输入快照，SS 一次性回收运行时输出结果”。** `CreateBattle` 是输入快照，`FinishBattle` 是结果快照。
- **`CS` 才是用户、经济、结算、持久化的所有者；`SS` 只是战斗运行时的所有者。** 所以 `SS` 回给 `CS` 的不是简单胜负，而是按玩家维度展开的完整统计结果。
- **在线/离线支线只负责恢复路由与 battle 内运行态，不负责完整世界恢复。** `NotifyUserOnline / NotifyUserOffline` 的真实意义是修正 `guid/netInfo` 与 battle 里的在线状态。
- **`SyncAllBattleInfo` 不是普通业务消息，而是 `CS/SS` 重连或异常恢复后的 battle 差集对账机制。** 它的语义是“把我还活着的 battle 列给你，你把差集清掉”。
- **启动注册与配置同步是 battle 主链的前置地基。** 没有 `AskRegisteRet + AskAllCfgList + Notify*CfgList`，`SS` 不具备完整建战所需的配置与环境。
- **proto 里有少量“已声明但不在当前主运行链核心消费”的消息。** 例如 `NotifyUserReconnectGame`、`ReportUserOffline`、`FinishBattleResponse` 在当前源码里都更像预留/弱依赖消息，而不是主链中心节点。
- **Java 迁移时真正应该保住的是“边界语义”，而不是照抄所有细碎消息。** 跨所有权边界的协议要保留；配置拉取、日志开关、零散账户回写更适合收敛到服务接口或基础设施。
- **实现状态补充（2026-04-08）**：Java 已把这条链继续从“结果快照 + 基础结算”推进到“真实身份链 + 奖励/任务/成就主链闭环”：`scene-server.BattleService.finishBattle(...)` 仍按真实来源组装 `SSToCS.FinishBattle`；`central-server` 侧则进一步补齐了 `UserStatusService` 的 `nsid <-> userId` 绑定、`MatchmakingService.handleCreateMatchTeam(...)` 对真实 `CreateBattle.userinfo[].guid` 的下发、`BattleSettlementService` 对 C++ `CaculateExp/CaculateGold/CaculateFWGold` 风格奖励公式的消费，以及 `BattleQuestTypes(GameWin/GamePlay/KillPlayer/KillBuild)` 任务事件分发与 `BattleAchievementFacade` 的持久化成就门面。与此同时，`QuestManager` 已完全切到 `StatusRepository + StatusCache + User`，不再依赖旧 `Player` 仓储；任务进度达标后会直接自动完成并把金币/钻石/经验奖励写回 `User`，`player_achievements` 表也已补齐 `total_progress/claimed_rewards/claimed_at` 等字段，`BattleRewardProperties` 则正式接入 `application.yml` 作为奖励公式配置入口。相关定向回归 `BattleSettlementServiceTest`、`BattleAchievementFacadeTest`、`BattleAchievementFacadePersistenceTest`、`QuestManagerTest`、`BattleManagerSceneFinishBattleTest`、`MatchmakingServiceIdentityTest` 与 `UserStatusServiceSessionBindingTest` 已通过；当前更靠后的剩余长尾，主要转为“成就奖励领取接口/UI 暴露”和“更高层活动/成长服务继续拆分”，而不再是 battle 主链本身。




---

## 关键类与职责

### 1. `CSceneSession`

- `CS -> SS` 连接建立后的外层会话对象。
- 负责把 `AskRegisteRet` 发给 `SS`，并承接 `SS -> CS` 发回来的注册后消息。
- 它本身不做 battle 结算，只是 `CS` 面向 `SS` 的协议入口。

### 2. `CCSBattleMgr`

- `CS` 侧 battle 容器与 `SS` 消息分发中心。
- 负责处理：
  - `OnMsgFromSS_AllBattleInfo(...)`
  - `OnMsgFromSS_CreateBattleResponse(...)`
  - `OnMsgFromSS_FinishedBattle(...)`
  - `OnMsgFromSS_AskAllCfgList(...)`
- 它决定建战成功/失败如何收口，也负责在 `SS` 恢复时做 battle 对账。

### 3. `CCSBattle`

- `CS` 侧单场 battle 编排器。
- 负责把 `guid/seat/grpId/nickname/diamond/gold/netInfo/canUseHeroList/runePages` 等用户快照组装进 `CSToSS::CreateBattle`。
- 在收到 `SSToCS::FinishBattle` 后执行 `OnFinish(...)` / `CaculateResult(...)`，消费战斗结果并把用户从 `SS` 归属关系中清掉。

### 4. `CCSUserMgr`

- 负责处理少量用户侧回写消息，例如 `AskAddGold`、`AskChangeFirstWinTime`。
- 这类消息不属于战斗主链核心，更像 battle 结束之外的零散账户侧补写接口。

### 5. `CCentralSession`

- `SS` 侧面向 `CS` 的连接会话对象。
- 连接建立后发 `AskRegiste`，注册成功后触发 `EVT_ON_CS_REGISTERED` 与 `EVT_SS2CS_SyncAllGameInfo`。
- 它是 `SS` 端注册、拉配置、恢复对账的起点。

### 6. `CSSWorkThreadMgr`

- `SS` 侧外层总调度器。
- 负责把 `CS` 消息投递到正确 actor/battle，并统一向 `CS`、`GS` 回推消息。
- `AskAllCfgList`、`GameLogSwitch`、`SyncAllBattleInfo` 的主动发起都与它相关。

### 7. `CSSBattleMgr`

- `SS` 侧 battle manager。
- 当前 `CS -> SS` 主运行链只显式注册了三类核心入口：
  - `CreateBattle`
  - `OneUserOnline`
  - `OneUserOffline`
- 它负责在 actor 线程内创建 `CSSBattle`、给 battle/user 建立运行时对象，并把结果回报给 `CS`。

### 8. `CSSBattle`

- `SS` 侧单场战斗运行时。
- 负责：
  - `LoadMapData(...)`
  - 绑定用户运行态
  - battle 心跳与战斗推进
  - `PostMsgToCS_BattleEnd(...)` 回报 `FinishBattle`
  - `OnUserOnline(...) / OnUserOffline(...)` 在 battle 内变更玩家在线状态

### 9. Java 建议承载点

- **跨服务入口**：`CreateBattleHandler`、`NotifyUserOnlineHandler`、`NotifyUserOfflineHandler`、对账/注册 handler
- **battle 归属与路由**：`EnhancedBattleSessionManager`、`BattleSessionRegistry`、`UserNetRegistry`
- **进场与恢复分层**：`BattleEntryAppService`、`BattlePhaseAppService`
- **结果消费与结算编排**：建议独立成 `BattleResultAppService` / `BattleSettlementAppService`，而不是让 battle session 直接承担账户写入

---

## 核心函数与调用链

### 1. `SS` 启动注册与配置同步链

`CCentralSession::SendInitData()`
→ `SSToCS::AskRegiste`
→ `CSceneSession::SendInitData()`
→ `CSToSS::AskRegisteRet`
→ `CCentralSession::OnRealEstablish()`
→ `CSSWorkThreadMgr::OnEvent(EVT_ON_CS_REGISTERED)`
→ `SSToCS::AskAllCfgList + GameLogSwitch`
→ `CCSBattleMgr::OnMsgFromSS_AskAllCfgList(...)`
→ `CSToSS::SSGameFuncSwitch + Notify*CfgList`

说明：

- **这条链是 battle 主链的启动前置条件。** `SS` 先注册身份、监听地址和密码，再从 `CS` 拉全量战斗配置。
- `AskAllCfgList` 实际会触发一组大扇出的 `NotifyNPCCfgList / NotifyHeroCfgList / NotifyGoodsCfgList / NotifyNewSkillCfgList / NotifySkillModel* / NotifyPassitive*`。
- 从迁移视角看，这一段更像“配置同步面”和“环境协商面”，不是 battle 领域逻辑本身。

### 2. `CS -> SS` 建战主链

`CCSBattle::Start()`
→ 组装 `CSToSS::CreateBattle`
→ `GetCSKernelInstance()->PostMsgToSS(...)`
→ `CSSBattleMgr::OnMsgFromCS_CreateBattle(...)`
→ 创建 `CSSBattle / CSSGuideBattle`
→ `LoadMapData(mapId)`
→ 遍历 `userinfo[]` 创建/绑定 `CSSUser`
→ `SSToCS::CreateBattleResponse`
→ `CCSBattleMgr::OnMsgFromSS_CreateBattleResponse(...)`
→ `CCSBattle::OnCreate()` 或 `Abort()`

说明：

- **`CreateBattle` 的真实语义是“下发完整运行快照”。** 这里已经把 `SS` 建战所需的大部分稳定输入一次性塞完，而不是让 `SS` 再跨服回查用户数据。
- `CreateBattleResponse` 只是“建战成功/失败的编排确认”，不是 battle 结果。
- 如果创建失败，`CS` 会 `Abort()` 并清 battle；如果创建成功，后续客户端才会进入 `AskEnterBattle` 等链路。

### 3. `SS -> CS` 结算主链

`CSSBattle::Finish()`
→ `CSSBattle::PostMsgToCS_BattleEnd(...)`
→ `SSToCS::FinishBattle(battleId, winGrpId, battelUserDataList[])`
→ `CCSBattleMgr::OnMsgFromSS_FinishedBattle(...)`
→ `CCSBattle::OnFinish(...)`
→ `CSToSS::FinishBattleResponse`
→ `CCSBattle::CaculateResult(...)`
→ 清理 `gAllUserInSS` / 清 battle 归属 / 同步用户状态

说明：

- **`FinishBattle` 才是主链真正的“结果出口”。** 这里回给 `CS` 的不是布尔值，而是每个玩家的完整战斗统计。
- `CS` 在 `OnFinish(...)` 里先回 `FinishBattleResponse`，再做 `CaculateResult(...)`、经验金币结算、battle 清理。
- 当前源码层面 `FinishBattleResponse` 更像一个轻量确认包；`SSBattleMgr` 主 handler 注册里没有把它当成 battle 主链核心消费入口。

### 4. 在线 / 离线支线

`CCSBattle::PostMsgToSS_NotifyUserIsOnline(...)`
→ `CSToSS::NotifyUserOnline / NotifyUserOffline`
→ `CSSBattleMgr::OnMsgFromCS_UserOnline / OnMsgFromCS_UserOffline`
→ `CSSBattle::OnUserOnline / OnUserOffline`
→ 更新 `netInfo`、离线标记、重连标记

说明：

- **这条支线只负责“恢复/移除路由 + 修改 battle 内在线态”。** 它不负责完整的世界恢复。
- `OnUserOnline(...)` 的核心动作是更新 `UserNetInfo` 并给客户端单播 `BattleBaseInfo(ifReconnect=true)`，邀请其重新进入 battle。
- `OnUserOffline(...)` 会清理网络映射并把 battle-user 标记成待重连；battle 归属本身仍然保留。

### 5. 异常恢复 / 全量对账支线

`CCentralSession::OnRealEstablish()`
→ `CSSWorkThreadMgr::OnEvent(EVT_SS2CS_SyncAllGameInfo)`
→ `SSToCS::SyncAllBattleInfo(playbattle[], maxbattleid)`
→ `CCSBattleMgr::OnMsgFromSS_AllBattleInfo(...)`
→ 比较 `CS` 认为存在的 battle 与 `SS` 仍然活着的 battle
→ 对差集执行 `OnFinish(NULL)` + 清理

说明：

- **这不是常规业务主链，而是恢复链。** 它解决的是“`CS` 认为 battle 还在，但 `SS` 实际已经没有”的脏状态。
- `maxbattleid` 还承担了 battle id 上界校准作用，防止恢复后 battle id 回退。

---

## 算法语义 / 技术细节

### 1. `CreateBattle` 不是“建个空 battle”，而是完整输入快照

- `CreateBattle.userinfo[]` 至少携带：
  - `guid`
  - `seat`
  - `grpId`
  - `nickName`
  - `diamond/gold`
  - `usernetinfo`
  - `canUseHeroList`
  - `runePages`
- 这意味着 `SS` 的责任是“消费并运行”，而不是“再向 `CS` 查询原始上下文”。
- 这也是为什么 Java 迁移时必须保住“建战输入一次性齐备”的边界语义。

### 2. `FinishBattle` 不是“胜负广播”，而是完整结果快照

- `FinishBattle.battelUserDataList[]` 至少携带：
  - `guid/heroguid`
  - `timeinsecond`
  - `ifEnd`
  - `heroid/runepage`
  - `deadtimes/herokills/destorybuilding`
  - `diamondused/goldused`
  - `lasthitnum/asskillnum`
  - `herolv/totalcp`
- `CS` 收到后会据此更新总胜场、总局数、击杀、死亡、拆塔、金币、经验、等级等长期数据。
- 所以从语义上讲，`FinishBattle` 更像“战斗结算事件载荷”，而不是一般 RPC 返回值。

### 3. `NotifyUserOnline / NotifyUserOffline` 的真实目标是修复 battle 路由

- `NotifyUserOnline` 在 proto 名字上是“上线”，但默认枚举值实际是 `eMsgToSSFromCS_OneUserOnline`。
- `NotifyUserOffline` 同理对应 `eMsgToSSFromCS_OneUserOffline`。
- 这两个消息真正修改的是：
  - `SS` 侧 `user -> netInfo` 路由可达性
  - battle 内 `bIfReconnect / bIfLoadComplete / offlineTime` 之类运行态
- **不要把它们误解成完整重连恢复协议。** 真正的世界恢复还要等 `AskEnterBattle / LoadBattleComplete` 支线继续推进。

### 4. `SyncAllBattleInfo` 的算法是“差集收敛”

- `CS` 先取出“当前挂在该 `SS` 下的所有 battle”。
- 再用 `playbattle[]` 把 `SS` 仍然存在的 battle 从集合里删掉。
- 最终剩下的差集就是“`CS` 以为还活着、但 `SS` 已经没有”的 battle，统一执行 `OnFinish(NULL)` 收尾。
- 这是一种很典型的 **最终一致性恢复算法**：不是回放每条日志，而是直接对齐存活集合。

### 5. 当前主链真正依赖的 `CS -> SS` 消息并不多

- `SSBattleMgr` 当前主 handler 注册里，`CS -> SS` 真正挂上的 battle 业务入口只有：
  - `CreateBattle`
  - `OneUserOnline`
  - `OneUserOffline`
- 这说明很多 proto 消息虽然存在，但没有进入当前 battle 主运行链的中心位置。
- 迁移时如果不先区分“核心入口”和“预留消息”，很容易把精力浪费在低价值兼容层上。

---

## 主链时序图

### 1. PlantUML：`CS -> SS -> CS` 战斗主闭环

```plantuml
@startuml
autonumber
participant "CentralServer" as CS
participant "SceneServer" as SS
participant "Gate/Client" as GC

CS -> CS: 选定 SS，创建 CCSBattle
CS -> CS: 组装 CreateBattle 输入快照\nuserinfo[] / aiRobotList[]
CS -> SS: CSToSS.CreateBattle
SS -> SS: 创建 CSSBattle / CSSGuideBattle
SS -> SS: LoadMapData(mapId)
SS -> SS: 绑定 CSSUser 与 battle runtime
SS --> CS: SSToCS.CreateBattleResponse(rst)

alt 创建成功
  CS -> CS: OnCreate()，等待客户端进入战斗
  SS --> GC: BattleBaseInfo(ifReconnect=false)
else 创建失败
  CS -> CS: Abort() 并删除 battle
end

... battle 运行 ...

SS -> SS: Finish() / PostMsgToCS_BattleEnd()
SS -> CS: SSToCS.FinishBattle\n(winGrpId, battelUserDataList[])
CS --> SS: CSToSS.FinishBattleResponse(rst=true)
CS -> CS: CaculateResult()
CS -> CS: 更新胜负 / 经验 / 金币 / 等级 / 统计
CS -> CS: 清 battle 归属与用户 SS 绑定
@enduml
```

### 2. 主链阅读要点

- **`CreateBattle` 是输入快照，`FinishBattle` 是输出快照。**
- `CS` 是所有持久化与结算的最终消费者，`SS` 不拥有长期账户状态。
- `CreateBattleResponse` 与 `FinishBattleResponse` 都只是编排确认，不是 battle 业务本身。

---

## 支线时序图

### 1. Mermaid：启动注册与配置同步

```mermaid
sequenceDiagram
    autonumber
    participant SS as SceneServer
    participant CS as CentralServer

    SS->>CS: SSToCS::AskRegiste(ssid, ip, port, userpwd)
    CS-->>SS: CSToSS::AskRegisteRet(ret, time, basegsid, gsinfo[])
    SS->>CS: SSToCS::AskAllCfgList
    SS->>CS: SSToCS::GameLogSwitch
    CS-->>SS: CSToSS::SSGameFuncSwitch
    CS-->>SS: NotifyNPCCfgList / NotifyHeroCfgList / NotifyGoodsCfgList / ...
    CS-->>SS: NotifyNewSkillCfgList / NotifySkillModel* / NotifyPassitive*
```

### 2. Mermaid：在线 / 离线 / 重连邀请

```mermaid
sequenceDiagram
    autonumber
    participant CS as CentralServer
    participant SS as SceneServer
    participant GC as Gate/Client

    alt 用户重新在线
        CS->>SS: CSToSS::NotifyUserOnline(battleId, userGuid, userNetInfo)
        SS->>SS: OnUserOnline() 更新 netInfo 与 battle-user 状态
        SS-->>GC: BattleBaseInfo(ifReconnect=true)
        Note over GC,SS: 客户端后续再走 AskEnterBattle / LoadBattleComplete
    else 用户离线
        CS->>SS: CSToSS::NotifyUserOffline(battleId, userGuid)
        SS->>SS: OnUserOffline() 清理网络映射并标记待重连
    end
```

### 3. Mermaid：恢复 / 全量对账

```mermaid
sequenceDiagram
    autonumber
    participant SS as SceneServer
    participant CS as CentralServer

    SS->>CS: SSToCS::SyncAllBattleInfo(playbattle[], maxbattleid)
    CS->>CS: 找出当前挂在该 SS 下的 battle 集合
    CS->>CS: 删除 playbattle[] 中仍存在的 battle
    CS->>CS: 对剩余差集执行 OnFinish(NULL) + 清理
    CS->>CS: 更新 maxBattleId，重置 SS 网络状态
```

### 4. 支线阅读要点

- **注册/配置同步支线** 解决的是“`SS` 有没有能力接 battle”。
- **在线/离线支线** 解决的是“battle 里的这个人当前是否还能路由到客户端”。
- **恢复/对账支线** 解决的是“`CS` 和 `SS` 对 battle 存活集合的认知是否一致”。

---

## 协议表

### 1. 当前主链与必要支线协议

| 方向 | 协议 | 关键载荷 | 当前作用 | Java 迁移建议 |
| - | - | - | - | - |
| `SS -> CS` | `AskRegiste` | `ssid/ip/port/userpwd` | `SS` 注册与身份协商 | **可保留或下沉到基础设施**：若仍走专用 TCP 控制面则保留；若完全走注册中心/服务发现，可收敛 |
| `CS -> SS` | `AskRegisteRet` | `ret/time/basegsid/gsinfo[]` | 注册返回与环境下发 | **可保留或下沉到基础设施**：若 Java 已有稳定服务发现，可减少 battle 领域感知 |
| `SS -> CS` | `AskAllCfgList` | 无 | 请求全量战斗配置 | **建议收敛** 到统一配置同步服务，而不是继续维持大量点对点配置消息 |
| `SS -> CS` | `GameLogSwitch` | 无 | 请求日志开关 | **建议收敛** 到运维/配置中心能力 |
| `CS -> SS` | `SSGameFuncSwitch` + `Notify*CfgList` | 各类配置文本/开关 | 给 `SS` 准备运行环境 | **建议收敛** 成 `SceneConfigSyncService` 或版本化配置快照 |
| `CS -> SS` | `CreateBattle` | `battleId/mapId/battleType/userinfo[]/aiRobotList[]` | 下发完整建战输入快照 | **必须保留**：这是跨所有权边界的核心协议 |
| `SS -> CS` | `CreateBattleResponse` | `battleId/rst` | 建战结果确认 | **建议保留**：用于建战失败快速收口与重试/熔断 |
| `CS -> SS` | `NotifyUserOnline` | `battleId/userGuid/userNetInfo` | 恢复在线用户路由与重连邀请前置 | **建议保留，但可统一抽象** 为 `NotifyUserNetStateChange` |
| `CS -> SS` | `NotifyUserOffline` | `battleId/userGuid` | battle 内离线标记与路由摘除 | **建议保留，但可统一抽象** 为 `NotifyUserNetStateChange` |
| `SS -> CS` | `FinishBattle` | `battleId/winGrpId/battelUserDataList[]` | 回报完整战斗结果 | **必须保留**：这是 battle 结果跨边界出站协议 |
| `CS -> SS` | `FinishBattleResponse` | `battleId/rst` | 结果确认 | **可弱化**：若 Java 用可靠事件/outbox，可不必保留成显式业务协议 |
| `SS -> CS` | `SyncAllBattleInfo` | `playbattle[]/maxbattleid` | 重连恢复后的 battle 差集对账 | **建议保留**：这是恢复一致性的重要兜底协议 |

### 2. 当前偏弱依赖 / 建议收敛 / 可废弃协议

| 协议 | 当前观察 | Java 建议 |
| - | - | - |
| `ReportUserOffline` | `SSUser_MsgPoster.cpp` 有发送，但当前 `CentralServer` 主 battle 链未见稳定处理闭环 | **建议并入在线状态服务**，不要单独保留为 battle 领域协议 |
| `AskAddGold` | 已有处理，但属于零散账户写入 | **建议并入结算服务**，由 `FinishBattle` 消费后统一落账 |
| `AskChangeFirstWinTime` | 已有处理，但也是账户/活动侧补写 | **建议并入结算服务或成就服务** |
| `NotifyUserReconnectGame` / `NotifyUserReconnect` | proto 存在，但当前 `SSBattleMgr` 主链未见核心消费注册 | **建议废弃或保持兼容壳**，不要作为 Java 主设计中心 |
| `AskPing` / `GameLogSwitch` 这类运维消息 | 与 battle 领域弱相关 | **建议完全下沉** 到基础设施，不再占用 battle 协议面 |

---

## 为什么这样设计

### 1. 把长期状态所有权稳定留在 `CS`

- `CS` 掌握用户资产、结算、匹配、持久化与服务编排。
- `SS` 只掌握 battle 运行时，因此其扩缩容、重启、恢复都可以更轻量。
- 这种划分天然适合把 battle 作为“纯运行域”，而把账户侧作为“权威领域域”。

### 2. 让 `SS` 的战斗执行尽量无外部依赖

- `CreateBattle` 一次性喂足输入，可以减少 `SS` 运行过程中的跨服 RPC。
- `FinishBattle` 一次性吐回结果，可以避免在战斗中途不断向 `CS` 写长期状态。
- 这样 `SS` 的关键性能瓶颈更集中在单服战斗执行，而不是分布式依赖。

### 3. 用支线把最终一致性补齐

- 在线/离线支线保证 battle 运行期间用户路由可以增量修复。
- 对账支线保证 `SS` 重启或连接恢复后，`CS` 的 battle 存活视图不会一直脏下去。
- 这是一种典型的“主链简洁、支线兜底”的分布式服务划分方式。

---

## 优点 / 局限 / 坑点

### 优点

- **边界非常清晰**：`CS` 管长期状态，`SS` 管战斗运行态。
- **主链代价低**：一进一出两大快照消息就能闭环 battle 核心。
- **恢复能力强**：`SyncAllBattleInfo` 允许在异常后做集合对账，而不是强依赖逐条日志回放。

### 局限

- **配置面过碎**：`AskAllCfgList` 背后扇出大量 `Notify*CfgList`，消息面太宽。
- **账户回写过散**：`AskAddGold`、`AskChangeFirstWinTime` 这类零散消息会让 battle 协议边界变脏。
- **保留消息过多**：proto 中存在一些不再主用的消息，容易让后续迁移误判真实主链。

### 迁移时最容易踩的坑

- **把 `NotifyUserOnline/Offline` 误当成完整重连恢复协议。** 实际它们只负责路由和在线态。
- **只迁 `CreateBattle` 壳，不迁 `userinfo[]` 的完整快照语义。** 这样 Java battle 会被迫重新查外部服务，破坏原边界。
- **把 `FinishBattle` 简化成胜负标记。** 这样会丢掉后续结算所需的完整玩家统计。
- **为了“兼容 proto”把所有低价值消息都继续搬过去。** 这样 Java 会继承 C++ 历史负担，而不是收敛边界。
- **忽略 `SyncAllBattleInfo` 的恢复价值。** 没有这条兜底，对战斗恢复后的脏 battle 清理会变得很脆弱。

---

## Java 迁移提示

### 1. 哪些消息应该保留

- **必须保留为 battle 领域协议**：
  - `CreateBattle`
  - `CreateBattleResponse`
  - `FinishBattle`
  - `SyncAllBattleInfo`
- **建议保留但可抽象统一**：
  - `NotifyUserOnline`
  - `NotifyUserOffline`
  - 可以收敛为单个 `NotifyUserNetStateChange`，通过状态枚举区分 online/offline/netInfoChange
- **按基础设施成熟度决定是否保留**：
  - `AskRegiste`
  - `AskRegisteRet`
  - 如果 Java 侧完全改成注册中心 + 长连接路由管理，这一对可从 battle 领域协议面退出

### 2. 哪些消息应该收敛成服务接口

- **配置同步面**：`AskAllCfgList + Notify*CfgList + SSGameFuncSwitch`
  - 建议收敛为统一的 `SceneConfigSyncService`
  - 支持版本号、增量/全量、配置快照校验，而不是几十个碎片消息
- **账户/结算补写面**：`AskAddGold`、`AskChangeFirstWinTime`
  - 建议并入 `BattleSettlementAppService`
  - 由 `FinishBattle` 消费后统一发内部命令或领域事件落账
- **在线状态补报面**：`ReportUserOffline`
  - 建议并入 `UserPresenceService` 或统一在线态事件流
  - 不建议继续作为 battle 协议主面独立存在
- **运维控制面**：`GameLogSwitch`、`AskPing`
  - 建议并入运维/配置中心/健康检查能力

### 3. 哪些消息建议废弃或只保留兼容壳

- `NotifyUserReconnectGame`
- `NotifyUserReconnect`
- `FinishBattleResponse`（如果结果传输已走可靠事件/outbox/幂等消费）

建议策略：

- **协议兼容期**：先保留解析壳，但业务不再围绕它们设计主链
- **迁移稳定期**：通过埋点确认零调用后再彻底下线

### 4. 优先补哪些回归

1. **建战输入完整性回归**
   - 校验 Java `CreateBattle` 是否完整承载 `userinfo[]/aiRobotList[]` 语义
2. **结果结算幂等回归**
   - 校验 `FinishBattle` 重放或重复消费时不会重复落账
3. **在线/离线边界回归**
   - 校验 `NotifyUserOnline/Offline` 只修路由与运行态，不越权做世界恢复
4. **恢复对账回归**
   - 校验 `SyncAllBattleInfo` 能在 `SS` 重连后收敛 battle 差集

---

## 源码定位

### C++ 主干

- `CentralServer/CSBattleMgr/Net/SceneSession.cpp`
- `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp`
- `CentralServer/CSBattleMgr/CSBattle.cpp`
- `CentralServer/CSBattleMgr/CSBattle_MsgPoster.cpp`
- `CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp`
- `SceneServer/SSBattleMgr/Net/CentralSession.cpp`
- `SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp`
- `SceneServer/SSBattleMgr/SSBattleMgr.cpp`
- `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp`
- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
- `SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp`
- `ThirdFunc/ProtoFile/CSToSS.proto`
- `ThirdFunc/ProtoFile/SSToCS.proto`

### Java 对应面（当前或建议承载）

- `scene-server` 的 `CreateBattleHandler`、`NotifyUserOnlineHandler`、`NotifyUserOfflineHandler`
- `scene-server` 的 `EnhancedBattleSessionManager`、`BattleSessionRegistry`、`UserNetRegistry`
- `scene-server` 的 `BattleEntryAppService`、`BattlePhaseAppService`
- 建议新增或继续收口的 `BattleResultAppService / BattleSettlementAppService / SceneConfigSyncService`

---

## 一句话记忆法

> **`CS` 把战斗所需输入一次性喂给 `SS`，`SS` 把战斗产出的结果一次性吐回 `CS`；注册、在线态、对账只是围绕这条闭环做环境准备与一致性兜底。**

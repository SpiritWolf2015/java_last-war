## Why

上一轮 change `align-cpp-reconcile-ss-ownership` 给对账补上了「只清上报方 SS 名下的战斗」
（对齐 C++ `CSBattleMgr_SSMsg.cpp:19-26` 的 `GetSSID()` 过滤），但它有一个未闭合的前置依赖：
**CS 必须知道「一场战斗归哪台 SS」且能把建战请求发到那一台**。

Java 现状：`MatchmakingService.sendCreateBattleToScene` 用
`ServerConnectionManager.trySendMsg(ServerType.SCENE_SERVER, ...)` 下发 `CreateBattle`，
而 `getConnection(ServerType)` → `ConnectionPool.getConnection()` 是 `ConcurrentLinkedQueue.peek()`——
**恒取队首，没有按实例选路的能力**。因此：

- 多 SS 部署时建战会全部投到同一台 SS；
- `Battle.ssId` 恒等于那一台的 ssid，归属过滤退化为「全清」，上一轮的修复失去意义。

C++ 的原型（本轮考古，行号均实测）：

- CS 持有一份静态 SS 表 `m_pcSSInfoList`（`CentralServer/CSBattleMgr/CSKernel.cpp:75-90`，
  索引 = `ssid - un32SSBaseIdx`）。
- 选路函数 `CCSKernel::GetMiniBattleNumSS()`（`CSKernel_MainThread.cpp:245-270`）四条判据：
  ① 网络状态 ∈ {`eSNS_Free`, `eSNS_Busy`}；② ping 新鲜
  （`m_tLastPingMilSec + c_tSSPingCSCDTick*2 >= curTime`）；③ 已建连（`m_n32NSID != 0`）；
  ④ 在合格者中取 `m_n32BattleNum` 最小（平局取先）。
- 归属落地：`CCSBattle::m_n32SSID = 选中 SS 的 GetSSID()`（`CSBattle.cpp:25`）。
- 两种模式：匹配战与引导战由 **CS 选最闲的 SS**（`CSBattleMgr_AskHandler.cpp:31`、`:255`，
  `CSUserMgr_GCGuideMsg.cpp:73`）；房间战与 SS 主动发起的由**请求方自己承载**
  （`CSBattleMgr_AskHandler.cpp:280` 用 `piSSInfo->GetSSID()`）。
- 负载状态机 `CCSSSInfo::AddBattleNum`（`CSSSInfo.cpp:34-49`）：`< c_n32MaxBattleInSS/2` → `Free`，
  否则 `Busy`。

## What Changes

- **连接池可枚举**：`ConnectionPool` 暴露当前全部连接快照；`ServerConnectionManager` 增加按服务类型取全部连接的入口。
- **SS 实例注册表**（central 新增）：按 ssid 记录连接、最近活跃时间与本 SS 承载的战斗数；
  提供「选最闲 SS」与「按 ssid 取连接」两个能力，对齐 C++ `GetMiniBattleNumSS()` + `GetSSInfoBySSID()`。
- **按实例下发建战**：`MatchmakingService.sendCreateBattleToScene` 改为「先选 SS → 取该 SS 的连接 → 下发」，
  不再用队首连接；选不到可用 SS 时建战失败并告警，**不误投到别的 SS**。
- **负载计数双向**：建战成功 `+1`，战斗销毁/孤儿清除 `-1`（**刻意不照抄 C++**：C++ 只有 `+1`，
  全库无 `AddBattleNum(-1)` 调用点，负载只会涨）。
- 不改协议与消息 ID；不动对账过滤（上一轮已修）。

## Capabilities

### New Capabilities

- `scene-server-instance-routing`：CS 到多台 SceneServer 的实例级选路与归属绑定——
  建战 SHALL 发到选定的那一台 SS，且战斗归属 SHALL 与该选择一致；
  无可用 SS 时 SHALL 显式失败。

### Modified Capabilities

- 无。既有 spec 未约束 CS→SS 的选路。

## Impact

- **架构原则 A6（完整复刻 C++ 语义）**：补上 C++ 有、Java 缺的 `GetMiniBattleNumSS()` 选路。
- **架构原则 A5（归属唯一）**：战斗归属由「选中的实例」唯一确定，不再依赖连接池队首这一偶然性。
- **架构原则 A4**：不改服务发现通道，仍走 Nacos；只新增「同一服务类型下多实例的选取」能力。
- **受影响文件**：`common/.../connection/ServerConnectionManager.java`（`ConnectionPool` 增快照方法）；
  `central-server/.../connection/SceneServerRegistry.java`（新增）；
  `central-server/.../handler/SsAskRegisteHandler.java`（注册实例）；
  `central-server/.../service/MatchmakingService.java`（按实例下发 + 计数 +1）；
  `central-server/.../battle/BattleManager.java`（销毁/清孤儿时计数 -1）；测试新增。
- **行为变更**：单 SS 部署行为不变（注册表只有一条）；多 SS 部署时建战将按负载分发而非固定队首。
- **涉及 C++ 语义移植**，归档前需按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。

## Context

C++ 原型（本轮考古，全部 `grep -n` 实测）：

| 能力 | C++ | 行号 |
|---|---|---|
| SS 静态表 | `CCSKernel::m_pcSSInfoList`（索引 = `ssid - un32SSBaseIdx`） | `CentralServer/CSBattleMgr/CSKernel.cpp:75-90` |
| 选路 | `GetMiniBattleNumSS()`：状态 ∈ {Free,Busy} + ping 新鲜 + 已建连 + 取 `m_n32BattleNum` 最小（平局取先） | `CSKernel_MainThread.cpp:245-270` |
| 负载状态机 | `AddBattleNum`：`< c_n32MaxBattleInSS/2` → Free，否则 Busy | `CSSSInfo.cpp:34-49` |
| 归属落地 | `CCSBattle::m_n32SSID = 选中 SS 的 GetSSID()` | `CSBattle.cpp:25` |
| 匹配/引导战 | CS 选最闲 | `CSBattleMgr_AskHandler.cpp:31`、`:255`；`CSUserMgr_GCGuideMsg.cpp:73` |
| 房间/SS 主动 | 请求方自己承载 | `CSBattleMgr_AskHandler.cpp:280` |
| 断线 | `m_eSSNetState = eSNS_Closed` | `Net/SceneSession.cpp:70` |

Java 现状：`MatchmakingService.sendCreateBattleToScene`（`:649-727`）用
`trySendMsg(ServerType.SCENE_SERVER, ...)`；`getConnection(ServerType)` → `ConnectionPool.getConnection()`（`:306-318`）
是 `ConcurrentLinkedQueue.peek()`，恒取队首。上一轮的 `Battle.ssId` 因此恒等于队首那台的 ssid。

## Goals / Non-Goals

**Goals:**

- 让 CS 能枚举同类型的多实例连接，并「先选实例 → 再定向下发」。
- 选路口径对齐 C++：可用连接 + 最少承载数 + 平局取先（确定性）。
- 承载计数双向（比 C++ 更完整）。

**Non-Goals:**

- **不做 C++ 的 ping 新鲜判据**：C++ 靠 SS 周期性 ping 更新 `m_tLastPingMilSec`；
  Java 侧的 SS→CS 心跳处理器在 `common` 模块，无法回调 central 的注册表。
  改为依赖 Netty 的 `channel.isActive()` 与连接管理器的重连，已覆盖假死场景；
  这条差异在 spec 与文档中显式登记。
- 不做 C++ 的 `Free/Busy/Full` 网络状态机（Java 用连接活性即可，且 C++ 的 Full 分支实际不可达）。
- 不改服务发现通道（仍 Nacos），不改协议。
- 不处理「房间战/SS 主动发起由请求方自己承载」这条支线（Java 当前无该入口）。

## Decisions

**决策 1：注册表按 ssid 建索引，而不是按 nsid。**
对账过滤用的是 ssid（`Battle.ssId`、C++ `GetSSID()`），选路结果也要落到 ssid；
以 ssid 为键可以让「选路 → 归属 → 对账过滤」三段共用同一个标识，不引入第二套 ID。

**决策 2：选路结果必须是确定的（平局取先注册者）。**
C++ 是遍历静态表取最小、平局取先；若 Java 用 `HashMap` 迭代顺序，同一输入可能选出不同 SS，
对账与归属就会漂移。注册表用 `LinkedHashMap` 按注册顺序迭代。

**决策 3：承载计数双向（不照抄 C++）。**
C++ 全库没有 `AddBattleNum(-1)` 调用点 → 负载只涨不跌，长时间运行后所有 SS 都会被推到 Busy。
按「禁止照抄 C++ 死代码/缺陷」与正确性优先，Java 做双向计数，并在文档中记录该差异。

**决策 4：无可用实例时建战失败，而不是退回旧行为。**
退回「投给队首」会让归属再次失真，且把错误藏起来；显式失败 + warn 更符合「缺依赖要显式失败」。

## Risks / Trade-offs

- **[风险] 注册表与连接状态不同步**（连接断开但注册表未清理）：
  → 缓解：选路时校验 `channel.isActive()`；不可用的实例被跳过。断线主动清理需要 common 侧钩子，
  登记为后续议题。
- **[风险] 单 SS 部署下的行为回归**：
  → 缓解：注册表只有一条时选路结果就是它，与旧行为一致；已有 `MatchmakingServiceCreateBattleTest` 覆盖。
- **[风险] 计数漂移**（某些销毁路径没走 -1）：
  → 缓解：-1 收敛在 `BattleManager` 的两个出口（`destroyBattle`、`removeOrphanBattle`），
  并对 null 归属做保护（不动任何计数）。
- **[权衡] 放弃 ping 新鲜判据**：少了 C++ 的一层保护；依赖 Netty 活性已足够，差异已登记。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「CS→SS 的实例级选路与归属绑定」 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增注册表与枚举方法，不改既有取连接行为 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 依赖既有 `ServerConnectionManager` / `NetUtils` |
| 5 | 接口精简（ISP） | 触及 | 只新增「枚举连接」一个必要入口 |
| 6 | 跨层访问（LoD） | 触及 | 选路逻辑收在注册表，MatchmakingService 只取结果 |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | — |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | 注册表是 Spring bean |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | 不新建线程 |
| 11 | 服务发现无静态兜底（A4） | 触及 | 不改发现通道；但「选不到实例即失败」而非静默降级，与 A4 精神一致 |
| 12 | 路由唯一归属（A5） | 触及 | 建战归属由选中的实例唯一确定 |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `GetMiniBattleNumSS()`；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `ConnectionPool.getConnections()` + `ServerConnectionManager.getChannels(ServerType)`（只增，不改旧方法）。
2. 新增 `SceneServerRegistry`（central），注册入口挂在 `SsAskRegisteHandler`。
3. `MatchmakingService.sendCreateBattleToScene` 改为「选实例 → 取连接 → 下发」，成功 +1、失败显式返回 false。
4. `BattleManager` 的 `destroyBattle` / `removeOrphanBattle` 对归属实例 -1。
5. 新增注册表单测；跑全模块回归。
6. 回写 `SceneServerAnalysis`；归档。
7. 回滚：纯逻辑变更，回退 commit 即可；无数据迁移（`Battle.ssId` 仍是可空字段）。

## Open Questions

- SS 断线的主动清理（注册表条目移除）需要 common 侧连接断开钩子，本 change 只用 `isActive()` 兜底，
  是否要在后续 change 加钩子？
- 周期性活跃刷新（对齐 C++ ping）同样受限于 common/central 分层，是否把注册表下沉到 common？
  下沉会让 common 承载 CS 专属语义，倾向不做。
- 「房间战 / SS 主动发起由请求方自己承载」支线（C++ `CSBattleMgr_AskHandler.cpp:280`）Java 无对应入口，
  若将来要支持多 SS 房间战，需要再评估。

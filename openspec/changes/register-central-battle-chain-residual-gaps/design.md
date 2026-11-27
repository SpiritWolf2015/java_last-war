# Design：建战全链路残留缺口（实施阶段）

## 定位

本 change 是活动 change `activate-battle-full-chain` 实施阶段「不静默扩范围」的落点，
按 `移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change
登记，不静默放过」建立。2026-11-27 先建登记态 change（`skip_specs: true`）；用户 push
完成后裁定进入实施阶段：一路做到阶段 5、按 C++ 实证删除整条自造匹配链、6.1 真机联调
保留未勾选；每阶段独立验证、独立本地 commit（不 push）。

## 实证结论（2026-11-27，含 1.2 C++ 只读考古）

1. **`CentralBattleConfiguration` 是第二个零调用死工厂**：全库 Grep 只命中类声明自身与
   归档文档；`CentralRuntimeBootstrap` 全程显式 `new` 构造 6 个 battle 层对象，从不调用该工厂。
   按 A6 SHALL 删除，SHALL NOT 保留做「接线复用」。
2. **`ProcessMatchingTask` / `waitingPlayers` 是 Java 自造并行匹配路径**：C++ 侧
   `cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:34-35` 只注册一个
   `AddTimer(std::bind(&CCSMatchMgr::Update, m_pMatchMgr, ...), c_matcherDelay=100, true)`；
   `BattleMatcher/src/CMatchMgr.cpp:141-150` 的 `Update(int64_t tUTCMilsec, int64_t tTickSpan)`
   双层遍历 `mAllMatchList[eMatchType_Total]` 逐个 `it->second->Update()`；全库无第二套匹配
   队列。其余 `AddTimer`（`CSKernel.cpp:185` ProfileReport 5000ms、`CSUserMgr.cpp:157`）
   与匹配无关。Java 侧 `waitingPlayers` 由 `startMatchmaking`（经 `MatchmakingHandler`
   的 JSON 命令路径）填充、`processMatching` 消费；`MatchmakingHandler` 是 msgId=3003 的
   简化实现（`extractOperation` 硬编码返回 `startMatchmaking`、响应全是空 `LOGGER.debug`），
   robot-client 走 8280/8284/8287，无真实调用方。按 A6 SHALL 删除整条路径。
3. **`SsToCsHeartbeatHandler.sceneServerRegistry` 零注入**：`CentralRuntimeBootstrap.java:279`
   只构造无 configure；`SsToCsHeartbeatHandler.java:56` 以 `!= null` 静默短路，
   `touchPing` 恒不触发。`SceneServerRegistry.register()` 只把 `lastPingTimeMillis` 初始化为
   当前时间，`selectLeastLoadedSsid()` 以 `lastPingTimeMillis + 60_000L < now` 过滤；
   60 秒后所有 SS 被判假死，建战退回 legacy `trySendMsg` 分支。C++ 依据
   `CSKernel_MainThread.cpp:156` 的 `ResetPing()`。按 A4 SHALL 由启动壳显式注入注册表
   并删除短路，SHALL NOT 保留静默返回。
4. **`AskRegisteRet.basegsid` 在 SS 侧零消费**：`scene-server` 全库 Grep `basegsid` 零命中。
   Java 三处同源后是否需补 SS 侧消费留【待确认】，须真机联调实证，SHALL NOT 写成确定结论。

## 决策

**D1 · 分阶段实施顺序**：SHALL 按「死工厂治理 → 心跳注册接线 → 自造队列清理 →
全量回归与文档沉淀 → 真机联调」推进，每阶段独立验证、独立本地 commit（不 push）；
SHALL NOT 与 `activate-battle-full-chain` 的激活改动混批。用户 2026-11-27 裁定
「一路做到阶段 5」，6.1 保留未勾选。

**D2 · 删除第二个死工厂**：`CentralBattleConfiguration` SHALL 删除，
SHALL NOT 保留零调用工厂；其 6 个工厂方法对应的对象已由 `CentralRuntimeBootstrap`
显式构造，删除 SHALL NOT 改变装配结果。删除会令
`InjectionAnnotationMigrationTest` 的 `@Named` / `@Inject` import 文件计数下降，
下限 SHALL 同步调整并注明原因（该门禁统计全库规模、语义为「覆盖未倒退」）。

**D3 · 心跳接线**：`SsToCsHeartbeatHandler` SHALL 补 `configure(SceneServerRegistry)`，
由启动壳注入与 `MatchmakingService` / `SsAskRegisteHandler` / `BattleManager` 共享的
同一实例，删除 `!= null` 短路（A4 / A5）；SHALL NOT 引入 `getInstance()` / 容器反查（A2）。

**D4 · 自造队列删除定稿**（用户 2026-11-27 裁定）：C++ 考古与全库实证已确认
`ProcessMatchingTask` / `waitingPlayers` / `MatchmakingHandler` 整条路径在 C++ 无对应、
在 Java 无真实客户端调用方，SHALL 按 A6 删除，SHALL NOT 保留为可运行但无调用方的
并行路径。删除范围：`ProcessMatchingTask.java`、`MatchmakingService` 的老队列字段与方法、
`MatchmakingHandler.java` 与其工厂方法 / bootstrap 装配、`CentralProcessGraphEntry` 的
第三个 periodicTask 与 `MATCHING_INTERVAL_MILLIS` 常量；SHALL 同步
`CentralProcessGraphSmokeTest` 断言。全局 actor SHALL 只保留两个 periodicTask
（`MATCH_MGR_UPDATE_INTERVAL_MILLIS=100L` 与 `BATTLE_CLEANUP_INTERVAL_MILLIS=60_000L`）。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 满足：装配只改构造与注入，删除只减不增业务算法。 |
| 2 | OCP | 满足：沿用既有 `configure` 注入形态，不改消息处理器契约。 |
| 3 | LSP | 不适用，无继承体系新增。 |
| 4 | DIP | 满足：依赖构造注入，SHALL NOT 容器反查。 |
| 5 | ISP | 满足：沿用窄接口。 |
| 6 | LoD | 满足：启动壳显式装配。 |
| 7 | CARP | 满足：组合复用。 |
| 8 | A1 BattleSession 边界 | 不涉及，改动限于 central-server。 |
| 9 | A2 单例 / 无 Spring | 满足：SHALL NOT 引入 `getInstance()` / Spring 注解 / 容器反查。 |
| 10 | A3 虚拟线程 | 满足：不新起线程，复用既有全局 actor。 |
| 11 | A4 无静默降级 | 满足：心跳 `!= null` 短路 SHALL 被真实接线取代。 |
| 12 | A5 路由唯一归属 | 满足：注册表实例 SHALL 四处共享同一实例，歧义报错不误投。 |
| 13 | A6 完整移植 / 无死代码 | 满足：D2 删除死工厂、D4 删除整条 C++ 无对应的自造队列。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 | 不涉及：SHALL NOT 改动协议字段。 |
| 16 | A9 外部源码只读 | 满足：C++ 考古只读 `cpp_lastwar`，引用一律绝对路径。 |
| 17 | A10 一文件一主体 / 禁 lambda | 满足：新增测试类各自独立文件，SHALL NOT 用 lambda / 匿名类 / enum-switch。 |
| 18 | A10 P1/P5/P6 结构变更 | 登记：删除类与方法、新增 configure（P1），SHALL 按停服更新发布，SHALL NOT 走热更 patch。 |

## 【待确认】

- `AskRegisteRet.basegsid` 在 SS 侧零消费点，是否需补 SS 侧消费 SHALL 由真机联调实证，
  SHALL NOT 写成确定结论。
- 真机 robot-client 全流程联调（含心跳刷新后的建战选路与 `basegsid` 消费口径）
  AI 无法代跑，留 `tasks.md` 6.1 未勾选；SHALL NOT 写成「已实证」。

## 文档沉淀声明

实施阶段已产生 C++ 语义结论（节拍与自造队列判定），SHALL 按
`移植文档沉淀规则.md` 以 token=`cs` 回写 `docs/cppToJava/servers/central/`
（tasks 5.2）；无 C++ 语义变更的部分 SHALL 在归档说明里注明。

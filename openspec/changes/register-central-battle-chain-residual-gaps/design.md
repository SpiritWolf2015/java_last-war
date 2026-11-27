# Design：建战全链路残留缺口登记（登记态）

## 定位

本 change 是活动 change `activate-battle-full-chain` 实施阶段「不静默扩范围」的落点，
按 `移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change
登记，不静默放过」建立。2026-11-27 用户裁定：本轮只建登记态 change，不写 Java 代码，
保持 ACTIVE 待后续排期；`skip_specs: true`，登记态不改变任何 spec 契约。

## 实证结论（2026-11-27）

1. **`CentralBattleConfiguration` 是第二个零调用死工厂**：全库 Grep 只命中类声明自身与
   归档文档；`CentralRuntimeBootstrap` 全程显式 `new` 构造 6 个 battle 层对象，从不调用该工厂。
   按 A6 SHALL 删除（或确证无保留价值后删除），SHALL NOT 保留做「接线复用」。
2. **`ProcessMatchingTask` / `waitingPlayers` 是 Java 自造并行匹配路径**：C++ 侧
   `CSBattleMgr.cpp:34-36` 只注册一个 `CCSMatchMgr::Update` 100ms 定时器，
   `BattleMatcher/src/CMatchMgr.cpp:141-150` 的 Update 遍历全部匹配列表；全库无第二套匹配队列。
   Java 的 `waitingPlayers` 队列由 `startMatchmaking`（经 `MatchmakingHandler` 的 JSON 命令路径）
   填充、`processMatching` 消费。按 A6「禁止照抄 C++ 无调用点的死代码」SHALL 评估删除，
   但删除会牵连 `MatchmakingHandler` 与 `CentralProcessGraphEntry` 的第三个 periodicTask，
   属行为变更，SHALL 单独评估并同步 `CentralProcessGraphSmokeTest` 断言。
3. **`SsToCsHeartbeatHandler.sceneServerRegistry` 零注入**：`CentralRuntimeBootstrap.java:279`
   只构造无 configure；`SsToCsHeartbeatHandler.java:56` 以 `!= null` 静默短路，
   `touchPing` 恒不触发。`SceneServerRegistry.register()` 只把 `lastPingTimeMillis` 初始化为
   当前时间，`selectLeastLoadedSsid()` 以 `lastPingTimeMillis + 60_000L < now` 过滤；
   60 秒后所有 SS 被判假死，建战退回 legacy `trySendMsg` 分支。按 A4「无静默降级」
   SHALL 由启动壳显式注入注册表并删除短路，SHALL NOT 保留静默返回。
4. **`AskRegisteRet.basegsid` 在 SS 侧零消费**：`scene-server` 全库 Grep `basegsid` 零命中。
   Java 三处同源后是否需补 SS 侧消费留【待确认】，须真机联调实证，SHALL NOT 写成确定结论。

## 决策

**D1 · 分阶段实施顺序**：SHALL 按「死工厂治理 → 心跳注册接线 → 自造队列评估与清理 →
真机联调」推进，每阶段独立验证、独立本地 commit（不 push）；SHALL NOT 与
`activate-battle-full-chain` 的激活改动混批。

**D2 · 删除第二个死工厂**：`CentralBattleConfiguration` SHALL 删除，
SHALL NOT 保留零调用工厂；其 6 个工厂方法对应的对象已由 `CentralRuntimeBootstrap`
显式构造，删除 SHALL NOT 改变装配结果。

**D3 · 心跳接线**：`SsToCsHeartbeatHandler` SHALL 补 `configure(SceneServerRegistry)`，
由启动壳注入与 `MatchmakingService` / `SsAskRegisteHandler` / `BattleManager` 共享的同一实例，
删除 `!= null` 短路（A4 / A5）；SHALL NOT 引入 `getInstance()` / 容器反查（A2）。

**D4 · 自造队列单独评估**：`ProcessMatchingTask` / `waitingPlayers` 的删除属行为变更，
SHALL 先补 C++ 考古确认无遗漏调用点，再单独评估；SHALL NOT 在登记态写成确定结论。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 待实施核对：装配只改构造与注入，SHALL NOT 往业务类加算法。 |
| 2 | OCP | 待实施核对：沿用既有 configure 注入形态，不改消息处理器契约。 |
| 3 | LSP | 不适用，无继承体系新增。 |
| 4 | DIP | 满足：依赖构造注入，SHALL NOT 容器反查。 |
| 5 | ISP | 满足：沿用窄接口。 |
| 6 | LoD | 满足：启动壳显式装配。 |
| 7 | CARP | 满足：组合复用。 |
| 8 | A1 BattleSession 边界 | 不涉及，改动限于 central-server。 |
| 9 | A2 单例 / 无 Spring | 满足：SHALL NOT 引入 `getInstance()` / Spring 注解 / 容器反查。 |
| 10 | A3 虚拟线程 | 满足：不新起线程。 |
| 11 | A4 无静默降级 | 涉及：心跳 `!= null` 短路 SHALL 被真实接线取代。 |
| 12 | A5 路由唯一归属 | 涉及：注册表实例 SHALL 四处共享同一实例，歧义报错不误投。 |
| 13 | A6 完整移植 / 无死代码 | 涉及：D2 删除死工厂、D4 评估自造队列。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 | 不涉及：SHALL NOT 改动协议字段。 |
| 16 | A9 外部源码只读 | 满足：C++ 考古只读 `cpp_lastwar`。 |
| 17 | A10 一文件一主体 / 禁 lambda | 满足：新增类各自独立文件。 |
| 18 | A10 P1/P5/P6 结构变更 | 登记：接线涉及新增字段与方法（P1），SHALL 按停服更新发布。 |

## 【待确认】

- `AskRegisteRet.basegsid` 在 SS 侧零消费点，是否需补 SS 侧消费 SHALL 由真机联调实证，
  SHALL NOT 写成确定结论。
- `ProcessMatchingTask` / `waitingPlayers` 删除的下行影响（客户端 222/223 之外的
  JSON 命令路径是否有真实调用方）SHALL 经真机联调与全库实证后定稿。
- 真机 robot-client 全流程联调（`activate-battle-full-chain` 8.1）AI 无法代跑，留待人工。

## 文档沉淀声明

登记态不产生 C++ 语义结论，本轮不派 doc-syncer。实施阶段若产生 C++ 语义结论，
SHALL 按 `移植文档沉淀规则.md` 以 token=`cs` 回写 `docs/cppToJava/servers/central/`。

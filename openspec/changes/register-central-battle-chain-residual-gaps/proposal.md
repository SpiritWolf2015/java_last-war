# Register CentralServer battle-chain residual gaps

## Why

活动 change `activate-battle-full-chain` 在 2026-11-27 激活了建战全链路，并按 C++ 实证对齐了
匹配节拍与 GSID 基准。实施过程中的全库实证复核发现了 4 处**不在该 change 范围内**的残留缺口：
按用户 2026-11-27 裁定「只删 `CentralMiscConfiguration`、`CentralBattleConfiguration` 另开 change
登记」，以及按 A6「完整复刻 C++ 语义、禁止照抄 C++ 无调用点的死代码 / 不留死代码」，
这些缺口 SHALL NOT 静默混入激活 change，SHALL 另开登记态 change 落盘，保持 ACTIVE 待排期。

本轮**只建登记态 change**：把实证盘点与处置口径落盘，不写任何 Java 代码，
不改变任何 spec 契约（`skip_specs: true`，零 delta）。

## 实证证据（2026-11-27，全库复核）

| 类别 | 实证位置 | 现状 |
|---|---|---|
| `CentralBattleConfiguration` 零调用死工厂 | 类声明自身 + 归档文档；生产装配零调用 | 6 个工厂方法（`battleAchievementFacade()` / `battleIdGenerator()` / `battleManager()` / `battleReconciliationService()` / `battleRewardProperties()` / `battleSettlementService()`）从未被 `CentralRuntimeBootstrap` 调用；与已删除的 `CentralMiscConfiguration` 同类 |
| `ProcessMatchingTask` / `waitingPlayers` 自造队列 | `ProcessMatchingTask.java:17` → `MatchmakingService.processMatching()`；`waitingPlayers` 仅被 `startMatchmaking` / `processMatching` 使用 | C++ 全库只有单个 `CCSMatchMgr::Update` 100ms 定时器（`CSBattleMgr.cpp:34-36`），无第二套匹配队列；该队列是 Java 自造、C++ 无对应调用点 |
| `SsToCsHeartbeatHandler.sceneServerRegistry` 零注入 | `SsToCsHeartbeatHandler.java:41` 字段、`:56` `!= null` 短路；`CentralRuntimeBootstrap.java:279` 只 `handlerFactory.ssToCsHeartbeatHandler()` 无 configure | SS 心跳 `touchPing` 恒不触发 → `lastPingTimeMillis` 只在 `register()` 初始化一次 → 60s 后 `selectLeastLoadedSsid()` 判全部 SS 假死 → 建战退回 legacy `trySendMsg` 分支 |
| `AskRegisteRet.basegsid` 在 SS 侧零消费 | `scene-server` 全库 Grep `basegsid` 零命中 | Java 下发 `basegsid` 后无消费方；三处同源后是否需补 SS 侧消费须真机联调实证 |

## What Changes

- 登记上述 4 处残留缺口的实证位置与处置口径（分阶段任务），不产生代码变更。
- 明确本 change 在「登记态」阶段 `skip_specs: true`；进入实施阶段 SHALL 先移除
  `skip_specs: true` 并补齐对应 spec delta，再动 Java 代码。
- 不改变任何现有 spec 契约、不新增 Java / 配置 / 知识库文档内容。

## Capabilities

登记态无新增 capability（`skip_specs: true`，零 delta）。

## Impact

- 仅新增 `openspec/changes/register-central-battle-chain-residual-gaps/` 四个产物文件；
  生产代码、配置、测试零改动。
- 涉及的架构原则：A4（无静默降级，心跳 null 短路）、A5（路由唯一归属）、A6（无死代码）、
  A9（C++ 原件只读）、A10（一文件一主体 / 禁 lambda）。
- 有意偏差：真机 robot-client 全流程联调（`activate-battle-full-chain` 8.1）AI 无法代跑，
  `AskRegisteRet.basegsid` 的 SS 侧消费结论 SHALL 留【待确认】，由人工实证。

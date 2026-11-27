# Register CentralServer battle-chain residual gaps

## Why

活动 change `activate-battle-full-chain` 在 2026-11-27 激活了建战全链路，并按 C++ 实证对齐了
匹配节拍与 GSID 基准。实施过程中的全库实证复核发现了 4 处**不在该 change 范围内**的残留缺口：
按用户 2026-11-27 裁定「只删 `CentralMiscConfiguration`、`CentralBattleConfiguration` 另开 change
登记」，以及按 A6「完整复刻 C++ 语义、禁止照抄 C++ 无调用点的死代码 / 不留死代码」，
这些缺口 SHALL NOT 静默混入激活 change，SHALL 另开登记态 change 落盘，保持 ACTIVE 待排期。

2026-11-26/27 先建登记态 change（只落盘、不写 Java 代码）；用户 push 完成后于
2026-11-27 裁定进入实施阶段：一路做到阶段 5、按 C++ 实证删除整条自造匹配链、
6.1 真机联调保留未勾选。每阶段独立验证、独立本地 commit（不 push）。

## 实证证据（2026-11-27，全库复核）

| 类别 | 实证位置 | 现状 |
|---|---|---|
| `CentralBattleConfiguration` 零调用死工厂 | 类声明自身 + 归档文档；生产装配零调用 | 6 个工厂方法（`battleAchievementFacade()` / `battleIdGenerator()` / `battleManager()` / `battleReconciliationService()` / `battleRewardProperties()` / `battleSettlementService()`）从未被 `CentralRuntimeBootstrap` 调用；与已删除的 `CentralMiscConfiguration` 同类 |
| `ProcessMatchingTask` / `waitingPlayers` 自造队列 | `ProcessMatchingTask.java:17` → `MatchmakingService.processMatching()`；`waitingPlayers` 仅被 `startMatchmaking` / `processMatching` 使用 | C++ 全库只有单个 `CCSMatchMgr::Update` 100ms 定时器（`CSBattleMgr.cpp:34-36`），无第二套匹配队列；该队列是 Java 自造、C++ 无对应调用点 |
| `SsToCsHeartbeatHandler.sceneServerRegistry` 零注入 | `SsToCsHeartbeatHandler.java:41` 字段、`:56` `!= null` 短路；`CentralRuntimeBootstrap.java:279` 只 `handlerFactory.ssToCsHeartbeatHandler()` 无 configure | SS 心跳 `touchPing` 恒不触发 → `lastPingTimeMillis` 只在 `register()` 初始化一次 → 60s 后 `selectLeastLoadedSsid()` 判全部 SS 假死 → 建战退回 legacy `trySendMsg` 分支 |
| `AskRegisteRet.basegsid` 在 SS 侧零消费 | `scene-server` 全库 Grep `basegsid` 零命中 | Java 下发 `basegsid` 后无消费方；三处同源后是否需补 SS 侧消费须真机联调实证 |

## What Changes

- 2026-11-27 用户裁定进入实施阶段：删除零调用死工厂 `CentralBattleConfiguration`（D2）、
  给 `SsToCsHeartbeatHandler` 补注册表接线并删除 null 短路（D3）、按 C++ 实证删除
  整条 Java 自造匹配链（D4）；每阶段独立验证、独立本地 commit（不 push）。
- `skip_specs: true` 已在实施阶段前置动作移除；本 change 以两条 spec delta
  （SS 心跳注册接线 S1/S2、死代码清零 S3/S4）承载契约，每个 Scenario 在 `tasks.md`
  有对应命名验收项与语义锁测试。
- C++ 考古结论（1.2）：`CSBattleMgr.cpp:34-35` 只有单个 `CCSMatchMgr::Update` 100ms
  定时器，`BattleMatcher/src/CMatchMgr.cpp:141-150` 遍历 `mAllMatchList`，全库无第二套
  匹配队列；其余 `AddTimer`（`CSKernel.cpp:185` ProfileReport 5000ms、`CSUserMgr.cpp:157`）
  与匹配无关。Java 的 `MatchmakingHandler` 是 msgId=3003 的简化 JSON 路径
  （`extractOperation` 硬编码返回 `startMatchmaking`、响应全是空 `LOGGER.debug`），
  robot-client 走 8280/8284/8287，无真实调用方，按 A6 SHALL 删除。
- 真机 robot-client 全流程联调 AI 无法代跑，保留 `tasks.md` 6.1 未勾选与【待确认】；
  SHALL NOT 写成「`AskRegisteRet.basegsid` 已被 SS 消费」的确定结论。

## Capabilities

实施阶段新增两条 capability（登记态 `skip_specs: true` 已移除）：

- `specs/ss-heartbeat-registry-wiring/spec.md`：SS 心跳注册接线（S1 / S2）。
- `specs/central-dead-code-hygiene/spec.md`：死代码清零（S3 / S4）。

每个 Scenario SHALL 在 `tasks.md` 有对应命名验收项与语义锁测试（见「Scenario →
命名验收项/测试映射」），SHALL NOT 留下无测试的 Scenario。

## Impact

- 登记态仅新增四个产物文件；2026-11-27 起进入实施阶段，改动落在 `central-server`
  （config / handler / bootstrap / service / global）、`central-server/src/test`、
  `openspec/changes/.../specs/` 与 `docs/cppToJava/servers/central/`。
- 涉及的架构原则：A2（无 Spring / 编译期图）、A4（无静默降级）、A5（路由唯一归属）、
  A6（无死代码）、A9（C++ 原件只读）、A10（一文件一主体 / 禁 lambda）。
- 有意偏差：删除自造匹配链属行为变更，经 C++ 考古 + 全库实证（无真实客户端调用方）
  后按用户 2026-11-27 裁定执行；SHALL NOT 保留为可运行但无调用方的并行路径。
- 真机 robot-client 全流程联调 AI 无法代跑，SHALL 留 `tasks.md` 6.1 未勾选与【待确认】，
  由人工执行。

# Wire CentralServer BattleManager dependencies

## Why

`enforce-di-contract-coverage` 开工前实证发现一个**既有缺口**：`BattleManager` 虽由编译期
Dagger 图构造，但除 `BattleCleanupTask`（全局 actor 单线程）外，几乎所有业务持有方的
`battleManager` 字段都**没有注入点**，相关流程从未生效。按
`移植文档沉淀规则.md` 规则 5「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change
登记，不静默放过」，本 change 专门登记该缺口，不在契约治理 change 里顺手激活。
2026-11-26 用户裁定「实施依赖接线 change」+「一个 change 分批次全做完」，本 change 已进入实施。

### 实证证据（2026-11-26）

| 持有方 | 注入点 | 现状 |
|---|---|---|
| `MatchmakingService` (`centralserver/service`) | 全库 `setBattleManager` 零命中 | 恒 null，6 处调用全在 `if (battleManager != null)` 内 |
| `FinishBattleHandler` | 无 setter / 无 `configure` / 无反射注入 | 恒 null，`battleManager != null && ...` 短路，`ok` 恒 false |
| `CreateBattleResponseHandler` | 同上 | 恒 null，`if (battleManager == null) return;` 直接跳过 |
| `BattleReconciliationService` | 无生产注入 | 仅 `BattleReconciliationServiceTest` 用 mock 注入 |
| `SyncAllBattleInfoHandler` → `BattleReconciliationService` | 无生产注入 | 批次 1 二次实证新增：整链零注入，`:50` 直接 `reconcile(...)`，接线前恒 NPE |
| `BattleCleanupTask` ← `CentralProcessGraphEntry` | 构造器注入 ✅ | 唯一真实写入方，跑在全局 actor 单线程 |

`MatchmakingService` 的调用点实测为 6 处（`:513` / `:517` / `:679` / `:750` / `:777` / `:789`），
均带 `if (battleManager != null)` 保护。

`CentralHandlerConfiguration` 的类注释声称「handler 的字段依赖由 `CentralRuntimeBootstrap`
显式注入」，但装配段（`CentralRuntimeBootstrap.java:230-251`）只给 `MatchmakingHandler` /
`RankingHandler` / `ReportGCMsgHandler` / `ServerStatusHandler` / `UserMessageHandler`
调了 `configure(...)`，`createBattleHandler` / `finishBattleHandler` / `syncBattleHandler` 三个
battle 相关 handler 均没有。

运行日志佐证：`logs/central-server.log` 与 `logs/central-server-2026-11-16-1.log` 里
`BattleManager destroyed` 有命中（关闭时 `destroy()`），而 `BATTLE_FLOW` / `BATTLE_FINISH` /
`CreateBattleResponse` / `Async state timeout` / `Cleaning up expired battle` **全部 0 命中**。

## What Changes

- 给 `MatchmakingService`、`FinishBattleHandler`、`CreateBattleResponseHandler`、
  `BattleReconciliationService` / `SyncAllBattleInfoHandler` 补上 `BattleManager` 依赖
  （优先构造器 / `configure` 显式注入，SHALL NOT 用容器反查或 `getInstance()`）。
- 接线前 SHALL 先把这些 `@MessageHandler` 的写入收口到全局 actor 的 command 通道
  （新增 3 个具名顶层 `Runnable` command，复用既有 `ActorCommandSink` / `RunnableCommand`
  适配层投递，SHALL NOT 用 lambda / 方法引用），
  **SHALL NOT 直接恢复 `ConcurrentHashMap` / `AtomicLong`** —— 对齐
  `战斗内线程安全与零额外加锁规则.md` §10.4「越界写入缺口走 command 通道收口，
  不得用恢复并发容器替代」。
- 接线后 SHALL 跑真机 robot-client 全流程联调，验证建战 → 选英雄 → 加载 → 移动 / 技能 →
  结算 / 回滚 / SS 对账；补齐相关定向测试与运行日志证据。
- 保持 `enforce-di-contract-coverage` 已落地的门禁判据与 `BattleManager implements ProcessService`
  不变；`MatchmakingService.java` 作为进程级 DI 构造点，补 `configure(...)` 后 SHALL 同步
  `implements ProcessService` 并按 `STALE` 规则从 `di_contract_allowlist.txt` 销项 1 行
  （构造点变合规的正向销项，非新增放行）。

## Capabilities

无新增 capability（`skip_specs: true`）：本 change 是缺陷登记与接线实施，
不改变 `di-contract-coverage` / `central-battle-manager-contract` 两个 spec 的契约。

## Impact

- `central-server`：`MatchmakingService`、三个 `@MessageHandler`、
  `BattleReconciliationService`、`CentralRuntimeBootstrap` / `CentralProcessGraphEntry` 装配段，
  以及 3 个新增具名顶层 command 类。
- 行为变更：完成 `BattleManager` 依赖接线与跨线程写入的 command 收口；建战 / 结算 / 回滚 /
  超时兜底流程此前从未生效，本 change **SHALL NOT 声称全链路已激活**——`MatchmakingService`
  的上游匹配依赖仍零注入，全链路激活 SHALL 另开 change（见 `design.md`「越界登记」）。
  真机 robot-client 全流程联调按 tasks 3.2 留【待确认】。
- 无 C++ 语义移植（接线是修 Java 侧装配缺口），按 `移植文档沉淀规则.md` 第 4 节注明
  「无 C++ 语义变更，不同步对应服务器知识库」。

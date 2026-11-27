# Spec Delta

## Purpose

定义 SS 心跳与实例注册表的接线契约：SS 心跳 SHALL 刷新该实例的 ping 新鲜时间，使全局 actor 选路在心跳周期内持续可用，SHALL NOT 以 null 短路静默跳过。

## ADDED Requirements

### Requirement: SS 心跳 SHALL 刷新实例注册表的 ping 新鲜时间

`SsToCsHeartbeatHandler` SHALL 由启动壳显式注入与 `MatchmakingService` / `SsAskRegisteHandler` / `BattleManager` 共享的同一 `SceneServerRegistry` 实例；收到 SS 心跳时 SHALL 按连接上的 ssid 调用 `touchPing`，SHALL NOT 保留 `!= null` 静默短路。C++ 依据：`cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:156` 的 `ResetPing()`。

#### Scenario: S1 心跳 SHALL 保持实例在 60s 阈值内可选

- **WHEN** 注册一个 SS 实例、把可控时钟推进到接近 `SS_PING_STALE_THRESHOLD_MILLIS`、期间收到一次该实例的 SS 心跳
- **THEN** `selectLeastLoadedSsid()` SHALL 仍返回该 ssid，且 `touchPing` SHALL 已刷新该实例的 `lastPingTimeMillis`

#### Scenario: S2 真红拒绝心跳接线回退

- **WHEN** 删除 `CentralRuntimeBootstrap` 对 `ssHeartbeatHandler.configure(sceneServerRegistry)` 的调用，或恢复 `SsToCsHeartbeatHandler` 的 `!= null` 短路
- **THEN** `SsHeartbeatRegistryWiringTest`（验收项 S2）SHALL FAIL，恢复后 SHALL GREEN

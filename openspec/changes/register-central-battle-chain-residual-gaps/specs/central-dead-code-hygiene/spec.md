# Spec Delta

## Purpose

定义 central-server 死代码清零契约：C++ 无对应的 Java 自造匹配链与零调用显式工厂 SHALL 删除，SHALL NOT 保留为可运行但无调用方的并行路径。

## ADDED Requirements

### Requirement: 零调用死工厂与 Java 自造匹配链 SHALL 清零

`CentralBattleConfiguration`（零调用显式工厂）、`ProcessMatchingTask` / `waitingPlayers` / `startMatchmaking` 等老队列 API、`MatchmakingHandler` 的简化 JSON 命令路径、`CentralProcessGraphEntry` 的第三个 periodicTask 与 `MATCHING_INTERVAL_MILLIS` 常量 SHALL 全部删除；全局 actor SHALL 只保留两个 periodicTask（匹配列表判定 100ms、过期战斗清理 60000ms）。C++ 依据：`cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:34-35` 只有单个 `CCSMatchMgr::Update` 定时器，`BattleMatcher/src/CMatchMgr.cpp:141-150` 遍历 `mAllMatchList`，C++ 全库无第二套匹配队列。

#### Scenario: S3 死代码 SHALL 零残留

- **WHEN** 检查 `central-server/src/main/java` 源码与 `CentralProcessGraphSmokeTest`
- **THEN** SHALL NOT 存在 `CentralBattleConfiguration` / `ProcessMatchingTask` / `MatchmakingHandler` / `waitingPlayers` / `startMatchmaking` / `MATCHING_INTERVAL_MILLIS`，且 `CentralProcessGraphEntry.initializeGraph()` SHALL 只注册两个 periodicTask

#### Scenario: S4 真红拒绝死代码回退

- **WHEN** 恢复 `CentralBattleConfiguration.java` 或恢复 `ProcessMatchingTask` 的 periodicTask 注册
- **THEN** `CentralDeadCodeHygieneTest`（验收项 S4）SHALL FAIL，恢复后 SHALL GREEN

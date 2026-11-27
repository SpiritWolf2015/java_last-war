# Spec Delta

## Purpose

定义中心服匹配节拍与 C++ 原件的对齐契约：C++ 只有一个 100ms 的匹配判定定时器，Java 侧由全局 actor 承载的两个匹配定时任务 SHALL 收敛到同一 100ms 节拍，且 SHALL 有语义锁测试拒绝回退。

## ADDED Requirements

### Requirement: 匹配判定节拍 SHALL 对齐 C++ c_matcherDelay=100ms

`CentralProcessGraphEntry` 的 `MATCHING_INTERVAL_MILLIS` 与 `MATCH_MGR_UPDATE_INTERVAL_MILLIS` SHALL 均为 100L，SHALL NOT 保留 1000L / 2000L；全局 actor 注册的匹配相关任务 SHALL 按 100ms 触发，`CentralPeriodicTaskTest` 的间隔断言 SHALL 同步。C++ 实证与 Java 自造队列的处置见 `design.md`「C++ 语义实证结论」。

#### Scenario: S1 匹配节拍常量 SHALL 为 100ms

- **WHEN** 核对 `cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604`（`c_matcherDelay = 100`）、`CSBattleMgr.cpp:34-36`（仅一个 `CCSMatchMgr::Update` 定时器）、`BattleMatcher/src/CMatchMgr.cpp:141-150`（Update 接收毫秒参数），并检查 `CentralProcessGraphEntry` 的两个间隔常量与 `initializeGraph()` 注册结果
- **THEN** 两个常量 SHALL 均为 100L，匹配相关 periodicTask SHALL 按 100ms 触发

#### Scenario: S2 真红拒绝节拍回退

- **WHEN** 把 `MATCH_MGR_UPDATE_INTERVAL_MILLIS` 改回 1000L 或 `MATCHING_INTERVAL_MILLIS` 改回 2000L
- **THEN** `MatchCadenceAlignmentTest`（验收项 S2）SHALL FAIL，恢复后 SHALL GREEN

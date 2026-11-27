# match-cadence-alignment Specification

## Purpose

定义中心服匹配节拍与 C++ 原件的对齐契约：C++ 只有一个 100ms 的匹配判定定时器，Java 侧由全局 actor 承载的匹配判定任务 SHALL 收敛到 100ms 节拍，且 SHALL 有语义锁测试拒绝回退。2026-11-27 后续订正：Java 自造的 `processMatching` 队列由 change `register-central-battle-chain-residual-gaps` 删除，匹配判定只剩唯一任务。

## Requirements

### Requirement: 匹配判定节拍 SHALL 对齐 C++ c_matcherDelay=100ms

中心服全局 actor 的匹配判定任务 SHALL 按 100ms 节拍触发，其间隔常量 SHALL 为 100L、SHALL NOT 保留 1000L；已删除的 Java 自造匹配队列节拍常量 SHALL NOT 恢复，匹配判定 SHALL 只保留唯一任务。C++ 实证见 change `activate-battle-full-chain` 的 `design.md`「C++ 语义实证结论」。

#### Scenario: S1 唯一匹配判定节拍常量 SHALL 为 100ms

- **WHEN** 核对 `cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604`（`c_matcherDelay = 100`）、`CSBattleMgr.cpp:34-36`（仅一个 `CCSMatchMgr::Update` 定时器）、`BattleMatcher/src/CMatchMgr.cpp:141-150`，并检查 `CentralProcessGraphEntry` 的间隔常量与 `initializeGraph()` 注册结果
- **THEN** `MATCH_MGR_UPDATE_INTERVAL_MILLIS` SHALL 为 100L，匹配判定 periodicTask SHALL 按 100ms 触发，且 `MATCHING_INTERVAL_MILLIS` SHALL NOT 存在

#### Scenario: S2 真红拒绝节拍回退

- **WHEN** 把 `MATCH_MGR_UPDATE_INTERVAL_MILLIS` 改回 1000L
- **THEN** `MatchCadenceAlignmentTest`（验收项 S2）SHALL FAIL，恢复后 SHALL GREEN

# create-battle-thread-start-order Specification

## Purpose

CentralServer 下发 CreateBattle 后的建战时序契约：装配期在 owner 线程启动前写入全部玩家与状态，装配代码 SHALL NOT 依赖尚未启动的线程，状态写完后才由 startBattle 启动 actor 并下发成功响应。

## Requirements

### Requirement: 建战装配期 SHALL NOT 依赖尚未启动的 owner 线程

CentralServer 下发 CreateBattle 后的装配阶段 SHALL 允许 `getProcessingThread()` 为 null，加人、状态写入与日志 SHALL NOT 因读取 owner 线程名而中断；全部状态写入完成后 SHALL 才由 `startBattle` 启动 owner 线程。

#### Scenario: 装配期加人后启动（S1）

- **WHEN** 对 pending-start 的战斗会话执行 `addPlayerToBattle` 再执行 `startBattle`
- **THEN** 加人 SHALL 返回 true 且不抛异常，启动前 `getProcessingThread()` SHALL 为 null，启动后 SHALL 非 null 且会话 SHALL 处于 running
- **AND THEN** `CreateBattleThreadStartOrderTest` 的 S1 用例 SHALL 以「恢复直接调用 getName()」验证真红

### Requirement: CreateBattle SHALL 成功创建战斗并下发成功响应

SceneServer 处理 CS 下发的 CreateBattle 时 SHALL 完成玩家装配、启动 owner 线程、下发 BattleBaseInfo 并回 `CreateBattleResponse` 成功，SHALL NOT 回 `battleId=-1, success=false`，SHALL NOT 让客户端的进入战斗请求因战斗未运行被拒。

#### Scenario: 建战入口成功路径（S2）

- **WHEN** `BattleMessageService.handleCreateBattle` 收到带真人玩家信息的 CreateBattle
- **THEN** SHALL 返回 true，战斗会话 SHALL 处于 running 且玩家数 SHALL 为 1
- **AND THEN** `CreateBattleThreadStartOrderTest` 的 S2 用例 SHALL 以「恢复直接调用 getName()」验证真红

#### Scenario: 单进程运行（S3）

- **WHEN** 以 ALL_IN_ONE 启动并达成一次 6/6 匹配
- **THEN** SS 日志 SHALL NOT 含 `Error handling create battle message` 或 `CreateBattleResponse ... success=false`，CS 侧 SHALL 收到成功响应且客户端 SHALL 进入选择英雄界面

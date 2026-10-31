## Why

Java 在同一 battleId 上二次收到 `CreateBattle` 时，走的是「刷新运行期」（`refreshExistingRuntime`）
甚至「停掉旧 session + 注销 + 重建」（`EnhancedBattleSessionManager.java:96-126`）。
这两条路径在 C++ 都没有对应物：

- C++ `OnMsgFromCS_CreateBattle` 发现 battleId 已存在就直接记 warning 并返回 `eEc_existBattle`
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:37-41`），
  且**不发 `CreateBattleResponse`**（响应构造在函数尾部 `:210-213`，早退被跳过）。
- C++ 的战斗类型在建战时就定死（`new CSSGuideBattle` / `new CSSBattle`，`:46`），运行期不会换类型，
  因此 Java 的 `requiresRuntimeReplacement`（guide 特化切换 → 重建）也是自造。

更关键的是：这两条自造路径正是 `BattleSession` 上 `navMap` / `mapId` / `battleInfo` 三个 `volatile`
**唯一站得住脚的理由**（对已运行的战斗做无同步的运行期重装配）；它们同时也是
「EnterBattle 先到就建占位战斗」这一兜底存在的前提——而 C++ 对应处
（`SSBattleMgr_GCMsg.cpp:51-57`）是返回 `eEC_InvalidBattleID`，根本不建战斗。

删掉这些自造路径，Java 的 battleId 语义才与 C++ 一致，三个 `volatile` 也才能退化为纯冗余、
按 `audit-battle-thread-ownership` 的分类清单安全删除。

## What Changes

- **重复 `CreateBattle` 按 C++ 拒绝**：battleId 已存在时记 warn 并返回既有 `BattleInfo`，
  SHALL NOT 重装配、SHALL NOT 停旧重建、SHALL NOT 再发 `CreateBattleResponse`、SHALL NOT 重复加玩家。
- **删除 `BattleSessionRuntimeFactory.refreshExistingRuntime`（`:136`）与 `requiresRuntimeReplacement`（`:150`）**。
- **删除 `createBattleWithId` 里的「停止旧 session + 注销 + 重建」分支**（`:96-126`）。
- **删除 EnterBattle 的占位战斗兜底**：`BattleService.ensureBattleForEnter`（`:166`）的创建分支与
  `EnhancedBattleSessionManager.submitBattleMessage`（`:509-527`）里的 placeholder 创建，
  对齐 C++ `eEC_InvalidBattleID`（战斗不存在时报错，不创建）。
- **保留**：`supportsGuideBattleSpecialization()`（`BattleSession.java:794`，被 `:1829` 与
  `BattleSpawnSystem.java:304` 使用）；首次建战链路；`volatile` 字段本身（删除归后续 change）。

## Capabilities

### New Capabilities

- `duplicate-battle-creation`：battleId 唯一性语义——重复 `CreateBattle` 的处理方式、
  建战失败/战斗缺失时不得就地兜底创建、以及建战幂等性的边界。

### Modified Capabilities

- 无。既有 spec 未约束重复建战行为。

## Impact

- **架构原则 A1（线程边界与职责边界不得下沉）**：消掉一条最大的运行期越界写入路径
  （外部线程对运行中战斗重设 `battleInfo`/`mapId`/`navMap`），为后续删除三个 `volatile` 铺路。
- **架构原则 A6（完整复刻 C++ 语义、禁止自造）**：删除三条 C++ 无对应物的自造路径
  （运行期刷新、特化切换重建、EnterBattle 占位建战）。
- **行为变更（**BREAKING**）**：此前「重复 CreateBattle 会刷新/重建战斗」的行为被改为「拒绝并保留既有战斗」；
  此前「EnterBattle 先到会建占位战斗」被改为「拒绝进入」。协议与消息 ID 不变。
- **受影响文件**：`scene-server/.../battle/manager/{EnhancedBattleSessionManager,BattleSessionRuntimeFactory}.java`、
  `battle/service/BattleService.java`、`battle/entry/BattleEntryAppService.java`、
  `service/BattleMessageService.java`（回包分支）。
- **不涉及 C++ 语义以外的改动**，按 `.codebuddy/rules/移植文档沉淀规则.md` 属移植对齐类，
  归档前需回写 `SceneServerAnalysis`。
- **【待确认】**：全部日志文件中未检索到 `Refreshed existing battle runtime` /
  `Recreating battle runtime` / `CreateBattle miss detected` 三条 marker，
  即这些路径疑似从未在现网触发；删除的风险评估依赖联调复验。

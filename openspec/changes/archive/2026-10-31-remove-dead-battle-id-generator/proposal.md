## Why

`EnhancedBattleSessionManager` 里有一个**只写不读**的 battleId 水位：

- `BATTLE_ID_GENERATOR`（`:48`，初值 1000）唯一的写入点是 `createBattleWithId` 开头
  `BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId))`（`:71`）；
  全库（`src/main` 与 `src/test`）**没有任何读取点**。
- 因为它在判重分支之前执行，被拒绝的重复建战也会抬高这个水位——水位本身没人读，但这是
  「先无条件抬高、再判断该不该建」的错误顺序。

C++ 侧对照：

- SceneServer 的 `CSSBattleMgr::m_un64MaxBattleID` 只在构造时初始化为 1
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr.cpp:25`），
  **全库没有任何更新点**——SS 不维护 battleId 水位。
- SS 上报给 CS 的 `maxbattleid` 是遍历现存战斗现算出来的
  （`SSBattleMgr_MsgPoster.cpp:25-34`：`if (pBattle->GetBattleID() > maxbattleId) maxbattleId = ...`），不来自水位。
- battleId 的唯一发号器在 CentralServer：`CSBattleMgr.h:41 GenerateBattleID() { return ++m_un64MaxBattleID; }`；
  Java 的对应物是 `central-server` 的 `BattleIdGenerator`（`BattleManager.java:93` 取号、
  `BattleReconciliationService.java:45` 抬水位）。

所以 scene 侧这个静态水位是 Java 自造且已死的字段。

## What Changes

- 删除 `EnhancedBattleSessionManager.BATTLE_ID_GENERATOR` 字段与 `createBattleWithId` 中的 `updateAndGet` 调用。
- 新增 `battle-id-watermark` capability：禁止 SceneServer 再引入 battleId 水位/发号器，
  battleId SHALL 由 CentralServer 下发（对齐 C++ `CCSBattleMgr::GenerateBattleID`）。
- 不改建战流程、不改动 `createBattleWithId` 的判重语义、不动协议。

## Capabilities

### New Capabilities

- `battle-id-watermark`：battleId 的归属与水位维护方——发号与水位抬升 SHALL 只发生在 CentralServer，
  SceneServer SHALL NOT 持有 battleId 生成器或水位字段。

### Modified Capabilities

- 无。既有 spec 未约束 battleId 水位归属。

## Impact

- **架构原则 A6（完整复刻 C++ 语义、禁止自造）**：删除 C++ 无对应物的自造水位字段。
- **架构原则 A1**：`createBattleWithId` 不再在判重前做无意义的全局副作用。
- **受影响文件**：`scene-server/.../battle/manager/EnhancedBattleSessionManager.java`（删 1 字段 + 1 行）。
- **无破坏性变更**：该字段无读取点，删除不改变任何可观测行为；协议与消息 ID 不变。
- **不涉及玩法/C++ 语义移植**（删除自造死代码），按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，
  归档说明需注明「无 C++ 语义变更，不同步 SceneServerAnalysis」，但 `08-Java迁移代码对照表.md` 需登记条目。

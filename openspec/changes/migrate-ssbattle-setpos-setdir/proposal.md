## Why

C++ `CSSBattle` 提供了两个静态工具函数 `SetPos` 和 `SetDir`，统一将服务端 `CVector3D` 坐标/方向向量转换为协议消息 `GSToGC::Pos` / `GSToGC::Dir`，并在 `SyncState`、`GOAppear`、技能特效同步等所有下行消息构造链路中集中调用。

Java 侧目前缺少对应的集中工具类，相同协议序列化逻辑散落在多个系统中重复实现（`MovementSyncSystem`、`SkillStateSyncSystem`、`SightNotifyService`、`ActionStateSyncSystem`、`BattleNotifyService` 等），存在以下问题：

1. **行为一致性风险**：各系统独立构造 `Pos`/`Dir` 时，角度计算、坐标取整等细节可能出现偏差，导致与 C++ 行为不一致。
2. **重复代码**：相同的 `(int) Math.round(posX)` + `BattleMath.calcAngleDeg(dir)` 模式在 10+ 处重复。
3. **迁移对齐困难**：后续从 C++ 移植 `SyncState`、`ResetPos` 等调用链时，需要逐处手动对齐协议构造逻辑。

## What Changes

- **新增** `BattleProtocolUtils` 工具类，提供静态方法：
  - `static GSToGC.Pos toPos(Position pos)`
  - `static GSToGC.Pos toPos(float x, float z)`
  - `static GSToGC.Dir toDir(Vector3 dir)`
  - `static GSToGC.Dir toDir(float dx, float dz)`
  - `static int calcProtocolAngle(Vector3 dir)`（封装 `BattleMath.calcAngleDeg` 语义，明确协议角度单位）
- **重构** 所有散落的 `Pos`/`Dir` 构造点，改为调用 `BattleProtocolUtils`。
- **对齐** C++ `SetPos`/`SetDir` 的调用链语义，确保 `SyncState`（含 `Free`/`Running`/`PrepareSkill`/`ReleasingSkill`/`UsingSkill`/`LastingSkill`/`Relive`/`Dead` 等状态）下行构造与 C++ 一致。

## Capabilities

### New Capabilities

- `battle-protocol-utils`：集中管理 `CVector3D → GSToGC.Pos` 和 `方向向量 → GSToGC.Dir` 的协议序列化逻辑，统一坐标取整、角度计算、消息构造等行为。

### Modified Capabilities

（无，本次仅新增工具类并重构现有调用点，不改变外部规格行为。）

## Impact

- **受影响代码**：
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/MovementSyncSystem.java`
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SkillStateSyncSystem.java`
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/ActionStateSyncSystem.java`
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/notify/SightNotifyService.java`
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleNotifyService.java`
  - 其他构造 `GSToGC.Pos` / `GSToGC.Dir` 的 System/Service 类。
- **协议行为**：不改变下行消息内容（重构前后协议字段值一致）。
- **性能**：无显著影响（工具类为静态方法，无额外对象分配）。

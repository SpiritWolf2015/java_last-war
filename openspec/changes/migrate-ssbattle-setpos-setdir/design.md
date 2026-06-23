## Context

C++ `CSSBattle` 提供了两个静态工具函数：

- `SetPos(const CVector3D& pos, GSToGC::Pos& toPos)`：将 `CVector3D`（X/Z 坐标）转换为协议 `Pos` 消息（`set_x`/`set_z`）。
- `SetDir(const CVector3D& dir, GSToGC::Dir& toDir)`：将方向向量转换为协议 `Dir` 消息（`set_angle(atan2f(z,x) * 10000)`）。

这两个函数在 C++ 的 `SyncState`、`GOAppear`、`SSSkillEffect_Range` 等所有下行消息构造链路中集中调用。

Java 侧目前缺少对应的集中工具类，相同协议序列化逻辑散落在多个系统中重复实现：
- `MovementSyncSystem`（RunningState / FreeState）
- `SkillStateSyncSystem`（PrepareSkillState / ReleaseSkillState / UsingSkillState / LastingSkillState）
- `ActionStateSyncSystem`（ReliveState / DeadState / FreeState）
- `SightNotifyService`（GOAppear）
- `BattleNotifyService`（NotifySkillModelStartForceMove 等）

## Goals / Non-Goals

**Goals:**

- 集中管理 `Position → GSToGC.Pos` 和 `Vector3 → GSToGC.Dir` 的协议序列化逻辑。
- 消除重复转换代码，降低行为一致性风险。
- 为后续从 C++ 移植 `SyncState`、`ResetPos` 等调用链提供统一收口点。

**Non-Goals:**

- 不改变下行协议消息的格式（重构前后协议字段值保持一致）。
- 不修复潜在的角度计算偏差问题（记录为风险，见下文）。

## Decisions

### Decision 1：工具类名称与位置

**决策**：在 `com.gzc.just.play.last.war.sceneserver.battle.util` 包中新增 `BattleProtocolUtils` 工具类。

**理由**：
- 与现有工具类 `BattleMath` 同包，便于发现和使用。
- 静态方法，无实例化，与 C++ 静态函数语义一致。
- 命名明确表达"协议消息构造"职责。

### Decision 2：暴露的方法签名

**决策**：提供以下静态方法：

```java
static GSToGC.Pos toPos(Position pos)
static GSToGC.Pos toPos(float x, float z)
static GSToGC.Dir toDir(Vector3 dir)
static GSToGC.Dir toDir(float dx, float dz)
```

**理由**：
- `Position` 是 Java 侧标准坐标类，`Vector3` 是标准方向类。
- 提供 raw float 重载，允许调用方在没有对象时直接传入坐标/方向分量。
- 与 C++ `SetPos(const CVector3D&, GSToGC::Pos&)` 和 `SetDir(const CVector3D&, GSToGC::Dir&)` 签名对齐。

### Decision 3：坐标取整策略

**决策**：使用 `(int) Math.round(x)` 进行坐标取整，与现有 Java 代码保持一致。

**C++ 对照**：
- C++ `SetPos` 直接赋值 `toPos.set_x(pos.m_fX)`，依赖协议层的浮点→整型转换（通常是截断）。
- Java 现有代码使用 `Math.round()` 四舍五入。

**风险**：C++ 与 Java 的坐标取整策略可能存在偏差。
- **缓解措施**：记录为已知风险，在后续 C++ 协议对齐专项中统一处理。

### Decision 4：角度计算策略

**决策**：使用 `BattleMath.calcAngleRadTimes10000(dir)` 计算角度，与 C++ `SetDir` 完全对齐。

**C++ 对齐依据**：

C++ `CSSBattle::SetDir` 实现：
```cpp
void CSSBattle::SetDir(const CVector3D& dir, GSToGC::Dir& toDir) {
    toDir.set_angle(atan2f(dir.m_fZ, dir.m_fX) * 10000);
}
```

Java 新增 `BattleMath.calcAngleRadTimes10000`：
```java
public static int calcAngleRadTimes10000(Vector3 dir) {
    if (dir == null) {
        return 0;
    }
    return (int) (Math.atan2(dir.getZ(), dir.getX()) * 10000);
}
```

**公式对齐验证**：

| 实现 | 计算公式 | 示例：dir=(1,0,0) | 示例：dir=(0,0,1) |
|------|----------|---------------------|---------------------|
| C++ `SetDir` | `atan2f(z,x) * 10000` | `atan2f(0,1)*10000 = 0` | `atan2f(1,0)*10000 = 15708` |
| Java `calcAngleRadTimes10000` | `atan2(z,x) * 10000` | `atan2(0,1)*10000 = 0` | `atan2(1,0)*10000 = 15708` |

**已废弃**：`BattleMath.calcAngleDeg` 标记为 `@Deprecated`，协议角度场景请使用 `calcAngleRadTimes10000`。

## Risks / Trade-offs

**[Risk] 坐标取整策略偏差**
- C++ `SetPos` 直接赋值 `toPos.set_x(pos.m_fX)`，依赖协议层的浮点→整型转换（通常是截断）。
- Java 使用 `Math.round()` 四舍五入。
- **Mitigation**：记录为已知风险，后续专项处理。

**[Risk] 重构引入回归**
- **Mitigation**：为每个修改后的调用点补充单元测试；合并前全量运行现有测试套件。

## Open Questions

1. **是否需要将 `BattleProtocolUtils` 扩展至其他高频协议构造类型**（如 `GSToGC.Speed` 等）？建议后续按需扩展。

## Migration Plan

1. ~~新增 `BattleProtocolUtils` 工具类（静态方法）。~~ ✅ 已完成
2. ~~在 `BattleMath` 中新增 `calcAngleRadTimes10000`，废弃 `calcAngleDeg`。~~ ✅ 已完成
3. 逐文件重构调用点（将 `calcAngleDeg` 替换为 `calcAngleRadTimes10000`）：
   - [x] `MovementSyncSystem`
   - [x] `SkillStateSyncSystem`
   - [x] `ActionStateSyncSystem`
   - [x] `SightNotifyService`
   - [x] `BattleNotifyService`
   - [x] `FlyEffect`
   - 其他构造 `GSToGC.Dir` 的调用点。
4. 为每个修改点补充单元测试。
5. 全量运行测试，确保无回归。

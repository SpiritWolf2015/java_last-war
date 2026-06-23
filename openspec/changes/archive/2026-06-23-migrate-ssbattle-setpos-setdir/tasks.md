## 1. 新增 BattleMath.calcAngleRadTimes10000（对齐 C++ SetDir）

- [x] 1.1 在 `BattleMath.java` 中新增 `calcAngleRadTimes10000(Vector3 dir)` 方法，实现 `atan2(z, x) * 10000`。
- [x] 1.2 将 `calcAngleDeg` 标记为 `@Deprecated`，Javadoc 指向 `calcAngleRadTimes10000`。
- [x] 1.3 运行现有测试验证无回归。

## 2. 全局替换 calcAngleDeg → calcAngleRadTimes10000

- [x] 2.1 `SightNotifyService.java`：`buildAppearInfo()` 和 `buildRangeMsg()` 中的 `calcAngleDeg` → `calcAngleRadTimes10000`。
- [x] 2.2 `SkillStateSyncSystem.java`：`buildMessage()` 和 `sendFreeStateToVisibleWatchers()` 中的 `calcAngleDeg` → `calcAngleRadTimes10000`。
- [x] 2.3 `MovementSyncSystem.java`：`syncUnit()` 中的 `calcAngleDeg` → `calcAngleRadTimes10000`。
- [x] 2.4 `BattleNotifyService.java`：所有 `calcAngleDeg` 调用点（共 6 处）替换为 `calcAngleRadTimes10000`。
- [x] 2.5 `ActionStateSyncSystem.java`：所有 `calcAngleDeg` 调用点（共 4 处）替换为 `calcAngleRadTimes10000`。
- [x] 2.6 `FlyEffect.java`：`notifySkillModelEmit` 中的 `calcAngleDeg` → `calcAngleRadTimes10000`。
- [x] 2.7 全文搜索确认无遗漏的 `calcAngleDeg` 协议调用点（仅剩 `BattleMath.java` 中的方法定义）。
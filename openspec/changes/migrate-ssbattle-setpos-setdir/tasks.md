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

## 3. 验证

- [ ] 3.1 全量运行测试：`mvn clean test -pl scene-server`，确保无回归。
- [ ] 3.2 对比重构前后 `Dir.angle` 字段值，确认与 C++ `SetDir` 计算一致。
- [ ] 3.3 如果有客户端联调环境，验证方向显示是否正确。

## 4. 提交与代码审查

- [ ] 4.1 提交代码，写清 commit message（关联本 OpenSpec 变更 `migrate-ssbattle-setpos-setdir`）。
- [ ] 4.2 发起代码审查，重点确认：`calcAngleRadTimes10000` 与 C++ `SetDir` 公式一致、所有调用点已替换。
- [ ] 4.3 根据审查反馈修改并合并。

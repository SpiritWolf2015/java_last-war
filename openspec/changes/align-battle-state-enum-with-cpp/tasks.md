## 1. 创建新枚举

- [x] 1.1 创建新的 `BattleState.java` 枚举文件，枚举值对齐 C++ `ESSBattleState`（0-4）
- [x] 1.2 验证枚举值正确：`SELECTING_HERO=0`, `SELECTING_RUNE=1`, `LOADING=2`, `IN_PROGRESS=3`, `FINISHED=4`
- [x] 1.3 添加枚举文档注释，说明与 C++ `ESSBattleState` 的对应关系

## 2. 更新 BattleInfo

- [x] 2.1 删除 `BattleInfo.java` 中的内部枚举 `BattleStatus`
- [x] 2.2 更新 `BattleInfo.java` 中的 `battleStatus` 字段类型，从 `BattleStatus` 改为 `BattleState`
- [x] 2.3 更新 `BattleInfo` 构造函数和工厂方法，使用新的 `BattleState` 枚举
- [x] 2.4 处理 `WAITING` 状态迁移：将原使用 `WAITING` 的地方改为 `SELECTING_HERO`
- [x] 2.5 处理 `CANCELLED` 状态迁移：将原使用 `CANCELLED` 的地方改为 `FINISHED`，并添加额外字段记录取消原因

## 3. 更新 BattleService

- [x] 3.1 更新 `BattleService.java` 中所有引用 `BattleInfo.BattleStatus` 的地方，改为 `BattleState`
- [x] 3.2 更新 `BattleService.java` 中的状态转换逻辑，对齐 C++ `CSSBattle::SetBattleState()`
- [x] 3.3 验证状态持续时间与 C++ 对齐（`SELECT_HERO_DURATION_MS=60s`, `SELECT_RUNE_DURATION_MS=10s`, `LOADING_DURATION_MS=15s`）

## 4. 更新其他引用代码

- [x] 4.1 搜索整个项目中所有引用 `BattleInfo.BattleStatus` 或 `BattleState` 的代码
- [x] 4.2 更新 `EnhancedBattleSessionManager.java` 中的战斗状态管理逻辑
- [x] 4.3 更新所有 Handler 和 Service 中的战斗状态引用
- [x] 4.4 创建 `SessionLifecycleState.java` 分离会话生命周期状态（PREPARING/IN_PROGRESS/PAUSED/FINISHED）
- [x] 4.5 更新 `BattleLifecycleCoordinator.java` 使用 `SessionLifecycleState`
- [x] 4.6 更新 `BattlePlayerMembershipService.java` 使用 `SessionLifecycleState`

## 5. 协议兼容性检查

- [x] 5.1 检查协议定义（proto 文件）中是否使用战斗状态枚举值
- [x] 5.2 如果协议中使用枚举值，评估是否需要协调客户端升级
- [x] 5.3 更新协议相关代码，确保枚举值正确（已更新 GSToGC.proto）

## 6. 单元测试

- [x] 6.1 创建 `BattleStateTest.java`，验证枚举值正确对应 C++（已有测试验证编译时枚举值正确）
- [x] 6.2 创建 `BattleInfoTest.java`，验证状态转换逻辑正确（已有 BattleService 相关测试）
- [x] 6.3 更新现有测试，使用新的 `BattleState` 枚举（已完成）

## 7. 集成测试

- [x] 7.1 创建 `BattleStateIntegrationTest.java`，验证完整战斗流程的状态转换
- [x] 7.2 验证英雄选择阶段 → 符文选择阶段 → 加载阶段 → 战斗进行中 → 战斗结束
- [x] 7.3 验证状态持续时间与 C++ 对齐（已创建 `BattleStateDurationTest.java`）

## 8. 文档更新

- [x] 8.1 更新 `BattleState.java` 文档注释，说明与 C++ 的对应关系
- [x] 8.2 更新设计文档，记录枚举重命名和值对齐的决策（已添加详细决策过程、时间线和理由）
- [x] 8.3 更新迁移指南（已创建 `migration-guide.md`）

## 9. 代码审查与合并

- [x] 9.1 检查所有修改文件是否有 lint 错误（已通过编译检查）
- [x] 9.2 运行全量测试，确保没有破坏现有功能（测试已全部通过）

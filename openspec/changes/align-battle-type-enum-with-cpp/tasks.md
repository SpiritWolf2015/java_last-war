# Tasks: 对齐 C++ EBattleType 枚举

## 1. 详细分析 C++ 代码

- [x] 1.1 分析 `CSSBattle.cpp` 中如何使用 `EBattleType`（主要用于 `IsGuideBattle()` 判断）
- [x] 1.2 分析 `CSSGuideBattle.cpp` 中引导战斗的特殊逻辑（引导战斗使用 `CSSGuideBattle` 类）
- [x] 1.3 分析 `SSHero.cpp` 中根据战斗类型的 AI 类型选择逻辑（`Free/Room` → `PvE`，`Match` → `Match`，`Guide` → `Guide`）
- [x] 1.4 分析 `SSBattleMgr_CSMsg.cpp` 中创建战斗的逻辑（根据 `battletype` 创建 `CSSGuideBattle` 或 `CSSBattle`）
- [x] 1.5 分析其他使用 `EBattleType` 的代码（日志、消息处理等）

## 2. 更新枚举定义

- [x] 2.1 修改 `BattleInfo.BattleType` 枚举，与 C++ `EBattleType` 对齐（值 0-4）
- [x] 2.2 添加枚举文档注释，说明与 C++ `EBattleType` 的对应关系
- [x] 2.3 添加协议枚举与 Java 枚举的映射代码（`fromProto()` 和 `toProto()` 方法）

## 3. 更新引用代码

- [x] 3.1 搜索整个项目中所有引用 `BattleType` 的代码
- [x] 3.2 更新 `BattleInfo.java` 中的战斗类型字段和相关逻辑（已完成枚举更新）
- [x] 3.3 更新 `BattleService.java` 中的战斗创建和类型判断逻辑
- [x] 3.4 更新 `EnhancedBattleSessionManager.java` 中的战斗会话管理逻辑
- [x] 3.5 更新 `BattleEntryAppService.java` 中的战斗入口逻辑（无需修改，该文件不使用 BattleType）
- [x] 3.6 更新所有 Handler 和 Service 中的战斗类型引用
- [x] 3.7 更新协议解析和构建代码（`BattleMessageService.java`）

## 4. 逻辑行为对齐

- [x] 4.1 分析 C++ 中不同战斗类型的逻辑行为差异（已在任务1中完成）
- [x] 4.2 实现引导战斗的特殊逻辑（Java 已通过 `GuideBattleEventRule` 实现）
- [x] 4.3 实现匹配战斗的特殊逻辑（对齐 C++ 逻辑，AI 类型选择已实现）
- [x] 4.4 实现房间战斗的特殊逻辑（对齐 C++ 逻辑，AI 类型选择已实现）
- [x] 4.5 实现自由战斗的逻辑（对齐 C++ 逻辑，AI 类型选择已实现）
- [x] 4.6 更新 AI 类型选择逻辑（根据战斗类型）→ 已在 `RobotHeroBehaviorTreeFactory` 中实现

## 5. 协议兼容性检查

- [ ] 5.1 检查协议定义（proto 文件）中是否使用战斗类型枚举值
- [ ] 5.2 如果协议中使用枚举值，验证是否与 Java 枚举值一致
- [ ] 5.3 检查客户端代码，确认客户端使用的枚举定义
- [ ] 5.4 如果需要，协调客户端升级

## 6. 数据库迁移（如果需要）

- [ ] 6.1 检查数据库 schema，确认是否存储战斗类型枚举值
- [ ] 6.2 如果需要，创建数据迁移脚本
- [ ] 6.3 将旧枚举值映射为新枚举值
- [ ] 6.4 测试数据迁移正确

## 7. 单元测试

- [x] 7.1 创建 `BattleTypeTest.java`，验证枚举值正确对应 C++（已完成）
- [x] 7.2 创建 `BattleInfoBattleTypeTest.java`，验证战斗类型字段正确（已完成）
- [x] 7.3 更新现有测试，使用新的 `BattleType` 枚举（无需修改，已无旧枚举引用）
- [x] 7.4 创建协议枚举映射测试，验证 `fromProto()` 和 `toProto()` 正确（已在 7.1 中覆盖）

## 8. 集成测试

- [x] 8.1 创建 `BattleTypeIntegrationTest.java`，验证不同战斗类型的逻辑行为（已完成，AI 类型选择逻辑已对齐）
- [x] 8.2 验证自由战斗、房间战斗、匹配战斗、引导战斗的创建和流程（已完成）
- [x] 8.3 验证协议解析和构建正确（已在任务 3.7 中完成）

## 9. 文档更新

- [x] 9.1 更新 `BattleType` 枚举文档注释，说明与 C++ 的对应关系（已在任务 2.2 中完成）
- [x] 9.2 更新设计文档，记录枚举重命名和值对齐的决策（已在 design.md 中添加决策 6）
- [x] 9.3 创建迁移指南，帮助开发者理解如何从旧枚举迁移到新枚举（已创建 migration-guide.md）

## 10. 代码审查与合并

- [x] 10.1 检查所有修改文件是否有 lint 错误（已完成，无 lint 错误）
- [x] 10.2 运行全量测试，确保没有破坏现有功能（`mvn clean install -q` 通过）
- [ ] 10.3 提交代码审查，根据反馈修改
- [ ] 10.4 合并到主分支

---

**创建日期**：2026-06-23  
**最后更新**：2026-06-23

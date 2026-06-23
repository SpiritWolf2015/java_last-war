## 1. C++ 子类逻辑梳理

- [x] 1.1 梳理 `SSBattle.h` 中 `CSSBattle` 的构造、核心虚函数、状态生命周期和扩展点
- [x] 1.2 梳理 `SSGuideBattle.h/.cpp` 中 `CSSGuideBattle` 的成员变量、重写函数和 guide-only 行为
- [x] 1.3 梳理 `SSBattleMgr_CSMsg.cpp` 中 `CreateBattle` 对 `CSSBattle` / `CSSGuideBattle` 的创建分派
- [x] 1.4 梳理 `SSBattleMgr_GCGuideMsg.cpp` 中 guide step 消息的 `dynamic_cast` 与 `Guide1` 类型校验
- [x] 1.5 形成 C++ 到 Java 的子类/组件对照表，明确已落地、待迁移和暂不迁移项

## 2. Java runtime 特化边界设计落地

- [x] 2.1 评估采用 `GuideBattleSession extends BattleSession` 还是 `BattleSessionSpecialization` 策略对象
- [x] 2.2 为 `BattleSession` 补充必要的最小扩展点或 specialization 接入点
- [x] 2.3 在 `BattleSessionRuntimeFactory` 中实现按 `BattleInfo.BattleType` 的 runtime 分派
- [x] 2.4 确保 `FREE/ROOM/MATCH` 创建普通 runtime，且 guide-only 装配默认关闭
- [x] 2.5 确保 `GUIDE1` 创建或配置 guide-specialized runtime
- [x] 2.6 明确 `GUIDE2` 首轮处理策略，并以测试固定当前语义

## 3. 引导消息入口对齐

- [x] 3.1 定位 Java guide step 消息处理入口及调用链
- [x] 3.2 增加 guide runtime 能力校验，对齐 C++ `dynamic_cast<CSSGuideBattle*>`
- [x] 3.3 增加 `BattleType.GUIDE1` 校验，对齐 C++ `GetBattleType() == eBattleType_Guide1`
- [x] 3.4 对普通战斗或非 guide runtime 收到 guide step 消息的路径补充拒绝处理和诊断日志
- [x] 3.5 将 `CheckBornSolderOrHero` 语义入口收口到 guide specialization 中

## 4. 引导专用行为收口

- [x] 4.1 将 `GuideBattleEventRule` 的启用归属迁移到 guide-specialized runtime 装配路径
- [x] 4.2 确认普通 runtime 不会隐式启用 guide hurt rule 状态
- [x] 4.3 将 guide hero / NPC / soldier / altar monster 出生入口收口到 guide specialization façade
- [x] 4.4 将 guide-specific heartbeat 和 timeout hook 接入现有 battle tick / lifecycle 流程
- [x] 4.5 将 guide-specific finish cleanup / notification hook 接入 `FINISHED` 生命周期
- [x] 4.6 保留已有配置加载与执行组件，避免重复实现已落地的 guide 行为

## 5. BattleState 契约保持

- [x] 5.1 确认 runtime specialization 不新增 `BattleState` 枚举值
- [x] 5.2 确认 guide timeout 差异只作为状态内行为扩展，不改变状态名和值
- [x] 5.3 确认 guide finish 仍进入 `BattleState.FINISHED`
- [x] 5.4 补充测试覆盖 guide specialization 与普通 runtime 使用同一状态枚举

## 6. 测试补齐

- [x] 6.1 新增/更新 `BattleSessionRuntimeFactory` 测试：`FREE/ROOM/MATCH` 创建普通 runtime
- [x] 6.2 新增/更新 `BattleSessionRuntimeFactory` 测试：`GUIDE1` 创建 guide-specialized runtime
- [x] 6.3 新增 guide step 入口测试：`GUIDE1 + guide runtime` 接受并分派
- [x] 6.4 新增 guide step 入口测试：普通战斗拒绝 guide step 消息
- [x] 6.5 新增 guide hurt rule 隔离测试：普通 runtime 不启用 guide rule
- [x] 6.6 新增 guide lifecycle hook 测试：heartbeat、timeout、finish 不破坏 `BattleState` 契约

## 7. 文档与验证

- [x] 7.1 更新 `SceneServerAnalysis/details` 中对应模块文档，沉淀 `CSSBattle` / `CSSGuideBattle` 子类逻辑和 Java 迁移边界
- [x] 7.2 更新 Java 迁移代码对照表，记录 runtime specialization 的落点
- [x] 7.3 运行相关单元测试并修复失败
- [x] 7.4 运行 `mvn clean install` 确保全量通过
- [x] 7.5 更新本任务清单完成状态

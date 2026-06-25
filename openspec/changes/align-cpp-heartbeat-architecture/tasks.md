## 1. Rename GameUnit.processHeartbeat to onHeartBeat

- [x] 1.1 Rename `GameUnit.processHeartbeat(long, long)` to `onHeartBeat(long, long)` (align with C++ `CSSGameUnit::OnHeartBeat()`)
- [x] 1.2 Update all callers of `processHeartbeat()` to call `onHeartBeat()` instead (search and replace in entire project)
- [x] 1.3 Remove AI logic from `GameUnit.onHeartBeat()` (move to `NPC.onHeartBeat()`)

## 2. Modify NPC Class

- [x] 2.1 Override `onHeartBeat(long currentTime, long deltaTime)` in `NPC` class (align with C++ `CSSNPC::OnHeartBeat()`)
- [x] 2.2 Implement `NPC.onHeartBeat()` to call `aiController.heartBeat()` (align with C++ `m_pAI->HeartBeat()`)
- [x] 2.3 Remove `protected abstract void processAI(long currentTime, long deltaTime)` from `NPC` class
- [x] 2.4 Update `NPC` subclasses to remove `processAI()` implementations (anonymous inner classes in `BattleMapNpcManager`, `BattleSpawnSystem`, `SkillEffectFactory`)
- [x] 2.5 Add unit tests to verify `NPC.onHeartBeat()` correctly calls `AIController.heartBeat()` - **已完成（2026-06-25）**

## 3. Modify Hero Class

- [x] 3.1 Rename `Hero.processHeartbeat()` to `Hero.onHeartBeat()` (override parent class method)
- [x] 3.2 Ensure `Hero.onHeartBeat()` does not call AI logic (heroes are player-controlled)
- [x] 3.3 Add unit tests to verify `Hero.onHeartBeat()` does not call `AIController.heartBeat()` - **已完成（2026-06-25）**

## 4. Delete All processAI Implementations

- [x] 4.1 Delete `processAI()` implementation in `BattleMapNpcManager.createStaticNpc()`
- [x] 4.2 Delete `processAI()` implementations in `BattleSpawnSystem.createMonsterNpc()` and related methods
- [x] 4.3 Delete `processAI()` implementation in `SkillEffectFactory.createSummonNpc()`
- [x] 4.4 Delete `processAI()` implementations in all test files (search and replace)

## 5. Verification

- [x] 5.1 Compile project to verify no errors (`mvn compile`) - **已完成（2026-06-24）**
- [x] 5.2 Run existing unit tests to verify no regressions - **已完成（2026-06-25，82个测试用例全部通过）**
- [ ] 5.3 Manual testing: verify static NPC (base, turret) AI behavior unchanged
- [ ] 5.4 Manual testing: verify monster NPC AI behavior unchanged
- [ ] 5.5 Manual testing: verify summoned NPC AI behavior unchanged
- [ ] 5.6 Manual testing: verify hero behavior unchanged (no AI logic executed)

## 6. Documentation

- [x] 6.1 Update JavaDoc comments in `GameUnit.onHeartBeat()` (explain alignment with C++ `CSSGameUnit::OnHeartBeat()`) - **已完成**
- [x] 6.2 Update JavaDoc comments in `NPC.onHeartBeat()` (explain alignment with C++ `CSSNPC::OnHeartBeat()` and `m_pAI->HeartBeat()`) - **已完成**
- [x] 6.3 Update migration document (`java_last-war/docs/cppToJava/battle/SceneServerAnalysis/`) to reflect the architecture alignment - **已完成（2026-06-24）**

---

## 当前状态（2026-06-25）

### 已完成
1. ✅ 主代码改造（任务1-4）
2. ✅ 测试文件改造（任务4.4）- 删除所有`processAI()`实现
3. ✅ 编译验证（任务5.1）- 编译成功
4. ✅ 单元测试验证无回归（任务5.2）- 82个测试用例全部通过
5. ✅ 补充单元测试（任务2.5、3.3）
   - 任务2.5：`NPCTest.testOnHeartBeatCallsAIControllerHeartBeat()` - 验证`NPC.onHeartBeat()`正确调用`AIController.heartBeat()`
   - 任务3.3：`HeroTest.testOnHeartBeatDoesNotCallAIControllerHeartBeat()` - 验证`Hero.onHeartBeat()`不调用`AIController.heartBeat()`
6. ✅ JavaDoc注释更新（任务6.1-6.2）
7. ✅ 迁移文档更新（任务6.3）- 创建详细改造文档并更新对照表

### 待完成
- **手动测试**（任务5.3-5.6）：需要实际运行游戏验证AI行为不变
  - 5.3 手动测试：验证静态NPC（基地、炮塔）AI行为不变
  - 5.4 手动测试：验证怪物NPC AI行为不变
  - 5.5 手动测试：验证召唤NPC AI行为不变
  - 5.6 手动测试：验证英雄行为不变（不执行AI逻辑）

### 参考资料
- 详细改造文档：`java_last-war/docs/cppToJava/battle/SceneServerAnalysis/details/08-心跳架构对齐-C++OnHeartBeat到Java-onHeartBeat迁移记录.md`
- 迁移对照表更新：`java_last-war/docs/cppToJava/battle/SceneServerAnalysis/08-Java迁移代码对照表.md`（2026-06-24更新）

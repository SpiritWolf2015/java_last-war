# Tasks: add-sight-light-call

> 对应 change：`add-sight-light-call`
> 创建时间：2026-06-03
> 目的：将 C++ `CSSBattle::AddSightLight` / `RemoveSightLight` 调用链移植到 Java

---

## 任务清单

- [x] 1. 分析 C++ 源码：`CSSBattle::AddSightLight` / `RemoveSightLight` 函数逻辑 ✅ 已完成
- [x] 2. 分析 C++ 源码：`CSSight::AddSightLight` / `RemoveSightLight` 底层实现 ✅ 已完成
- [x] 3. 分析 C++ 调用点：`SSBattle_Scene.cpp`（单位进入/离开战场）✅ 已完成
- [x] 4. 分析 C++ 调用点：`SSSkillEffect_Range.cpp`（范围技能效果）✅ 已完成
- [x] 5. 检查 Java 侧现有实现状态：`ISSightLight` / `CssSight` / `CssSightMgr` ✅ 已完成
- [x] 6. 新增 `SightSystem.addSightLight(light, asSightObj, camp)` 方法 ✅ 已完成
- [x] 7. 新增 `SightSystem.removeSightLight(light, asSightObj, camp)` 方法 ✅ 已完成
- [x] 8. 修改单位进入战场逻辑：调用 `addSightLight`（对齐 C++ `EnterBattle`）✅ 已完成
- [x] 9. 修改单位离开战场逻辑：调用 `removeSightLight`（对齐 C++ `LeaveBattle`）✅ 已完成
- [x] 10. 验证范围技能效果调用点：`registerOrUpdateRangeModel` 已正确调用 `addSightLight` ✅ 已完成
- [x] 11. 验证范围技能效果调用点：`unregisterRangeModel` 已正确调用 `removeSightLight` ✅ 已完成
- [x] 12. 创建单元测试：`AddSightLightCallTest.java` ✅ 已完成
- [x] 13. 运行单元测试并修复错误 ✅ 已完成（10/10 通过）
- [x] 14. 更新文档：`07.4.2-视野系统-AddSightObject函数分析与Java实现.md` 新增第 10 章 ✅ 已完成
- [x] 15. 代码审查：检查 lint 错误和代码质量 ✅ 已完成（0 errors, 0 warnings）
- [x] 16. 归档变更：移动到 `openspec/changes/archive/` ✅ 已完成

---

## 任务详情

### 任务 6：新增 `SightSystem.addSightLight()` 方法

**目标：** 对齐 C++ `CSSBattle::AddSightLight`

**实现步骤：**
1. 在 `SightSystem.java` 中新增方法：
   ```java
   public void addSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)
   ```
2. 实现逻辑：
   - 参数校验：`light == null || camp == null` → 返回
   - 调用 `getSightByCamp(camp, true)` 获取或创建阵营 sight
   - 调用 `cssSightMgr.addSightLight(sight, light)`

**验收标准：**
- 方法签名正确
- 参数校验正确
- 成功将光源添加到阵营 sight

---

### 任务 7：新增 `SightSystem.removeSightLight()` 方法

**目标：** 对齐 C++ `CSSBattle::RemoveSightLight`

**实现步骤：**
1. 在 `SightSystem.java` 中新增方法：
   ```java
   public void removeSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)
   ```
2. 实现逻辑：
   - 参数校验：`light == null || camp == null` → 返回
   - 调用 `getSightByCamp(camp, false)` 获取已存在的阵营 sight（不创建）
   - 如果 sight == null → 返回
   - 调用 `cssSightMgr.removeSightLight(sight, light)`

**验收标准：**
- 方法签名正确
- 参数校验正确
- 成功从阵营 sight 移除光源

---

### 任务 8：修改单位进入战场逻辑

**目标：** 对齐 C++ `SSBattle_Scene.cpp` 第 64-68 行

**实现步骤：**
1. 找到单位进入战场的方法（可能在 `BattleSession` 或 `SightSystem`）
2. 添加判断：
   ```java
   if (gameUnit.getLightDistance() > 0) {
       ISSightLight light = ...;  // 获取单位的 ISSightLight 实现
       ISSightObject asSightObj = ...;  // 获取单位的 ISSightObject 实现
       addSightLight(light, asSightObj, gameUnit.getCamp());
   }
   ```

**验收标准：**
- 单位进入战场时，如果 `getLightDistance() > 0`，自动注册光源
- 单元测试验证

---

### 任务 9：修改单位离开战场逻辑

**目标：** 对齐 C++ `SSBattle_Scene.cpp` 第 92-96 行

**实现步骤：**
1. 找到单位离开战场的方法
2. 添加判断：
   ```java
   if (gameUnit.getLightDistance() > 0) {
       ISSightLight light = ...;
       ISSightObject asSightObj = ...;
       removeSightLight(light, asSightObj, gameUnit.getCamp());
   }
   ```

**验收标准：**
- 单位离开战场时，如果 `getLightDistance() > 0`，自动注销光源
- 单元测试验证

---

### 任务 10-11：验证范围技能效果调用点

**目标：** 确认 `registerOrUpdateRangeModel` / `unregisterRangeModel` 已正确调用 `addSightLight` / `removeSightLight`

**实现步骤：**
1. 搜索 `registerOrUpdateRangeModel` 方法
2. 检查是否已调用 `addSightLight` 或 `cssSightMgr.addSightLight`
3. 搜索 `unregisterRangeModel` 方法
4. 检查是否已调用 `removeSightLight` 或 `cssSightMgr.removeSightLight`
5. 如果没有，补全调用

**验收标准：**
- 范围技能效果开始时，光源正确注册到阵营 sight
- 范围技能效果结束时，光源正确从阵营 sight 移除

---

### 任务 12-13：创建并运行单元测试

**目标：** 验证 `addSightLight` / `removeSightLight` 的正确性和边界条件

**测试场景：**
1. 正常注册/注销
2. 边界条件：`light == null`、`camp == null`
3. 阵营 sight 不存在时的行为
4. 多次注册/注销的幂等性

**验收标准：**
- 单元测试全部通过
- 覆盖率 > 80%

---

### 任务 14：更新文档

**目标：** 在 `07.4.2-视野系统-AddSightObject函数分析与Java实现.md` 中新增 `AddSightLight/RemoveSightLight` 调用链分析章节

**实现步骤：**
1. 读取现有文档
2. 在文档末尾（参考资料章节之前）新增章节：
   - `## 14. AddSightLight / RemoveSightLight 调用链分析`
   - C++ 函数分析
   - Java 实现
   - C++ 与 Java 对应表
   - 迁移提示

**验收标准：**
- 文档更新完成
- 内容准确、完整

---

### 任务 15：代码审查

**目标：** 检查 lint 错误和代码质量

**实现步骤：**
1. 运行 `mvn clean compile` 检查编译错误
2. 运行 `mvn spotbugs:check` 或类似工具检查代码质量
3. 修复发现的问题

**验收标准：**
- 无编译错误
- 无 lint 警告

---

### 任务 16：归档变更

**目标：** 将变更移动到 `openspec/changes/archive/`

**实现步骤：**
1. 确认所有任务已完成
2. 确认单元测试全部通过
3. 确认文档已更新
4. 移动到 `openspec/changes/archive/2026-06-03-add-sight-light-call/`

**验收标准：**
- 变更已归档
- 归档目录结构正确

---

## 进度跟踪

| 任务 | 状态 | 完成时间 |
|------|------|----------|
| 1 | ✅ 已完成 | 2026-06-03 |
| 2 | ✅ 已完成 | 2026-06-03 |
| 3 | ✅ 已完成 | 2026-06-03 |
| 4 | ✅ 已完成 | 2026-06-03 |
| 5 | ✅ 已完成 | 2026-06-03 |
| 6 | ⏳ 待开始 | - |
| 7 | ⏳ 待开始 | - |
| 8 | ⏳ 待开始 | - |
| 9 | ⏳ 待开始 | - |
| 10 | ⏳ 待开始 | - |
| 11 | ⏳ 待开始 | - |
| 12 | ⏳ 待开始 | - |
| 13 | ⏳ 待开始 | - |
| 14 | ⏳ 待开始 | - |
| 15 | ⏳ 待开始 | - |
| 16 | ⏳ 待开始 | - |

---

## 笔记

- C++ 中 `AddSightLight` 和 `RemoveSightLight` 是按阵营操作的，Java 中也需要按阵营获取 `CssSight`
- C++ 中 `pAsSightObj->SetOwner(this)` 用于优化 `IsInSight` 判断，Java 中可以通过 `ObjectSource.isInSightContainer()` 实现类似功能
- 范围技能效果的调用点已在 `SightSystem.java` 中部分实现，需要验证完整性

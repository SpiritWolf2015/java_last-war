## Context

C++ `CSSightMgr` 通过 `AddChildSightObject` / `RemoveChildSightObject` 管理子视野对象（Buff 效果、被动技能、链接效果）。这些子对象不独立计算视野，而是跟随父对象的可见性——当父对象在某个观察者的视野中时，子对象也会对该观察者可见。

Java `SightSystem` 已完成 `addSightObject` / `removeSightObject` 的移植（变更 `add-sight-object-call`），但缺少子对象管理功能。这导致 Buff/被动技能/链接效果无法在视野系统中正确显示和消失。

**当前状态**：
- `SightSystem.java` 有 `addSightObject()` / `removeSightObject()` 方法
- `CssSightMgr.java` 管理视野对象到 sight 的映射
- `SightObjectRegistry.java` 跟踪已注册的视野对象
- 缺少：`childSet` 等价结构、子对象 Appear/Disappear 逻辑

**约束**：
- 必须在战斗线程（BattleSession executor）中调用
- 子对象不独立计算视野，仅跟随父对象
- 对齐 C++ 的调用顺序（先通知观察者，再从集合移除）

## Goals / Non-Goals

**Goals:**

- 在 `SightSystem.java` 中添加 `addChildSightObject(father, child)` 和 `removeChildSightObject(father, child)` 方法，对齐 C++ `CSSightMgr::AddChildSightObject` / `RemoveChildSightObject`
- 增强 `CssSightMgr` 维护每个父对象的子对象集合（对齐 C++ `SSightObjectInfo.childSet`）
- 在 `SightSystem.addChildSightObject()` 中实现对子对象的 Appear 通知逻辑（遍历父对象所在的所有 sight，向有观察者的 sight 发送 Appear）
- 在 `SightSystem.removeChildSightObject()` 中实现对子对象的 Disappear 通知逻辑（先通知观察者，再从集合移除，对齐 C++ 顺序）
- 修改 6 个调用点（Buf/PassiveSkill/Link 的 Begin/End 或等价方法），调用新的 `addChildSightObject` / `removeChildSightObject`

**Non-Goals:**

- 不修改视野计算逻辑（`CssSight.isInSight()` 已独立实现）
- 不添加新视野类型
- 不修改 `addSightObject` / `removeSightObject` 的现有逻辑
- 不处理嵌套子对象（子对象不能再有子对象）

## Decisions

### 决策 1：在 `SightSystem.java` 中添加方法（而非 `CssSightMgr`）

**选择**：在 `SightSystem.java` 中添加 `addChildSightObject()` / `removeChildSightObject()` 方法

**理由**：
- `SightSystem` 是对外 API 门面，所有视野操作都通过它
- 对齐 `addSightObject` / `removeSightObject` 的位置
- 便于集中管理调用顺序和线程安全

**替代方案**：
- 直接在 `CssSightMgr` 中添加方法 → 违反门面模式，调用方需要直接依赖 `CssSightMgr`

### 决策 2：在 `CssSightMgr` 中维护 `fatherToChildren` 映射

**选择**：在 `CssSightMgr.java` 中添加 `Map<Long, Set<Long>> fatherToChildren` 字段（fatherGuid → Set of childGuids）

**理由**：
- 对齐 C++ `SSightObjectInfo.childSet`（每个父对象一个子对象集合）
- `CssSightMgr` 已维护 `sightObjectInfoMap`（对齐 C++ `m_SightObjectMap`），在此处添加子对象映射是自然扩展
- 支持通过父对象查询所有子对象（用于 Disappear 通知）

**替代方案**：
- 在 `SightObjectRegistry` 中维护 → `SightObjectRegistry` 职责是对象注册/注销，不应包含子对象关系逻辑

### 决策 3：Appear/Disappear 通知逻辑的实现方式

**选择**：在 `SightSystem.addChildSightObject()` 中遍历父对象所在的所有 sight，若 sight 有观察者则调用 `child.onAppearInSight(watcherGuid, ctx)`

**理由**：
- 完全对齐 C++ 逻辑：
  ```cpp
  for (int i = 0; i < pInfo->c_maxSightSize; ++i) {
      CSSight* pSight = pInfo->sightArray[i];
      if (pSight == NULL) continue;
      if (false == pSight->HasWatcher()) continue;
      pChild->OnAppearInSight(pSight->GetWatchers());
  }
  ```
- 使用已有的 `CssSightMgr` API 获取父对象所在的 sight 集合

**实现细节**：
- 需要 `CssSightMgr` 提供 `getSightsForObject(fatherGuid)` 方法
- 需要 `CssSight` 的 `hasWatcher()` 和 `getWatchers()` 方法（已在 `add-sight-object-call` 中改为 public）

### 决策 4：移除顺序（先通知，再移除）

**选择**：在 `removeChildSightObject()` 中，先遍历父对象的 sight 发送 Disappear，再从 `fatherToChildren` 移除子对象

**理由**：
- 对齐 C++ 顺序：
  ```cpp
  // 先发送 Disappear
  for (int i = 0; i < pInfo->c_maxSightSize; i++) {
      CSSight* pSight = pInfo->sightArray[i];
      if (pSight == NULL) continue;
      pChild->OnDisappearInSight(pSight->GetWatchers());
  }
  // 再从 childSet 移除
  pInfo->childSet.erase(pChild);
  ```
- 若先移除再通知，可能无法正确获取父对象的 sight 集合

## Risks / Trade-offs

### Risk 1：子对象可能无法正确 Appear/Disappear

**风险**：如果父对象的 sight 跟踪不正确（例如 `CssSightMgr` 中的映射未正确维护），子对象可能无法正确显示/消失

**缓解措施**：
-  thorough 单元测试，模拟父对象在不同 sight 中的场景
- 集成测试，验证 Buf/PassiveSkill/Link 的 Appear/Disappear 消息发送

### Risk 2：性能开销

**风险**：遍历父对象的所有 sight 可能产生性能开销（每个父对象最多 `c_maxSightSize` 个 sight，通常为 3）

**缓解措施**：
- 当前 C++ 逻辑也是 O(sights per father)，性能特征相同
- 如果未来成为瓶颈，可以优化（例如缓存每个 sight 的观察者列表）
- 实际场景中，sight 数量很小，性能影响可忽略

### Risk 3：调用点遗漏

**风险**：Java 中等价于 C++ `CSSSkillEffect_Buf`、`CSSPassiveSkill`、`CSSSkillEffect_Link` 的类可能未正确调用 `addChildSightObject` / `removeChildSightObject`

**缓解措施**：
- 详细列出所有 6 个调用点（C++ 调用点 → Java 调用点对应表）
- 单元测试验证每个调用点正确调用新方法
- 代码审查时重点检查调用点

## Migration Plan

由于这是纯 Java 代码变更（无数据库迁移、无配置变更），部署步骤为：

1. **代码审查**：审查 `SightSystem.java` 新增方法、`CssSightMgr.java` 新增字段、6 个调用点修改
2. **单元测试**：运行 `AddChildSightObjectCallTest.java` 所有测试用例
3. **集成测试**：在测试环境中验证 Buff/PassiveSkill/Link 效果的 Appear/Disappear
4. **部署**：滚动部署到生产环境
5. **回滚策略**：若出现问题，回滚到上一版本（无数据迁移，回滚安全）

## Open Questions

1. **Q1**：Java 中 `CSSSkillEffect_Buf`、`CSSPassiveSkill`、`CSSSkillEffect_Link` 的等价类是什么？
   - **A1**：需要搜索 Java 代码库确认（可能是 `SkillEffectBuf`、`PassiveSkill`、`SkillEffectLink` 等）

2. **Q2**：是否需要支持子对象的嵌套（子对象再有子对象）？
   - **A2**：当前不需要。C++ 代码中也未处理嵌套子对象。若未来需要，可以扩展。

3. **Q3**：如果父对象尚未注册到视野系统（`addSightObject` 未调用），调用 `addChildSightObject` 应如何处理？
   - **A3**：对齐 C++ 逻辑，直接返回（C++ 中若 `m_SightObjectMap.find(pFather) == m_SightObjectMap.end()` 则直接返回）

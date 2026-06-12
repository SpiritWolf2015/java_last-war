## 1. 增强 `CssSightMgr` 以支持子对象跟踪

- [x] 1.1 在 `CssSightMgr.java` 中添加 `fatherToChildren` 字段（`Map<Long, Set<Long>>`，父对象 GUID → 子对象 GUID 集合）
- [x] 1.2 在 `CssSightMgr.java` 中添加 `addChild(fatherGuid, childGuid)` 方法，将子对象添加到父对象的子对象集合中
- [x] 1.3 在 `CssSightMgr.java` 中添加 `removeChild(fatherGuid, childGuid)` 方法，从父对象的子对象集合中移除子对象
- [x] 1.4 在 `CssSightMgr.java` 中添加 `getChildren(fatherGuid)` 方法，返回父对象的所有子对象 GUID 集合
- [x] 1.5 在 `CssSightMgr.java` 中添加 `getSightsForObject(objGuid)` 方法，返回指定对象所在的所有 `CssSight` 集合（对齐 C++ `SSightObjectInfo.sightArray`）

## 2. 在 `SightSystem.java` 中添加 `addChildSightObject` / `removeChildSightObject` 方法

- [x] 2.1 在 `SightSystem.java` 中添加 `addChildSightObject(ISSightObject father, ISSightObject child)` 方法签名
- [x] 2.2 实现 `addChildSightObject` 逻辑：将 `child` 添加到 `father` 的子对象集合，遍历 `father` 所在的所有 sight，若 sight 有观察者则调用 `child.onAppearInSight(watcherGuid, ctx)`（对齐 C++ `CSSightMgr::AddChildSightObject`）
- [x] 2.3 添加空值检查：`father == null` 或 `child == null` 时直接返回
- [x] 2.4 添加方法注释，说明对齐 C++ `CSSightMgr::AddChildSightObject`
- [x] 2.5 在 `SightSystem.java` 中添加 `removeChildSightObject(ISSightObject father, ISSightObject child)` 方法签名
- [x] 2.6 实现 `removeChildSightObject` 逻辑：遍历 `father` 所在的所有 sight，若 sight 有观察者则调用 `child.onDisappearInSight(watcherGuid, ctx)`，再从 `father` 的子对象集合中移除 `child`（对齐 C++ 顺序：先通知，再移除）
- [x] 2.7 添加空值检查：`father == null` 或 `child == null` 时直接返回
- [x] 2.8 添加方法注释，说明对齐 C++ `CSSightMgr::RemoveChildSightObject`

## 3. 修改调用点 - Buff 效果

- [x] 3.1 找到 Java 中等价于 C++ `CSSSkillEffect_Buf` 的类（`BuffManager` / `BuffInstance`）
- [x] 3.2 修改该类的 `Begin()` 方法，在 Buff 效果开始时调用 `sightSystem.addChildSightObject(this, this)`（对齐 C++ `CSSSkillEffect_Buf::Begin()` 第 126 行）
- [x] 3.3 修改该类的 `End()` 方法，在 Buff 效果结束时调用 `sightSystem.removeChildSightObject(this, this)`（对齐 C++ `CSSSkillEffect_Buf::End()` 第 220 行）
- [x] 3.4 添加注释，说明对齐 C++ `CSSSkillEffect_Buf::Begin/End` 的调用逻辑

## 4. 修改调用点 - 被动技能

- [x] 4.1 找到 Java 中等价于 C++ `CSSPassiveSkill` 的类（`PassiveSkillInstance`）
- [x] 4.2 修改该类的 `OnAdd()` 方法，当配置表明该被动技能有启动效果时，调用 `sightSystem.addChildSightObject(this, this)`（对齐 C++ `CSSPassiveSkill::OnAdd()` 第 246 行）
- [x] 4.3 修改该类的 `OnRemove()` 方法，当配置表明该被动技能有启动效果时，调用 `sightSystem.removeChildSightObject(this, this)`（对齐 C++ `CSSPassiveSkill::OnRemove()` 第 254 行）
- [x] 4.4 添加注释，说明对齐 C++ `CSSPassiveSkill::OnAdd/OnRemove` 的调用逻辑

## 5. 修改调用点 - 链接效果

- [x] 5.1 找到 Java 中等价于 C++ `CSSSkillEffect_Link` 的类（`LinkEffect`）
- [x] 5.2 修改该类的 `Begin()` 方法，在链接效果开始时调用 `sightSystem.addChildSightObject(this, this)`（对齐 C++ `CSSSkillEffect_Link::Begin()` 第 37 行）
- [x] 5.4 添加注释，说明对齐 C++ `CSSSkillEffect_Link::Begin/End` 的调用逻辑

## 6. 添加单元测试

- [x] 6.1 创建测试类 `AddChildSightObjectCallTest.java`（位于 `scene-server/src/test/java/.../sight/`）
- [x] 6.2 添加测试方法：`testAddChildSightObjectWhenFatherInSightWithWatchers`（验证父对象在有观察者的 sight 中时，子对象收到 Appear 消息）
- [x] 6.3 添加测试方法：`testAddChildSightObjectWhenFatherNotInSightWithWatchers`（验证父对象不在有观察者的 sight 中时，子对象不收到 Appear 消息）
- [x] 6.4 添加测试方法：`testAddChildSightObjectWhenFatherNotRegistered`（验证父对象未注册时，方法直接返回）
- [x] 6.5 添加测试方法：`testRemoveChildSightObjectWhenFatherInSightWithWatchers`（验证父对象在有观察者的 sight 中时，子对象收到 Disappear 消息）
- [x] 6.6 添加测试方法：`testRemoveChildSightObjectOrder`（验证先发送 Disappear，再从集合移除）
- [x] 6.7 添加测试方法：`testRemoveChildSightObjectWhenFatherNotRegistered`（验证父对象未注册时，方法直接返回）

## 7. 更新文档

- [x] 7.1 更新 `details/07.4.2-视野系统-AddSightObject函数分析与Java实现.md`，添加新章节 `## 13. AddChildSightObject / RemoveChildSightObject 调用链分析`
- [x] 7.2 在新章节中记录 C++ 函数分析（`CSSightMgr::AddChildSightObject` / `RemoveChildSightObject`）
- [x] 7.3 在新章节中记录 Java 调用点实现（Buff/PassiveSkill/Link 的 Begin/End）
- [x] 7.4 在新章节中记录 C++ 调用点与 Java 调用点的对应关系（调用点对应表）
- [x] 7.5 在新章节中添加迁移提示（Java 实现与 C++ 的差异点、潜在风险、后续优化方向）

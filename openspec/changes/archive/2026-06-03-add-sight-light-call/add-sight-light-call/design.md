## 设计文档：`addSightLight` / `removeSightLight` 调用链移植

> 对应 change：`add-sight-light-call`
> 日期：2026-06-03
> 目的：将 C++ `CSSBattle::AddSightLight` / `RemoveSightLight` 调用链移植到 Java

---

## 1. C++ 源码分析

### 1.1 `CSSBattle::AddSightLight` 函数签名

```cpp
// SceneServer/SSBattleMgr/SSBattle.h (第 406 行)
void AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp);
```

**参数含义：**

| 参数 | 类型 | 说明 |
|------|------|------|
| `pLight` | `ISSightLight*` | 视野光源指针（提供视野半径和位置） |
| `pAsSightObj` | `ISSightObject*` | 作为视野对象注册的实体（通常和 `pLight` 是同一对象） |
| `eCamp` | `EGameObjectCamp` | 阵营枚举，决定注册到哪个阵营 sight |

**返回值：** 无（`void`）

### 1.2 `CSSBattle::AddSightLight` 完整逻辑

```cpp
// SceneServer/SSBattleMgr/SSBattle.cpp (第 1013-1021 行)
void CSSBattle::AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)
{
    CSSight* pSight = GetSightByCamp(eCamp, true);  // true=如果不存在则创建
    if (pSight == NULL)
    {
        return;
    }
    pSight->AddSightLight(pLight, pAsSightObj);
}
```

**算法要点：**
1. 调用 `GetSightByCamp(eCamp, true)` 获取（或创建）该阵营的 `CSSight*`
2. 如果获取失败（返回 NULL），直接返回
3. 调用 `CSSight::AddSightLight(pLight, pAsSightObj)` 将光源添加到该 sight

### 1.3 `CSSight::AddSightLight` 底层实现

```cpp
// SceneServer/SSBattleMgr/SSight.cpp (第 42-46 行)
void CSSight::AddSightLight(ISSightLight* pISightLight, ISSightObject* pAsSightObj)
{
    pAsSightObj->SetOwner(this);  // 设置视野对象的 Owner 为当前 sight
    m_sightLishtMap.insert(pISightLight);  // 将光源插入到 sight 的光源集合
}
```

**关键点：**
- `pAsSightObj->SetOwner(this)`：将视野对象的 Owner 设置为当前 sight
  - 这使得 `CSSight::IsInSight()` 中可以快速判断：如果 `pSObject->GetOwner() == this`，则对象必然在该 sight 视野内
- `m_sightLishtMap.insert(pISightLight)`：将光源添加到 `hash_set<ISSightLight*>` 集合

### 1.4 `CSSBattle::RemoveSightLight` 完整逻辑

```cpp
// SceneServer/SSBattleMgr/SSBattle.cpp (第 1023-1031 行)
void CSSBattle::RemoveSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp)
{
    CSSight* pSight = GetSightByCamp(eCamp);  // 不创建，只获取已存在的
    if (pSight == NULL)
    {
        return;
    }
    pSight->RemoveSightLight(pLight, pAsSightObj);
}
```

**注意：** `RemoveSightLight` 调用 `GetSightByCamp(eCamp, false)`（默认第二参数为 false），即如果阵营 sight 不存在则不创建。

### 1.5 `CSSight::RemoveSightLight` 底层实现

```cpp
// SceneServer/SSBattleMgr/SSight.cpp (第 48-52 行)
void CSSight::RemoveSightLight(ISSightLight* pISightLight, ISSightObject* pAsSightObj)
{
    pAsSightObj->SetOwner(NULL);  // 清除视野对象的 Owner
    m_sightLishtMap.erase(pISightLight);  // 从光源集合中移除
}
```

---

## 2. C++ 调用点分析

| # | C++ 调用点 | 文件位置 | 调用时机 |
|---|-------------|----------|----------|
| 1 | `AddSightLight(pcGO, pcGO, pcGO->GetCampID())` | `SSBattle_Scene.cpp` 第 67 行 | 单位进入战场时，当 `GetLightDistance() > 0` |
| 2 | `RemoveSightLight(pcGO, pcGO, pcGO->GetCampID())` | `SSBattle_Scene.cpp` 第 95 行 | 单位离开战场时，当 `GetLightDistance() > 0` |
| 3 | `AddSightLight(this, this, m_Camp)` | `SSSkillEffect_Range.cpp` 第 100 行 | 范围技能效果开始时，当 `bIfHasEffect == true` |
| 4 | `RemoveSightLight(this, this, m_Camp)` | `SSSkillEffect_Range.cpp` 第 114 行 | 范围技能效果结束时，当 `bIfHasEffect == true` |

**调用模式总结：**
- 单位注册：当单位有视野半径（`GetLightDistance() > 0`）时，将自己注册为阵营 sight 的光源
- 范围效果注册：当范围效果有视觉效果（`bIfHasEffect == true`）时，将自己注册为阵营 sight 的光源
- `pLight` 和 `pAsSightObj` 通常是同一个对象（该对象同时实现 `ISSightLight` 和 `ISSightObject` 接口）

---

## 3. Java 实现方案

### 3.1 现有 Java 实现状态

| 组件 | 状态 | 说明 |
|------|------|------|
| `ISSightLight` 接口 | ✅ 已实现 | 已定义 `getSightX()`、`getSightZ()`、`getLightDistance()`、`isInSight()` |
| `CssSight.addSightLight()` | ✅ 已实现 | 将光源添加到 `lightSet` |
| `CssSight.removeSightLight()` | ✅ 已实现 | 从 `lightSet` 移除光源 |
| `CssSightMgr.addSightLight()` | ✅ 已实现 | 委托给 `CssSight.addSightLight()` |
| `CssSightMgr.removeSightLight()` | ✅ 已实现 | 委托给 `CssSight.removeSightLight()` |
| `SightSystem.addSightLight()` | ❌ 缺失 | 需要新增，对齐 `CSSBattle::AddSightLight` |
| `SightSystem.removeSightLight()` | ❌ 缺失 | 需要新增，对齐 `CSSBattle::RemoveSightLight` |
| 单位进入/离开战场调用 | ❌ 缺失 | 需要在 `enterBattle`/`leaveBattle` 中调用 |
| 范围效果调用点 | ⚠️ 部分实现 | `registerOrUpdateRangeModel` 已有部分逻辑，需验证完整性 |

### 3.2 新增 `SightSystem.addSightLight()` 方法

```java
/**
 * 对齐 C++ {@code CSSBattle::AddSightLight(pLight, pAsSightObj, eCamp)}。
 * 将视野光源注册到指定阵营的 sight。
 *
 * @param light       视野光源（实现 ISSightLight 接口）
 * @param asSightObj 作为视野对象注册的实体（实现 ISSightObject 接口）
 * @param camp       阵营枚举
 */
public void addSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp) {
    if (light == null || camp == null) {
        return;
    }
    
    CssSight sight = getSightByCamp(camp, true);
    if (sight == null) {
        return;
    }
    
    // 对齐 C++ pAsSightObj->SetOwner(this)
    // Java 中通过 ObjectSource.isInSightContainer() 实现类似语义
    // 如果需要设置 owner，可以在 ISSightObject 中新增 setOwner() 方法
    
    cssSightMgr.addSightLight(sight, light);
}
```

### 3.3 新增 `SightSystem.removeSightLight()` 方法

```java
/**
 * 对齐 C++ {@code CSSBattle::RemoveSightLight(pLight, pAsSightObj, eCamp)}。
 * 从指定阵营的 sight 移除视野光源。
 *
 * @param light       视野光源（实现 ISSightLight 接口）
 * @param asSightObj 作为视野对象注册的实体（实现 ISSightObject 接口）
 * @param camp       阵营枚举
 */
public void removeSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp) {
    if (light == null || camp == null) {
        return;
    }
    
    CssSight sight = getSightByCamp(camp, false);  // 不创建
    if (sight == null) {
        return;
    }
    
    // 对齐 C++ pAsSightObj->SetOwner(NULL)
    
    cssSightMgr.removeSightLight(sight, light);
}
```

### 3.4 单位进入/离开战场调用点

**单位进入战场（对齐 C++ `SSBattle_Scene.cpp` 第 64-68 行）：**

```java
// 在 SightSystem 或 BattleSession 的 enterBattle 方法中
if (gameUnit.getLightDistance() > 0) {
    ISSightLight light = ...;  // 获取单位的 ISSightLight 实现
    ISSightObject asSightObj = ...;  // 获取单位的 ISSightObject 实现
    addSightLight(light, asSightObj, gameUnit.getCamp());
}
```

**单位离开战场（对齐 C++ `SSBattle_Scene.cpp` 第 92-96 行）：**

```java
// 在 SightSystem 或 BattleSession 的 leaveBattle 方法中
if (gameUnit.getLightDistance() > 0) {
    ISSightLight light = ...;
    ISSightObject asSightObj = ...;
    removeSightLight(light, asSightObj, gameUnit.getCamp());
}
```

---

## 4. 边界条件与异常处理

| 场景 | C++ 行为 | Java 实现策略 |
|------|-----------|---------------|
| `pLight == NULL` | 不添加，直接返回 | `light == null` 时直接返回 |
| `eCamp` 无效 | `GetSightByCamp` 返回 NULL | `camp == null` 时直接返回 |
| 阵营 sight 不存在（`AddSightLight`） | `GetSightByCamp(eCamp, true)` 创建新 sight | `getSightByCamp(camp, true)` 创建新 sight |
| 阵营 sight 不存在（`RemoveSightLight`） | `GetSightByCamp(eCamp)` 返回 NULL，安全返回 | `getSightByCamp(camp, false)` 返回 NULL 时安全返回 |
| `pAsSightObj == NULL` | 仍设置 `SetOwner(NULL)`，但插入光源成功 | Java 中如果 `asSightObj == null`，跳过 owner 设置 |

---

## 5. 测试策略

### 5.1 单元测试覆盖场景

1. **正常注册/注销**：
   - 测试 `addSightLight` 成功将光源添加到阵营 sight
   - 测试 `removeSightLight` 成功从阵营 sight 移除光源

2. **边界条件**：
   - `light == null` 时不抛出异常
   - `camp == null` 时不抛出异常
   - 阵营 sight 不存在时 `removeSightLight` 安全返回

3. **多次注册/注销**：
   - 同一光源多次 `addSightLight` 不会重复添加（Set 特性）
   - 未注册的光源调用 `removeSightLight` 不会抛出异常

4. **集成测试**：
   - 单位进入战场时自动注册光源
   - 单位离开战场时自动注销光源
   - 范围效果开始/结束时注册/注销光源

---

## 6. 后续优化方向

1. **`ISSightObject.setOwner()` 方法**：
   - C++ 中 `SetOwner` 用于优化 `IsInSight` 判断
   - Java 中可以通过 `ObjectSource.isInSightContainer()` 实现类似功能
   - 如果需要更精细的控制，可以在 `ISSightObject` 中新增 `setOwner(CssSight sight)` 方法

2. **光源更新通知**：
   - C++ 中光源位置/半径变化时会触发视野重新计算
   - Java 中需要在 `ISSightLight` 的实现类中处理位置/半径变化事件

3. **多光源并集判定**：
   - C++ 中 `CSSight::IsInSight` 遍历所有光源，只要有一个能看到就返回 true
   - Java 中 `CssSight.isInSight()` 已经实现了相同逻辑

---

## 7. C++ 与 Java 对应表

| C++ 函数/调用点 | Java 方法 | 状态 |
|-------------------|----------|------|
| `CSSBattle::AddSightLight(pLight, pAsSightObj, eCamp)` | `SightSystem.addSightLight(light, asSightObj, camp)` | ❌ 待实现 |
| `CSSBattle::RemoveSightLight(pLight, pAsSightObj, eCamp)` | `SightSystem.removeSightLight(light, asSightObj, camp)` | ❌ 待实现 |
| `CSSight::AddSightLight(pLight, pAsSightObj)` | `CssSight.addSightLight(light)` | ✅ 已完成 |
| `CSSight::RemoveSightLight(pLight, pAsSightObj)` | `CssSight.removeSightLight(light)` | ✅ 已完成 |
| `SSBattle_Scene.cpp: EnterBattle` 中的 `AddSightLight` | 单位进入战场逻辑 | ❌ 待实现 |
| `SSBattle_Scene.cpp: LeaveBattle` 中的 `RemoveSightLight` | 单位离开战场逻辑 | ❌ 待实现 |
| `SSSkillEffect_Range::Begin` 中的 `AddSightLight` | `registerOrUpdateRangeModel` | ⚠️ 部分实现 |
| `SSSkillEffect_Range::End` 中的 `RemoveSightLight` | `unregisterRangeModel` | ⚠️ 部分实现 |

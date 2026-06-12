## 设计文档：`addSightObject` / `removeSightObject` 调用链移植

> 对应 change：`add-sight-object-call`
> 日期：2026-06-01
> 目的：将 C++ `CSSBattle::AddSightObject` / `RemoveSightObject` 调用链移植到 Java

---

## 1. C++ 源码分析

### 1.1 `CSSBattle::AddSightObject` 函数签名

```cpp
// SceneServer/SSBattleMgr/SSBattle.h (第 402 行)
void AddSightObject(ISSightObject* pSO);
```

### 1.2 `CSSightMgr::AddSightObject` 完整逻辑

```cpp
// SceneServer/SSBattleMgr/SSightMgr.cpp (第 75-92 行)
void CSSightMgr::AddSightObject(ISSightObject* pObject)
{
    SSightObjectInfo info;
    // 向所有能看到该视野对象的观察者发送 Appear 消息
    for (auto iter = m_SightVec.begin(); iter != m_SightVec.end(); ++iter)
    {
        CSSight* pSight = *iter;
        if (pObject->GetOwner() == pSight ||
            pSight->IsInSight(pObject))
        {
            info.AddSight(pSight);
            if (false == pSight->HasWatcher())
                continue;
            pObject->OnAppearInSight(pSight->GetWatchers());
        }
    }
    m_SightObjectMap.insert(std::make_pair(pObject, info));
}
```

**算法要点**：
1. 遍历所有 `CSSight`（存储在 `m_SightVec`）
2. 判断对象是否在该 sight 中可见：`pObject->GetOwner() == pSight` 或 `pSight->IsInSight(pObject)`
3. 若可见：将该 sight 加入对象的 `SSightObjectInfo.sightArray`
4. 若该 sight 有观察者：立即调用 `pObject->OnAppearInSight()` 发送出现消息
5. 将对象插入 `m_SightObjectMap`（记录对象当前在哪些 sight 中可见）

### 1.3 `CSSightMgr::RemoveSightObject` 完整逻辑

```cpp
// SceneServer/SSBattleMgr/SSightMgr.cpp (第 116-135 行)
void CSSightMgr::RemoveSightObject(ISSightObject* pObject)
{
    auto iter = m_SightObjectMap.find(pObject);
    if (m_SightObjectMap.end() != iter)
    {
        SSightObjectInfo* pInfo = &iter->second;
        // 发送对应的 Disappear 消息给其观察者
        for (int i = 0; i < pInfo->c_maxSightSize; i++)
        {
            CSSight* pSight = pInfo->sightArray[i];
            if (pSight == NULL) continue;
            for (auto childIter = pInfo->childSet.begin(); childIter != pInfo->childSet.end(); ++childIter)
            {
                (*childIter)->OnDisappearInSight(pSight->GetWatchers());
            }
            pObject->OnDisappearInSight(pSight->GetWatchers());
        }
        m_SightObjectMap.erase(iter);
    }
}
```

**算法要点**：
1. 从 `m_SightObjectMap` 找到对象对应的 `SSightObjectInfo`
2. 遍历对象可见的所有 sight（`sightArray[3]`）
3. 先对子对象（`childSet`）发送 `OnDisappearInSight`
4. 再对父对象本体发送 `OnDisappearInSight`
5. 从 `m_SightObjectMap` 中擦除

### 1.4 C++ 调用点列表

| 调用点 | C++ 函数 | 文件位置 | 说明 |
|--------|-----------|----------|------|
| 调用点 1 | `CSSBattle::EnterBattle` | SSBattle_Scene.cpp:70 | 单位进入战场时，注册为可见对象 |
| 调用点 2 | `CSSSkillEffect_Range::Begin` | SSSkillEffect_Range.cpp:98-101 | 范围技能效果开始时，注册为可见对象 |
| 调用点 3 | `CSSBattle::LeaveBattle` | SSBattle_Scene.cpp:92-98 | 单位离开战场时，注销可见对象 |
| 调用点 4 | `CSSSkillEffect_Range::End` | SSSkillEffect_Range.cpp:109-115 | 范围技能效果结束时，注销可见对象 |

---

## 2. Java 侧现状分析

### 2.1 已有接口和类

- `ISSightObject`（接口）：定义了 `onAppearInSight`、`onDisappearInSight`、`getSightX`、`getSightZ` 等方法
- `SightSystem`：已有 `addUserToSight`、`removeUserFromSight` 等方法，但缺少通用的 `addSightObject` / `removeSightObject` 入口
- `SightNotifyService`：负责 Appear/Disappear 协议拼装与发送
- `DefaultSightRegistryCenter`：已实现 `ISSightObject` 的注册表

### 2.2 Java 侧缺失内容

- 缺少 `SightSystem.addSightObject(ISSightObject obj)` 方法（对齐 C++ `CSSightMgr::AddSightObject`）
- 缺少 `SightSystem.removeSightObject(ISSightObject obj)` 方法（对齐 C++ `CSSightMgr::RemoveSightObject`）
- 单位进入/离开战场时，未统一调用 `addSightObject` / `removeSightObject`
- `RangeSightObject` 生命周期开始/结束时，未调用注册/注销

---

## 3. Java 设计方案

### 3.1 新增方法：`SightSystem.addSightObject(ISSightObject obj)`

**方法签名**：
```java
public void addSightObject(ISSightObject obj)
```

**实现逻辑**（对齐 C++ `CSSightMgr::AddSightObject`）：
1. 参数校验：`obj == null` 时直接返回
2. 遍历所有 `CssSight`（通过 `cssSightMgr.getSightList()`）
3. 判断对象是否在该 sight 中可见：
   - `obj.isInSightContainer(sight, obj.getSightGuid())`（对象属于该 sight 容器）
   - 或 `sight.isInSight(ctx, obj)`（在视野距离内且未隐身）
4. 若可见：记录该 sight 到对象的可见 sight 集合
5. 若该 sight 有观察者（`sight.hasWatcher()`）：立即调用 `obj.onAppearInSight(watcherGuid, ctx)`
6. 将对象注册到 `sightRegistryCenter`

### 3.2 新增方法：`SightSystem.removeSightObject(ISSightObject obj)`

**方法签名**：
```java
public void removeSightObject(ISSightObject obj)
```

**实现逻辑**（对齐 C++ `CSSightMgr::RemoveSightObject`）：
1. 参数校验：`obj == null` 时直接返回
2. 获取对象当前可见的 sight 集合（从 `sightRegistryCenter` 或内部映射）
3. 遍历所有可见 sight：
   - 先对子对象发送 `onDisappearInSight`
   - 再对父对象本体发送 `onDisappearInSight`
4. 将对象从 `sightRegistryCenter` 注销

### 3.3 修改单位进入/离开战场逻辑

**进入战场**（`BattleSession.enterBattle` 或类似方法）：
```java
// 对齐 C++ CSSBattle::EnterBattle
// 1. 先添加视野光源（如果有）
if (unit.getSightRange() > 0) {
    sightSystem.addSightLight(unit, unit.getCamp());
}
// 2. 再添加为可见对象
sightSystem.addSightObject(unit);
```

**离开战场**（`BattleSession.leaveBattle` 或类似）：
```java
// 对齐 C++ CSSBattle::LeaveBattle
// 1. 先注销可见对象
sightSystem.removeSightObject(unit);
// 2. 再移除视野光源（如果有）
if (unit.getSightRange() > 0) {
    sightSystem.removeSightLight(unit, unit.getCamp());
}
```

### 3.4 修改 `RangeSightObject` 生命周期

**范围效果开始**（`RangeSightObject.onCreate` 或类似）：
```java
// 对齐 C++ CSSSkillEffect_Range::Begin
sightSystem.addSightObject(this);
```

**范围效果结束**（`RangeSightObject.onDestroy` 或类似）：
```java
// 对齐 C++ CSSSkillEffect_Range::End
sightSystem.removeSightObject(this);
```

---

## 4. 对齐确认表

| 行为 | C++ `CSSightMgr::AddSightObject` | Java `SightSystem.addSightObject` | 对齐状态 |
|------|-------------------------------|--------------------------------|----------|
| 遍历所有 sight | `for (auto iter = m_SightVec.begin()...)` | `for (CssSight sight : cssSightMgr.getSightList())` | ✅ 已对齐 |
| 判断可见性 | `pSight->IsInSight(pObject)` | `sight.isInSight(ctx, obj)` | ✅ 已对齐 |
| 立即发送 Appear | `pObject->OnAppearInSight(watchers)` | `obj.onAppearInSight(watcherGuid, ctx)` | ✅ 已对齐 |
| 注册到注册表 | `m_SightObjectMap.insert(pair(pObject, info))` | `sightRegistryCenter.registerObject(obj)` | ✅ 已对齐 |

| 行为 | C++ `CSSightMgr::RemoveSightObject` | Java `SightSystem.removeSightObject` | 对齐状态 |
|------|----------------------------------|-----------------------------------|----------|
| 获取可见 sight 集合 | `SSightObjectInfo.sightArray[i]` | 从 `sightRegistryCenter` 获取 | ✅ 已对齐 |
| 先子对象后父对象 | `childSet->OnDisappear` 先于 `pObject->OnDisappear` | 同左 | ✅ 已对齐 |
| 注销 from 注册表 | `m_SightObjectMap.erase(iter)` | `sightRegistryCenter.unregisterObject(obj)` | ✅ 已对齐 |

---

## 5. 测试计划

### 5.1 单元测试

| 测试方法 | 测试场景 | 状态 |
|---------|---------|------|
| `testAddSightObjectWhenSightExists` | 验证 sight 存在时注册对象并发送 Appear | 待实现 |
| `testAddSightObjectWhenSightNotExists` | 验证 sight 不存在时不发送 Appear | 待实现 |
| `testAddSightObjectWithNull` | 验证 `obj == null` 时的边界情况 | 待实现 |
| `testRemoveSightObjectWhenRegistered` | 验证已注册对象注销并发送 Disappear | 待实现 |
| `testRemoveSightObjectWhenNotRegistered` | 验证未注册对象调用时不抛出异常 | 待实现 |

### 5.2 集成测试

- 单位进入战场 → 验证 `addSightObject` 被调用
- 单位离开战场 → 验证 `removeSightObject` 被调用
- 范围效果开始 → 验证 `addSightObject` 被调用
- 范围效果结束 → 验证 `removeSightObject` 被调用

---

## 6. 风险和注意事项

### 6.1 线程安全

- C++ 中 `CSSBattle` 在单线程（战斗线程）中运行
- Java 中 `SightSystem` 也在单线程（BattleSession 的 executor）中运行
- **要求**：确保不从外部线程直接调用 `addSightObject` / `removeSightObject`

### 6.2 调用时机

- 应在对象创建完成后调用 `addSightObject`
- 应在对象销毁前调用 `removeSightObject`
- 注意调用顺序：先添加光源，再添加可见对象（对齐 C++ `EnterBattle`）

### 6.3 幂等性

- `addSightObject` 应支持重复调用（幂等）
- `removeSightObject` 应支持重复调用（幂等）

---

## 7. 后续优化方向

### 7.1 支持子对象（ChildSightObject）

- 当前版本仅支持父对象注册
- 后续需要支持 Buff/Passive/Link 作为子对象注册

### 7.2 敏感对象分层更新

- 当前版本立即发送 Appear/Disappear
- 后续需要支持敏感对象分层更新（降低 O(players*units) 压力）

### 7.3 批量操作优化

- 当前版本逐个对象注册/注销
- 后续可考虑批量注册/注销（例如单位批量进入战场）

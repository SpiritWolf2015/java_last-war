# Proposal: 移除 SightGroup/SightKey，对齐 C++ CSSight 对象引用设计

## 概述

当前 Java 视野系统引入了 `SightGroup` 枚举和 `SightKey` 类来标识 `CssSight` 实例，但这是 Java 特有的设计。**C++ 中没有 `SightKey` 概念**，而是通过 `CSSight*` 指针直接引用 sight 实例。

本 proposal 建议移除 `SightGroup` 和 `SightKey`，让 Java 像 C++ 一样通过 `CssSight` 对象引用管理 sight 实例，完全对齐 C++ 设计。

**Java 架构决策**：保留 `SightSystem` 作为独立类（对齐 C++ `CSSBattle` 的职责），在 `SightSystem` 中用 `Map<Integer, CssSight>` 按阵营管理多个 sight，对齐 C++ `CSSBattle.m_pSightMap`。

---

## 背景与动机

### C++ 真实结构

C++ 中没有 `CSSightSystem` 类（该名称仅存在于旧 proposal 的示意伪代码中）。视野管理分散在两个类中：

**1. `CSSightMgr`（`SSightMgr.h`）—— 底层视野管理器**：

```cpp
class CSSightMgr {
private:
    vector<CSSight*> m_SightVec;  // 所有 CSSight 实例
    hash_map<ISSightObject*, SSightObjectInfo> m_SightObjectMap;

    struct SSightObjectInfo {
        static const UINT c_maxSightSize = 3;
        CSSight* sightArray[c_maxSightSize];  // 对象属于哪些 CSSight 实例（通过指针引用）
    };
public:
    CSSight* CreateSight();
    void RemoveSight(CSSight* pSight);
    void AddWatcherAndCheck(CSSight* pSight, CSSUser* pWatcher);
    void AddSightLight(CSSight* pSight, ISSightLight* pLight);
};
```

**2. `CSSBattle`（`SSBattle.h`，第 224/398 行）—— 按阵营管理多个 CSSight***：

```cpp
class CSSBattle {
private:
    CSSightMgr* m_pSightMgr;                  // 视野管理器
    map<INT32, CSSight*> m_pSightMap;         // 阵营 -> CSSight* 映射（关键！）

public:
    CSSight* GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild = FALSE, bool bIfOBSight = FALSE);

    // 玩家加入战场时，分配到对应阵营的 CSSight
    void AddISSUserToSight(CSSUser* pIUser, EGameObjectCamp eCamp, bool bIfOBSight) {
        CSSight* pSight = GetSightByCamp(eCamp, true);
        m_pSightMgr->AddWatcherAndCheck(pSight, pIUser);
    }

    // 添加视野光源时，自动路由到对应阵营的 CSSight
    void AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp) {
        CSSight* pSight = GetSightByCamp(eCamp, true);
        m_pSightMgr->AddSightLight(pSight, pLight);
    }
};
```

**关键特点**：
1. `CSSightMgr` 管理 `CSSight*` 实例列表（`m_SightVec`）
2. `CSSBattle` 持有 `map<INT32, CSSight*> m_pSightMap`，**按阵营管理多个 CSSight***
3. 调用者（如 `CSSBattle`）**直接持有 `CSSight*` 指针**来标识操作哪个 sight 实例
4. 没有 `SightKey` 或类似概念

### Java 当前设计的问题

```java
// 当前设计（Java 特有，C++ 没有）
public class CssSightMgr {
    private final Map<SightKey, CssSight> sights = new HashMap<>();

    public void addSightLight(SightKey key, ISSightLight light) {
        CssSight sight = sights.get(key);  // 通过 SightKey 查找
        // ...
    }
}
```

**问题**：
1. `SightGroup` 和 `SightKey` 是 Java 特有设计，C++ 没有对应概念
2. 通过 `SightKey` 查找 `CssSight` 增加了间接层，C++ 直接通过指针操作
3. 不符合"最小化 Java 与 C++ 差异"的迁移原则

---

## 解决方案

### 1. 移除 `SightGroup` 枚举

**文件**：`SightGroup.java`（删除）

**理由**：C++ 没有 `SightGroup` 对应概念。`CSSight` 实例的"类型"由调用者**持有不同 `CSSight*` 引用**隐式区分，无需显式 enum 分类。

### 2. 移除 `SightKey` 类

**文件**：`SightKey.java`（删除）

**理由**：C++ 没有 `SightKey` 概念。`CSSight` 实例通过 `CSSight*` 指针标识，Java 应通过 `CssSight` 对象引用标识。

### 3. 修改 `CssSightMgr` 管理 `CssSight` 实例列表

**对齐 C++ `CSSightMgr`**：
```cpp
vector<CSSight*> m_SightVec;
```

**Java 重构后**：
```java
public class CssSightMgr {
    private final List<CssSight> sightList = new ArrayList<>();  // 对齐 m_SightVec
    private final Map<Long, CssSight> watcherToSightMap = new HashMap<>();  // 快速查找：watcherGuid -> CssSight

    public CssSight createSight() {
        CssSight sight = new CssSight();
        sightList.add(sight);
        return sight;  // 返回对象引用，对齐 CSSight*
    }

    public void addSightLight(CssSight sight, ISSightLight light) {
        sight.addSightLight(light);  // 调用者持有 CssSight 引用，直接操作
    }

    public void addWatcherAndCheck(CssSight sight, long watcherGuid) {
        sight.addWatcher(watcherGuid);  // 对齐 C++ AddWatcherAndCheck(CSSight*, CSSUser*)
        watcherToSightMap.put(watcherGuid, sight);
    }
}
```

### 4. 修改 `SightSystem`（对齐 C++ `CSSBattle`）

**设计决策**：Java 保留 `SightSystem` 作为独立类，对齐 `CSSBattle` 的职责。

**对齐 C++ `CSSBattle`（`SSBattle.h` 第 224 行）**：
```cpp
map<INT32, CSSight*> m_pSightMap;  // 阵营 -> CSSight*
```

**Java 重构后**：
```java
public class SightSystem implements CssSightMgr.WatcherSource, CssSightMgr.ObjectSource {

    /** 对齐 C++ CSSBattle::m_pSightMgr */
    private final CssSightMgr cssSightMgr = new CssSightMgr();

    /** 对齐 C++ CSSBattle::m_pSightMap —— 阵营 -> CssSight */
    private final Map<Integer, CssSight> campSights = new HashMap<>();

    @PostConstruct
    public void init() {
        // 预创建各阵营的 CssSight（对齐 CSSBattle::GetSightByCamp 的 autoBuild）
        for (GameObjectCamp camp : GameObjectCamp.values()) {
            if (camp == GameObjectCamp.NEUTRAL) continue;
            CssSight sight = cssSightMgr.createSight();
            campSights.put(camp.getCode(), sight);
        }
    }

    /** 对齐 C++ CSSBattle::GetSightByCamp */
    public CssSight getSightByCamp(int campCode) {
        return campSights.get(campCode);
    }

    /** 对齐 C++ CSSBattle::AddISSUserToSight */
    public void addWatcherToCampSight(long watcherGuid, int campCode) {
        CssSight sight = getSightByCamp(campCode);
        if (sight != null) {
            cssSightMgr.addWatcherAndCheck(sight, watcherGuid);
        }
    }

    /** 对齐 C++ CSSBattle::AddSightLight(eCamp) */
    public void addSightLightToCamp(CssSightLight light, int campCode) {
        CssSight sight = getSightByCamp(campCode);
        if (sight != null) {
            cssSightMgr.addSightLight(sight, light);
        }
    }
}
```

---

## 影响范围

### 需要修改的文件

1. **删除**：
   - `SightGroup.java`
   - `SightKey.java`

2. **修改**：
   - `CssSight.java`：移除 `key` 字段（不再需要 `SightKey`）
   - `CssSightMgr.java`：从 `Map<SightKey, CssSight>` 改为 `List<CssSight>`，支持 `createSight()/addWatcherAndCheck(CssSight, long)`
   - `SightSystem.java`：
     - 添加 `Map<Integer, CssSight> campSights`（对齐 C++ `m_pSightMap`）
     - 移除 `SightKey` 引用，改为直接持有 `CssSight` 引用
     - 添加 `getSightByCamp(int campCode)`（对齐 `CSSBattle::GetSightByCamp`）
   - `VirtualSightObject.java`：移除 `scopedSightKey` 字段
   - `RangeSightObject.java`：移除 `scopedSightKey` 字段
   - `GameUnitSightAdapter.java`：修改 `isInSightContainer()` 方法签名
   - 所有测试文件

---

## 收益

1. **完全对齐 C++ 设计**：移除 Java 特有概念（`SightGroup`、`SightKey`）
2. **简化代码**：调用者直接持有 `CssSight` 引用，无需通过 `SightKey` 查找
3. **符合迁移原则**：最小化 Java 与 C++ 差异，降低维护成本
4. **性能优化**：移除 `Map<SightKey, CssSight>` 查找，直接通过对象引用操作
5. **架构清晰**：`SightSystem` 作为独立类对齐 `CSSBattle`，职责明确；`Map<Integer, CssSight>` 按阵营管理多 sight，对齐 `m_pSightMap`

---

## 风险与缓解

| 风险 | 缓解措施 |
|------|-----------|
| 调用者需要管理 `CssSight` 引用生命周期 | `CssSightMgr` 提供 `createSight()` 和 `removeSight()` 管理生命周期 |
| 一个 watcher 可能注册到多个 sight | 支持（通过 `watcherToSightMap` 或允许一个 watcher 在多个 sight 中） |
| 测试文件需要大幅修改 | 逐步迁移，确保测试覆盖 |

---

## 结论

移除 `SightGroup` 和 `SightKey`，让 Java 像 C++ 一样通过 `CssSight` 对象引用管理 sight 实例。Java 保留 `SightSystem` 作为独立类（对齐 `CSSBattle`），在 `SightSystem` 中用 `Map<Integer, CssSight>` 按阵营管理多个 sight，完全对齐 C++ `CSSBattle.m_pSightMap` 设计。这是**完全对齐 C++ 设计**的必要重构，符合"最小化 Java 与 C++ 差异"的迁移原则。

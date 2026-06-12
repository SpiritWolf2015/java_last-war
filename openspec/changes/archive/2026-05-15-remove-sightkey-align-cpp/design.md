# Design: 移除 SightGroup/SightKey，对齐 C++ CSSight 对象引用设计

## 技术设计

### 1. 移除 `SightGroup` 枚举

**文件**：`SightGroup.java`（删除）

**理由**：C++ 没有 `SightGroup` 对应概念。`CSSight` 实例的"类型"由调用者**持有不同 `CSSight*` 引用**隐式区分。

**影响范围**：
- 所有引用 `SightGroup` 的文件需要修改（`SightSystem.java`、`VirtualSightObject.java`、`RangeSightObject.java`、`GameUnitSightAdapter.java`、测试文件）

### 2. 移除 `SightKey` 类

**文件**：`SightKey.java`（删除）

**理由**：C++ 没有 `SightKey` 概念。`CSSight` 实例通过 `CSSight*` 指针标识，Java 应通过 `CssSight` 对象引用标识。

**影响范围**：
- `CssSight.java`：移除 `key` 字段
- `CssSightMgr.java`：从 `Map<SightKey, CssSight>` 改为 `List<CssSight>`
- 所有创建 `new SightKey(...)` 的地方需要修改为持有 `CssSight` 引用

### 3. 修改 `CssSight` 类

**对齐 C++ `CSSight` 类**（SSight.h）：

```cpp
class CSSight {
private:
    hash_set<ISSightLight*> m_sightLightSet;  // 光源集合
    vector<CSSUser*> m_watcherVec;           // 观察者列表
    ESightType m_sightType;                  // 视野类型（普通或OB）

public:
    CSSight();
    void Clear();
    bool HasWatcher();
    bool IsInSight(ISSightObject* pSObject);
    void AddSightLight(ISSightLight* pLight, ISSightObject* pAsObj);
    void RemoveSightLight(ISSightLight* pLight, ISSightObject* pAsObj);
    void AddWatcher(CSSUser* pWatcher);
    void RemoveWatcher(CSSUser* pWatcher);
};
```

**Java 重构后**：

```java
public class CssSight {
    private final Set<ISSightLight> lightSet = new HashSet<>();  // 对齐 m_sightLightSet
    private final Map<Long, Set<Long>> watchers = new HashMap<>();  // 对齐 m_watcherVec（但保留 watcherGuid -> visibleSet 映射）
    private SightType sightType = SightType.DEFAULT;  // 对齐 m_sightType

    // 构造方法（对齐 C++ CSSight()）
    public CssSight() {
        // C++ 中由构造函数初始化，Java 中由字段初始化
    }

    // 对齐 C++ 方法
    public boolean hasWatcher() { return !watchers.isEmpty(); }
    public void addSightLight(ISSightLight light) { lightSet.add(light); }
    public void removeSightLight(ISSightLight light) { lightSet.remove(light); }
    public void addWatcher(long watcherGuid) { watchers.put(watcherGuid, new HashSet<>()); }
    public void removeWatcher(long watcherGuid) { watchers.remove(watcherGuid); }

    // 对齐 C++ IsInSight()
    public boolean isInSight(SightContext ctx, ISSightObject pObject) {
        if (sightType == SightType.OB) return true;
        for (ISSightLight light : lightSet) {
            if (light.isInSight(ctx, pObject)) return true;
        }
        return false;
    }

    // Getter
    public Set<ISSightLight> getLightSet() { return lightSet; }
    public Map<Long, Set<Long>> getWatchers() { return watchers; }
    public SightType getSightType() { return sightType; }
    public void setSightType(SightType type) { this.sightType = type; }
}
```

**关键变化**：
- 移除 `key` 字段（不再需要 `SightKey`）
- 保留 `sightType` 字段（对齐 C++ `m_sightType`）

### 4. 修改 `CssSightMgr` 类

**对齐 C++ `CSSightMgr` 类**（SSightMgr.h）：

```cpp
class CSSightMgr {
private:
    vector<CSSight*> m_SightVec;  // 所有 CSSight 实例
    hash_map<ISSightObject*, SSightObjectInfo> m_SightObjectMap;

public:
    CSSight* CreateSight();  // 创建 CSSight 实例
    void RemoveSight(CSSight* pSight);  // 移除 CSSight 实例

    void AddWatcherAndCheck(CSSight* pSight, CSSUser* pWatcher);
    void AddSightLight(CSSight* pSight, ISSightLight* pLight, ISSightObject* pAsObj);
    void RemoveSightLight(CSSight* pSight, ISSightLight* pLight, ISSightObject* pAsObj);

    void DoSightDiff(TIME_MILSEC tUTCMilsec, TIME_TICK tTickSpan);
};
```

**Java 重构后**：

```java
public class CssSightMgr {
    // 对齐 C++ m_SightVec
    private final List<CssSight> sightList = new ArrayList<>();
    private final Map<Long, CssSight> watcherToSightMap = new HashMap<>();  // watcherGuid -> CssSight 快速查找

    // 对齐 C++ CreateSight()
    public CssSight createSight() {
        CssSight sight = new CssSight();
        sightList.add(sight);
        return sight;  // 返回对象引用，对齐 CSSight*
    }

    // 对齐 C++ RemoveSight(CSSight*)
    public void removeSight(CssSight sight) {
        sightList.remove(sight);
        // 清理 watcherToSightMap
        watcherToSightMap.entrySet().removeIf(entry -> entry.getValue() == sight);
    }

    // 对齐 C++ AddWatcherAndCheck(CSSight*, CSSUser*)
    public void addWatcherAndCheck(CssSight sight, long watcherGuid) {
        sight.addWatcher(watcherGuid);
        watcherToSightMap.put(watcherGuid, sight);
        // ... 其他逻辑
    }

    // 对齐 C++ AddSightLight(CSSight*, ISSightLight*, ISSightObject*)
    public void addSightLight(CssSight sight, ISSightLight light) {
        sight.addSightLight(light);
    }

    // 对齐 C++ RemoveSightLight(CSSight*, ISSightLight*, ISSightObject*)
    public void removeSightLight(CssSight sight, ISSightLight light) {
        sight.removeSightLight(light);
    }

    // 对齐 C++ DoSightDiff()
    public void tick(long time, boolean isSensitiveTick,
                    WatcherSource watcherSource, ObjectSource objectSource,
                    EventSink sink, SightContext ctx) {
        for (CssSight sight : sightList) {  // 遍历所有 CssSight 实例
            if (!sight.hasWatcher()) continue;
            // ... 差分逻辑
        }
    }
}
```

**关键变化**：
- 从 `Map<SightKey, CssSight> sights` 改为 `List<CssSight> sightList`
- 所有方法接收 `CssSight` 对象引用（对齐 C++ `CSSight*` 指针）
- 新增 `watcherToSightMap` 用于快速查找 watcher 所属的 `CssSight`

### 5. 修改 `SightSystem`（调用者）

**对齐 C++ `CSSightSystem`**（SSBattleMgr.cpp）：

```cpp
class CSSightSystem {
private:
    CSSightMgr* m_pSightMgr;
    CSSight* m_defaultSight;   // 持有 CSSight* 引用
    CSSight* m_campSight;
    CSSight* m_specialSight;
    CSSight* m_obSight;

public:
    void OnInit() {
        m_defaultSight = m_pSightMgr->CreateSight();
        m_campSight = m_pSightMgr->CreateSight();
        // ...
    }

    void OnHeartBeat() {
        // 传递 CSSight* 引用
        m_pSightMgr->AddWatcherAndCheck(m_defaultSight, pWatcher);
        // ...
    }
};
```

**Java 重构后**：

```java
public class SightSystem implements CssSightMgr.WatcherSource, CssSightMgr.ObjectSource {
    private CssSightMgr mgr;

    // 持有 CssSight 引用（对齐 C++ CSSight*）
    private CssSight defaultSight;
    private CssSight campSight;
    private CssSight specialSight;
    private CssSight obSight;

    public void onRegisterToSightMgr(CssSightMgr mgr) {
        this.mgr = mgr;
        // 创建 CssSight 实例并持有引用（对齐 C++ OnInit()）
        defaultSight = mgr.createSight();
        campSight = mgr.createSight();
        specialSight = mgr.createSight();
        obSight = mgr.createSight();
    }

    @Override
    public void tick(long time, CssSightMgr mgr) {
        // 传递 CssSight 引用（对齐 C++ OnHeartBeat()）
        for (long watcherGuid : getWatcherGuids()) {
            CssSight sight = getSightForWatcher(watcherGuid);
            mgr.addWatcherAndCheck(sight, watcherGuid);
        }
    }

    // 根据 watcher 类型返回对应的 CssSight 引用
    private CssSight getSightForWatcher(long watcherGuid) {
        if (isObWatcher(watcherGuid)) return obSight;
        if (isCampWatcher(watcherGuid)) return campSight;
        if (isSpecialWatcher(watcherGuid)) return specialSight;
        return defaultSight;
    }
}
```

**关键变化**：
- 移除 `getSightKey()` 方法（不再需要 `SightKey`）
- 持有 `CssSight` 引用，直接传递给 `CssSightMgr` 方法

---

## 数据结构对齐总结

| C++ 数据结构 | C++ 类型 | Java 重构后 | Java 类型 |
|----------------|-----------|--------------|----------|
| `m_SightVec` | `vector<CSSight*>` | `sightList` | `List<CssSight>` |
| `pSight` 参数 | `CSSight*` | `sight` 参数 | `CssSight` |
| `m_sightType` | `ESightType` | `sightType` | `SightType` |
| （无） | （无） | `watcherToSightMap` | `Map<Long, CssSight>` |

---

## 方法签名对齐总结

| C++ 方法 | Java 重构后方法 |
|-----------|----------------|
| `CreateSight()` | `createSight() -> CssSight` |
| `RemoveSight(CSSight*)` | `removeSight(CssSight)` |
| `AddWatcherAndCheck(CSSight*, CSSUser*)` | `addWatcherAndCheck(CssSight, long)` |
| `AddSightLight(CSSight*, ISSightLight*, ISSightObject*)` | `addSightLight(CssSight, ISSightLight)` |
| `RemoveSightLight(CSSight*, ISSightLight*, ISSightObject*)` | `removeSightLight(CssSight, ISSightLight)` |
| `DoSightDiff()` | `tick(long, boolean, WatcherSource, ObjectSource, EventSink, SightContext)` |

---

## 移除的文件清单

1. `SightGroup.java`（枚举，C++ 无对应）
2. `SightKey.java`（类，C++ 无对应）

---

## 修改的文件清单

1. `CssSight.java`：移除 `key` 字段
2. `CssSightMgr.java`：从 `Map<SightKey, CssSight>` 改为 `List<CssSight>`
3. `SightSystem.java`：持有 `CssSight` 引用
4. `VirtualSightObject.java`：移除 `scopedSightKey` 字段，修改 `isInSightContainer()` 签名
5. `RangeSightObject.java`：移除 `scopedSightKey` 字段，修改 `isInSightContainer()` 签名
6. `GameUnitSightAdapter.java`：修改 `isInSightContainer()` 签名
7. 所有测试文件

---

## 测试策略

1. **单元测试**：`CssSightTest.java`（验证 `CssSight` 独立类正确性）
2. **集成测试**：`CssSightMgrDoSightDiffIntegrationTest.java`（验证 `CssSightMgr` 主链）
3. **回归测试**：`CssSightMgrExtraLightTest.java`（验证光源管理）

---

## 风险与缓解

| 风险 | 缓解措施 |
|------|-----------|
| 调用者需要管理 `CssSight` 引用生命周期 | `CssSightMgr` 提供 `createSight()` 和 `removeSight()` 管理生命周期 |
| 一个 watcher 可能注册到多个 sight | 支持（通过 `watcherToSightMap` 或允许一个 watcher 在多个 sight 中） |
| 测试文件需要大幅修改 | 逐步迁移，确保测试覆盖 |
| 性能回归 | 移除 `Map<SightKey, CssSight>` 查找，直接通过对象引用操作，性能更优 |

---

## 结论

完全对齐 C++ 设计，移除 Java 特有概念（`SightGroup`、`SightKey`），让 Java 像 C++ 一样通过 `CssSight` 对象引用管理 sight 实例。符合"最小化 Java 与 C++ 差异"的迁移原则。

# 视野系统：CssSight 独立类设计说明

> 文档沉淀时间：2026-05-11  
> 对应 change：`extract-sight-to-independent-class`  
> 目的：记录将 `CssSightMgr.Sight` 内部类提取为独立类 `CssSight` 的设计决策、重构原委和迁移提示。

---

## 1. C++ 侧设计：`CSSight` 独立类

### 1.1 `CSSight` 类（独立文件）

```cpp
// SceneServer/SSBattleMgr/SSight.h
class CSSight {
public:
    CSSight(const SSightKey& key);
    bool HasWatcher() const;
    void AddSightLight(ISSightLight* light);
    void RemoveSightLight(ISSightLight* light);
    void Clear();
    bool IsInSight(ISSightObject* pObject);

private:
    SSightKey m_sightKey;
    map<long, set<long>> m_watcherVisibleMap;  // 观察者 -> 可见集合
    set<ISSightLight*> m_sightLightMap;     // 光源集合
    ESightType m_sightType;                // 视野类型
};
```

**特点**：
- `CSSight` 是**独立类**，有自己独立的 `.h`/`.cpp` 文件
- `m_watcherVisibleMap` 是 `map<long, set<long>>`（观察者 GUID → 可见对象 GUID 集合）
- 与 `CSSightMgr` 是**松耦合**的（`CSSightMgr` 通过 `vector<CSSight*>` 管理多个 `CSSight` 实例）

---

## 2. Java 侧原有设计的问题

### 2.1 原有 `CssSightMgr.Sight` 内部类

```java
// 修改前
public class CssSightMgr {
    private static final class Sight {
        private final SightKey key;
        private final Map<Long, WatcherState> watchers = new HashMap<>();
        private final Set<ISSightLight> lightSet = new HashSet<>();
        private SightType sightType = SightType.DEFAULT;

        // ... 方法
    }
}
```

**问题**：
1. **与 C++ 不对齐**：C++ `CSSight` 是独立类，Java 是内部类
2. **可测试性差**：需先构造外部类 `CssSightMgr` 实例才能使用 `Sight`
3. **职责不清晰**：`Sight` 内嵌在 `CssSightMgr` 中，代码可读性差
4. **`WatcherState` 冗余**：C++ `CSSight` 直接用 `map<long, set<long>>`，不需要 `WatcherState` 类

---

## 3. 重构方案

### 3.1 提取为独立类 `CssSight`

```java
// 对齐 C++ CSSight 独立类的设计
public class CssSight {
    private final SightKey key;
    private final Map<Long, Set<Long>> watchers = new HashMap<>();
    private final Set<ISSightLight> lightSet = new HashSet<>();
    private SightType sightType = SightType.DEFAULT;

    public CssSight(SightKey key) { ... }
    boolean hasWatcher() { ... }
    void addSightLight(ISSightLight light) { ... }
    void removeSightLight(ISSightLight light) { ... }
    void clear() { ... }
    boolean isInSight(SightContext ctx, ISSightObject pObject) { ... }
}
```

### 3.2 修改 `CssSightMgr` 引用

```java
// 修改前
private final Map<SightKey, Sight> sights = new HashMap<>();

// 修改后
private final Map<SightKey, CssSight> sights = new HashMap<>();
```

### 3.3 删除 `WatcherState` 内部类

**C++ 对齐**：`CSSight` 中并没有 `WatcherState` 这样的类，而是直接用 `map<long, set<long>>` 存储每个 watcher 的可见集合。

**Java 侧修改**：
- `CssSight.watchers` 字段类型改为 `Map<Long, Set<Long>>`
- 删除 `WatcherState` 内部类定义
- 修改所有使用 `WatcherState` 的地方，改为使用 `Set<Long>`

---

## 4. 设计决策与理由

### 4.1 为什么提取为独立类？

1. **与 C++ 对齐**：C++ `CSSight` 是独立类，Java 应该也是独立类
2. **可测试性**：`CssSight` 可以独立实例化测试，不需要先构造 `CssSightMgr`
3. **职责分离**：`CssSight` 管理单个视野容器的逻辑，`CssSightMgr` 管理多个视野容器
4. **代码复用**：如果未来其他 Manager 也需要使用 `CssSight`，可以直接复用

### 4.2 为什么删除 `WatcherState`？

1. **与 C++ 对齐**：C++ `CSSight` 没有 `WatcherState` 类
2. **简化设计**：`WatcherState` 的字段（`watcherGuid`、`visible`）可以直接用 `Map<Long, Set<Long>>` 表示
3. **性能**：减少对象创建开销

### 4.3 为什么 `CssSight.watchers` 类型是 `Map<Long, Set<Long>>`？

因为 C++ `CSSight.m_watcherVisibleMap` 是 `map<long, set<long>>`，Java 侧应该对齐。

---

## 5. 优点与缺点

### 5.1 优点

1. **与 C++ 对齐**：`CssSight` 是独立类，对齐 `CSSight` 的独立类设计
2. **可测试性**：可以独立编写单元测试
3. **代码清晰**：职责分离，可读性更好
4. **可维护性**：未来修改 `CssSight` 不会影响 `CssSightMgr`

### 5.2 缺点

1. **重构成本**：需要修改所有引用点（约 15 处）
2. **需要删除 `WatcherState`**：需要修改 `CssSightMgr` 中使用 `WatcherState` 的代码（约 10 处）

---

## 6. 迁移提示

### 6.1 如何判断某个类应该是独立类还是内部类？

| 判断标准 | 应该是独立类 | 应该是内部类 |
|-----------|----------------|--------------|
| C++ 侧是否独立类？ | 是 → Java 侧也应该是独立类 | 否 → Java 侧可以是内部类 |
| 是否需要独立实例化测试？ | 是 → 独立类 | 否 → 内部类 |
| 是否只被外部类使用？ | 否 → 独立类 | 是 → 内部类 |

### 6.2 C++ 与 Java 的对应关系

| C++ 概念 | Java 概念 | 说明 |
|-----------|-----------|------|
| `class CSSight { ... }` | `class CssSight { ... }` | 独立类，管理单个视野容器 |
| `map<long, set<long>> m_watcherVisibleMap` | `Map<Long, Set<Long>> watchers` | 观察者 → 可见集合 |
| `set<ISSightLight*> m_sightLightMap` | `Set<ISSightLight> lightSet` | 光源集合 |
| `ESightType m_sightType` | `SightType sightType` | 视野类型 |

### 6.3 后续重构建议

1. **继续补齐 `CssSight` 的方法**：对齐 C++ `CSSight` 的所有公共方法
2. **编写单元测试**：验证 `CssSight` 独立类的正确性
3. **性能优化**：考虑使用 `ArrayDeque` 替代 `HashSet`（对齐 C++ 使用数组的性能优化）

---

## 7. 验收标准

- [x] `CssSight.java` 已创建（独立类，对齐 C++ `CSSight`）
- [x] `CssSightMgr.sights` 字段的值类型已改为 `CssSight`
- [x] `CssSightMgr` 中所有引用 `Sight` 内部类的地方已改为 `CssSight`
- [x] `WatcherState` 内部类已删除
- [x] `CssSight.watchers` 字段类型已改为 `Map<Long, Set<Long>>`
- [x] 编译通过
- [ ] 现有测试通过（`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`）

---

## 8. 参考资料

- C++ 源码：`SceneServer/SSBattleMgr/SSight.h`、`SSight.cpp`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/CssSight.java`（新建）
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/CssSightMgr.java`（修改）
- Change 文档：`openspec/changes/extract-sight-to-independent-class/`

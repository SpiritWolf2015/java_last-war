# 视野系统：移除 SightKey 对齐 C++ 对象引用设计说明

> 文档沉淀时间：2026-05-11  
> 对应 change：`remove-sightkey-align-cpp`  
> 目的：记录移除 `SightKey`、对齐 C++ `CSSight*` 对象引用模型的设计决策、重构原委和迁移提示。

---

## 1. 背景与动机

### 1.1 C++ 侧原始设计

C++ `CSSight` 使用**对象指针**（`CSSight*`）进行引用：

```cpp
// SceneServer/SSBattleMgr/SSight.h
class CSSight {
private:
    map<long, set<long>> m_watcherVisibleMap;  // 观察者 -> 可见集合
    set<ISSightLight*> m_sightLightMap;         // 光源集合
    ESightType m_sightType;                     // 视野类型
};

// CSSightMgr 管理多个 CSSight 实例
class CSSightMgr {
private:
    vector<CSSight*> m_SightVec;  // 用 vector 存储 CSSight 指针
};
```

**关键特点**：
- `CSSight` 是独立类，通过对象指针（`CSSight*`）引用
- 没有 `SightKey` 概念
- 分组通过多个 `CSSight` 实例实现（例如 `sightArray[3]`）

### 1.2 Java 侧原有设计的问题

初始迁移时引入了 `SightKey` 类：

```java
// 修改前
public class CssSightMgr {
    private final Map<SightKey, CssSight> sights = new HashMap<>();
    
    // 所有方法都接受 SightKey 参数
    public void addSightLight(SightKey key, ISSightLight light) { ... }
    public void removeSightLight(SightKey key, ISSightLight light) { ... }
}

// SightKey 由 SightGroup + group 组成
public class SightKey {
    private final SightGroup group;
    private final int id;
}
```

**问题**：
1. **与 C++ 不对齐**：C++ 没有 `SightKey` 概念，而是直接通过 `CSSight*` 引用
2. **不必要的间接层**：`SightKey` 作为 Map 的 Key，增加了 API 复杂度
3. **语义偏差**：`SightKey` 暗示"键值"设计，而 C++ 是"对象引用"设计

---

## 2. 重构方案

### 2.1 删除 `SightGroup.java` 枚举

**原因**：C++ `ESightType` 只描述视野判定机制（DEFAULT/OB），分组通过多个 `CSSight` 实例实现，不需要 `SightGroup` 枚举。

```java
// 删除前
public enum SightGroup {
    DEFAULT,   // 默认分组
    CAMP,      // 阵营分组
    SPECIAL    // 专用分组
}

// 删除后
// 不再需要 SightGroup 枚举
```

### 2.2 删除 `SightKey.java` 类

**原因**：C++ `CSSight` 没有键值概念，而是通过对象指针（`CSSight*`）引用。

```java
// 删除前
public class SightKey {
    private final SightGroup group;
    private final int id;
}

// 删除后
// 不再需要 SightKey 类
// Java 侧直接持有 CssSight 引用（对齐 C++ CSSight*）
```

### 2.3 修改 `CssSight` 类

**修改前**：
```java
public class CssSight {
    private final SightKey key;  // 视野容器唯一标识
    private final Map<Long, Set<Long>> watchers = new HashMap<>();
    private final Set<ISSightLight> lightSet = new HashSet<>();
    private SightType sightType = SightType.DEFAULT;
    
    public CssSight(SightKey key) { ... }
}
```

**修改后**：
```java
public class CssSight {
    // 已删除 key 字段（SightKey 类型）
    private final Map<Long, Set<Long>> watchers = new HashMap<>();
    private final Set<ISSightLight> lightSet = new HashSet<>();
    private SightType sightType = SightType.DEFAULT;
    
    public CssSight() { ... }  // 无参构造，对齐 C++ CSSight()
}
```

### 2.4 修改 `CssSightMgr` 类

**修改前**：
```java
public class CssSightMgr {
    private Map<SightKey, CssSight> sights = new HashMap<>();
    
    public void addSightLight(SightKey key, ISSightLight light) {
        CssSight sight = sights.get(key);
        if (sight != null) {
            sight.addSightLight(light);
        }
    }
}
```

**修改后**：
```java
public class CssSightMgr {
    private List<CssSight> sightList = new ArrayList<>();  // 对齐 C++ m_SightVec
    private Map<Long, CssSight> watcherToSightMap = new HashMap<>();  // 快速查找
    
    public CssSight createSight() {
        CssSight sight = new CssSight();
        sightList.add(sight);
        return sight;
    }
    
    public void addSightLight(CssSight sight, ISSightLight light) {
        sight.addSightLight(light);
    }
}
```

### 2.5 修改调用者（`SightSystem`）

**修改前**：
```java
public class SightSystem {
    public void tick(long now) {
        for (Map.Entry<SightKey, CssSight> entry : mgr.getSights().entrySet()) {
            SightKey key = entry.getKey();
            CssSight sight = entry.getValue();
            // 使用 key 进行操作
        }
    }
}
```

**修改后**：
```java
public class SightSystem {
    private CssSight defaultSight;
    private CssSight campSight;
    private CssSight specialSight;
    private CssSight obSight;
    
    public void onRegisterToSightMgr() {
        defaultSight = mgr.createSight();
        campSight = mgr.createSight();
        campSight.setCampSight(true);
        // ...
    }
    
    public void tick(long now) {
        // 直接传递 CssSight 引用
        mgr.addWatcherAndCheck(defaultSight, watcherGuid);
        mgr.addWatcherAndCheck(campSight, watcherGuid);
    }
}
```

---

## 3. 设计决策与理由

### 3.1 为什么移除 `SightKey`？

1. **与 C++ 对齐**：C++ `CSSight` 没有键值概念，而是直接通过对象指针（`CSSight*`）引用
2. **简化 API**：直接传递 `CssSight` 引用比传递 `SightKey` 更直观
3. **消除间接层**：不再需要通过 `SightKey` 查找 `CssSight`，而是直接持有引用
4. **语义更准确**：对象引用（`CssSight`）比键值（`SightKey`）更贴近 C++ 的设计

### 3.2 为什么 `CssSight` 使用无参构造？

因为 C++ `CSSight` 使用无参构造：
```cpp
// C++ CSSight 构造
CSSight::CSSight() {
    // 初始化 m_watcherVisibleMap, m_sightLightMap, m_sightType
}
```

Java 侧应该对齐：
```java
public class CssSight {
    public CssSight() {
        // 初始化 watchers, lightSet, sightType
    }
}
```

### 3.3 为什么 `CssSightMgr` 使用 `List<CssSight>` 而不是 `Map<SightKey, CssSight>`？

因为 C++ `CSSightMgr` 使用 `vector<CSSight*>`：
```cpp
// C++ CSSightMgr 存储
vector<CSSight*> m_SightVec;
```

Java 侧应该对齐：
```java
public class CssSightMgr {
    private List<CssSight> sightList = new ArrayList<>();
}
```

---

## 4. 优点与缺点

### 4.1 优点

1. **与 C++ 对齐**：Java 侧现在完全对齐 C++ 的 `CSSight*` 对象引用设计
2. **简化 API**：方法签名更直接（`addSightLight(CssSight, ISSightLight)` 而非 `addSightLight(SightKey, ISSightLight)`）
3. **消除间接层**：不再需要通过 `SightKey` 查找 `CssSight`
4. **提高可读性**：代码更直观，更容易理解

### 4.2 缺点

1. **重构成本**：需要修改所有引用点（约 20 处）
2. **需要删除文件**：需要删除 `SightGroup.java` 和 `SightKey.java`
3. **测试更新**：需要更新所有相关测试（`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`、`CssSightSourceAdapterTest`）

---

## 5. 迁移提示

### 5.1 如何判断应该使用对象引用还是键值？

| 判断标准 | 应该使用对象引用 | 应该使用键值 |
|-----------|----------------|--------------|
| C++ 侧是否使用指针/引用？ | 是 → Java 侧也应该使用对象引用 | 否 → Java 侧可以使用键值 |
| 是否需要在 Map 中快速查找？ | 否 → 对象引用 | 是 → 键值 |
| 是否需要序列化/反序列化？ | 否 → 对象引用 | 是 → 键值 |

### 5.2 C++ 与 Java 的对应关系

| C++ 概念 | Java 概念 | 说明 |
|-----------|-----------|------|
| `CSSight*`（对象指针） | `CssSight`（对象引用） | 直接引用，无需键值 |
| `vector<CSSight*>` | `List<CssSight>` | 管理多个实例 |
| `map<long, CSSight*>` | `Map<Long, CssSight>` | 快速查找 |

### 5.3 后续重构建议

1. **继续补齐 `CssSight` 的方法**：对齐 C++ `CSSight` 的所有公共方法
2. **编写单元测试**：验证 `CssSight` 对象引用设计的正确性
3. **性能优化**：考虑使用 `ArrayDeque` 替代 `HashSet`（对齐 C++ 使用数组的性能优化）

---

## 6. 验收标准

- [x] 1. 删除 `SightGroup.java` 枚举
- [x] 2. 删除 `SightKey.java` 类
- [x] 3. 修改 `CssSight.java`：移除 `key` 字段，修改构造方法为无参
- [x] 4. 修改 `CssSightMgr.java`：将 `sights` 字段改为 `List<CssSight> sightList`，新增 `watcherToSightMap`
- [x] 5. 修改 `CssSightMgr.java` 的方法签名：所有接受/返回 `SightKey` 的地方改为 `CssSight`
- [x] 6. 修改 `SightSystem.java`：持有 `CssSight` 引用，通过 `mgr.createSight()` 创建
- [x] 7. 更新测试：`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`、`CssSightSourceAdapterTest`
- [x] 8. 编译通过
- [x] 9. 测试通过

---

## 7. 参考资料

- C++ 源码：`SceneServer/SSBattleMgr/SSight.h`、`SSight.cpp`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/CssSight.java`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/CssSightMgr.java`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/system/SightSystem.java`
- Change 文档：`openspec/changes/remove-sightkey-align-cpp/`
- 任务文档：`openspec/changes/remove-sightkey-align-cpp/tasks.md`
- 设计说明：`details/09-视野系统-CssSight独立类设计说明.md`（前期设计）

---

## 8. 修改记录

| 日期 | 修改内容 | 修改人 |
|------|---------|--------|
| 2026-05-11 | 初始版本，记录移除 SightKey 对齐 C++ 对象引用设计的决策 | AI Assistant |

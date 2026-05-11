# 视野系统：SightType 与 SightGroup 设计说明

> 文档沉淀时间：2026-05-11  
> 对应 change：`refactor-sighttype-to-match-cpp`  
> 目的：记录 C++ `ESightType` 到 Java 的迁移决策、重构原委、设计理由和迁移提示。

---

## 1. C++ 侧设计：`ESightType` 与多 CSSight 实例

### 1.1 `ESightType` 枚举（机制维度）

```cpp
// SceneServer/SSBattleMgr/SSight.h
enum ESightType {
    ESightType_Normal,  // 普通视野：用 lightSet 判定可见性
    ESightType_OB       // 观察者/上帝视角：全图可见
};
```

**特点**：
- 只描述**视野判定机制**（怎么判定可见性），不描述分组
- 在 `CSSight::IsInSight()` 中使用：`if (m_sightType == ESightType_OB) return true;`
- 与**分组**完全正交

### 1.2 多 CSSight 实例（分组维度）

```cpp
// SceneServer/SSBattleMgr/SSight.h
struct SSightObjectInfo {
    CSSight* sightArray[3];  // 一个对象可同时处于最多 3 个 Sight 中
    // ...
};
```

**特点**：
- C++ 通过**多个 `CSSight` 实例**来实现不同分组（阵营、专用等）的视野隔离
- 每个 `CSSight` 实例有自己的 `sightKey`（由 `SightType` + `group` 组成，但 C++ 没有显式的 `SightKey` 类）
- 分组信息体现在 `CSSightMgr` 管理多个 `CSSight` 实例的方式中

---

## 2. Java 侧原有设计的问题

### 2.1 原有 `SightType` 枚举（混淆了两个维度）

```java
// 修改前
public enum SightType {
    DEFAULT,  // 普通视野
    CAMP,     // 阵营分组 ← 这是"分组"概念，不是"机制"概念
    OB,       // 全图可见
    SPECIAL   // 专用分组 ← 这也是"分组"概念
}
```

**问题**：
1. **混淆了两个正交维度**：
   | 维度 | 含义 | C++ 对应 | Java 原有设计 |
   |------|------|----------|--------------|
   | 视野机制 | 怎么判定可见性 | `ESightType`（2 个值） | 混杂在 `SightType` 里 |
   | 视野分组 | 对象属于哪个 Sight 实例 | 多个 `CSSight` 实例 | 也混杂在 `SightType` 里 |

2. **导致逻辑错误风险**：`SightType.OB` 是机制（`CSSightMgr` 第 193 行直接判断 `if (sightType == SightType.OB)`），但 `CAMP`/`SPECIAL` 在机制判断中无意义。

3. **与 C++ 不对齐**：C++ `ESightType` 只有 2 个值，Java 有 4 个值。

---

## 3. 重构方案

### 3.1 拆分两个正交枚举

```java
// 对齐 C++ ESightType（视野判定机制）
public enum SightType {
    DEFAULT,  // 对应 ESightType_Normal
    OB         // 对应 ESightType_OB
}

// 描述视野分组，对应 C++ 多个 CSSight 实例的设计
public enum SightGroup {
    DEFAULT,  // 默认分组（如全图普通视野）
    CAMP,     // 阵营分组（同阵营共享视野）
    SPECIAL   // 专用分组（关卡脚本/阶段隔离等最小闭环）
}
```

### 3.2 修改 `SightKey` 类

```java
// 修改前
public final class SightKey {
    private final SightType type;  // ← 混淆了机制和分组
    private final int group;
    // ...
}

// 修改后
public final class SightKey {
    private final SightGroup groupType;  // ← 只描述分组
    private final int group;
    // ...
}
```

### 3.3 修改引用点

| 文件 | 修改前 | 修改后 |
|------|--------|--------|
| `SightSystem.java` | `new SightKey(SightType.DEFAULT, 0)` | `new SightKey(SightGroup.DEFAULT, 0)` |
| `SightSystem.java` | `SightType.CAMP` | `SightGroup.CAMP` |
| `SightSystem.java` | `SightType.SPECIAL` | `SightGroup.SPECIAL` |
| `VirtualSightObject.java` | `sightKey.getType() == SightType.SPECIAL` | `sightKey.getGroupType() == SightGroup.SPECIAL` |
| `RangeSightObject.java` | `sightKey.getType() == SightType.CAMP` | `sightKey.getGroupType() == SightGroup.CAMP` |
| `GameUnitSightAdapter.java` | `sightKey.getType() != SightType.CAMP` | `sightKey.getGroupType() != SightGroup.CAMP` |
| `CssSightMgr.java` | `sight.key.getType() == SightType.CAMP` | `sight.key.getGroupType() == SightGroup.CAMP` |

---

## 4. 设计决策与理由

### 4.1 为什么拆分成两个枚举？

1. **与 C++ 对齐**：C++ `ESightType` 只描述机制，分组通过多个 `CSSight` 实例实现。
2. **单一职责**：每个枚举只负责一个维度，避免混淆。
3. **可扩展性**：未来如果需要新的分组类型（如 `FACTION`），只需修改 `SightGroup`，不影响 `SightType`。

### 4.2 为什么 `SightType` 只保留 2 个值？

因为 C++ `ESightType` 只有 2 个值：`ESightType_Normal` 和 `ESightType_OB`。Java `SightType` 应该严格对齐。

### 4.3 为什么 `SightGroup` 有 3 个值？

因为 Java 侧需要描述**视野分组**：
- `DEFAULT`：默认分组（如全图普通视野）
- `CAMP`：阵营分组（同阵营共享视野）
- `SPECIAL`：专用分组（关卡脚本/阶段隔离等最小闭环）

这对应 C++ 中通过多个 `CSSight` 实例来实现不同分组的设计。

---

## 5. 优点与缺点

### 5.1 优点

1. **与 C++ 对齐**：`SightType` 严格对齐 `ESightType`，`SightGroup` 对齐多 `CSSight` 实例设计。
2. **类型安全**：编译器会阻止将 `SightGroup.CAMP` 传递给期望 `SightType` 的方法。
3. **代码清晰**：阅读代码时，一眼就能看出是机制判断还是分组判断。
4. **可维护性**：未来修改机制或分组时，互不影响。

### 5.2 缺点

1. **重构成本**：需要修改所有引用点（约 20 处）。
2. **学习成本**：新开发者需要理解两个枚举的区别。

---

## 6. 迁移提示

### 6.1 如何判断应该用 `SightType` 还是 `SightGroup`？

| 使用场景 | 应该用 | 示例 |
|----------|--------|------|
| 判断视野机制（是否 OB 全图可见） | `SightType` | `if (sightType == SightType.OB)` |
| 判断视野分组（是否同阵营） | `SightGroup` | `if (sightKey.getGroupType() == SightGroup.CAMP)` |
| 构造 SightKey | `SightGroup` | `new SightKey(SightGroup.CAMP, campId)` |

### 6.2 C++ 与 Java 的对应关系

| C++ 概念 | Java 概念 | 说明 |
|-----------|-----------|------|
| `enum ESightType { ESightType_Normal, ESightType_OB }` | `enum SightType { DEFAULT, OB }` | 视野判定机制 |
| 多个 `CSSight` 实例 | `enum SightGroup { DEFAULT, CAMP, SPECIAL }` | 视野分组 |
| `CSSightMgr::GetWatcherBySightType(ESightType, ...)` | `CssSightMgr` 中按 `SightType` 过滤 | 按机制过滤 |

### 6.3 后续重构建议

1. **将 `CssSightMgr.Sight` 提取为独立类 `CssSight`**：对齐 C++ `CSSight` 独立类的设计（已在 `extract-sight-to-independent-class` change 中规划）。
2. **继续补齐视野系统的其他部分**：如 `CSSightMgr::OnHeartBeat()` 的 Java 对齐。

---

## 7. 验收标准

- [x] `SightType` 只有 2 个值（`DEFAULT`、`OB`）
- [x] `SightGroup` 有 3 个值（`DEFAULT`、`CAMP`、`SPECIAL`）
- [x] `SightKey` 使用 `SightGroup` 作为分组类型
- [x] 所有引用点已修改（`SightSystem`、`VirtualSightObject`、`RangeSightObject`、`GameUnitSightAdapter`、`CssSightMgr`）
- [x] 编译通过
- [x] 现有测试通过（`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`）

---

## 8. 参考资料

- C++ 源码：`SceneServer/SSBattleMgr/SSight.h`、`SSight.cpp`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/SightType.java`
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/SightGroup.java`（新建）
- Java 源码：`scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/SightKey.java`
- Change 文档：`openspec/changes/refactor-sighttype-to-match-cpp/`

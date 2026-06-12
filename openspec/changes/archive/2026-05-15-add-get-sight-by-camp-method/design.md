## Context

C++ 场景服务器中的 `CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)` 函数是视野系统的核心方法，用于根据阵营获取或创建 `CSSight*`。Java 场景服务器中没有严格按 C++ 的方法签名实现该方法，导致没有对应 C++ 的 `GetSightByCamp` 函数的调用流程逻辑链条的逻辑。

当前 Java 中的 `SightSystem` 类有 `getSightForWatcher` 方法，它实现了类似的功能，但方法签名不同，且包含了额外的逻辑（如 SPECIAL、OB、DEFAULT 等）。为了完全对齐 C++ 实现，需要新增一个严格按 C++ 方法签名的方法。

## Goals / Non-Goals

**Goals:**

- 在 `SightSystem.java` 中新增 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 方法
- 严格对齐 C++ `CSSBattle::GetSightByCamp` 的方法签名和功能
- 确保 Java 中有对应 C++ 的 `GetSightByCamp` 函数的调用流程逻辑链条的逻辑
- 修改 `SightSystem.java` 中与阵营视野相关的调用点，使用新的 `getSightByCamp` 方法

**Non-Goals:**

- 不修改 `CssSight.java` 类的核心逻辑
- 不修改 `CssSightMgr.java` 类的核心逻辑
- 不重构现有的 `getSightForWatcher` 方法（保留用于其他场景）

## Decisions

### 1. 方法签名设计

**决策**: 使用 `getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)` 作为方法名和参数列表

**理由**: 
- 严格对齐 C++ `CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)` 的方法签名
- 参数顺序和含义完全一致
- 返回值类型对应：C++ 返回 `CSSight*`（指针），Java 返回 `CssSight`（对象引用）

**替代方案**:
- 使用 `getSightByCamp(int campCode, boolean ifAutoBuild, boolean ifOBSight)`：使用 int 类型表示阵营代码
- 不采用原因：Java 中已经定义了 `GameObjectCamp` 枚举，使用枚举更安全，避免传入无效的阵营代码

### 2. 阵营枚举映射

**问题**: C++ 的 `EGameObjectCamp` 枚举与 Java 的 `GameObjectCamp` 枚举不一致：
- C++ 有 `eGOCamp_AllEnemy = -1`（所有敌人），Java 没有
- C++ 有 `eGOCamp_AllPeace = 0`（所有友方），Java 对应的是 `NEUTRAL(0)` 但语义不同
- C++ 有 6 个具体阵营（1-6），Java 只有 3 个（RED、BLUE、MONSTER）
- Java 的命名（RED、BLUE、MONSTER）与 C++ 的命名（eGOCamp_1 到 eGOCamp_6）不一致

**决策**: 修改 Java 的 `GameObjectCamp` 枚举，使其与 C++ 的 `EGameObjectCamp` 枚举定义**完全一致**，包括命名和代码值

**理由**: 
- 完全对齐 C++ 实现，确保 `getSightByCamp` 方法的功能完整
- 使用与 C++ 相同的命名规范，提高代码可读性和可维护性
- 避免在使用 `int` 类型时传入无效的阵营代码

**修改方案**:
1. 将 Java 的 `GameObjectCamp` 枚举改为与 C++ 完全一致：
   ```java
   public enum GameObjectCamp {
       ALL_ENEMY(-1),    // 对应 C++ 的 eGOCamp_AllEnemy
       ALL_PEACE(0),     // 对应 C++ 的 eGOCamp_AllPeace
       CAMP_1(1),       // 对应 C++ 的 eGOCamp_1
       CAMP_2(2),       // 对应 C++ 的 eGOCamp_2
       CAMP_3(3),       // 对应 C++ 的 eGOCamp_3
       CAMP_4(4),       // 对应 C++ 的 eGOCamp_4
       CAMP_5(5),       // 对应 C++ 的 eGOCamp_5
       CAMP_6(6);       // 对应 C++ 的 eGOCamp_6
   }
   ```
2. 删除现有的 `RED(1)`、`BLUE(2)`、`MONSTER(3)` 枚举值
3. 修改所有使用 `GameObjectCamp.RED` 的地方，将其改为 `GameObjectCamp.CAMP_1`
4. 修改所有使用 `GameObjectCamp.BLUE` 的地方，将其改为 `GameObjectCamp.CAMP_2`
5. 修改所有使用 `GameObjectCamp.MONSTER` 的地方，将其改为 `GameObjectCamp.CAMP_3`（或根据实际语义选择其他 CAMP_*）

**替代方案**:
- 保留现有的 RED、BLUE、MONSTER 命名：不采用，因为与 C++ 命名不一致，降低代码可读性
- 使用 `int` 类型表示阵营代码：不采用，因为类型安全性降低

**影响范围**:
- 需要修改 `GameObjectCamp.java` 文件（枚举定义）
- 需要修改所有使用 `GameObjectCamp.RED`、`GameObjectCamp.BLUE`、`GameObjectCamp.MONSTER`、`GameObjectCamp.NEUTRAL` 的地方（影响约 19 个文件）
- 需要更新 `GameObjectCamp.fromCode(int code)` 方法，使其支持新的枚举值
- 需要添加 `GameObjectCamp.fromCode(int code)` 方法的测试用例

### 3. 自动创建逻辑

**决策**: 当 `ifAutoBuild=true` 且阵营视野不存在时，自动创建新的 `CssSight` 实例

**理由**: 
- 对齐 C++ 的实现：`if (bIfAutoBuild && eCamp != eGOCamp_AllEnemy) { CSSight* pSight = m_pSightMgr->CreateSight(); m_pSightMap[eCamp] = pSight; }`
- Java 中使用 `computeIfAbsent` 方法实现自动创建逻辑

**实现方案**:
```java
if (ifAutoBuild && camp != GameObjectCamp.NEUTRAL) {
    return campToSight.computeIfAbsent(camp.getCode(), k -> {
        CssSight s = new CssSight();
        s.setCampSight(true);
        s.setCamp(camp);
        return s;
    });
}
```

### 4. OB 类型处理

**决策**: 当 `ifOBSight=true` 时，设置返回的 `CssSight` 的类型为 `SightType.OB`

**理由**: 
- 对齐 C++ 的实现：`if (bIfOBSight) { pSight->m_sightType = ESightType_OB; }`
- Java 中有 `SightType` 枚举，包含 `DEFAULT`, `OB`

**实现方案**:
```java
if (ifOBSight && sight != null) {
    sight.setSightType(SightType.OB);
}
```

### 5. 返回值处理

**决策**: 当找不到阵营视野且 `ifAutoBuild=false` 时，返回 `null`

**理由**: 
- 对齐 C++ 的实现：`if (!bIfAutoBuild) { return NULL; }`
- Java 中使用 `Optional` 或返回 `null` 来表示“找不到”的情况
- 为了简单对齐 C++，选择返回 `null`

## Risks / Trade-offs

1. **Risk**: Java 中的 `GameObjectCamp` 枚举可能没有覆盖 C++ 中的所有阵营
   - **Mitigation**: 扩展 `GameObjectCamp` 枚举，添加 `CAMP_1` 到 `CAMP_6` 等

2. **Risk**: `getSightByCamp` 方法和现有的 `getSightForWatcher` 方法可能有重复逻辑
   - **Mitigation**: 让 `getSightForWatcher` 方法在特定情况下调用 `getSightByCamp` 方法，减少重复

3. **Risk**: 修改 `SightSystem.java` 中的调用点可能会引入新的 bug
   - **Mitigation**: 详细测试所有与阵营视野相关的功能，确保没有回归

4. **Risk**: C++ 中的 `eGOCamp_AllEnemy = -1` 在 Java 中没有对应值
   - **Mitigation**: 特殊处理，当 `camp` 为 `null` 或表示“所有敌人”时，返回 `null`

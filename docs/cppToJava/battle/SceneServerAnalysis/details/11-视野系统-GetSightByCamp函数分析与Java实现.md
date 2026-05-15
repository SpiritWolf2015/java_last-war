# 视野系统：GetSightByCamp 函数分析与 Java 实现

> 文档创建时间：2026-05-15  
> 对应 change：`add-get-sight-by-camp-method`  
> 目的：专门记录 `GetSightByCamp` 函数的完整分析和 Java 实现细节。

---

## 1. C++ `GetSightByCamp` 函数分析

### 1.1 函数签名

```cpp
// SceneServer/SSBattleMgr/SSBattle.h (第 398 行)
CSSight* GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild = FALSE, bool bIfOBSight = FALSE);
```

### 1.2 参数含义

| 参数 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `eCamp` | `EGameObjectCamp` | 无 | 目标阵营（枚举值：`-1=AllEnemy`, `0=AllPeace`, `1~6=Camp1~6`） |
| `bIfAutoBuild` | `bool` | `FALSE` | 当阵营视野不存在时，是否自动创建 |
| `bIfOBSight` | `bool` | `FALSE` | 是否设置为 OB 视野类型（`ESightType_OB`） |

### 1.3 返回值说明

- **成功**：返回对应阵营的 `CSSight*` 指针
- **失败**：返回 `NULL`（当阵营视野不存在且 `bIfAutoBuild=FALSE` 时）

### 1.4 完整实现逻辑

```cpp
// SceneServer/SSBattleMgr/SSBattle.cpp (第 934-961 行)
CSSight* CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)
{
    // 1. 从 m_pSightMap 查找阵营视野
    auto iter = m_pSightMap.find(eCamp);
    if (iter != m_pSightMap.end())
    {
        // 1.1 如果找到，且 bIfOBSight=true，设置视野类型为 OB
        if (bIfOBSight)
        {
            iter->second->m_sightType = ESightType_OB;
        }
        return iter->second;
    }

    // 2. 如果没找到，检查是否需要自动创建
    if (bIfAutoBuild && eCamp != eGOCamp_AllEnemy)
    {
        // 2.1 自动创建新 CSSight（通过 CSSightMgr 创建）
        CSSight* pSight = m_pSightMgr->CreateSight();
        m_pSightMap[eCamp] = pSight;
        
        // 2.2 如果 bIfOBSight=true，设置视野类型为 OB
        if (bIfOBSight)
        {
            pSight->m_sightType = ESightType_OB;
        }
        return pSight;
    }
    else
    {
        // 3. 如果不自动创建，返回 NULL
        return NULL;
    }
}
```

### 1.5 调用流程链条分析

#### 调用点列表

| 调用点 | 位置 | 调用场景 | `bIfAutoBuild` | `bIfOBSight` |
|--------|------|----------|----------------|--------------|
| `AddISSUserToSight` | SSBattle.cpp:975 | 添加玩家到阵营视野 | `TRUE` | 由参数传入 |
| `RemoveISSUserToSight` | SSBattle.cpp:985 | 从阵营视野移除玩家 | `FALSE`（默认） | `FALSE`（默认） |
| `AddSightLight` | SSBattle.cpp:1015 | 添加视野光源到阵营 | `TRUE` | `FALSE`（默认） |
| `RemoveSightLight` | SSBattle.cpp:1025 | 从阵营移除视野光源 | `FALSE`（默认） | `FALSE`（默认） |

#### 调用场景详细说明

1. **`AddISSUserToSight`**：
   - 当玩家进入战场时，将其添加到对应阵营的视野中
   - 如果阵营视野不存在，自动创建（`bIfAutoBuild=TRUE`）
   - 如果是 OB 观众，设置视野类型为 OB（`bIfOBSight=TRUE`）

2. **`RemoveISSUserToSight`**：
   - 当玩家离开战场时，从对应阵营视野中移除
   - 不需要自动创建（`bIfAutoBuild=FALSE`），如果阵营视野不存在，直接返回

3. **`AddSightLight`**：
   - 当游戏单位（如英雄、建筑）进入战场时，将其作为视野光源添加到对应阵营
   - 如果阵营视野不存在，自动创建（`bIfAutoBuild=TRUE`）

4. **`RemoveSightLight`**：
   - 当游戏单位离开战场时，从对应阵营视野中移除其光源
   - 不需要自动创建（`bIfAutoBuild=FALSE`）

---

## 2. Java `getSightByCamp` 方法实现

### 2.1 方法签名

```java
// scene-server/src/main/java/.../battle/system/SightSystem.java (第 1759 行)
/**
 * 对齐 C++ {@code CSSBattle::GetSightByCamp(EGameObjectCamp eCamp, bool bIfAutoBuild, bool bIfOBSight)}。
 *
 * <p>从 {@code campToSight} 中查找指定阵营的 {@link CssSight}：
 * <ul>
 *   <li>若找到且 {@code ifOBSight == true}，设置视野类型为 {@link SightType#OB} 并返回</li>
 *   <li>若未找到且 {@code ifAutoBuild == true} 且阵营不是 {@link GameObjectCamp#ALL_ENEMY}，自动创建新 {@link CssSight} 并返回</li>
 *   <li>若未找到且 {@code ifAutoBuild == false}，返回 {@code null}</li>
 * </ul>
 *
 * @param camp          阵营（对应 C++ {@code EGameObjectCamp}）
 * @param ifAutoBuild   当阵营视野不存在时，是否自动创建
 * @param ifOBSight    是否设置为 OB 视野类型
 * @return 对应阵营的 {@link CssSight}，若不存在且不允许自动创建则返回 {@code null}
 */
public CssSight getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight)
```

### 2.2 设计决策

| 设计点 | C++ 实现 | Java 实现 | 理由 |
|--------|----------|-----------|------|
| 阵营映射 | `map<EGameObjectCamp, CSSight*> m_pSightMap` | `Map<Integer, CssSight> campToSight` | Java 使用 `Integer` 作为键（枚举的 code 值） |
| 自动创建 | `m_pSightMgr->CreateSight()` | `new CssSight()` | Java 直接创建实例，不通过 Manager |
| OB 类型设置 | `pSight->m_sightType = ESightType_OB` | `sight.setSightType(SightType.OB)` | Java 使用 setter 方法 |
| ALL_ENEMY 处理 | `eCamp != eGOCamp_AllEnemy` | `camp != GameObjectCamp.ALL_ENEMY` | 对齐 C++ 语义 |
| 空值返回 | `return NULL` | `return null` | Java 空值约定 |

### 2.3 完整实现逻辑

```java
// scene-server/src/main/java/.../battle/system/SightSystem.java (第 1759-1786 行)
public CssSight getSightByCamp(GameObjectCamp camp, boolean ifAutoBuild, boolean ifOBSight) {
    if (camp == null) {
        return null;
    }

    Integer campCode = camp.getCode();
    CssSight sight = campToSight.get(campCode);

    if (sight != null) {
        if (ifOBSight) {
            sight.setSightType(SightType.OB);
        }
        return sight;
    }

    if (ifAutoBuild && camp != GameObjectCamp.ALL_ENEMY) {
        CssSight newSight = new CssSight();
        newSight.setCampSight(true);
        newSight.setCamp(camp);
        if (ifOBSight) {
            newSight.setSightType(SightType.OB);
        }
        campToSight.put(campCode, newSight);
        return newSight;
    }

    return null;
}
```

### 2.4 与 C++ 的对应关系表

| C++ 概念 | Java 概念 | 说明 |
|----------|----------|------|
| `EGameObjectCamp` | `GameObjectCamp` | 阵营枚举 |
| `eGOCamp_AllEnemy` (-1) | `GameObjectCamp.ALL_ENEMY` (-1) | 全敌方 |
| `eGOCamp_AllPeace` (0) | `GameObjectCamp.ALL_PEACE` (0) | 全和平 |
| `eGOCamp_1` (1) | `GameObjectCamp.CAMP_1` (1) | 阵营 1 |
| `map<EGameObjectCamp, CSSight*> m_pSightMap` | `Map<Integer, CssSight> campToSight` | 阵营 → 视野映射 |
| `CSSight* pSight = m_pSightMgr->CreateSight()` | `CssSight newSight = new CssSight()` | 创建新视野 |
| `pSight->m_sightType = ESightType_OB` | `sight.setSightType(SightType.OB)` | 设置 OB 类型 |
| `return NULL` | `return null` | 返回空值 |

---

## 3. 调用流程链条迁移

### 3.1 C++ 调用点列表

| 调用点函数 | 位置 | 调用场景 | 已迁移 |
|-----------|------|----------|--------|
| `AddISSUserToSight` | SSBattle.cpp:975 | 添加玩家到阵营视野 | ❌ |
| `RemoveISSUserToSight` | SSBattle.cpp:985 | 从阵营视野移除玩家 | ❌ |
| `AddSightLight` | SSBattle.cpp:1015 | 添加视野光源到阵营 | ✅ (Java: `registerOrUpdateRangeModelInternal`) |
| `RemoveSightLight` | SSBattle.cpp:1025 | 从阵营移除视野光源 | ❌ |
| `getSightForWatcher` | SightSystem.java:1730 | 获取观察者对应的阵营视野 | ✅ |

### 3.2 Java 对应调用点实现状态

| Java 方法 | 位置 | 对应 C++ 调用点 | 状态 |
|----------|------|-----------------|------|
| `getSightByCamp` | SightSystem.java:1759 | `GetSightByCamp` | ✅ 已实现 |
| `getSightForWatcher` | SightSystem.java:1730 | `GetSightByCamp` (间接) | ✅ 已重构复用 `getSightByCamp` |
| `registerOrUpdateRangeModelInternal` | SightSystem.java:1529 | `AddSightLight` (间接) | ✅ 已重构复用 `getSightByCamp` |

### 3.3 已迁移的调用点详细说明

#### 3.3.1 `getSightForWatcher` 方法

**C++ 对应逻辑**：
```cpp
// C++ 中 getSightForWatcher 的对应逻辑（简化）
CSSight* CSSBattle::GetSightForWatcher(CSSUser* pWatcher) {
    // 获取玩家的英雄单位
    CSSGameUnit* pHero = GetHeroByUser(pWatcher);
    if (pHero != NULL) {
        EGameObjectCamp camp = pHero->GetCamp();
        if (camp != eGOCamp_AllPeace) {
            return GetSightByCamp(camp, TRUE);  // 自动创建阵营视野
        }
    }
    return m_pSightMgr->GetDefaultSight();
}
```

**Java 实现**：
```java
// SightSystem.java:1730
private CssSight getSightForWatcher(long watcherGuid) {
    Long heroObjGuid = session.getPlayerRegistry() != null
            ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap().get(watcherGuid)
            : null;
    if (heroObjGuid != null && heroObjGuid > 0) {
        GameUnit hero = session.getUnitRegistry() != null
                ? session.getUnitRegistry().getUnitsMap().get(heroObjGuid)
                : null;
        if (hero != null) {
            GameObjectCamp camp = hero.getCamp();
            if (camp != null && camp != GameObjectCamp.ALL_PEACE) {
                // 对齐 C++：复用 getSightByCamp 获取/创建阵营视野
                CssSight sight = getSightByCamp(camp, true, false);
                if (sight != null) {
                    return sight;
                }
            }
        }
    }
    return cssSightMgr.getDefaultSight();
}
```

#### 3.3.2 `registerOrUpdateRangeModelInternal` 方法

**C++ 对应逻辑**：
```cpp
// C++ 中 AddSightLight 的对应逻辑
void CSSBattle::AddSightLight(ISSightLight* pLight, ISSightObject* pAsSightObj, EGameObjectCamp eCamp) {
    CSSight* pSight = GetSightByCamp(eCamp, true);  // 自动创建阵营视野
    if (pSight == NULL) {
        return;
    }
    pSight->AddSightLight(pLight, pAsSightObj);
}
```

**Java 实现**：
```java
// SightSystem.java:1529 (重构后)
if (resolvedCampGroup > 0) {
    // 对齐 C++ AddSightLight：复用 getSightByCamp 获取/创建阵营视野
    GameObjectCamp campForSight = GameObjectCamp.fromCode(resolvedCampGroup);
    CssSight sight = getSightByCamp(campForSight, true, false);
    if (sight != null) {
        ISSightLight light = sightRegistryCenter.getLight(rangeObjGuid);
        if (light != null) {
            sight.addSightLight(light);
        }
    }
}
```

### 3.4 待迁移的调用点计划

| 待迁移调用点 | 优先级 | 计划迁移时间 | 备注 |
|-------------|--------|--------------|------|
| `AddISSUserToSight` | 中 | 后续变更 | 需要在玩家进入战场时调用 `getSightByCamp` |
| `RemoveISSUserToSight` | 中 | 后续变更 | 需要在玩家离开战场时调用 `getSightByCamp` |
| `RemoveSightLight` | 低 | 后续变更 | 需要在游戏单位离开战场时调用 `getSightByCamp` |

---

## 4. 测试验证

### 4.1 单元测试覆盖情况

**测试文件**：`scene-server/src/test/java/.../sight/SightSystemTest.java`

| 测试方法 | 测试场景 | 状态 |
|---------|---------|------|
| `testGetSightByCamp_WhenSightExists_shouldReturnExistingSight` | 当阵营视野存在时，返回该视野 | ✅ 通过 |
| `testGetSightByCamp_WhenSightNotExistsAndAutoBuildTrue_shouldCreateNewSight` | 当阵营视野不存在且 `ifAutoBuild=true` 时，自动创建 | ✅ 通过 |
| `testGetSightByCamp_WhenSightNotExistsAndAutoBuildFalse_shouldReturnNull` | 当阵营视野不存在且 `ifAutoBuild=false` 时，返回 `null` | ✅ 通过 |
| `testGetSightByCamp_WhenOBSightTrue_shouldSetOBType` | 当 `ifOBSight=true` 时，设置视野类型为 `OB` | ✅ 通过 |
| `testGetSightByCamp_WhenCampIsAllEnemy_shouldNotAutoBuild` | 当阵营为 `ALL_ENEMY` 时，不自动创建 | ✅ 通过 |
| `testGetSightByCamp_WhenCampIsNull_shouldReturnNull` | 当阵营为 `null` 时，返回 `null` | ✅ 通过 |
| `testGetSightByCamp_WhenSightExistsAndOBSightFalse_shouldNotChangeType` | 当视野存在且 `ifOBSight=false` 时，不改变类型 | ✅ 通过 |

**测试结果**：7 个测试全部通过（2026-05-15 验证）

### 4.2 集成测试覆盖情况

| 测试场景 | 测试方法 | 状态 |
|---------|---------|------|
| `getSightForWatcher` 调用 `getSightByCamp` | 现有集成测试 | ✅ 通过 |
| `registerOrUpdateRangeModelInternal` 调用 `getSightByCamp` | 现有集成测试 | ✅ 通过 |

---

## 5. 迁移提示

### 5.1 Java 实现与 C++ 的差异点

1. **自动创建逻辑**：
   - C++ 中通过 `CSSightMgr::CreateSight()` 创建新实例（由 Manager 管理生命周期）
   - Java 中直接 `new CssSight()` 创建（由 `campToSight` Map 持有引用）

2. **键值类型**：
   - C++ 中使用 `EGameObjectCamp` 枚举作为 `map` 的键
   - Java 中使用 `Integer`（`GameObjectCamp.getCode()` 的返回值）作为 `Map` 的键
   - **理由**：Java 的 `EnumMap` 性能不如 `HashMap`，且 C++ 的 `map<EGameObjectCamp, ...>` 实际比较的是枚举的整数值

3. **空值处理**：
   - C++ 返回 `NULL` 指针
   - Java 返回 `null` 引用
   - **注意**：Java 调用点需要添加 `null` 检查（C++ 调用点也有 `if (pSight == NULL)` 检查）

### 5.2 潜在的风险和注意事项

1. **线程安全**：
   - C++ 中 `CSSBattle` 在单线程（战斗线程）中运行，不需要考虑线程安全
   - Java 中 `SightSystem` 也在单线程（BattleSession 的 executor）中运行，但需要确保不从外部线程直接调用 `getSightByCamp`
   - **建议**：在方法上添加 `@ThreadSafe(require = ThreadConstraint.BATTLE_THREAD)` 注解（如果项目支持）

2. **内存泄漏**：
   - C++ 中 `CSSight` 的生命周期由 `CSSightMgr` 管理，调用 `RemoveSightByCamp` 时会删除
   - Java 中需要确保在战斗结束时清理 `campToSight` Map（已在 `SightSystem.destroy()` 中处理）

3. **枚举值对齐**：
   - 必须确保 `GameObjectCamp` 的 code 值与 C++ `EGameObjectCamp` 完全一致
   - 已在 `GameObjectCamp.java` 中修复（见 `tasks.md` 1.2 节）

### 5.3 后续优化方向

1. **添加 `removeSightByCamp` 方法**：
   - 对齐 C++ `CSSBattle::RemoveSightByCamp`
   - 在玩家离开战场时清理不需要的阵营视野

2. **预创建阵营视野**：
   - 在战斗初始化时预创建所有阵营的 `CssSight`
   - 减少运行时的 `computeIfAbsent` 开销

3. **添加性能监控**：
   - 监控 `getSightByCamp` 的调用频率和耗时
   - 如果频繁调用，考虑添加缓存

---

## 6. 参考资料

- **C++ 源码**：
  - `SceneServer/SSBattleMgr/SSBattle.h` (第 398 行)
  - `SceneServer/SSBattleMgr/SSBattle.cpp` (第 934-961 行)
- **Java 源码**：
  - `scene-server/src/main/java/.../battle/system/SightSystem.java` (第 1759-1786 行)
  - `scene-server/src/main/java/.../battle/model/GameObjectCamp.java`
- **测试源码**：
  - `scene-server/src/test/java/.../sight/SightSystemTest.java`
- **相关文档**：
  - `details/09-视野系统-CssSight独立类设计说明.md` (第 9 章)
  - `details/07-视野系统-CSSight与CSSightMgr设计和算法详解.md`

## 规格说明：`addSightLight` / `removeSightLight` 调用链移植

> 对应 change：`add-sight-light-call`
> 日期：2026-06-03
> 目的：定义 `addSightLight` / `removeSightLight` 的功能规格

---

## 1. 功能概述

将 C++ `CSSBattle::AddSightLight` / `RemoveSightLight` 调用链移植到 Java，建立统一的视野光源注册/注销入口。

---

## 2. 功能规格

### 2.1 `SightSystem.addSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)`

**功能：** 将视野光源注册到指定阵营的 sight。

**输入参数：**

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `light` | `ISSightLight` | 是 | 视野光源（提供视野半径和位置） |
| `asSightObj` | `ISSightObject` | 是 | 作为视野对象注册的实体 |
| `camp` | `GameObjectCamp` | 是 | 阵营枚举，决定注册到哪个阵营 sight |

**处理逻辑：**
1. 校验参数：`light == null` 或 `camp == null` → 直接返回
2. 调用 `getSightByCamp(camp, true)` 获取（或创建）该阵营的 `CssSight`
3. 如果获取失败（返回 null），直接返回
4. 调用 `CssSightMgr.addSightLight(sight, light)` 将光源添加到该 sight

**输出：** 无（void）

**异常：** 不抛出异常，参数错误时直接返回。

---

### 2.2 `SightSystem.removeSightLight(ISSightLight light, ISSightObject asSightObj, GameObjectCamp camp)`

**功能：** 从指定阵营的 sight 移除视野光源。

**输入参数：**

| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `light` | `ISSightLight` | 是 | 视野光源 |
| `asSightObj` | `ISSightObject` | 是 | 作为视野对象注册的实体 |
| `camp` | `GameObjectCamp` | 是 | 阵营枚举 |

**处理逻辑：**
1. 校验参数：`light == null` 或 `camp == null` → 直接返回
2. 调用 `getSightByCamp(camp, false)` 获取已存在的阵营 `CssSight`（不创建）
3. 如果获取失败（返回 null），直接返回
4. 调用 `CssSightMgr.removeSightLight(sight, light)` 从该 sight 移除光源

**输出：** 无（void）

**异常：** 不抛出异常，参数错误时直接返回。

---

### 2.3 单位进入战场调用点

**触发时机：** 单位进入战场时（`enterBattle`）

**判断条件：** `gameUnit.getLightDistance() > 0`

**处理逻辑：**
1. 获取单位的 `ISSightLight` 实现
2. 获取单位的 `ISSightObject` 实现
3. 调用 `addSightLight(light, asSightObj, gameUnit.getCamp())`

**对齐 C++：** `SSBattle_Scene.cpp` 第 64-68 行

---

### 2.4 单位离开战场调用点

**触发时机：** 单位离开战场时（`leaveBattle`）

**判断条件：** `gameUnit.getLightDistance() > 0`

**处理逻辑：**
1. 获取单位的 `ISSightLight` 实现
2. 获取单位的 `ISSightObject` 实现
3. 调用 `removeSightLight(light, asSightObj, gameUnit.getCamp())`

**对齐 C++：** `SSBattle_Scene.cpp` 第 92-96 行

---

### 2.5 范围技能效果开始调用点

**触发时机：** 范围技能效果开始时（`CSSkillEffect_Range::Begin`）

**判断条件：** `m_RangEffectCfg->bIfHasEffect == true`

**处理逻辑：**
1. 获取范围效果的 `ISSightLight` 实现
2. 获取范围效果的 `ISSightObject` 实现
3. 调用 `addSightLight(light, asSightObj, m_Camp)`

**对齐 C++：** `SSSkillEffect_Range.cpp` 第 98-101 行

---

### 2.6 范围技能效果结束调用点

**触发时机：** 范围技能效果结束时（`CSSkillEffect_Range::End`）

**判断条件：** `m_RangEffectCfg->bIfHasEffect == true`

**处理逻辑：**
1. 获取范围效果的 `ISSightLight` 实现
2. 获取范围效果的 `ISSightObject` 实现
3. 调用 `removeSightLight(light, asSightObj, m_Camp)`

**对齐 C++：** `SSSkillEffect_Range.cpp` 第 111-115 行

---

## 3. 数据规格

### 3.1 `ISSightLight` 接口

```java
public interface ISSightLight {
    long getSightGuid();           // 光源 GUID
    double getSightX(SightContext ctx);   // 光源 X 坐标
    double getSightZ(SightContext ctx);   // 光源 Z 坐标（C++ 的 Y）
    double getLightDistance(SightContext ctx);  // 视野半径
    boolean isLightActive(SightContext ctx);   // 光源是否激活
    boolean isInSight(double x, double y, SightContext ctx);  // 判断点是否在视野内
}
```

### 3.2 `ISSightObject` 接口

```java
public interface ISSightObject {
    long getSightGuid();
    double getSightX(SightContext ctx);
    double getSightZ(SightContext ctx);
    boolean isSightVisible(SightContext ctx);
    boolean isInvisibleTo(long watcherGuid, SightContext ctx);
    boolean isSensitive(SightContext ctx);
    void onAppearInSight(long watcherGuid, SightContext ctx);
    void onDisappearInSight(long watcherGuid, SightContext ctx);
}
```

### 3.3 `CssSight` 类

**关键字段：**
- `lightSet: Set<ISSightLight>` — 光源集合（对齐 C++ `m_sightLishtMap`）

**关键方法：**
- `addSightLight(ISSightLight light)` — 添加光源
- `removeSightLight(ISSightLight light)` — 移除光源

---

## 4. 性能要求

| 指标 | 要求 | 说明 |
|------|------|------|
| `addSightLight` 执行时间 | < 1ms | 同步调用，需在游戏帧内完成 |
| `removeSightLight` 执行时间 | < 1ms | 同步调用，需在游戏帧内完成 |
| 内存占用 | 无额外分配 | 复用已有 `CssSight` 实例 |

---

## 5. 测试规格

### 5.1 单元测试

| 测试场景 | 预期结果 |
|---------|---------|
| `addSightLight` 正常注册 | 光源成功添加到阵营 sight 的 `lightSet` |
| `removeSightLight` 正常注销 | 光源成功从阵营 sight 的 `lightSet` 移除 |
| `light == null` | 直接返回，不抛出异常 |
| `camp == null` | 直接返回，不抛出异常 |
| 阵营 sight 不存在（`addSightLight`） | 自动创建新 sight，注册成功 |
| 阵营 sight 不存在（`removeSightLight`） | 直接返回，不抛出异常 |
| 同一光源多次 `addSightLight` | 不会重复添加（`Set` 特性） |
| 未注册的光源调用 `removeSightLight` | 直接返回，不抛出异常 |

### 5.2 集成测试

| 测试场景 | 预期结果 |
|---------|---------|
| 单位进入战场（`getLightDistance() > 0`） | 自动注册光源到阵营 sight |
| 单位离开战场（`getLightDistance() > 0`） | 自动注销光源从阵营 sight |
| 范围效果开始（`bIfHasEffect == true`） | 自动注册光源到阵营 sight |
| 范围效果结束（`bIfHasEffect == true`） | 自动注销光源从阵营 sight |
| 光源注册后，`CssSight.isInSight()` 正确判定 | 对象进入光源半径后出现，离开后消失 |

---

## 6. 验收标准

1. ✅ `SightSystem.addSightLight()` 方法实现完成
2. ✅ `SightSystem.removeSightLight()` 方法实现完成
3. ✅ 单位进入/离开战场调用点实现完成
4. ✅ 范围技能效果开始/结束调用点验证完成
5. ✅ 单元测试全部通过（覆盖率 > 80%）
6. ✅ 集成测试全部通过
7. ✅ 文档更新完成（`07.4.2-视野系统-AddSightObject函数分析与Java实现.md`）
8. ✅ 代码审查通过，无 lint 错误

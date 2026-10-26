# cssight-independent-class Specification

## Purpose

把 `CssSightMgr.Sight` 内部类提取为独立类 `CssSight`，对齐 C++ `CSSight` 独立类的设计，提升可测试性与代码组织；同时约束其公开 API、`isInSight()` 行为与原内部类的移除。

## Requirements


### Requirement: CssSight 作为独立类存在

系统 SHALL 提供 `CssSight` 独立类（新文件 `CssSight.java`），对应 C++ `CSSight` 独立类的设计。

`CssSight` SHALL 包含以下字段：
- `key`（`SightKey` 类型）：Sight 的唯一标识
- `watchers`（`Map<Long, WatcherState>` 类型）：观察者状态映射
- `lightSet`（`Set<ISSightLight>` 类型）：光源集合
- `sightType`（`SightType` 类型）：视野类型（DEFAULT 或 OB）

#### Scenario: CssSight 可以独立实例化

- **WHEN** 调用 `new CssSight(key)`（`key` 为非 null 的 `SightKey`）
- **THEN** 系统 SHALL 返回 `CssSight` 实例，其 `key` 字段等于传入的 `key`，`sightType` 为 `key.getType()`（如 `key` 为 null 则为 `SightType.DEFAULT`）

#### Scenario: CssSight 与 C++ CSSight 对齐

- **WHEN** 查看 `CssSight.java`
- **THEN** 系统 SHALL 提供与 C++ `CSSight` 对齐的独立类（非内部类）

---

### Requirement: CssSight 提供与原有 Sight 内部类相同的公开 API

`CssSight` SHALL 提供以下方法，与原 `CssSightMgr.Sight` 内部类的公开方法保持一致：

- `boolean hasWatcher()`：返回 `!watchers.isEmpty()`
- `void addSightLight(ISSightLight light)`：向 `lightSet` 添加光源
- `void removeSightLight(ISSightLight light)`：从 `lightSet` 移除光源
- `void clear()`：清空 `watchers` 和 `lightSet`
- `boolean isInSight(SightContext ctx, ISSightObject pObject)`：判断对象是否在视野内（对齐 C++ `CSSight::IsInSight`）

#### Scenario: addSightLight 添加光源

- **WHEN** 调用 `cssSight.addSightLight(light)`（`light` 为非 null）
- **THEN** `cssSight.lightSet` SHALL 包含 `light`

#### Scenario: removeSightLight 移除光源

- **WHEN** 调用 `cssSight.removeSightLight(light)`（`light` 在 `lightSet` 中）
- **THEN** `cssSight.lightSet` SHALL 不再包含 `light`

#### Scenario: isInSight 对 OB 类型返回 true

- **WHEN** `cssSight.sightType == SightType.OB`
- **THEN** `cssSight.isInSight(ctx, pObject)` SHALL 返回 `true`

#### Scenario: isInSight 对无观察者返回 false

- **WHEN** `cssSight.hasWatcher()` 返回 `false`
- **THEN** `cssSight.isInSight(ctx, pObject)` SHALL 返回 `false`

#### Scenario: isInSight 遍历光源判定可见性

- **WHEN** `cssSight.sightType == SightType.DEFAULT` 且 `cssSight.hasWatcher()` 返回 `true`
- **THEN** `cssSight.isInSight(ctx, pObject)` SHALL 遍历 `lightSet` 中所有 `ISSightLight`，只要有一个 `light.isInSight(x, y, ctx)` 返回 `true`，则整体返回 `true`

---

### Requirement: CssSightMgr 使用 CssSight 替代原有 Sight 内部类

`CssSightMgr` SHALL 使用 `CssSight` 独立类替代原有的 `Sight` 内部类。

`CssSightMgr.sights` 字段（`Map<SightKey, ?>`）的值类型 SHALL 为 `CssSight`。

#### Scenario: CssSightMgr 构造 CssSight 实例

- **WHEN** 调用 `cssSightMgr.addSightLight(key, light)`（且 `key` 对应的 `CssSight` 不存在）
- **THEN** 系统 SHALL 创建新的 `CssSight(key)` 实例，并放入 `sights` Map

#### Scenario: CssSightMgr 调用 CssSight 方法

- **WHEN** 调用 `cssSightMgr.doSightDiff(...)`（内部需要判定可见性）
- **THEN** 系统 SHALL 调用 `CssSight.isInSight(ctx, pObject)`（而非原内部类 `Sight.isInSight()`）

---

### Requirement: 原 Sight 内部类被移除

`CssSightMgr` SHALL NOT 包含 `private static final class Sight` 定义。

#### Scenario: 编译时无 Sight 内部类

- **WHEN** 查看 `CssSightMgr.java`
- **THEN** 系统 SHALL NOT 包含 `private static final class Sight` 定义

---

### Requirement: CssSight 的 isInSight() 对齐 C++ CSSight::IsInSight()

`CssSight.isInSight(SightContext ctx, ISSightObject pObject)` SHALL 对齐 C++ `CSSight::IsInSight(ISSightObject* pSObject)` 的逻辑：

1. 如果 `!hasWatcher()`，返回 `false`
2. 如果 `sightType == SightType.OB`，返回 `true`
3. 如果 `pObject == null || ctx == null`，返回 `false`
4. 遍历 `lightSet` 中所有 `ISSightLight`：
   - 对每个 `light`，调用 `light.isInSight(x, y, ctx)`（`x`/`y` 为 `pObject` 的坐标）
   - 如果任一 `light.isInSight()` 返回 `true`，则整体返回 `true`
5. 所有光源都不在视野内，返回 `false`

#### Scenario: 坐标转换正确（C++ Y → Java Z）

- **WHEN** 调用 `cssSight.isInSight(ctx, pObject)`
- **THEN** 系统 SHALL 使用 `pObject.getSightZ(ctx)` 作为 Y 坐标（对应 C++ `GetSightPosY()`）

#### Scenario: 光源判定逻辑正确

- **WHEN** `lightSet` 包含 `light1`、`light2`，且 `light1.isInSight(x, y, ctx)` 返回 `false`，但 `light2.isInSight(x, y, ctx)` 返回 `true`
- **THEN** `cssSight.isInSight(ctx, pObject)` SHALL 返回 `true`

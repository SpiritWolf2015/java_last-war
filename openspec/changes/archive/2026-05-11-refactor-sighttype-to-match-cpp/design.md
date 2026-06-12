## Context

当前 Java 视野系统中，`SightType` 枚举混淆了两个在 C++ 中完全独立的概念：

1. **视野机制**（`ESightType_Normal` / `ESightType_OB`）：决定"怎么判定可见性"
   - `Normal`：使用 `lightSet` 中的光源进行圆形判定
   - `OB`：观察者/上帝视角，全图可见（`CssSightMgr.java:193` 实现此分支）

2. **视野分组**（`CAMP` / `SPECIAL`）：决定"对象属于哪个 `CSSight` 实例"
   - C++ 通过 `SSightObjectInfo.sightArray[3]` 让一个对象同时处于最多 3 个 `CSSight` 实例中
   - Java 错误地将分组值塞进了 `SightType` 枚举

当前 `SightType.CAMP` 和 `SightType.SPECIAL` 从未参与视野判定逻辑（只有 `OB` 被检查），但出现在 `SightKey` 的构造中作为"分组标识"。这导致：
- 类型系统无法区分"机制类型"和"分组类型"
- 未来在 `isInSight()` 中增加 `CAMP`/`SPECIAL` 分支时会与 C++ 行为不一致

## Goals / Non-Goals

**Goals:**

- 将 `SightType` 精简为与 C++ `ESightType` 对齐的 2 个值（`DEFAULT`、`OB`）
- 新建 `SightGroup` 枚举容纳分组概念（`DEFAULT`、`CAMP`、`SPECIAL`）
- 修改 `SightKey` 使用 `SightGroup` 作为分组字段
- 更新所有引用点，保证编译通过

**Non-Goals:**

- 不改变视野判定逻辑的行为（`isInSight()` 中的 `OB` 分支保持不变）
- 不修改 C++ 代码
- 不增加新的视野机制（如 `CAMP` 类型的特殊判定）

## Decisions

### Decision 1: 新建 `SightGroup` 枚举而非复用 `SightType`

**选择**：新建独立枚举 `SightGroup`

**理由**：
- `SightType` 对应 C++ `ESightType`，应保持 1:1 映射
- `SightGroup` 描述"对象属于哪个 Sight 实例"，与"视野判定机制"完全正交
- 未来若 C++ 增加新的 `ESightType` 值（如 `ESightType_Camp`），只需修改 `SightType`，不影响分组逻辑

**替代方案**：
- 复用 `SightType` 并添加 Java-only 值 → 拒绝，因为会导致与 C++ 不对齐
- 用 `int group` 字段完全替代枚举 → 拒绝，因为失去类型安全

### Decision 2: `SightKey` 字段从 `SightType type` 改为 `SightGroup groupType`

**选择**：`SightKey` 中新增 `groupType` 字段（`SightGroup` 类型），移除 `type` 字段

**理由**：
- `SightKey` 的作用是"标识一个 Sight 实例"，应包含分组信息
- 原 `type` 字段名易混淆（让人误以为是"机制类型"），改为 `groupType` 更清晰

**迁移策略**：
- 所有 `new SightKey(SightType.CAMP, campId)` → `new SightKey(SightGroup.CAMP, campId)`
- 所有 `new SightKey(SightType.SPECIAL, stageId)` → `new SightKey(SightGroup.SPECIAL, stageId)`
- 所有 `new SightKey(SightType.DEFAULT, 0)` → `new SightKey(SightGroup.DEFAULT, 0)`

### Decision 3: `VirtualSightObject` / `RangeSightObject` 的 `getSightType()` 返回类型变更

**选择**：方法名改为 `getSightGroup()`，返回类型从 `SightType` 改为 `SightGroup`

**理由**：
- 这些对象返回的 `CAMP`/`SPECIAL` 是分组信息，不是机制类型
- 方法名 `getSightType()` 易混淆，改为 `getSightGroup()` 更准确

## Risks / Trade-offs

**[编译错误]** → 所有 `SightKey` 构造点和 `getType()` 调用点都需要更新，遗漏会导致编译错误
- **缓解**：Java 编译器会捕获所有类型不匹配错误，批量替换后编译一次即可发现所有问题

**[混淆]** → 同时存在 `SightType` 和 `SightGroup`，开发者可能用错
- **缓解**：在 JavaDoc 中明确说明两者的区别；`SightType` 的 JavaDoc 注明"对齐 C++ ESightType"；`SightGroup` 的 JavaDoc 注明"描述视野分组，对应 C++ 多个 CSSight 实例"

**[额外类型]** → 新增 `SightGroup` 枚举增加代码量
- **权衡**：类型安全的收益大于代码量增加的成本

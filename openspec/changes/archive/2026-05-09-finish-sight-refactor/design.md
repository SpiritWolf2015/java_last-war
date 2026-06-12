## Context

视野模块接口化重构已完成第四到第六阶段首轮收口：
- `ISSightLight`/`ISSightObject` 契约已建立
- `SightNotifyService` 已抽取
- 新对象类（`GameUnitSightAdapter`、`RangeSightObject`、`LinkSightObject`、`VirtualSightObject`、`BuffSightObject`、`PassiveSightObject`）已实现并接入 registry

**当前问题**：`SightSystem.java` 中仍保留 `RangeSightModel`、`LinkSightModel`、`VirtualSightModel` 三个内部类作为运行时数据容器。这导致：
1. 新旧两套数据模型并存
2. `SightSystem` 仍然过厚
3. 接口化重构目标未完全达成

**约束**：
- 不修改 `CssSightMgr` 的 AOI diff 算法骨架
- 不重构 `SightNotifyService` 的协议发送逻辑
- 必须保证所有现有测试继续通过

## Goals / Non-Goals

**Goals:**

1. 删除 `SightSystem` 中的 `RangeSightModel`、`LinkSightModel`、`VirtualSightModel` 内部类
2. 将旧 Model 类中的运行时数据字段迁移到对应的新 Object 类中
3. 修改 `SightSystem` 中所有引用旧 Model 类的代码，改为使用新 Object 类
4. 补充更多 sight 类型的测试覆盖（Trap、Private Effect、Level Object 等）
5. 细化运行态边界的验收条件

**Non-Goals:**

- 不修改 `CssSightMgr` 的 AOI diff 算法
- 不重构 `SightNotifyService` 的协议发送逻辑
- 不新增 sight 类型（只完善现有类型的测试）
- 不修改 `ISSightLight`/`ISSightObject` 接口定义

## Decisions

### 决策 1：数据迁移策略 —— 字段提升（Field Promotion）

**决策**：将 `RangeSightModel`/`LinkSightModel`/`VirtualSightModel` 中的字段直接迁移到对应的 `RangeSightObject`/`LinkSightObject`/`VirtualSightObject` 中。

**理由**：
- 新 Object 类已经实现了 `ISSightObject`/`ISSightLight` 接口
- 旧 Model 类只是纯数据容器，没有业务逻辑
- 字段提升是最直接的迁移方式，不需要额外的映射层

**替代方案**：
- *创建适配器*：在旧 Model 类和新 Object 类之间创建适配器。❌ 拒绝——这会增加而非减少复杂度。
- *保留 Model 类作为 DTO*：让新 Object 类持有 Model 实例。❌ 拒绝——这会导致新旧并存，违背清退目标。

**迁移步骤**：
1. 识别 `RangeSightModel` 中的所有字段
2. 将这些字段移动到 `RangeSightObject` 中
3. 修改 `SightSystem` 中对这些字段的访问，改为通过 `RangeSightObject` 实例访问
4. 对 `LinkSightModel` 和 `VirtualSightModel` 重复相同步骤

### 决策 2：注册表查询策略 —— 优先从 Registry 获取

**决策**：修改 `SightSystem` 中的代码时，优先从 `SightObjectRegistry` 获取对象实例，而不是维护单独的 Model Map。

**理由**：
- Registry 已经是新架构中的标准对象注册中心
- 减少 `SightSystem` 中维护的 Map 数量
- 符合接口化重构的设计目标

**具体做法**：
- 删除 `SightSystem` 中的 `rangeSightModels`、`linkSightModels`、`virtualSightModels` Map
- 改为从 `SightObjectRegistry` 获取对应的 Object 实例
- 利用 `DefaultSightRegistryCenter` 的 `snapshotObjectGuids()` 等方法遍历对象

### 决策 3：测试策略 —— 先回归后扩展

**决策**：先确保所有现有测试通过，再添加新的测试覆盖。

**理由**：
- 清退旧 Model 类属于结构性重构，不应改变外部行为
- 现有测试已经覆盖了主要场景
- 新测试应该聚焦于之前未覆盖的 sight 类型和边界条件

**测试计划**：
1. 运行现有视野相关测试，建立基线
2. 执行重构，确保测试继续通过
3. 添加新的测试用例：
   - Trap 类型的可见性规则
   - Private Effect 的 owner-only 可见性
   - Level Object 的 SPECIAL sightKey 分组可见性
   - 单位死亡/离线时的视野清理顺序
   - 多 sight 容器的边界条件（已部分覆盖，需补充）

## Risks / Trade-offs

### Risk 1：引用遗漏 → 增量删除 + 编译器检查

**风险**：删除旧 Model 类时，可能遗漏 `SightSystem` 中的某些引用点。

**缓解措施**：
- 采用增量删除策略：先删除一个 Model 类，编译检查，再删下一个
- 利用 Java 编译器的类型检查：删除 Model 类后，所有引用点都会变成编译错误
- 使用 IDE 的 "Find Usages" 功能确保所有引用点都已修改

### Risk 2：运行时行为改变 → 充分测试 + 灰度发布

**风险**：数据迁移过程中，可能无意中改变了运行时行为。

**缓解措施**：
- 在修改前后分别运行测试，对比结果
- 重点关注状态管理相关字段（如 `isActive`、`isVisible` 等）
- 如果可能，添加日志记录数据迁移前后的状态

### Risk 3：代码变更范围大 → 分步提交 + Code Review

**风险**：`SightSystem` 是核心类，修改范围广，容易引入 bug。

**缓解措施**：
- 将修改分成多个小提交，每个提交只处理一个 Model 类
- 每个提交都包含完整的测试回归
- Code Review 时重点关注状态管理和协议发送逻辑

## Open Questions

1. **`RangeSightModel` 中的某些字段是否有特殊用途？** 需要详细检查每个字段的语义，确保迁移不遗漏。

2. **是否需要保留 Model 类作为临时兼容层？** 如果要最大化安全性，可以先将 Model 类标记为 `@Deprecated`，在下一次发布时再删除。

3. **测试覆盖是否足够？** 可能需要添加更多边界条件的测试，如并发访问、异常路径等。

## Migration Plan

### 步骤 1：准备工作
- [ ] 运行所有现有测试，记录基线
- [ ] 详细分析 `RangeSightModel`/`LinkSightModel`/`VirtualSightModel` 的所有字段和使用场景

### 步骤 2：迁移 `RangeSightModel` → `RangeSightObject`
- [ ] 将 `RangeSightModel` 中的字段移动到 `RangeSightObject`
- [ ] 修改 `SightSystem` 中对 `RangeSightModel` 的引用
- [ ] 删除 `RangeSightModel` 类
- [ ] 运行测试，确保通过

### 步骤 3：迁移 `LinkSightModel` → `LinkSightObject`
- [ ] 将 `LinkSightModel` 中的字段移动到 `LinkSightObject`
- [ ] 修改 `SightSystem` 中对 `LinkSightModel` 的引用
- [ ] 删除 `LinkSightModel` 类
- [ ] 运行测试，确保通过

### 步骤 4：迁移 `VirtualSightModel` → `VirtualSightObject`
- [ ] 将 `VirtualSightModel` 中的字段移动到 `VirtualSightObject`
- [ ] 修改 `SightSystem` 中对 `VirtualSightModel` 的引用
- [ ] 删除 `VirtualSightModel` 类
- [ ] 运行测试，确保通过

### 步骤 5：清理 `SightSystem`
- [ ] 删除 `SightSystem` 中维护的旧 Model Map
- [ ] 简化 `SightSystem` 的注册/注销方法
- [ ] 运行测试，确保通过

### 步骤 6：补充测试
- [ ] 添加 Trap 类型的可见性测试
- [ ] 添加 Private Effect 的 owner-only 可见性测试
- [ ] 添加 Level Object 的 SPECIAL sightKey 测试
- [ ] 添加运行态边界测试

### Rollback Plan
- 每个步骤都是一个独立的提交
- 如果某个步骤引入问题，可以回退到前一个提交
- 保留旧 Model 类的备份分支，以便在紧急情况下快速恢复

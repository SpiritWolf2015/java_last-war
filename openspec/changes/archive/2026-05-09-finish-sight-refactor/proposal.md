## Why

视野模块接口化重构已完成第四到第六阶段首轮收口（2026-04-29 ~ 2026-05-07），`ISSightLight`/`ISSightObject` 契约已建立，`SightNotifyService` 已抽取，各类 sight 对象（`GameUnitSightAdapter`、`RangeSightObject`、`LinkSightObject`、`VirtualSightObject`、`BuffSightObject`、`PassiveSightObject`）已实现。但根据 `08-Java迁移代码对照表.md` 第 467 行和重构方案文档第 698 行，**旧数据容器尚未清退**：`RangeSightModel`/`LinkSightModel`/`VirtualSightModel` 仍留在 `SightSystem` 内部作为运行时数据容器。这导致：

1. **结构混乱**：新旧两套数据模型并存，增加维护成本
2. **迁移不完整**：接口化重构的目标之一是"消灭 `SightSystem` 私有内部类"，尚未完全达成
3. **测试覆盖不足**：更多 sight 类型扩面和更细运行态边界尚未完整验收

现在需要完成清退工作，使视野模块真正达到"接口化重构完整收口"状态。

## What Changes

- **删除** `SightSystem` 中的 `RangeSightModel`、`LinkSightModel`、`VirtualSightModel` 内部类
- **迁移** 所有运行时数据字段到对应的新对象类（`RangeSightObject`、`LinkSightObject`、`VirtualSightObject`）
- **适配** `SightSystem` 中所有引用旧 Model 类的代码，改为使用新 Object 类
- **补充** 更多 sight 类型的测试覆盖（如 Trap、Private Effect、Level Object 等）
- **细化** 运行态边界的验收条件（如单位死亡/离线时的视野清理顺序）

### 非目标（Non-Goals）

- 不修改 `CssSightMgr` 的 AOI diff 算法骨架
- 不重构 `SightNotifyService` 的协议发送逻辑
- 不新增新的 sight 类型（只完善现有类型的测试）

## Capabilities

### New Capabilities

- `sight-module-cleanup`: 清理视野模块中的旧数据容器，完成接口化重构的最后收口

### Modified Capabilities

（无——此变更主要是代码清理，不涉及 spec 级行为变更）

## Impact

- **代码影响**：
  - `SightSystem.java`：删除内部类，修改引用点
  - `RangeSightObject.java`、`LinkSightObject.java`、`VirtualSightObject.java`：可能新增字段/方法
  - 测试文件：新增/修改测试用例

- **依赖影响**：
  - 无外部依赖变更

- **风险**：
  - 删除旧 Model 类时可能遗漏引用点
  - 数据迁移时可能改变运行时行为

- **验收标准**：
  - 所有现有测试继续通过
  - 新增测试覆盖 Trap/Private Effect/Level Object 等 sight 类型
  - `SightSystem` 中不再有 `RangeSightModel`/`LinkSightModel`/`VirtualSightModel` 的引用

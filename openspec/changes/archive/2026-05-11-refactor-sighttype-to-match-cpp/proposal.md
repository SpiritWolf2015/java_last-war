## Why

Java `SightType` 枚举混淆了两个在 C++ 中完全独立的概念：
1. **视野机制**（`ESightType_Normal` / `ESightType_OB`）：决定"怎么判定可见性"
2. **视野分组**（`CAMP` / `SPECIAL`）：决定"对象属于哪个 `CSSight` 实例"

C++ 中"分组"是通过**多个 `CSSight` 实例**实现的（`SSightObjectInfo.sightArray[3]`），而 Java 错误地将分组值塞进了 `SightType` 枚举。`CssSightMgr.java` 第 193 行只在 `sightType == OB` 时分支，`CAMP`/`SPECIAL` 从未参与视野判定逻辑，导致 Java 视野处理与 C++ 不一致。

## What Changes

- **重构** `SightType.java`：保留 2 个值（`DEFAULT`、`OB`），与 C++ `ESightType` 对齐
- **新增** `SightGroup.java` 枚举：容纳分组概念（`DEFAULT`、`CAMP`、`SPECIAL`）
- **修改** `SightKey.java`：将 `type` 字段从 `SightType` 改为 `SightGroup`
- **修改** `SightSystem.java`：所有 `SightKey` 构造点从 `SightType.CAMP`/`SightType.SPECIAL` 改为 `SightGroup.CAMP`/`SightGroup.SPECIAL`
- **修改** `VirtualSightObject.java`、`RangeSightObject.java`：`getType()` 返回值从 `SightType` 改为 `SightGroup`
- **更新** 相关文档：`07-C++视野与广播系统.md`、`08-Java迁移代码对照表.md`

## Capabilities

### New Capabilities

- `sighttype-refactor`: 重构 `SightType` 枚举，将视野机制（DEFAULT/OB）与视野分组（DEFAULT/CAMP/SPECIAL）拆分为独立类型，使 Java 视野系统与 C++ `ESightType` + 多 `CSSight` 实例设计对齐

### Modified Capabilities

（无已有 spec 需要修改）

## Impact

- **代码**：`SightType.java`（精简为 2 个值）、`SightGroup.java`（新增枚举）、`SightKey.java`（改字段类型）、`SightSystem.java`（约 10 处构造点）、`VirtualSightObject.java`、`RangeSightObject.java`、`GameUnitSightAdapter.java`、`CssSightMgr.java`（如有引用）
- **文档**：`07-C++视野与广播系统.md`、`08-Java迁移代码对照表.md`
- **依赖**：无新增外部依赖；`SightKey` 是值对象，改动影响编译时类型检查，无运行时行为变化

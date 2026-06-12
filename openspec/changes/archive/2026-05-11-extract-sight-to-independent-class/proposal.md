## Why

Java 侧 `CssSightMgr.Sight` 是 `CssSightMgr` 的**私有内部类**，而 C++ 侧 `CSSight` 是**独立类**（有独立的 `SSight.h`/`SSight.cpp` 文件）。这导致：

1. **架构不对齐**：Java 内部类暗示"`Sight` 强依赖 `CssSightMgr`"，但 C++ 中两者是松耦合的独立类
2. **可测试性差**：无法直接实例化 `Sight` 进行单元测试，必须先构造 `CssSightMgr`
3. **文件组织混乱**：`CssSightMgr.java` 当前约 2000+ 行，`Sight` 内部类（约 80 行）混在其中，降低可读性
4. **复用受限**：如果未来有其他 Manager 需要使用 `Sight` 逻辑，内部类无法被外部访问

注意：`Sight` 当前已是 `private static final class`，不依赖外部类实例，提取为独立类的成本很小。

## What Changes

- **提取** `CssSightMgr.Sight` 为独立类 `CssSight`（新文件 `CssSight.java`）
- **修改** `CssSightMgr`：将 `Map<SightKey, Sight>` 的值类型从内部类 `Sight` 改为独立类 `CssSight`（实际无需修改，因为 `Sight` 是 `private` 的，提取后 `CssSightMgr` 会引用新的 `CssSight`）
- **修改** `CssSight` 的构造方法：接受 `SightKey` 参数（与原内部类一致）
- **保留** `SightType`、`SightGroup`、`SightKey` 等依赖类型的引用（这些将在 `refactor-sighttype-to-match-cpp` change 中处理，本 change 假设它们已正确）

## Capabilities

### New Capabilities

- `cssight-independent-class`: 将 `CssSightMgr.Sight` 提取为独立类 `CssSight`，对齐 C++ `CSSight` 的独立类设计，提升可测试性和代码组织

### Modified Capabilities

（无已有 spec 需要修改）

## Impact

- **代码**：`CssSightMgr.java`（移除 `Sight` 内部类，新增 `CssSight` 引用）、新增 `CssSight.java` 文件
- **测试**：`CssSightMgrExtraLightTest`、`CssSightMgrDoSightDiffIntegrationTest`（可能需要调整导入）
- **依赖**：`SightType`、`SightGroup`、`ISSightLight`、`ISSightObject`、`SightContext`（均为接口/枚举，无循环依赖）

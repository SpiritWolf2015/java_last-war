## Context

当前 Java 视野系统中，`Sight` 是 `CssSightMgr` 的**私有静态内部类**（`private static final class Sight`）。

C++ 侧 `CSSight` 是独立类，有独立的 `SSight.h`/`SSight.cpp` 文件，`CSSightMgr` 通过 `vector<CSSight*>` 管理多个 `CSSight` 实例，两者是松耦合的。

`Sight` 当前是 `static` 内部类，不依赖外部类实例，提取为独立类的成本很小，但能带来架构对齐、可测试性提升、代码组织优化等收益。

## Goals / Non-Goals

**Goals:**

- 将 `CssSightMgr.Sight` 提取为独立类 `CssSight`（新文件 `CssSight.java`）
- 对齐 C++ `CSSight` 的独立类设计
- 保持 `CssSight` 的公开 API（`addSightLight()`、`removeSightLight()`、`hasWatcher()`、`isInSight()`）不变
- 更新 `CssSightMgr` 中对 `Sight` 内部类的引用，改为引用 `CssSight`

**Non-Goals:**

- 不改变 `CssSight` 的内部逻辑（`isInSight()` 判定逻辑保持不变）
- 不修改 `SightType`/`SightGroup` 枚举（这些在 `refactor-sighttype-to-match-cpp` change 中处理）
- 不修改 `CssSightMgr` 的公开 API（`addSightLight()`、`removeSightLight()` 等方法签名不变）

## Decisions

### Decision 1: 新类名定为 `CssSight` 而非 `Sight`

**选择**：`CssSight`

**理由**：
- 与 C++ `CSSight` 类名对齐（保留 `CS` 前缀）
- 避免与 Java 已有 `Sight` 相关概念混淆
- 包内唯一性：`com.gzc.just.play.last.war.sceneserver.sight.cssight` 包下尚无 `CssSight` 类

**替代方案**：
- `Sight` → 拒绝，因为太泛，且可能与 `ISSightLight`/`ISSightObject` 命名风格不一致
- `CssSightImpl` → 拒绝，因为不是接口实现，是直接对应 C++ `CSSight`

### Decision 2: `CssSight` 放在同一包下

**选择**：`com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight`

**理由**：
- 与 `CssSightMgr` 同包，可以访问包私有（package-private）成员（如果需要）
- C++ 中 `CSSight` 和 `CSSightMgr` 也在同一 `SceneServer` namespace 下
- 不需要新增包结构

### Decision 3: 保持 `CssSight` 的字段可见性为 package-private 或 private

**选择**：`CssSight` 的字段（`key`、`watchers`、`lightSet`、`sightType`）保持 `private`，提供包私有或公开 getter（如需要）。

**理由**：
- `CssSightMgr` 是 `CssSight` 的唯一使用者，两者在同一包内
- 可以适度使用 package-private 可见性简化代码（如 `CssSightMgr` 直接访问 `CssSight.lightSet`）
- 但更推荐保持 `private` + getter，以便未来变化

**替代方案**：
- 将 `CssSight` 的字段设为 `public` → 拒绝，因为破坏封装

### Decision 4: 提取后 `CssSightMgr.sights` Map 值类型自动变更

**选择**：`CssSightMgr.sights` 字段声明从 `Map<SightKey, Sight>` 变为 `Map<SightKey, CssSight>`，但这是**编译时自动推断**的，不需要显式修改字段声明（Java 泛型会在编译时捕获类型不匹配）。

**实际步骤**：
1. 删除 `CssSightMgr` 中的 `private static final class Sight` 定义
2. 新增 `CssSight.java` 文件
3. 编译时，所有 `new Sight(key)` 会编译错误 → 改为 `new CssSight(key)`
4. 所有 `Sight::method()` 调用 → 改为 `CssSight::method()`

## Risks / Trade-offs

**[编译错误]** → 删除内部类后，所有对 `Sight` 的引用都会编译错误
- **缓解**：Java 编译器会精确报出所有引用点，批量替换即可

**[测试中断]** → 现有测试可能直接引用 `Sight` 内部类（如通过反射）
- **缓解**：检查测试代码，如有直接引用，改为引用 `CssSight`；实际上 `Sight` 是 `private` 的，测试代码无法直接引用

**[包组织]** → 新增 `CssSight.java` 文件，包内需组织好
- **缓解**：放在 `cssight` 包下，与 `CssSightMgr.java` 并列，清晰明了

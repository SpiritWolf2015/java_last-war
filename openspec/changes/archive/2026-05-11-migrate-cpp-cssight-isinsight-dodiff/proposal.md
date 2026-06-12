## Why

当前 `ISSightLight.isInSight(double x, double y, SightContext ctx)` default 方法已恢复并实现圆形判定逻辑，但 `CssSightMgr.doSightDiff()` 主链仍使用直接坐标计算判定可见性，未调用 `ISSightLight.isInSight()`。这导致 Java 侧视野判定逻辑与 C++ `CSSight::IsInSight()` 不一致——C++ 中 `CSSight` 遍历 `m_sightLishtMap` 中的所有光源，调用 `pLight->IsInSight(pObject->GetSightPosX(), pObject->GetSightPosY())` 判定可见性。

需要将 `ISSightLight.isInSight()` 接入 `CssSightMgr.doSightDiff()` 主链，使 Java 侧视野判定逻辑与 C++ 对齐。

## What Changes

- 修改 `CssSightMgr.Sight` 内部类，使其作为 C++ `CSSight` 的对应类，持有 `lightSet`（光源集合）并提供 `isInSight(SightContext ctx, ISSightObject pObject)` 方法
- 修改 `CssSightMgr` 的 `tick()`/`doSightDiff()` 方法，传入 `SightContext` 参数
- 修改 `CssSightMgr` 的可见性判定逻辑，在 `doSightDiff()` 中调用 `sight.isInSight(ctx, pObject)` 替代直接坐标计算
- 添加 `addSightLight`/`removeSightLight` 公共方法，供外部注册/注销光源
- 确保 `ObjectSource.getLightRange()` 和 `ISSightLight.getLightDistance()` 语义一致

## Capabilities

### New Capabilities
- `cssight-isinsight-integration`: 将 `ISSightLight.isInSight()` 接入 `CssSightMgr.doSightDiff()` 主链，对齐 C++ `CSSight::IsInSight` 的调用逻辑

### Modified Capabilities
- `issightlight-isinsight-migration`: 原有 change 已完成接口契约补齐，本 change 在其基础上完成主链接入

## Impact

- **代码**：`CssSightMgr.java`（主要修改）、`ISSightLight.java`（已修改，无需再改）、`SightContext.java`（可能需要扩展）
- **API**：`CssSightMgr` 的公共方法可能新增 `addSightLight`/`removeSightLight`
- **依赖**：需要 `SightContext` 实例，可能需要在 `SightSystem` 或调用层创建并传入
- **系统**：视野判定逻辑改变，影响所有依赖 `CssSightMgr` 的模块（如 `SightSystem`）
- **测试**：需要编写单元测试验证 `CssSightMgr.Sight.isInSight()` 方法，以及集成测试验证主链接入后的视野判定正确性

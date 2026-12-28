# Proposal

## Why

里程碑 B / M2-5 第六个子批（runtime-owner 逐批收口第二批）：`ExplicitCollectionConfig`
的 `MessageHandlerRegistry` / `MessageDeserializerScanner` 2 条装配期显式集合构造边，
上一子批实测后判定 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS` 有限例外集合。
两者都是「构造期从显式集合生成只读不可变索引」，final 字段与发布后只读语义
SHALL NOT 因改造退化为 setter 注入；运行期集合值按里程碑 design D2 由
`@BindsInstance` 提供，是 M2-3 已验证的 seed 形态。

## What Changes

- 新建 `HandlerRegistryComponent` / `DeserializerRegistryComponent` 两个编译期子图
  （`@Component.Builder` + `@BindsInstance` 绑定 `ExplicitHandlerCollection` /
  `ExplicitDeserializerConfigCollection`，各提供静态 `create(collection)` 便捷入口）。
- `MessageHandlerRegistry` / `MessageDeserializerScanner` 各加一个 `@Inject` 有参构造，
  委托原有 `Collection` 构造器；原构造器与只读索引构建逻辑一字不改，测试与历史调用点不变。
- `ExplicitCollectionConfig` 两个方法改为子图 provision 转发，方法签名、唯一显式装配点
  与每次调用返回独立实例的语义保持不变（子图 unscoped binding）。
- 基线 65 → 63（33 runtime-owner + 30 assembly），有限具名例外集合 13 条不变。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「装配期显式集合入口 SHALL 由 @BindsInstance 子图构造」Requirement。

## Impact

- 代码：5 个 Java 文件（2 新增 + 3 修改）、基线、主 spec 与子 change 产物；
  7 个启动壳的 `collectionConfig.*` 调用链零改动。
- 门禁：第 18 步基线 65 → 63；第 4 步 DI 覆盖率新增 4 个构造点
  （2 个 `@BindsInstance` + 2 个 `@Inject` 构造），契约族 / 作用域与 process 匹配。
- **BREAKING**：新增构造器与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第六个子批，销 2 条（65 → 63）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

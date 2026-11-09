## Why

主 spec `battle-pojo-anemia` req1 正文只写「只保留字段、构造器、状态访问器与基于自身字段的只读值查询」，但契约测试实际按两份按类显式登记的清单（19 项 + 24 项，合计 43 项 / 10 类）放行状态刷新、事件通知、容器增删、值对象原语与对象复制等方法。这些例外在 `2026-11-07-battle-pojo-anemia/design.md` 的 D1 / D13 已逐项论证（`:528-543`、`:741`「登记名单不得放宽、只登记原语」），并由契约测试的两条防腐化断言守卫，但主 spec 从未承认例外，形成「design 已定稿 vs spec 未同步」的口径张力（与 P0-1 同型）。

项目已有「spec 显式例外」先例：`virtual-thread-usage` 的独立例外 requirement、`scene-config-spring-beans` 的正文例外；本轮照此把例外口径补进主 spec，不改任何实现。

## What Changes

- 由 tasks 直接改 `openspec/specs/battle-pojo-anemia/spec.md` req1：正文单行补「按类显式登记、由契约静态断言守卫的原语 SHALL 视为访问器等价形态」例外；追加 1 个 scenario 明确「已登记」与「未登记」的判定边界，避免与既有「简单状态变更也计入业务逻辑」scenario 冲突。
- 新增 capability `battle-pojo-primitive-exceptions`，用 ADDED requirement 固化「例外 SHALL 显式登记且不放宽、登记项 SHALL 确有声明且不冗余」（不编码类名，符合 `config.yaml` 的 specs 规则）。
- 按 `fix-battle-spec-purpose-sections` 先例，零语义变更不建 MODIFIED delta（避免归档覆盖主 spec 丢细节）。

## Impact

- 仅 `openspec/specs/battle-pojo-anemia/spec.md` 一个既有文件的正文与 scenario 追加，以及 openspec change；Java 代码、两份登记清单、契约测试断言零改动。
- 归档后新增主 spec `battle-pojo-primitive-exceptions`。
- 纯 spec 文档对齐、无 C++ 语义变更，不适用 `SceneServerAnalysis` 回写。

# Proposal

## Why

里程碑 B / M2-3 处理 central-server / scene-server 共 80 条 `assembly` 构造边。
实证确认它们不是词法误报，而是「启动壳显式 `new` → `XxxSingletonSeed` → 编译期图
`@Provides` 转发」的 seed 过渡态，与规则 6.1「六类契约实例 SHALL 由编译期 Dagger 图
经 `@Inject` 构造器或 `@Provides` 构造，SHALL NOT 经手写装配器构造」冲突。
`ProcessSingletonModule` 类注释已把「字段改为由图的 `@Inject` 构造直接提供」列为后续目标。

## What Changes

- 给被构造的契约实现类补 `@Inject` 构造器 + `@Singleton`，把 seed 转发 `@Provides`
  与显式工厂方法的手写 `new` 退场，启动壳 / 图入口改从图根组件 provision 取实例。
- 依赖 `JdbcTemplate` / `ConfigPayloadCodec` / 配置值等运行期值的部分由
  `@BindsInstance` seed 字段提供，SHALL NOT 扩 `NAMED_ASSEMBLY_FACTORIES`。
- 基线按子批销项，语义锁、`check_all.py` 第 18 步与主 spec 同步。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「seed 过渡态 SHALL 退场为 `@Inject` 构造」Requirement。

## Impact

- 代码：2 个启动壳、8 个显式工厂 / 图入口、被构造的契约实现类、seed 与 module。
- 门禁：第 18 步只减不增基线由 195 条逐批销项；其余 17 步不变。
- **BREAKING**：构造器、图组件与装配时序变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新、不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 B / M2-3，纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。
- 图装配链论证：80 条 assembly 是「启动壳显式 new → seed → 编译期图转发」过渡态，
  `ProcessSingletonModule` 注释已把「字段改为图的 @Inject 构造直接提供」列为后续目标。
- 三批共销 50 条（195 → 145）：M2-3a `SceneConfigManagerComponent` 12 类；
  M2-3b 4 个 scene 子图 13 类；M2-3c `CentralRuntimeComponent` 25 类。
  形态统一为「@Inject 无参构造 + @Singleton，显式工厂 / 启动壳只做 provision 转发」，
  codec 等运行期值由装配期具名入口 `configureCodec` 注入，SHALL NOT 进图锚点。
- `AIManager` 因契约作用域基线 changed 阻断移出本批（保留基线）；
  `SceneConstructorInjectionTest` 的 S1 断言改为 `countFieldInject`（构造器 @Inject 由图构造）。
- 剩余 central 21 条有参构造边与 scene 8 条有参 / 动态构造边需独立论证
  （`@BindsInstance` 运行期值或 `RUNTIME_OWNER` 具名承载者），留后续子 change。
- 验证：全 18 步 exit=0、全库测试通过、`openspec validate --changes --strict`
  与 `--specs` 通过；第 17 步 mode=full、第 3 步 16 条、第 14 步 refs=155、
  5 个 `.proto` 零改动。
- **BREAKING**：新增构造器、字段与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。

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

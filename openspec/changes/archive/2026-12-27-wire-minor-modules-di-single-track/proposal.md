# Proposal

## Why

里程碑 B / M2-4 处理其余 5 个模块（all-in-one / balance-server / gate-server /
login-server / robot-client）共 29 条 `assembly` 构造边。沿用 M2-3 已验证的
「编译期子图 + `@Inject` 构造 + 显式工厂 provision 转发」形态，销其中 18 条无参构造边；
有参构造边（运行期 `config` / `ttlSeconds` / `serviceDiscovery` / `connectionManager`）
与带字段级 `@Inject` 的 `NacosServiceWatcher` / `RobotClientManager` 留后续子批独立论证。

## What Changes

- 5 个 `XxxRuntimeComponent`（`@Singleton @Component`）按模块提供进程级对象。
- 7 个类补 `@Inject` 无参构造 + `@Singleton`；common 侧已有 `@Inject` 的
  `NacosServiceRegistry` / `ServerConfigXml` / `DeploymentModeFactory` 直接复用。
- 8 个装配文件改为 provision 转发，基线 145 → 127。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：无新增 Requirement，仅存量销项。

## Impact

- **BREAKING**：新增构造器、字段与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 B / M2-4，销 18 条（145 → 127）；验证全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

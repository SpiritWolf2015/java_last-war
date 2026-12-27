# Proposal

## Why

里程碑 B / M2-5 首个子批：7 个 `*Application.java` 手写启动壳里 3 个 common 启动对象
（`ServerStartup` / `DeploymentModeFactory` / `ServerConfigXml`）仍以 `new` 构造，
登记为 `runtime-owner` 存量。三者均为无参构造的进程级对象，复用 M2-3 / M2-4 已验证的
「编译期子图 + `@Inject` 构造 + provision 转发」形态，销 21 条。

## What Changes

- 新建 common 侧 `StartupComponent`（`@Singleton @Component`），3 个 provision 方法。
- `ServerStartup` 补 `@Inject` 无参构造 + `@Singleton`；
  `DeploymentModeFactory` / `ServerConfigXml` 复用既有注解。
- 7 个 Application 改由 `StartupComponent.create()` 取实例；基线 127 → 106。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：无新增 Requirement，仅存量销项。

## Impact

- **BREAKING**：新增构造器与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- M2-5 首个子批，销 21 条（127 → 106）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 里程碑 tasks 1.5 留待 M2-5 剩余 65 条 runtime-owner 与 41 条有参 assembly 收口后勾选。

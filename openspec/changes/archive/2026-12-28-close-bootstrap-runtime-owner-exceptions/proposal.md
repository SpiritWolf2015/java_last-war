# Proposal

## Why

里程碑 B / M2-5 第五个子批（runtime-owner 逐批收口第一批）：7 个 `*Application.java`
仍以 `new XxxRuntimeBootstrap(...)` 构造装配入口，登记为 `runtime-owner` 存量。
它们既不是具名承载者按主键创建的运行期动态实例，也不是框架自身线程模型骨架，
SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS` 有限例外集合；按已验证形态改由
各模块 `XxxRuntimeComponent` 的 provision 方法取得。

## What Changes

- 7 个 Application 改为 `XxxRuntimeComponent.create().xxxRuntimeBootstrap()`，
  `StartupComponent` 仍只负责 `ServerStartup` / `DeploymentModeFactory` / `ServerConfigXml`。
- 7 个 `XxxRuntimeComponent` 各加 1 个 bootstrap provision 方法
  （central / scene 的 component 在 `config` 包，补对应 import）。
- `AllInOneRuntimeBootstrap` 补 `@Singleton` + `@Inject` 无参构造；
  `RobotRuntimeBootstrap` 补同注解并把 Nacos 客户端移到启动期 `configureClients(config)`，
  与 M2-5 第三批的 4 个 bootstrap 同构；其余 5 个 bootstrap 已有 `@Inject` 无参构造。
- 基线 72 → 65（保持 42 - 7 = 35 runtime-owner + 30 assembly）。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「手写启动壳 SHALL 由模块子图 provision 取得装配入口」Requirement。

## Impact

- 代码：16 个 Java 文件（7 Application + 7 component + 2 bootstrap）、基线、主 spec 与子 change 产物。
- 门禁：第 18 步只减不增基线 72 → 65；有限具名例外集合 13 条不变；其余 17 步保持绿。
- **BREAKING**：新增构造器与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第五个子批，销 7 条（72 → 65）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

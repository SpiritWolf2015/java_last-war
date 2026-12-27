# Proposal

## Why

里程碑 B / M2-5 第二个子批：common 侧 6 处 `new ServerConfigXml()` 与
生产零引用的 `DataAccessConfig`（4 个按形态构造的数据/缓存实现）构成 10 条
`runtime-owner` 存量。前者复用 `StartupComponent` 子图，后者与权威的
`DeploymentModeFactory` 功能重复且仅被单测引用，按 A9 死代码清理。

## What Changes

- 6 处局部 `ServerConfigXml` 改由 `StartupComponent.create().serverConfigXml()` 取得。
- 删除 `DataAccessConfig`，同步 `ClusterModeServicesTest` S1 断言与注释。
- 基线 106 → 96。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：无新增 Requirement，仅存量销项。

## Impact

- **BREAKING**：删除生产类属 P1 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 销 10 条（106 → 96）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

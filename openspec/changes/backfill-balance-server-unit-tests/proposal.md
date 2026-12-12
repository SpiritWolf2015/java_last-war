# Proposal

## Why

JaCoCo 0.8.16 实测 balance-server 的 INSTRUCTION 覆盖率仅 **0.273**（709 covered / 1887 missed，达 0.80 还需 1367 指令）。现有 4 个测试类全是 Wiring / Smoke / LayerContract / Executor 语义锁，几乎没有业务路径单测。按类明细，缺口集中在 `ServerManager` 655、`ServerListHandler` 225、`HealthCheckHandler` 208、`ServerStatusHandler` 148、`LoadBalanceHandler` 119、`ServerInfo` 90，以及 manager 包两个小类 `ServerIdAllocator` 11 / `ServiceRefreshListener` 7。这些类多为纯内存状态或示例/占位 handler，可用 Mockito + 真实 `ServerManager` 组合直接测，是投入产出最高的一批。

## What Changes

- 新增定向单测：`ServerManagerTest`（刷新视图、tcpReady 过滤、ID 分配与消失实例清理、maxLoad / serverType 归一化、状态更新与查询、最小负载选择、订阅/退订异常分支）、`ServerInfoTest`、`ServerIdAllocatorTest`、`ServiceRefreshListenerTest`、`BalanceHandlerContractTest`（4 个 handler 的 handle 主路径与消息 ID / 名称契约），以及 `SendGateAddressTaskTest` / `BalanceShutdownTaskTest` 两个具名任务类单测。
- **不改任何生产代码**，不改 JaCoCo 版本与 80% check 的显式留白状态，不改 wrapper / 插件版本与 CI workflow。
- 测试代码按项目规则：CRLF 行尾、中文注释、import 分组、4 空格缩进、120 行宽；`src/test` 不受 A10 热更形态与 Java 源文件规模约束。

## Capabilities

### New Capabilities
- `balance-server-unit-tests`：balance-server 核心视图与 handler 的定向单测覆盖、覆盖率可量化提升与回归不变的契约。

### Modified Capabilities
（无；不改动既有 capability 的行为）

## Impact

- 代码面：仅 `balance-server/src/test/java` 下新增测试类；无生产代码改动。
- 验证面：定向 `-Dtest=` 测试、`./mvnw verify` 后读取 `jacoco.csv` 对比覆盖率、`check_all.py` 12 步、`openspec validate`。
- 本轮不追求直接把 0.80 check 打开（需约 1367 指令覆盖，留待后续批次）；`git push` 由用户手动执行。

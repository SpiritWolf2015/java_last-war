# Proposal

## Why

归档 change `close-thread-ownership-baseline-governance` 的 D4 / §7 明确登记：common 9 / robot-client 7 共 16 条框架层真实跨线程边界，需要把 Netty 连接 / 订阅回调 / 心跳 / 重连执行器收口到单 owner 命令通道后逐批销项；`RobotGlobalActorRuntime` 类注释也写明「三类执行器（定时调度器 / 重连 / 每机器人 5s 心跳循环）按裁定的收敛改写留后续子批」。规则 4 要求「越界写入缺口 SHALL 走 command 通道收口，SHALL NOT 用降级容器压住真实越界写入」，规则 6 要求基线条目只减不增、逐批销项。

实测 16 个目标文件共 4856 行、约 30 处并发 API 命中，`ServerConnectionManager` 单文件就有 62 个引用方；这是跨连接管理、Nacos 发现、序列化单例与机器人状态机的框架级重构，SHALL 独立 change 论证。

## What Changes

- **建立单 owner 命令通道并收口三类执行器**：复用既有 `ProcessGlobalActorRuntime` / `ProcessGlobalInbox` 骨架与具名 `ProcessGlobalCommand`，把机器人定时调度器 / 重连 / 每机器人心跳循环改为向全局 actor 投递具名命令；按 `ThreadDispatchRoute` 声明方向。
- **逐文件降级并发保护**：确认单 owner 后把 `Atomic*` / `ConcurrentHashMap` / `CopyOnWriteArrayList` / `volatile` / `synchronized` 改为普通字段 / `HashMap` / `ArrayList`，主体逻辑逐字保留；SHALL NOT 只靠换容器压住越界写入。
- **逐批销项基线**：`thread_ownership_allowlist.txt` 对应条目按 STALE 销项，条数由 32 逐批下降；同步 31 处 `32, "线程归属基线"` 语义锁计数与 `ThreadOwnershipBaselineClosureContractTest` 的断言口径。
- **执行点**：`openspec/config.yaml` context / rules、`.codebuddy/workflows/change-review.js` 的 `thread-ownership` 维度、四个 agent 检查表、`.codebuddy/rules/线程归属与零额外加锁规则.md` §7 与新增源码语义锁。
- **BREAKING（对外契约）**：`GateTokenService.validateAndBindSession` 由 `boolean` 同步返回改为
  `Consumer<Boolean>` 回调发布，调用方 `SimpleLoginHandler` 以具名回调承接后续动作；
  这是 D5 裁定的「同步 API 改回调命令」形态，SHALL NOT 静默改契约。
- **BREAKING**：删除框架执行器与字段类型变化属 `JVM热更友好编码规范` P1 / P6 结构变更，发布 SHALL 走停服更新；消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论不变。

## Capabilities

### Modified Capabilities

- `thread-ownership-no-lock`：新增「框架执行器 SHALL 收敛到单 owner 命令通道」Requirement 与 Scenario，既有 Requirement 文字不变。

## Impact

- 代码：16 个 `src/main` 文件、机器人类/框架类具名命令与窄回调、约 19 个测试文件的计数断言；`scripts/ci/thread_ownership_allowlist.txt`。
- **对外契约（D6 论证后补齐）**：`ServerConnectionManager` 的 `trySendMsg` / `hasServerConfig` /
  `getConnection` 按 D3 改为 `Consumer` 回调形态；`BattleSyncAllBattleInfoService.reportToCentral()`
  由 `boolean` 改 `void`；`sendMsg` / `registerServerConfig` / `startHeartbeat` / `stopHeartbeat` /
  `shutdown*` / `destroy` 等 void API 签名不变、语义改为投递具名命令。决策型结果经
  `DispatchCommandSink`（central）/ `GlobalActorCommandSink`（scene）以具名命令回投原 owner actor，
  SHALL NOT 在连接状态 owner 线程就地写业务状态。完整论证见 `design.md` D6。
- 门禁：第 4 步 283 点、第 13 步 8 条 `<calls>=10`、第 14 步 `refs=155` 不变；第 3 步 32 条逐批下降（当前 19）。
- 架构原则：触及 **A1**（线程归属）、**A3**（异步统一走 VirtualExecutors）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、禁 lambda / 匿名类 / 任何 switch）。
- 文档：纯 Java 框架线程模型收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-26）

- 纯 Java 框架线程模型收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
- 同步返回 API 改回调形态、删除框架执行器与字段类型变化属 `JVM热更友好编码规范` P1 / P6 结构变更，发布 SHALL 走停服更新、不作 hotfix patch。
- 最终回归：`check_all.py` 全 14 步 exit=0、`./mvnw -q test` 全库通过、`openspec validate converge-framework-thread-model --strict` 通过、5 个 `.proto` 与只读外部源码零改动；`thread_ownership_allowlist.txt` 由 32 条逐批销至 16 条（规则 5 保留的框架 command 通道 / 生命周期合法边界），31 处语义锁计数断言同步至 16。
- `thread-ownership-no-lock` delta 已同步主 spec（新增「框架执行器 SHALL 收敛到单 owner 命令通道」Requirement 与 S5 Scenario），`openspec validate --specs` 207 项通过。

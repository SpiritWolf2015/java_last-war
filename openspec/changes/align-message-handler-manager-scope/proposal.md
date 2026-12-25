# Proposal

## Why

批 I（`2026-12-25-demote-common-startup-registries`）收口 3 张 common 装配期注册表并销 3 条基线（62 → 59），但按用户裁定回退了 `MessageHandlerManager`，原因是两处门禁冲突：该文件声明 `TcpSessionDao`（tcpsession 契约族）而 `check_thread_ownership_no_lock.py` 的 `scope_of()` 按包路径判 process，登记在 `thread_ownership_contract_scope_allowlist.txt`；改动文件即触发 `CONTRACT_SCOPE_CHANGED`（规则 7 要求对齐契约声明并销项），而直接把契约改为 `ProcessDao` 又令 J10 `check_cross_scope_dependency.py` 检出新跨族目标（`UNDECLARED_CROSS_SCOPE_TARGET MessageHandlerManager refs=4`，`refs` 155 → 159）。实测这 4 处引用是 `ServerSession` 的字段 + 2 个构造参数与 `VirtualThreadServerFramework` 的字段，J10 判据只扫描字段 / 构造参数，不看方法返回类型。本 change 先把这 4 处引用收口到两个无契约标记窄接口，再把 `MessageHandlerManager` 的契约声明对齐为 `ProcessDao`，销线程归属基线 1 条（59 → 58）与契约作用域基线 1 条（26 → 25），同时保持 J10 `refs=155` 与 DI 283 点不变。

## What Changes

- **窄接口收口**：新增 `InboundHandlerLookup`（`findHandler` / `getMessageName`）与 `InboundHandlerRegistry extends InboundHandlerLookup`（`registerHandler` / `processMessage`）两个无契约标记窄接口；`MessageHandlerManager implements ProcessDao, InboundHandlerRegistry`。`ServerSession` 的字段与 2 个构造参数改为 `InboundHandlerLookup`；`VirtualThreadServerFramework` 字段改为 `InboundHandlerRegistry`，`getHandlerManager()` 仍返回 `MessageHandlerManager`（构造时由该类创建），外部调用方与 `registerHandler` / `processMessage` 调用点逐字不动。
- **契约声明对齐**：`MessageHandlerManager` 的 `TcpSessionDao` 改为 `ProcessDao`，与 `scope_of()` 判定的 process 作用域一致；同步把 `CommonLayerContractTest` 的 `TCP_SESSION_CHAIN_CLASSES` 清单由 5 个类收敛为 4 个（移除 `MessageHandlerManager`），注释与 Scenario 标题随之更新。
- **容器降级闭环**：把批 I 回退的 `handlersByPeer` 两级 `ConcurrentHashMap` 降为普通 `HashMap`，`table(MessagePeer)` 的 `putIfAbsent` 改为装配期单线程等价的 `get` + `put`，`import` 与局部变量泛型同步收敛；`(namespace, msgId)` 分表语义、`checkNoConflict` fail-fast 与日志键逐字保留。这是销线程归属基线条目的必要条件（文件须零违规 API，第 3 步 `STALE` 判据自然满足）。
- **两份基线销项**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `MessageHandlerManager.java|process|ConcurrentHashMap|`，59 → 58；从 `scripts/ci/thread_ownership_contract_scope_allowlist.txt` 删除该文件的 `declared=tcpsession measured=process` 条目，26 → 25。SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 59 → 58；新增批 J 语义锁，把「回添跨族字段类型 / 回添基线条目」「改空门禁判据」三类回退变成真红。
- **本 change 不做**：不动其余 58 条线程归属基线与 25 条契约作用域基线；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt` 46 条（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改 `MessageHandlerScanner` / `MessageDeserializerScanner` 的注册时序、消息 ID、命名空间分表规则与协议线格式。

## Capabilities

### New Capabilities

- `message-handler-manager-scope-alignment`：定义 `MessageHandlerManager` 的契约族 SHALL 与包路径作用域一致、4 处跨族引用 SHALL 经无契约标记窄接口、两份基线 SHALL 只减不增销项，以及 J10 / DI / 对外 API SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `cross-scope-dependency` / `process-layer-contract` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`common` 新增 2 个窄接口、改 `MessageHandlerManager`（契约 + 容器）/ `ServerSession` / `VirtualThreadServerFramework` / `CommonLayerContractTest`、两份基线各销 1 条、既有语义锁断言适配、新增 `MessageHandlerManagerScopeContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=58 used=58 violations=0 stale=0`、`contract-scope: declared=363 allowlist=25 violations=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；`implements` 变更与构造器参数类型变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（作用域归属清晰）、**A7**（ISP 窄接口按角色拆分）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A6/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 契约声明与基线销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

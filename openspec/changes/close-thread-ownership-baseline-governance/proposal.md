# Proposal

## Why

批 O（`2026-12-26-confine-minor-module-ownership-state`）归档后 `thread_ownership_allowlist.txt` 剩 32 条，由 87 条经批 K~O 逐批销项而来。逐批销项前实测剩余 16 条「可销项」的调用面，结论是它们全部是框架层线程模型遗留项，而非治理时判定的「存量业务态并发保护 / 进程级注册表」：

- common 9 条：`ServerConnectionManager` / `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` 由 Netty 连接虚拟线程、Nacos 订阅回调、心跳调度线程共同读写（源文件注释明确「启动线程写、关闭线程取消，属跨线程发布，保留 volatile」）；`InMemoryGateTokenService` 是跨实例静态共享、`NacosServiceDiscovery` 由订阅回调写 consumer 表、`CaffeineCacheService` 多 battle 线程读过期表、`SerializerFactory` 是 DCL 手写单例且注释写明 SHALL NOT 删除 volatile、`RedisStore` 是 compat 内存 Redis 模拟。
- robot-client 7 条：`NettyRobotClient` 的 13 个 `volatile` 字段逐条注明「连接线程写、业务线程读，属跨线程发布，保留 volatile」；`NacosServiceWatcher` 的 `synchronized` + `notifyAll()` 是订阅回调与启动线程的等待/唤醒；`RobotClientManager` 的重连标志由重连任务线程 `compareAndSet`。`RobotGlobalActorRuntime` 类注释明确「三类执行器（定时调度器 / 重连 / 每机器人 5s 心跳循环）按裁定的收敛改写留后续子批」。

按 `线程归属与零额外加锁规则.md` §3 规则 3 第 1 类，「框架 command 通道 / 生命周期」是**合法跨线程边界**，SHALL 按文件登记为基线，SHALL NOT 与业务运行态容器混为一谈；规则 5「SHALL NOT 写成『全库已零锁』」仍成立。把这 16 条继续记成「留后续逐批销项」是治理时的误分类，会诱导后续批次用「降级容器」压住真实越界写入，违反规则 4。因此本轮收口基线治理：订正分类口径、同步规范文档与执行点，宣告可销项清零，SHALL NOT 改动生产代码、SHALL NOT 销项。

## What Changes

- **基线分类口径订正（16 条）**：把 11 条「存量业务态并发保护（登记基线，留后续逐批销项）」与 5 条「进程级注册表 / 全局单例（跨线程共享，待逐批销项）」的 `reason` 改为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，与既有 16 条同类条目一致。SHALL NOT 改 `rel_key` / `scope` / `allowed_apis`，SHALL NOT 增删条目，条数保持 32。
- **规则文档同步**：`.codebuddy/rules/线程归属与零额外加锁规则.md` 规则 5 正文的「存量 87 条 SHALL 逐批收口销项」订正为「87 条已逐批收口至 32 条，剩余 32 条全部为规则 3 第 1 类框架合法边界」；§7 末尾追加现状小节（只增不改留档），登记 87 → 32 的销项历程、16 条 reason 订正、common 9 / robot-client 7 的收敛改写属后续独立 change、以及 SHALL NOT 再以可销项 reason 登记。
- **执行点**：新增 `ThreadOwnershipBaselineClosureContractTest`（仅 `src/test`），断言 32 条基线的 reason SHALL 全部为框架合法边界、两种旧可销项 reason SHALL 零命中、条数与 `allowed_apis` 形态不变，把「回退分类口径」变成真红。SHALL NOT 改 `check_thread_ownership_no_lock.py` 判据、`check_all.py` 任何一步、任何其它基线文件。
- **本 change 不做**：不改 `src/main` 任何 Java 文件；不销任何基线条目；不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、协议线格式、5 个 `.proto` 与 C++ 对齐结论；不启动 common 9 / robot-client 7 的框架线程模型收敛改写（另开 change 登记）。

## Capabilities

### New Capabilities

- `thread-ownership-baseline-closure`：定义 32 条线程归属基线 SHALL 全部按规则 3 第 1 类框架合法边界登记、SHALL NOT 再以可销项 reason 登记、条数与 `allowed_apis` SHALL 保持等价、以及门禁判据与计数 SHALL 保持只减不增形态的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` 的 Requirement 已描述「全库基线白名单、STALE 销项与至少一处强制执行点」，本 change 不修改其文字。

## Impact

- 代码：仅新增 1 个 `src/test` 语义锁；`scripts/ci/thread_ownership_allowlist.txt`（16 行 reason 字段）、`.codebuddy/rules/线程归属与零额外加锁规则.md`（规则 5 正文订正 + §7 追加小节）、change 四份产物。
- 门禁：第 3 步线程归属 `allowlist=32 used=32 violations=0 stale=0`；第 4 步 DI 283 点、第 5 步热更形态、第 11 步四层卫生、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无。`src/main` 零改动，不触发 `JVM热更友好编码规范` 的 P1 结构变更，发布方式不受本 change 影响。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界的口径订正）、**A10**（一文件一主体）。不触及 A2~A9。刻意偏离：无。
- 文档：本 change 是纯分类口径与规范文档收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

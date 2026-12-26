# Proposal

## Why

跨线程命令投递的「谁发给谁」目前只写在注释、类名与 `cross_thread_dispatch_allowlist.txt` 的第 4 字段自然语言里（如「GS 到 SS 的连接虚拟线程」），不可判定；同时投递 API 有 6 种异构形态（`commandSink.accept` / `commandSink.submit` / `globalActor.submit` / `session.offerCommand` / `threadContext.offerCommand` / 纯异步 `executor.submit`），`check_cross_thread_dispatch.py` 靠 4 个方法名的词法扫描 + 8 条文件白名单兜底。基线治理收口后，下一阶段的可读性与 CI 明确性瓶颈正是这个方向维度，因此按 TCP 消息按 `(namespace, msgId)` 唯一归属的既有思路，为线程间命令定义显式的通信方向枚举。

## What Changes

- **新增方向枚举**：定义 `ThreadDispatchRoute`，取值按三作用域契约族的「作用域对」命名（`NETTY_TO_TCP_SESSION` / `TCP_SESSION_TO_PROCESS` / `PROCESS_TO_BATTLE` / `BATTLE_TO_PROCESS` / `PROCESS_TO_IO`），与 `check_thread_ownership_no_lock.py` 的 `scope_of()` 共用同一套作用域定义，SHALL NOT 按具体线程实现名命名。
- **方向由投递点声明，命令类零改动**：统一投递 API 或在投递点标注方向（如 `submit(ThreadDispatchRoute route, ...)` / `@ThreadDispatch`），不向 49 个 `*Command` 类的构造器逐个加参数；方向天然绑定「谁在投递」，可由 CI 用包路径反推的 `from` 作用域交叉校验。
- **handler 侧注解桥接**：`@MessageHandler` 增加带默认值的方向元素，`MessageHandlerManager` 按既有 `resolvePeer()` 的桥接先例把注解值接成可判定元数据；方向枚举 SHALL NOT 与 `MessagePeer`（网络对端）混用。
- **CI 判据升级**：`check_cross_thread_dispatch.py` 从「按文件白名单 + 自然语言说明」升级为「按 `(route, 文件)`」，新增 `ROUTE_UNDECLARED` / `ROUTE_MISMATCH` / `ROUTE_DUPLICATE` 三类判据，保留 `CALLS_INCREASE` / `STALE` / `UNDECLARED_DISPATCH`；`cross_thread_dispatch_allowlist.txt` 的线程归属说明字段改为枚举值。
- **执行点同步**：把新契约挂到 `openspec/config.yaml` 的 context / rules、`.codebuddy/workflows/change-review.js` 评审维度、四个只读评审 agent 检查表、`check_all.py` 第 13 步与新增源码语义锁，SHALL NOT 只留在文档里。
- **BREAKING**：统一投递 API 会改变对外方法签名，属 `JVM热更友好编码规范` P1 结构变更，发布 SHALL 走停服更新；枚举值增删属 P5，SHALL NOT 作为 hotfix patch。存量命令类与消息 ID / 协议线格式 / 5 个 `.proto` 的语义 SHALL 保持不变。

## Capabilities

### New Capabilities

- `thread-dispatch-route`: 定义跨线程命令投递 SHALL 显式声明通信方向、方向 SHALL 按作用域对命名、方向 SHALL 与 `scope_of()` 交叉校验且按唯一归属判定的可判定行为契约，并锁定 handler 注解桥接与 CI 执行点。

### Modified Capabilities

- `cross-thread-dispatch-only`: 既有 Requirement「合法跨线程入口 SHALL 由只减不增基线登记且带线程归属理由」改为携带方向枚举，基线 SHALL 按 `(route, 文件)` 登记并新增方向一致性判据；其余三个 Requirement 文字不变。

## Impact

- 代码：`common` 新增枚举与统一投递 API/注解；8 个模块约 49 个投递点分批标注方向；`@MessageHandler` 82 处 import 的注解元素与 `MessageHandlerManager` 桥接；`scripts/ci/check_cross_thread_dispatch.py` 判据与 `cross_thread_dispatch_allowlist.txt` 8 条登记；`openspec/config.yaml`、`change-review.js`、四个 agent 检查表、新增源码语义锁。
- 门禁：第 3 步线程归属 32 条、第 4 步 DI 覆盖 283 点、第 5 步热更形态、第 11 步四层卫生、第 12 步源码规模、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变；第 13 步判据扩充但 `allowlist=8` 条数不变。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模、禁 lambda / 方法引用 / 匿名类 / 任何 switch 语法）。不触及 A2~A9。
- 刻意偏离：无。方向分派 SHALL 用 `if-else` 或具名顶层策略类，**不**用 `switch`，亦**不**用 `EnumMap` 配 lambda 的分派表——这是对 H2/H3 的遵守而非偏离，SHALL 在 design 中作为决策记录。
- 文档：本 change 是纯 Java 契约与 CI 判据改造，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明

本 change 为纯 Java 契约与 CI 判据改造，无 C++ 语义变更，不同步对应服务器知识库（`移植文档沉淀规则.md` §4）。
投递 API 重载、注解元素与枚举新增属 `JVM热更友好编码规范.md` 的 P1 与 P5 结构变更，
发布 SHALL 走停服更新、不作 hotfix patch（`HOTSWAP_PATCH_MODE=1` 下由 `check_hotswap_structural_diff.py` 阻断）。
全部投递点迁移完成后 SHALL 删除旧投递重载，并按 `STALE` 销项或同步下调基线 `<calls>` 计数，SHALL NOT 长期保留双轨 API。

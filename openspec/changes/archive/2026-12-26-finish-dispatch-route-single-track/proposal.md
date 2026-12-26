# Proposal

## Why

归档 change `introduce-thread-dispatch-route-enum` 的 Workflow follow-up 明确要求：全部投递点迁移完成后 SHALL 删除旧投递重载，SHALL NOT 长期保留双轨 API。实测该前提尚未成立：`central-server` 19 处 `commandSink.accept(new ...)`、`balance-server` 5 处 `commandSink.submit(new ...)` 仍只带 `@ThreadDispatch` 声明注释、走旧重载；7 个源码语义锁测试锁定这些字符串形态，另有 5 个测试桩依赖旧 `offerCommand` / `Consumer.accept` 重载；8 个 API 骨架文件同时存在新旧签名。本 change 把双轨收敛为单轨，兑现归档说明与 follow-up。

## What Changes

- **24 处投递点迁移**：按模块分批改为调用带 `ThreadDispatchRoute` 实参的重载，方向声明从注释升级为可编译校验的实参；逐处保留线程来源说明。
- **删除旧投递重载**：能删的自造旧重载一律删除；`Consumer<Runnable>.accept(Runnable)` 与 `Executor.execute(Runnable)` 属 JDK 框架契约不可删，SHALL 保留为「兼容桥接」并注明单行委托，业务代码 SHALL NOT 直接调用。
- **同步源码语义锁与桩测试**：7 个断言旧字符串形态的语义锁改为断言新形态；5 个依赖旧重载的测试桩对齐新签名；语义不变、只换形态。
- **基线口径**：`cross_thread_dispatch_allowlist.txt` 8 条 `<calls>=10` 不变（8 个基线文件的 `offerCommand` 调用点未消失），第 13 步判据与 22 个具名真红保持。
- **BREAKING**：删除方法重载属 `JVM热更友好编码规范.md` P1 结构变更，发布 SHALL 走停服更新、不作 hotfix patch；消息 ID / 协议线格式 / 5 个 `.proto` 语义不变。

## Capabilities

### Modified Capabilities

- `thread-dispatch-route`: 新增「投递 API SHALL 单轨，旧重载 SHALL 退场」Requirement 与对应 Scenario，其余 Requirement 文字不变。

## Impact

- 代码：8 个 API 骨架文件、24 个投递点生产文件、12 个测试文件；`scripts/ci/check_cross_thread_dispatch.py` 只在必要时调整方向声明识别口径。
- 门禁计数：第 3 步 32 条、第 4 步 283 点、第 13 步 8 条 `<calls>=10`、第 14 步 `refs=155` 均不变。
- 架构原则：触及 **A1**（线程归属）、**A10**（一文件一主体、禁 lambda / 匿名类 / 任何 switch）；不触及 A2~A9。
- 文档：纯 Java 契约与 CI 判据收尾、无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。
## 归档说明

本 change 为纯 Java 契约与 CI 判据收尾，无 C++ 语义变更，不同步对应服务器知识库
（`移植文档沉淀规则.md` §4）。
删除投递 API 重载属 `JVM热更友好编码规范.md` 的 P1 结构变更，发布 SHALL 走停服更新、
不作 hotfix patch（`HOTSWAP_PATCH_MODE=1` 下由 `check_hotswap_structural_diff.py` 阻断）。

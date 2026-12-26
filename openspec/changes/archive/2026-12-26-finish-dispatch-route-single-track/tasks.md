# Tasks

## 1. 子批 1：balance-server 单轨

- [x] 1.1 5 个 handler 与 `ServiceRefreshListener` 的 6 处投递点改走 `submit(ThreadDispatchRoute.X, new XxxCommand(...))`，逐处保留线程来源说明。
- [x] 1.2 `balance/global/GlobalActorCommandSink` 删除旧 `submit(ProcessGlobalCommand)`，带方向重载改为唯一抽象签名；`BalanceGlobalActorRuntime` 对齐实现。
- [x] 1.3 同步 `ServerManagerContainerDemotionContractTest`、`UniqueIdSequenceOwnershipContractTest`、`ServiceRefreshListenerTest`、`BalanceHandlerContractTest` 的形态断言与桩。
- [x] 1.4 验证：`check_cross_thread_dispatch.py`（含 --self-test）、`check_all.py` 全 14 步、balance 定向测试；记录命令 / exit code / 用例数 / commit hash 后本地 commit（未 push）。

## 2. 子批 2：central-server 单轨

- [x] 2.1 19 处 `commandSink.accept(new XxxCommand(...))` 改为带方向实参；handler 的命令通道依赖收敛为方向感知签名，测试桩同步构造。
- [x] 2.2 `ActorCommandSink.accept(Runnable)` 与 `CentralActorExecutor.execute(Runnable)` 保留为注明「兼容桥接」的框架接口单行委托，删除自造的重复重载；业务代码 SHALL NOT 直接调用旧签名。
- [x] 2.3 同步 6 个源码语义锁断言与 `ReportGCMsgHandlerMatchTeamListTest` 行为捕获。
- [x] 2.4 验证同 1.4（central 定向测试），单独本地 commit（未 push）。

## 3. 子批 3：common / scene 骨架旧重载退场

- [x] 3.1 `ProcessGlobalActorRuntime`、两个 `GlobalActorCommandSink`、`BattleThreadContext`、`BattleSession`、`BattleActorRuntime` 删除可删的旧重载，只留带方向签名；`ProcessGlobalActorRuntime.start()` 的框架 `executor.submit` 保持并由方向声明注释覆盖。
- [x] 3.2 同步 `ProcessGlobalActorRuntimeTest`、`BattleActorRuntimeTest`、`BattleServiceFinishRulesTest`、`BattleServiceSelectRunePhaseTest` 及其余受影响的桩。
- [x] 3.3 验证同 1.4（common / scene 定向测试），单独本地 commit（未 push）。

## 4. 子批 4：回归、同步主 spec 与归档

- [x] 4.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（第 3 步 32 条 / 第 4 步 283 点 / 第 13 步 8 条 `<calls>=10` / 第 14 步 `refs=155`）、`./mvnw -q test` 全库测试、`openspec validate finish-dispatch-route-single-track --strict`、`git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录证据后本地 commit（未 push）。
- [x] 4.2 按 `openspec-sync-specs` 把 `thread-dispatch-route` 的 delta 同步到主 spec，`openspec validate --specs` 通过。
- [x] 4.3 归档说明注明「纯 Java 契约与 CI 判据收尾，无 C++ 语义变更，不同步对应服务器知识库」与「删除重载属 P1 结构变更，发布走停服更新、不作 hotfix patch」；change 目录移至 `openspec/changes/archive/<date>-finish-dispatch-route-single-track/`，本地 commit 后报告 hash（未 push）。

# Tasks

## 0. 实施前实证复核

- [x] 0.1 复核 `check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` / `ORIGINS` / `MAX_KNOWN_IN_BATTLE_ENTRIES`、`cross_thread_dispatch_allowlist.txt` 8 条登记、49 个 `*Command` 类与 6 种投递形态清单，记录到 design.md 的 Context 备查；确认 32 条线程归属基线、DI 283 点、`refs=155` 为改造前基线值。
- [x] 0.2 复核 `MessageHandlerManager.resolvePeer()` 的注解桥接先例与 `checkNoConflict()` 的 `(namespace, msgId)` 判据、`@MessageHandler` 82 处 import、`scope_of()` 的三作用域判定，确认方向枚举与 `MessagePeer` 不混用。
- [x] 0.3 复核 H2/H3 硬门禁形态（`check_hotswap_shape.py` 的 `--self-test` 七类真红）与 `check_hotswap_structural_diff.py` 的 P1/P5/P6 判据，确认新增枚举/注解元素/重载必须走停服更新。

## 1. 子批 1：common 骨架（S1）

- [x] 1.1 新建 `common/src/main/java/com/gzc/just/play/last/war/common/actor/ThreadDispatchRoute.java`（落 `common/actor/`，与 `ProcessGlobalCommand` / `ProcessGlobalInbox` 同包，属进程级框架骨架、不适用战斗内 4.1 落点目录）：单一顶层枚举 `ThreadDispatchRoute`，5 个作用域对取值；不 implements 任何契约、无嵌套类型/匿名类/lambda/switch，A10 合规；文件远低于 2000/200 有效行。
- [x] 1.2 新建 `common/src/main/java/com/gzc/just/play/last/war/common/actor/ThreadRouteValidator.java`（落 `common/actor/`）：单一顶层类 `ThreadRouteValidator implements ProcessService`，只做方向一致性校验、不持有运行态（无锁/volatile/原子类/并发容器），`scope=process`、owner 为进程全局 actor 线程；A10 合规、J1~J10 与规模限制合规。
- [x] 1.3 在既有 `common/actor/ProcessGlobalActorRuntime.java`、`scene-server/.../process/GlobalActorCommandSink.java`、`central-server/.../bootstrap/ActorCommandSink.java`、`balance-server/.../global/GlobalActorCommandSink.java`、`scene-server/.../battle/manager/BattleThreadContext.java` 增加 `submit(ThreadDispatchRoute route, ...)` / `offerCommand(ThreadDispatchRoute route, ...)` 重载，保留旧重载到全部迁移完成再删除；`ProcessGlobalCommand` / `BattleCommand` 接口与 49 个命令实现类零改动。每个改动文件声明其单一顶层类型并确认 A10 与规模限制。
- [x] 1.4 验证（记录命令、exit code、用例数、被测试树的 commit hash）：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `./mvnw -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=ProcessGlobalActorRuntimeTest,ThreadOwnershipContractTest test`、`python scripts/ci/check_hotswap_shape.py --all`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_thread_ownership_no_lock.py --self-test`、`python scripts/ci/check_cross_scope_dependency.py --self-test` 与 `python scripts/ci/check_all.py` 全 14 步；本地 commit（未 push）。

## 2. 子批 2：第 13 步判据升级与自测（S1 / S2 / cross-thread-dispatch-only S2）

- [x] 2.1 改 `scripts/ci/check_cross_thread_dispatch.py`：新增 `ROUTE_UNDECLARED` / `ROUTE_MISMATCH` / `ROUTE_DUPLICATE` 判据与 `--self-test` 具名真红（每类至少一个真红用例），保留 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` / `MAX_KNOWN_IN_BATTLE_ENTRIES=0`；脚本注释写明词法扫描的保守性与 `scope_of()` 口径。
- [x] 2.2 改 `scripts/ci/cross_thread_dispatch_allowlist.txt`：把 8 条的 `<线程归属说明>` 字段换成 `ThreadDispatchRoute` 枚举值，`<origin>` / `<calls>` / 条数不变；SHALL NOT 追加条目或抬高计数。
- [x] 2.3 验证 S1/S2 真红：把任一投递点方向改成与 `scope_of()` 不符 → `ROUTE_MISMATCH` FAIL；新增一处未声明方向的投递点 → `ROUTE_UNDECLARED` FAIL；制造一条已无投递点的登记 → `STALE` FAIL；把同线程投递点追加进基线 → 仍 `VIOLATION`。字节级恢复后 GREEN。跑 `python scripts/ci/check_cross_thread_dispatch.py --self-test` 与 `check_all.py` 第 13 步，记录 exit code 与 commit hash；本地 commit（未 push）。

## 3. 子批 3：投递点按模块分批标方向（S1 / S2）

- [x] 3.1 改 `central-server` 的 20+ 处 `commandSink.accept(new XxxCommand(...))` 投递点（`handler/` 目录）与 `global/CentralActorExecutor.java`：声明 `TCP_SESSION_TO_PROCESS`（SS/GS/GC 入站连接线程 → 进程全局 actor）；每个投递点 SHALL 说明线程来源，SHALL NOT 追加 `cross_thread_dispatch_allowlist.txt` 条目、SHALL NOT 抬高 `MAX_KNOWN_IN_BATTLE_ENTRIES`。
- [x] 3.2 改 `balance-server` 的 5 处 `commandSink.submit(...)` 与 `manager/ServiceRefreshListener.java`（`handler/` / `manager/` 目录）：声明 `TCP_SESSION_TO_PROCESS` / `PROCESS_TO_IO`（订阅回调线程）并逐处论证线程来源。
- [x] 3.3 改 `login-server` 的 `handler/LoginMessageHandler.java` 等 5 处 `globalActor.submit(...)` 与 `scene-server` 的 `connection/SceneCfgSyncService.java`、`gs/GateServerManager.java`、`process/EnhancedBattleSessionManager.java`：分别声明 `TCP_SESSION_TO_PROCESS` / `PROCESS_TO_BATTLE`。
- [x] 3.4 改 `scene-server` 的 8 条第 13 步基线内投递点（`battle/effect/BattleEffectChainFacade.java`、`handler/GSUserOfflineHandler.java`、`handler/NotifyOBUserHandler.java`、`handler/NotifyUserOfflineHandler.java`、`battle/manager/*`、`process/EnhancedBattleSessionManager.java`）：声明 `PROCESS_TO_BATTLE` / `BATTLE_TO_PROCESS`，保持 `<calls>` 计数不变；`BattleSession` 只保留门禁与单行委托，SHALL NOT 加业务逻辑（A1）。
- [x] 3.5 每个子批独立验证：`python scripts/ci/check_cross_thread_dispatch.py`（含 `--self-test`）、`check_all.py` 第 13 步、`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、相关模块定向 `./mvnw -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=XxxTest test`（JDK 25 前置）；记录命令、exit code、用例数、commit hash 后本地 commit（未 push），SHALL NOT 一次性全模块提交。

## 4. 子批 4：handler 注解桥接（S3）

- [x] 4.1 改 `common/annotation/MessageHandler.java` 增加带默认值的 `dispatch()` 元素（默认 `TCP_SESSION_TO_PROCESS`）、`common/handler/SimpleMessageHandler.java` 增加 `default ThreadDispatchRoute getDispatchRoute()`；两文件均声明单一顶层类型、A10 与规模限制合规，82 处存量 import 零改动。
- [x] 4.2 改 `common/handler/MessageHandlerManager.java`（落 `common/handler/`）：新增 `resolveDispatch()` 桥接（注解优先、接口回退），`checkNoConflict()` 的键纳入方向使 `(方向, 命名空间, msgId)` 判唯一归属、歧义报错不误投；SHALL NOT 用首个认领者责任链（A5），SHALL NOT 出现注解声明但注册表仍走默认值的脱节。
- [x] 4.3 验证 S3：跑 `./mvnw -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=MessageHandlerManagerScopeContractTest,MessageHandlerManagerTest test` 与 `check_all.py` 第 9 / 11 步；把桥接逻辑移除令语义锁 FAIL 的探针留到 5.2 统一执行；记录证据后本地 commit（未 push）。

## 5. 子批 5：执行点注入与语义锁（S1 / S2 / S3 / S4）

- [x] 5.1 改 `openspec/config.yaml` 的 context / design / tasks rules、`.codebuddy/workflows/change-review.js` 的 `cross-thread-dispatch` 维度、四个 agent 检查表（`.codebuddy/agents/architecture-reviewer.md` / `rule-compliance-reviewer.md` / `java-implementer.md` / `hotswap-reviewer.md`）、`.codebuddy/rules/线程归属与零额外加锁规则.md` §7、`check_all.py` 第 13 步注入说明；SHALL NOT 只留在文档里（S4）。
- [x] 5.2 新建 `common/src/test/java/com/gzc/just/play/last/war/common/thread/ThreadDispatchRouteContractTest.java`（`src/test` 豁免热更形态，仍须单主体、A10 与规模限制）：方法名带 scenario 编号——`#s1_routeDeclarationShallMatchScope`、`#s2_duplicateRouteShallBeRejected`、`#s3_handlerAnnotationShallBeBridged`、`#s4_injectionPointsShallStayIntact`，以及对应 `cross-thread-dispatch-only` S2 的 `#s2_staleAndNewViolationShallBeForced`；测试类名/短注释 SHALL 带相同 scenario 引用，保证 requirement → scenario → test 可追溯。
- [x] 5.3 语义锁真红验证（写明打破的确切行为并要求 FAIL）：删掉 `MessageHandlerManager.resolveDispatch()` 的注解桥接 → `s3_handlerAnnotationShallBeBridged` FAIL；把一条白名单方向改成不符值 → `s1_routeDeclarationShallMatchScope` 与 `cross-thread-dispatch-only` S2 断言 FAIL；移除 `config.yaml` 的规则注入 → `s4_injectionPointsShallStayIntact` FAIL；往投递基线追加条目 → S2 断言 FAIL。字节级恢复后 GREEN，SHALL NOT 残留探针。
- [x] 5.4 验证：跑 `./mvnw -q -Dsurefire.failIfNoSpecifiedTests=false -Dtest=ThreadDispatchRouteContractTest,CrossThreadDispatchContractTest,CrossScopeDependencyContractTest test`（JDK 25 前置）与 `python scripts/ci/check_all.py` 全 14 步；记录命令、exit code、用例数、commit hash 后本地 commit（未 push）。

## 6. 子批 6：最终回归、同步主 spec 与归档

- [ ] 6.1 最终回归（同一 commit 上）：`python scripts/ci/check_all.py` 全 14 步 exit=0（第 3 步 32 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）、`./mvnw -q test` 全库测试并记录用例数、`openspec validate introduce-thread-dispatch-route-enum --strict`、`git status --short` 确认未触碰 5 个 `.proto` 与只读外部源码；记录命令、exit code、用例数、commit hash 后本地 commit（未 push）。
- [ ] 6.2 按 `openspec-sync-specs` 把 `thread-dispatch-route` 与 `cross-thread-dispatch-only` 的 delta 同步到主 spec（MODIFIED 块 SHALL 携带完整 requirement 与全部 scenario），`openspec validate --specs` 通过。
- [ ] 6.3 归档说明注明「纯 Java 契约与 CI 判据改造，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「投递 API 重载/注解元素/枚举新增属 P1 与 P5 结构变更，发布走停服更新、不作 hotfix patch」；change 目录移至 `openspec/changes/archive/<date>-introduce-thread-dispatch-route-enum/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 全部投递点迁移完成后 SHALL 删除旧投递重载，并同步下调 `cross_thread_dispatch_allowlist.txt` 的 `<calls>` 计数或按 `STALE` 销项，SHALL NOT 长期保留双轨 API。
- common 9 / robot-client 7 的框架线程模型收敛改写仍按 `close-thread-ownership-baseline-governance` 归档说明另开 change，SHALL NOT 借本 change 顺手改。

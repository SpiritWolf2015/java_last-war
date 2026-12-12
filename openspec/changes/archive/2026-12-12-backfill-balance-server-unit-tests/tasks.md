# Tasks（补 balance-server 定向单测）

> 仅本地 commit，SHALL NOT `git push`；所有 `./mvnw` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 定向单测

- [x] 1.1 【B1.1】新增 `ServerManagerTest`：覆盖 `refreshService` 的 tcpReady 过滤、ID 分配与消失实例清理、maxLoad / serverType 归一化，`init` / `shutdown` 异常兜底，以及状态更新、各类查询与最小负载选择；断言真实 `ServerManager` 视图。 — 证据 [B1.1]：15 个用例，覆盖 tcpReady true/false/缺失/大小写、实例键复用、按 serviceName 前缀清理、maxLoad 合法/非法/空回落、serverType metadata 与 serviceName 归一化、init 拉取 4 个关注服务与 subscribe、getHealthyInstances/subscribe/unsubscribe 异常兜底、add/remove/update、状态与健康查询、按类型过滤、两个最小负载选择与饱和分支、占位计数与启动时间。
- [x] 1.2 【B1.1】新增 `ServerInfoTest`、`ServerIdAllocatorTest`、`ServiceRefreshListenerTest`，覆盖 getter / setter / 负载百分比边界、ID 递增与监听转发。 — 证据 [B1.1]：3 + 1 + 1 个用例；`getLoadPercentage` 覆盖 maxLoad 正数、超负载与 maxLoad=0 边界；`ServerIdAllocator.apply` 断言 10001→10002→10003；监听器用真实 `ServerManager` 验证 accept 非空/空列表的视图变化。
- [x] 1.3 【B1.1】新增 `BalanceHandlerContractTest`，覆盖 4 个 handler 的 handle 主路径（空视图 / 有视图）、getMessageId / getName / getLogger 契约；注释注明 handler 为占位实现。 — 证据 [B1.1]：5 个用例，覆盖 4 个消息 ID（2003/2004/2001/2002）、名称与日志器，ServerList / ServerStatus / LoadBalance 的空视图与有视图路径，HealthCheck 的自身检查 / 心跳成功 / 心跳失败三条路径（Netty `serverId` 属性 context mock）；另补 `SendGateAddressTaskTest`（1 例）与 `BalanceShutdownTaskTest`（1 例）覆盖两个具名 Runnable 的委托调用。类注释显式说明 handler 是示例/占位实现，不代表下行协议已验证。

## 2. 回归与覆盖率

- [x] 2.1 【B3.1】跑定向 `-Dtest=` 测试全绿；记录用例数。 — 证据 [B3.1]：`./mvnw -pl balance-server -Dtest=ServerManagerTest,ServerInfoTest,ServerIdAllocatorTest,ServiceRefreshListenerTest,BalanceHandlerContractTest,SendGateAddressTaskTest,BalanceShutdownTaskTest test` exit=0，**27 用例全绿**（15+3+1+1+5+1+1）；中途曾因 Mockito 泛型报错与 import 分组违规，分别以 `doReturn` 与 `spotless:apply` 修复后复跑通过，新文件保持 CRLF。
- [x] 2.2 【B2.1】【B3.1】`./mvnw verify` 后读取 `balance-server/target/site/jacoco/jacoco.csv`，对比基线 0.273（709 / 2596）并记录新覆盖率与新增覆盖指令数；`git diff --stat` 确认改动只在 `src/test` 与本 change 目录。 — 证据 [B2.1]：`./mvnw verify` exit=0 BUILD SUCCESS；新报告 `covered=2111 missed=485 ratio=0.8132`，较基线 0.273 **+1402 指令覆盖 / +0.540**，已越过 0.80 但本轮不启用 check（login 0.28、central 0.53 仍不达标，启用会让 verify 挂）。`git status --short` 与 `git diff --name-only` 显示改动仅 `balance-server/src/test/java` 下 7 个新文件与本 change 目录，`src/main` 零改动。
- [x] 2.3 【B3.1】`python scripts/ci/check_all.py` 12 步全绿、`openspec validate --changes --specs` 通过；记录退出码与 commit hash。 — 证据 [B3.1]：`check_all.py` exit=0、ALL CHECKS PASSED（spotless / checkstyle / 编码 / 注释语言门禁覆盖新测试文件）；`openspec validate --changes --specs` exit=0、181 passed / 0 failed；`git diff --check` exit=0。被测代码树 HEAD=`5613165d` + 本 change 未提交改动。

## 3. 收尾

- [x] 3.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。 — 证据：本轮只新增单测与 change artifacts，不搬运 C++ 原件逻辑、不引用 `cpp_lastwar` 行号、不改 proto / 线格式 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0、3 passed / 0 failed。本轮不归档，change 保持活动。
- [x] 3.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `af58070f`（13 files changed, 706 insertions(+)），含 7 个新测试类与 6 份 change artifacts；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| B1.1 | 视图与查询行为 | 1.1、1.2、1.3 | 定向测试断言 `[B1.1]` |
| B2.1 | 覆盖率与改动边界 | 2.2 | `jacoco.csv` 对比、`git diff --stat` `[B2.1]` |
| B3.1 | 回归 | 2.1、2.2、2.3 | `-Dtest=` 结果、`check_all.py` 12 步、`openspec validate` `[B3.1]` |

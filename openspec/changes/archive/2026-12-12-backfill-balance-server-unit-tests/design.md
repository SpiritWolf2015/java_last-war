# Design（补 balance-server 定向单测）

## Context

JaCoCo 0.8.16 报告（`balance-server/target/site/jacoco/jacoco.csv`，25 个类）：709 covered / 1887 missed = **0.273**。缺口排序：`ServerManager` 655、`BalanceLoginHandler` 244、`ServerListHandler` 225、`HealthCheckHandler` 208、`ServerStatusHandler` 148、`LoadBalanceHandler` 119、`ServerInfo` 90、`ServerIdAllocator` 11、`ServiceRefreshListener` 7。现有 4 个测试类为 `BalanceProcessGraphSmokeTest` / `BalanceRuntimeWiringTest` / `BalanceLoginHandlerExecutorTest` / `BalanceServerLayerContractTest`。

`ServerManager` 构造只需 `ServiceDiscovery`（接口，可 Mockito mock），`refreshService` 为包级私有（同包测试可直接调用），视图是纯内存 `ConcurrentHashMap`；`ServiceInstance` 提供 `addMetadata` / setters，便于构造实例。4 个 handler 继承 `SimpleMessageHandler`，`handle(Object, ChannelHandlerContext)` 当前为示例/占位实现（只组装 Map、打日志，不真正写 ctx），故 `handle(null, null)` 即可覆盖主路径。

## Goals / Non-Goals

- Goals：本轮覆盖 manager 包核心 + 4 个 handler，量化提升覆盖率；锁定行为契约；不改生产代码。
- Non-Goals：不测 `BalanceLoginHandler`（虚拟线程 executor + protobuf 链路，留后续批次）；不改生产代码、不启用 80% check、不动 wrapper / 插件 / CI。

## Decisions

### D1 · 测试落点与构造策略

测试类放被测类**同包**（`...balanceserver.manager` / `...balanceserver.handler`），可直接调用包级私有 `refreshService`。`ServiceDiscovery` 用 `mock(ServiceDiscovery.class)`；`ServiceInstance` 用真实对象 + `addMetadata("tcpReady", "true")` 等，SHALL NOT 全量 mock 值对象（避免覆盖率注水）。`ServerManager` 用真实实例，让 `ServerInfo`、`ServerIdAllocator`、`ServiceRefreshListener` 一并被真实调用链覆盖。

### D2 · 覆盖的关键分支

`refreshService`：tcpReady 过滤（true / false / 缺失 / 大小写）、`computeIfAbsent` 复用 ID、消失实例清理（按 `serviceName@` 前缀）、`resolveMaxLoad`（合法 / 空 / 非法文本回落 100）、`resolveServerType`（metadata 优先 + `normalizeServerType` 的 `_SERVER` / `-server` / 连字符归一化）、`buildServerName` / `instanceKey`。`init` / `shutdown`：`getHealthyInstances` / `subscribe` / `unsubscribe` 抛异常时的兜底分支。查询类：`getServerStatus` / `getServerHealthStatus` 的 null 分支、健康判定 30s、`getServersByType`、两个 `getLeastLoadedServer*` 的 running / maxLoad 条件。

### D3 · handler 占位实现的测试边界

4 个 handler 的 `handle` 只做日志与 Map 组装，测试 SHALL 断言「不抛异常 + `getMessageId` / `getName` / `getLogger` 契约 + 空视图与有视图两条路径」，并注明这是对占位实现的形态锁定，不代表真实下行协议已验证。`HealthCheckHandler` 需要带 `serverId` 属性的 Netty 上下文 mock（其 `handle` 读 `ctx.channel().attr(...)`），其余 handler 传 mock ctx 即可。另补 `SendGateAddressTask` / `BalanceShutdownTask` 两个具名 Runnable 的转发测试，用 Mockito 验证委托调用。

### D4 · 格式与门禁

新文件 CRLF 行尾、中文 Javadoc、import 三组分组、无通配符 import、4 空格 / 120 行宽；`src/test` 豁免 A10 与 Java 源文件规模，但 `check_all.py` 的 spotless（ratchet）、checkstyle、编码与注释语言门禁仍生效。定向测试用 `-Dtest=`，SHALL NOT 用全量 `mvn test` 代替；覆盖率对比用 `jacoco.csv` 的 INSTRUCTION_MISSED / COVERED 汇总。

## Risks / Trade-offs

- [handler 是占位实现，覆盖率提升不等于业务路径验证] → 在测试类注释与任务证据中显式说明，SHALL NOT 宣称下行协议已覆盖。
- [并发容器 / volatile 字段的测试稳定性] → 测试只走单线程调用链，SHALL NOT 引入并发断言改变生产线程模型。
- [覆盖率提升后仍不足 0.80] → 留待后续批次，不静默改阈值。

## Migration Plan

1. 写 5 个测试类，跑定向 `-Dtest=` 测试。
2. `./mvnw verify` 生成新报告，对比覆盖率并记录增量。
3. `check_all.py` 12 步、`openspec validate`、勾选 tasks、本地 commit。

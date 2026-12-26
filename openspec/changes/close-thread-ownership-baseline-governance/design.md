# Design

## Context

批 O 归档后 `thread_ownership_allowlist.txt` 剩 32 条：16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，11 条为「存量业务态并发保护（登记基线，留后续逐批销项）」，5 条为「进程级注册表 / 全局单例（跨线程共享，待逐批销项）」。用户先选 common 9 条，实测判定为框架层真实跨线程边界并改做小模块合并 6 条；本轮实测剩余 16 条「可销项」后，用户裁定收口基线治理。

实测依据（逐文件）：

| 组 | 文件 | 框架边界证据 |
|---|---|---|
| common 9 | `ServerConnectionManager` / `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` | Netty 连接虚拟线程、Nacos 订阅回调、心跳调度线程共同读写；`ServerConnectionManager` 注释「启动线程写、关闭线程取消，属跨线程发布，保留 volatile」 |
| common 9 | `InMemoryGateTokenService` / `NacosServiceDiscovery` / `CaffeineCacheService` / `SerializerFactory` / `RedisStore` | 跨实例静态共享、订阅回调写 consumer 表、多 battle 线程读过期表、DCL 单例且注释写明 SHALL NOT 删除 volatile、compat 内存 Redis 模拟 |
| robot 7 | `NettyRobotClient` / `NacosServiceWatcher` / `RobotClientManager` | 13 个 volatile 字段逐条注明跨线程发布；`synchronized` + `notifyAll()` 等待/唤醒；重连任务线程 `compareAndSet` |
| robot 7 | `RobotClient` / `RobotPlayer` / `ReconnectFlagAllocator` / `RobotReconnectTask` | 机器人状态与重连标志由上述执行器线程共享，`RobotGlobalActorRuntime` 注释明确三类执行器收敛改写留后续子批 |

`check_thread_ownership_no_lock.py` 的 `evaluate` 只按 `rel_key` / `scope` / `allowed_apis` 判定，不读 `reason` 区分条目类型；4 处既有语义锁断言 `allowlist.contains("框架自身线程模型 / 跨线程命令队列")` 与 32 条计数在订正后仍 GREEN。因此订正 reason 不改变任何门禁判据或计数，只是把治理时的误分类纠正为规则 3 第 1 类。

## Goals / Non-Goals

**Goals**：16 条 reason 订正；规则 5 正文与 §7 现状口径同步；新增 1 个 `src/test` 语义锁把分类口径变成可判定执行点；32 条、DI 283 点、投递 8 条、`refs=155` 等门禁计数零变化；`openspec validate --strict` 与 `--specs` 通过。

**Non-Goals**：不改 `src/main` 任何 Java 文件；不销任何基线条目；不改任何 CI 门禁脚本或其判据；不启动框架线程模型收敛改写；不改 `check_all.py` 步骤、其它基线文件与 5 个 `.proto`。

## Decisions

### D1 只订正 `reason`，不动 `rel_key` / `scope` / `allowed_apis`

16 条逐行把第 4 字段替换为既有 16 条框架边界的同一 reason 文本，前三字段逐字保留。基线仍是「只减不增」的有限文件集，`STALE` 强制销项、`allowed_apis` 子集校验与契约作用域交叉校验都不变；SHALL NOT 借订正之机放宽任何门禁或删条目。

### D2 规则 5 正文订正 + §7 追加现状小节

规则 5 现写「存量 87 条 SHALL 逐批收口销项，SHALL NOT 写成『全库已零锁』」。87 条已收口至 32 条且全为合法边界，前半句已过时，改为「存量 87 条已逐批收口至 32 条，剩余 32 条全部为规则 3 第 1 类框架合法边界，SHALL NOT 再按可销项 reason 登记」；「SHALL NOT 写成『全库已零锁』」逐字保留（32 条仍是登记中的并发保护）。§7 保留 2026-11-28 历史描述，仅在末尾追加现状小节，遵循「只增不改留档」。

### D3 用 `src/test` 语义锁作为执行点

新增 `ThreadOwnershipBaselineClosureContractTest`（`common/src/test/.../thread/`）：断言 32 条基线的第 4 字段 SHALL 全部等于框架合法边界 reason、两种旧可销项 reason SHALL 零命中、`assertEqualsCount(..., 32, ...)`、以及 `check_thread_ownership_no_lock.py` 的 `UNDECLARED_API` / `STALE` / `CONTRACT_SCOPE_CHANGED` 判据字符串 SHALL 保留。按「文档类约束必须有强制执行点」的约定，收口结论不靠文档自述生效。

### D4 Risks / Trade-offs

- **不是「全库已零锁」**：32 条框架合法边界仍登记并发保护，规则 5 的禁令继续有效；本 change 只纠正分类，SHALL NOT 被解读为允许新增业务态并发保护。
- **框架收敛改写未消失**：common 9 / robot-client 7 需要把 Netty 连接 / 订阅回调 / 心跳 / 重连执行器收口到单 owner 命令通道，属独立的框架线程模型重构（与 `RobotGlobalActorRuntime` 注释里的「后续子批」对应），SHALL 另开 change 论证，SHALL NOT 在本轮顺手改。
- **reason 不参与门禁判定**：订正后语义锁与门禁仍全绿，正是「零变化」的预期；真红验证靠新增语义锁的 S1 断言，而非现有门禁。

## Architecture Principles Compliance

- **A1**：把框架层真实跨线程边界与业务运行态容器区分开，口径与规则 3 一致。
- **A10**：新增语义锁一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 9 步与本批新增语义锁。

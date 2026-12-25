# Design

## Context

批 H 归档后 `thread_ownership_allowlist.txt` 剩 62 条（process 56 / battle 3 / tcpsession 3）。按 reason 分：28 条「存量业务态并发保护」、17 条「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」、16 条「进程级注册表 / 全局单例」、1 条「进程级配置表」。17 条框架合法边界按 `线程归属与零额外加锁规则.md` §3 规则 3 属基础设施层，SHALL NOT 销项。

`common` 模块 3 张装配期注册表实测（另有 `MessageHandlerManager` 因门禁冲突留后续，见 Risks）：

1. `ThreadedMessageRouter`：单字段 `handlers`，`registerHandler` 装配期写，`handleMessage` 运行期只读。
2. `MessageDeserializerRegistry`（`ProcessDao`）：静态 `REGISTRY` 与 `MESSAGE_ID_TO_MODULE`，`register(module, msgId, deserializer)` 用 `putIfAbsent` 建模块表。实测生产代码零 `register` 调用（仅 `MessageDeserializerFactory` 读 `getDeserializer` / `getSupportedMessageIds`），是历史遗留可写注册表；`MessageDeserializerScanner` 使用自身 `byModule` 局部表。
3. `ServiceInstance`：`metadata` 由构造器 `new ConcurrentHashMap<>()` 或 `new ConcurrentHashMap<>(metadata)` 构造；`addMetadata` 在 `VirtualThreadNettyServer.registerToNacos` 的 `serviceRegistry.register(serviceInstance)` 之前完成；`getMetadata()` 被 `NacosAwareConnector` / `NacosServiceDiscovery` / `NacosServiceRegistry` 读，`setMetadata` 只在构造新实例时调用。发布后无写入口。

批 F（`2026-12-25-demote-scene-config-registry-containers`）已给出样板：7 个构造期加载表的 `register*` 生产调用点为零、写只在构造器内发生，直接换 `HashMap` 且字段保持 `final`，无需快照整体替换。

## Goals / Non-Goals

**Goals**：3 表零 `ConcurrentHashMap` / `putIfAbsent`；写路径与发布时序不变；销 3 条基线（62 → 59）；对外 API、日志键与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动其余 59 条登记文件与 17 条框架合法边界；不改 `MessageHandlerScanner` / `MessageDeserializerScanner` 的注册时序、`GateNettyServer` 注册入口、`VirtualThreadNettyServer` 的 Nacos 注册流程；不改任何 DI 构造点或门禁脚本判据（除本批销项）。

## Decisions

### D1 直接换 HashMap，字段保持 final / static final（主线）

3 张表按批 F 样板把 `ConcurrentHashMap` 换成 `HashMap`：`import java.util.concurrent.ConcurrentHashMap` 收敛为 `java.util.HashMap`（已有则只删），`new ConcurrentHashMap<>(metadata)` → `new HashMap<>(metadata)`。字段的 `final` / `static final` 保持不变。

### D2 `putIfAbsent` 改为装配期单线程下等价的 get + put

`MessageDeserializerRegistry.register()` 的 `putIfAbsent` 是 `ConcurrentHashMap` 专有 API。装配期注册由单线程串行完成（扫描器逐个注册），可改为：
```
Map<...> moduleDeserializers = REGISTRY.get(module);
if (moduleDeserializers == null) { moduleDeserializers = new HashMap<>(); REGISTRY.put(module, moduleDeserializers); }
```
行为与「不存在则建模块表、存在则复用」逐字等价；`MessageDeserializerRegistry` 生产零 `register` 调用，改动不影响运行期读接口。

### D3 ServiceInstance 的 metadata 发布后只读

`addMetadata` 只在 `serviceRegistry.register(serviceInstance)` 之前调用，`getMetadata()` 返回内部 map 后由 Nacos SDK / 连接方只读。降级为普通 `HashMap` 后写入仍全部在实例发布前完成，读侧只见完整 map；SHALL NOT 以「SDK 可能持有引用」为由回添并发容器。`setMetadata` 目前把传入 map 直接赋给字段，本批不改其语义（调用点只在构造新实例时传 SDK 的只读快照）。

### D4 路线图与回滚

按 2 个子批推进：① 3 表降级、销 3 条基线、语义锁计数适配；② 语义锁 / 真红 / 回归 / 归档。每子批独立跑 `common` 全量测试 + 全 14 步门禁 + 本地 commit。回滚按 `git revert` 单个子批 commit；恢复 `ConcurrentHashMap` 会被第 3 步 `UNDECLARED_API` 与语义锁真红拦截。

## Risks / Trade-offs

- **`MessageDeserializerRegistry.register` 生产零调用**：静态注册表当前由 `MessageDeserializerScanner` 的局部 `byModule` 表承载，REGISTRY 一般为空。降级不改变这一事实，SHALL NOT 顺手删除注册表或改 scanner 语义（属后续死代码治理批次）。
- **`getMetadata()` 暴露内部 map**：Nacos SDK 与各调用方拿到的是同一 `HashMap` 引用，但全库无发布后写调用点（实测 `addMetadata` 生产调用仅在 `VirtualThreadNettyServer` 注册前、`setMetadata` 仅在构造新实例时）。SHALL 在 design 如实登记该暴露面，不声称已做防御性拷贝。
- **`putIfAbsent` 的并发语义**：原实现用 `putIfAbsent` 处理「并发注册同一 namespace」，本批论证装配期单线程后改 `get` + `put`；若后续出现运行期动态注册，SHALL 走 command 通道收口，SHALL NOT 恢复并发容器。
- **`MessageHandlerManager` 门禁冲突**：该文件声明 `TcpSessionDao` 而 `scope_of()` 按包路径判 process，登记在 `thread_ownership_contract_scope_allowlist.txt`；改动即触发 `CONTRACT_SCOPE_CHANGED`，按规则 7 须对齐契约声明并销项。实测改为 `ProcessDao` 后 J10 检出新跨族目标（`UNDECLARED_CROSS_SCOPE_TARGET MessageHandlerManager refs=4`，`refs` 155 → 159），且 `CommonLayerContractTest` 的 TCP 会话链清单要求它声明 `TcpSession*` 契约；与「门禁值不变」冲突。本批回退该文件的全部改动，留专门批次。
- **未收口项**：其余 59 条基线（含 17 条框架合法边界与 `MessageHandlerManager`）、`SerializerFactory` 的 DCL volatile（源码注释明确 SHALL NOT 删除）、配置下发命令化与 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag，SHALL 在 follow-up 如实登记为后续批次。

## Architecture Principles Compliance

- **A1**：进程级 / 会话级注册表由唯一 owner 在装配期独占写入，运行期只读。
- **A6**：沿用 C++ 单主线程语义，不引入 Java 自造的并发兜底。
- **A10**：不新增顶层类型、不改 DI 构造点，一文件一主体与 J1~J10 判据保持。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 步与本批新增语义锁。

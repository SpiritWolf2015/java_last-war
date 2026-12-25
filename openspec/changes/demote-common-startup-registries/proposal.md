# Proposal

## Why

批 H（`2026-12-25-confine-server-manager-containers`）已把 `ServerManager` 两表降级并销 1 条基线（63 → 62）。剩余 62 条中 17 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 属合法基线、SHALL NOT 销项。`common` 模块有 3 张成体系的装配期注册表仍登记 `|process|ConcurrentHashMap|`：`ThreadedMessageRouter`、`MessageDeserializerRegistry`（静态 REGISTRY）、`ServiceInstance`（metadata 载体）。实测写路径全部发生在启动装配期：`registerHandler` 在扫描注册期调用；`MessageDeserializerRegistry.register` 生产零调用（仅静态读接口被 `MessageDeserializerFactory` 使用）；`ServiceInstance.addMetadata` 在 `serviceRegistry.register(...)` 之前由 `VirtualThreadNettyServer` 完成，之后只读。批 F 已给出「构造期加载表直接换 HashMap、字段保持 final」的销项样板。本 change 按该样板收口 3 张表并销 3 条基线（62 → 59）。`MessageHandlerManager` 同为装配期注册表，但改动它会触发规则 7 的 `CONTRACT_SCOPE_CHANGED`（声明 `TcpSessionDao` 而 `scope_of()` 判 process），改契约声明又会令 J10 检出新跨族依赖（`refs` 155 → 159）；本批不动，留专门批次。

## What Changes

- **3 表降级**：`ThreadedMessageRouter` / `MessageDeserializerRegistry` / `ServiceInstance` 的 `ConcurrentHashMap`（含嵌套表与 `new ConcurrentHashMap<>(metadata)` 防御性拷贝）改为普通 `HashMap`，`import` 收敛；`MessageDeserializerRegistry` 的 `putIfAbsent` 改为装配期单线程下等价的 `get` + `put`。对外 API、方法签名与日志键逐字保留。
- **不改扫描顺序与 DI 构造点**：不改 `MessageHandlerScanner` / `MessageDeserializerScanner` 的注册时序，不改任何 `@Provides` / `@Inject` 构造点；`ServiceInstance` 的 `getMetadata()` 仍返回内部 map，但发布后只有读，SHALL NOT 新增运行期写入口。
- **基线销 3 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 3 个文件的登记条目，62 → 59；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 62 → 59；新增批 I 语义锁，把「回添并发容器 / 回添基线条目」「恢复 `putIfAbsent` 或改空门禁判据」三类回退变成真红。
- **本 change 不做**：不动其余 59 条基线登记文件（含 17 条框架合法边界与 `MessageHandlerManager`）；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、命名空间分表规则、协议线格式与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `common-startup-registry-demotion`：定义 3 张装配期注册表 SHALL 由普通 `HashMap` 持有、写 SHALL 只发生在启动装配期、线程归属基线 SHALL 只减不增销 3 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`common` 的 3 个文件、`scripts/ci/thread_ownership_allowlist.txt`（销 3 条）、既有语义锁断言适配、新增 `CommonStartupRegistryDemotionContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=59 used=59 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型与方法体局部变量类型变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由唯一 owner 独占）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 容器形态与基线销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

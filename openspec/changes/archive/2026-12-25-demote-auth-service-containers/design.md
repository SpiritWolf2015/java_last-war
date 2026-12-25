# Design

## Context

批 K 归档后 `thread_ownership_allowlist.txt` 剩 52 条，其中 16 条为框架合法边界（reason 含「框架自身线程模型 / 跨线程命令队列」），按 `线程归属与零额外加锁规则.md` §3 规则 3 SHALL NOT 销项。本批只处理 `login-server/com/gzc/just/play/last/war/loginserver/service/AuthService.java|process|AtomicLong,ConcurrentHashMap|` 一条。

实测 `AuthService`（368 行，`implements ProcessService`）：

- 4 个并发容器字段，声明类型均为 `Map<...>`：`userCache`（用户名 → `UserInfo`）、`emailToUsername`（邮箱 → 用户名）、`loginSessions`（用户 ID → `LoginSession`）、`resetRequests`（邮箱 → `PasswordResetInfo`）。
- 1 个 `private final AtomicLong userIdGenerator = new AtomicLong(100000)`，2 处 `incrementAndGet()`：`createUser` 与 `register`。首次返回 100001，与 `UserInfo(Long userId, ...)` 的装箱参数配合。
- 全库生产调用点 8 处：`LoginMessageHandler` / `LogoutMessageHandler` / `PasswordResetHandler`（3 处）/ `RegisterMessageHandler` / `TokenValidationHandler` 共 7 处 `authService.*`，全部位于批 K 新增的 `handleInOwnerThread`；`LoginRuntimeBootstrap.start()` 的 `authService.init()` 1 处在启动期。`getOnlineUserCount` / `getTotalUserCount` 只有测试调用。
- 批 K 接线实证：`LoginAuthCommand.execute()` 调 `sink.handleInOwnerThread(message, ctx)`；5 个 handler 的 `handle()` 投递 `globalActor.submit(new LoginAuthCommand(this, message, ctx))`；`LoginRuntimeBootstrap` 在 `initializeGraph()` 之后对 5 个 handler 调 `setGlobalActor(graphEntry.getGlobalActor())`，图内实例是 `LoginGlobalActorRuntime extends ProcessGlobalActorRuntime`（线程名前缀 `vt-login-global-actor-`，无 tick 节拍、只跑命令队列）。
- `AuthService` 未登记在 `thread_ownership_contract_scope_allowlist.txt`，不改 `implements ProcessService`，故不触发规则 7 的 `CONTRACT_SCOPE_CHANGED` / `CONTRACT_SCOPE_MISMATCH`。

结论：写路径已由唯一 owner 线程独占，容器降级与批 C（`BattleSessionRegistry`）、批 F（10 张配置表）同形态，无需新增命令类、窄接口或装配接线。

## Goals / Non-Goals

**Goals**：`AuthService` 零 `ConcurrentHashMap` / `AtomicLong`；ID 起点、首次取值与递增方向等价；销 1 条基线（52 → 51）；对外 API、日志键、消息 ID 与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 `SDKConnector` 与其余 51 条基线；不改 `LoginSingletonModule` / `LoginProcessGraphEntry` 的 DI 构造点；不改 `check_all.py` 判据或基线计数口径（除本批销项）；不改 handler 命令化形态。

## Decisions

### D1 直接降级，不新增命令

批 K 已完成跨线程收口，本批只做「把并发保护形态换成单 owner 形态」。按规则 4「越界写入缺口走 command 通道收口，不得用恢复并发容器替代」的反向应用：已无越界写入时，SHALL NOT 保留并发容器作为永久兜底。字段声明类型保持 `Map`，只改初始化表达式与 import，方法体零改动，把 diff 降到最小。

### D2 ID 序列保持语义等价

`private long userIdGenerator = 100000;` + 2 处 `++userIdGenerator`（前置递增，先加再用），与 `new AtomicLong(100000).incrementAndGet()` 的首次 100001、后续单调 +1 完全一致。去掉 `final`（普通 `long` 需自增）；装箱仍由 `Long userId = ++userIdGenerator;` 完成，`UserInfo(Long, ...)` 签名不变。SHALL NOT 改为「从 100000 开始返回」或从 `userCache.size()` 推导，避免改变示例用户与自动创建用户的 ID 序列。

### D3 注释与规则 29

4 个字段注释保持中文并补充「仅由登录服全局 actor 线程读写」；`userIdGenerator` 注释改为「用户 ID 生成器（单 owner 线程独占，起点 100000）」。不改日志模板（仍为英文）与日志键。

### D4 语义锁与真红

新增 `AuthServiceContainerDemotionContractTest`（放在 `login-server/src/test/.../service/`），三段判据：S1 扫描 4 字段 + import + 基线 51 条且目标条目销项；S2 复核 7 个 `authService` 调用点只在 `handleInOwnerThread`、5 个 `handle()` 只投递 `LoginAuthCommand`、`init()` 在启动期；S3 复核第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 283 点与 `refs=155` 不变。真红用 5 场景：基线绿、回添并发容器/基线条目、恢复就地调用、追加投递基线条目、字节级恢复后绿。

### D5 Risks / Trade-offs

- **启动期初始化**：`authService.init()` 由 `LoginRuntimeBootstrap.start()` 在启动单线程调用，早于 Netty 绑定与连接线程；`initSampleUsers()` 写 4 个容器与 `userIdGenerator`，与普通 `HashMap` / `long` 无并发冲突。该时序 SHALL 在语义锁中锁定。
- **降级后的正确性依赖批 K 命令化**：若后续有人把 `AuthService` 调用点移出 owner 线程，普通 `HashMap` 不再兜底；由 S2 语义锁与第 3 步门禁共同拦截，SHALL NOT 回添并发容器。
- **示例实现边界**：`AuthService` 的缓存是进程内示例态（无持久化），降级不改变对外结果 Map 的键与值、不改变日志键。
- **未收口项**：`SDKConnector` 的 `AtomicInteger,ConcurrentHashMap`、central 13 条、common 9 条、robot-client 7 条、gate-server 1 条、all-in-one 2 条、scene-server 2 条与 16 条框架合法边界，SHALL 在 follow-up 如实登记。

## Architecture Principles Compliance

- **A1**：`AuthService` 运行态由登录服全局 actor 线程独占，跨线程只经具名命令。
- **A6**：去掉 Java 自造的并发容器与原子类兜底。
- **A10**：不新增类型，一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。

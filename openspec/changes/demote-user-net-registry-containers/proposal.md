# Proposal

## Why

批 C（`2026-12-24-demote-battle-session-registry-containers`）已把 `BattleSessionRegistry` 三字段降为普通 `HashMap` 并销 1 条基线（85 → 84）。路线图批 D 为 `UserNetRegistry`（含 `getUserNetInfo` 2 处）。实测该注册表两字段仍是 `ConcurrentHashMap`，且其读写并未像战斗会话表那样命令化：写路径散落在 `handler/` 连接线程（`NotifyUserNetInfoChangeHandler` / `NotifyUserOnlineHandler` / `GSUserOfflineHandler` / `NotifyUserOfflineHandler`），读点散落在连接线程（`AskEnterBattleHandler` / `ReportGCMsgHandler` 的 guid 反查）、battle 线程（`BattleService` 2 处 `getUserNetInfo`、`BattleMessageOutbound`）与出站路由。`process-global-actor` spec 要求进程级注册表读写 SHALL 只发生在全局线程，因此直接降级容器会留下真实的跨线程并发写。本 change 先把主要读写入口经具名 `ProcessGlobalCommand` 收口到全局 actor 线程，再把两字段降为普通 `HashMap` 并销 1 条基线（84 → 83）。

## What Changes

- **读面命令化**：新增进程级窄接口与具名 `ProcessGlobalCommand` 类，把 `handler/` 层网络信息更新 / 离线清理 / guid 反查与分发、`BattleService` 的 2 处 `getUserNetInfo` 出站读点收口到全局 actor 命令体内；连接线程只做反序列化 + 投递命令，`submitGlobalCommand` 不在第 13 步 `DISPATCH_NAMES` 内，SHALL NOT 抬高投递基线 `calls`。
- **两字段降级**：`UserNetRegistry` 的 `guidToNetInfo` / `netInfoToGuid` SHALL 由 `ConcurrentHashMap` 改为普通 `HashMap`，`import` 同步收敛；9 个对外 API 与方法体逐字不变。
- **基线销 1 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `UserNetRegistry.java|process|ConcurrentHashMap|` 条目，84 → 83；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配 5 个既有源码语义锁的基线计数断言 84 → 83；新增批 D 语义锁，把「恢复并发容器」「回添基线条目」「恢复连接线程就地读写」三类回退变成真红；测试夹具经 `ImmediateCommandAnswer` 让命令同步执行以保持定向测试可验证。
- **本 change 不做**：不动 `GateServerManager` / 其余 83 条基线登记文件；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改协议线格式、消息 ID、战斗数值与 C++ 对齐结论。`BattleMessageOutbound` 的 `getUserNetInfo` 只读路径由 20+ 处 battle 内单播调用面共享、命令化会改变下行时序与 boolean 返回语义，SHALL 在 design Risks 如实登记为后续「出站命令化」批次，不写成已收口。

## Capabilities

### New Capabilities

- `user-net-registry-global-actor-demotion`：定义用户网络索引表的读写 SHALL 由全局 actor 命令体独占、两字段 SHALL 为普通 `HashMap`、线程归属基线 SHALL 只减不增销项，以及既有对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor` / `thread-ownership-no-lock` / `cross-thread-dispatch-only` / `battle-session-registry-container-demotion` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 `process/UserNetRegistry.java`（字段与 import）、`process/EnhancedBattleSessionManager.java`（实现新窄接口并在 owner 线程内承接读写）、新增若干具名命令类与进程级窄接口、6 个 `handler/*Handler.java`、`process/BattleService.java`（2 处）、`scripts/ci/thread_ownership_allowlist.txt`（销 1 条）、既有语义锁与测试夹具适配、新增 `UserNetRegistryDemotionContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=83 used=83 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、方法签名与新增命令类属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由全局 actor 独占，跨线程只经命令队列）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、`@BattleScope` 单轨 DI、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

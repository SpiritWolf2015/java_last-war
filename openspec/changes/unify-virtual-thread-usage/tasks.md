## 1. A 类：业务代码直接 startVirtualThread

- [x] 1.1 `LoginMessageHandler:103` → 持有 `VirtualExecutors.newVirtualPerTaskExecutor("login-bsaddr")`，
      `handle` 中用 `submit` 下发 BS 地址列表
- [x] 1.2 `BalanceLoginHandler:81` → 持有 `VirtualExecutors.newVirtualPerTaskExecutor("balance-gateaddr")`
- [x] 1.3 两个 handler 的任务体加 `try/catch` 记录业务日志（异常不再落到默认 handler）
- [x] 1.4 两个 handler 增加 `@PreDestroy` 关闭各自 executor
- [x] 1.5 `NettyRobotClient:378` / `:848` → 改用 `VirtualExecutors`（命名如 `robot-send` / `robot-connect`），
      并补异常兜底与关闭路径
- [x] 1.6 `AllInOneRobotConfig:39` → 改用 `VirtualExecutors`（命名如 `allinone-robot`）
- [x] 1.7 `RobotClientApplication:77` 关闭钩子：按决策 3 记录为已知例外（已显式命名），
      在代码注释中标注"框架自身线程模型，不走 VirtualExecutors"

## 2. B 类：业务代码自建 virtual-thread executor

- [x] 2.1 `AsyncPersistenceManager:28` → `VirtualExecutors.newVirtualPerTaskExecutor("central-async-persistence")`
      （保留已有 `@PreDestroy`）
- [x] 2.2 `SDKConnector:51` → 同上，命名 `login-sdk`（保留已有 `@PreDestroy`）
- [x] 2.3 `MessageBus:39` → 命名 `message-bus`（保留已有 `shutdown()`）
- [x] 2.4 `GuildManager:60` / `InventoryManager:64` / `QuestManager:38` → 逐个替换并核对关闭路径
- [x] 2.5 `AsyncTaskExecutor:26-27` / `VirtualThreadManager:23` → 逐个替换；若被高频复用，
      先只补线程命名，创建方式改动单独评估

## 3. C 类：明确不改

- [x] 3.1 在 `.codebuddy/rules/虚拟线程使用规则.md` 的例外清单中补全 `common/thread` 基础设施、
      `ClientSession` / `ServerSession` processingThread、`BattleActorRuntime`、`MessageBroadcaster`，
      并加入 `RobotClientApplication` 的关闭钩子

## 4. 单测

- [x] 4.1 断言 `VirtualExecutors.newVirtualPerTaskExecutor(name)` 产生的线程名以 `vt-<name>-` 为前缀
- [x] 4.2 `LoginMessageHandler` / `BalanceLoginHandler` 的 executor 在 `@PreDestroy` 后不再接受新任务
- [x] 4.3 任务体抛异常时 SHALL 被 `try/catch` 记录（可用日志附加器或 spy 验证不向外抛）

## 5. 回归

- [x] 5.1 `mvn -pl login-server -am test`、`mvn -pl balance-server -am test` 通过
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.4 重启 all-in-one + 端到端探针：登录链路能收到 BS 地址列表并进入下一跳
      （线程名在日志/dump 中可归因）
- [ ] 5.5 Unity 客户端复测：登录 → 匹配 → 选英雄 → 加载 → 进战斗

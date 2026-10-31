## Context

all-in-one 用 `@ComponentScan(basePackages = {…})` 覆盖 8 个包，把 scene / gate / login / central / balance
五个服务的配置类全部装进同一个 Spring 容器。而 `ServerConnectionManager` 是**角色专属**的：

| 配置类 | `@Bean` 方法 | 实例 |
|---|---|---|
| `SceneConnectionManagerConfig` | `sceneConnectionManager(...)` | `new ServerConnectionManager("scene", …)` |
| `GateConnectionManagerConfig` | `gateConnectionManager(...)` | `new ServerConnectionManager("gate", …)` |
| `CentralConnectionManagerConfig` | `centralConnectionManager(...)` | `new ServerConnectionManager("central", …)` |

独立部署时每个进程只有一个实例，按类型注入没问题；all-in-one 聚合后变成三个同类型 bean，按类型注入即歧义。
这解释了为什么这个缺陷只在聚合场景暴露，也解释了为什么它此前一直没被发现——单模块测试覆盖不到。

### 项目已有的正确写法

构造器注入 + `@Qualifier(XxxConnectionManagerConfig.BEAN_NAME)`：
`SceneServerConnector`、`GateServerConnector`、`CentralServerConnector`、`SceneCfgSyncService`。
字段注入也带 `@Qualifier`：`BattleService`、`BattleMessageService`、`GateNettyServer`。

### 全量排查结果

对全库 `ServerConnectionManager` 的注入点做排查（含字段/构造器参数，向上看 4 行内是否有 `@Qualifier`）：

- 生产代码**只有 1 处**缺失：`BattleSyncAllBattleInfoService.java:34`。
- `SceneCfgSyncService.java:48` 的字段虽无注解，但它是构造器注入（构造器参数 `:68` 带 `@Qualifier`），安全。
- `NacosAwareConnector` 的注入已带 `@Qualifier`。
- 测试类中的同类字段是 mock，不经 Spring 按类型解析，不受影响。

因此修复范围收敛为单点，不需要改动配置类或做大规模重构。

## Goals / Non-Goals

**Goals:**

- 消除 all-in-one 启动时的 `ServerConnectionManager` 注入歧义。
- 以**真实冒烟启动**作为验收（编译与单测覆盖不到 bean 歧义）。
- 沉淀约束：聚合场景下同类型多实例必须 `@Qualifier`。

**Non-Goals:**

- 不合并三个 bean——角色专属是正确设计。
- 不加 `@Primary`——会让其它按类型注入的位置静默取到错误角色实例，比报错更危险。
- 不改业务逻辑。

## Decisions

**决策 1：加 `@Qualifier` 指向本角色的 bean，而不是加 `@Primary` 或合并**

`@Primary` 看似改动最小，但会让**所有**按类型注入的位置静默取到同一个（scene 的）实例——
central / gate 侧如果将来出现未加 `@Qualifier` 的注入点，就会用错连接管理器而不报错，属于掩盖问题。
`@Qualifier` 明确指定实例，与项目已有写法一致，且独立部署时该 bean 唯一，不会引入新问题。

**决策 2：保留 `@Autowired(required = false)` 的语义**

该字段原本 `required = false`（某些测试或轻量上下文里没有这个 bean 也不失败）。
加 `@Qualifier` 不改变这一点：有 bean 时按名字取、没有时不注入。不加 `@Primary` 也符合这个语义。

**决策 3：验收必须包含冒烟启动，而不是只跑单测**

bean 歧义是**容器启动期**问题，现有 1000+ 单测没有「同一容器里三个同类型 bean 按类型注入」的场景，
所以测试全绿不代表修好了。本 change 明确要求：改完后真正拉起 all-in-one 并确认启动成功，
若冒烟暴露新的歧义点则在本 change 内继续修（迭代到能起来为止）。

**决策 4：只在 spec 沉淀约束，不做额外重构**

排查显示只有 1 处漏写，说明这不是系统性失控。把「同类型多实例必须 `@Qualifier`」写进 spec 即可，
不做跨模块的配置重构（风险与收益不成比例）。

## Risks / Trade-offs

- **[`@Qualifier` 名字写错]** → 用 `SceneConnectionManagerConfig.BEAN_NAME` 常量而非字符串字面量，编译期即能发现；
  冒烟启动会验证解析成功。
- **[独立部署受影响]** → 独立部署时该 bean 唯一，`@Qualifier` 精确匹配，不影响；以全模块测试验证。
- **[冒烟暴露更多歧义]** → 决策 3 已纳入计划：迭代修复，若范围扩大到需重构配置则另开 change。
- **[冒烟依赖外部环境]** → 需要 Nacos（127.0.0.1:8848）与 SQLite；冒烟前先确认 Nacos 可达。

## Migration Plan

1. 给 `BattleSyncAllBattleInfoService.serverConnectionManager` 加 `@Qualifier(SceneConnectionManagerConfig.BEAN_NAME)` 与 import。
2. 全模块 `mvn clean install -DskipTests` 编译。
3. 全模块 `mvn test`。
4. **冒烟启动 all-in-one**：确认出现 `Started AllInOneApplication`；若失败，按日志修复下一个歧义点并重复。
5. 停止冒烟进程（按 PID 精确停止，不批量杀 java）。
6. 回滚：单文件注解改动，`git revert` 即可。

## Open Questions

无。修复点唯一、写法与项目既有实践一致。若冒烟发现更多歧义，会在本 change 内记录并处理。

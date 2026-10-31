## Why

在 resolve-cross-module-duplicate-classes 的冒烟验证中尝试启动 all-in-one，**启动失败**：

```
Field serverConnectionManager in BattleSyncAllBattleInfoService required a single bean, but 3 were found:
  sceneConnectionManager / gateConnectionManager / centralConnectionManager
```

即 all-in-one 用 `@ComponentScan` 聚合 8 个包后，`ServerConnectionManager` 的三个角色专属实例同时进入容器，
而 `BattleSyncAllBattleInfoService` 按类型注入 → 无法唯一解析。

**这不是个体差异，而是聚合场景下的系统性问题**：三个 `@Bean` 分别由
`SceneConnectionManagerConfig`（`new ServerConnectionManager("scene", …)`）、
`GateConnectionManagerConfig`（`"gate"`）、`CentralConnectionManagerConfig`（`"central"`）定义，
各自有 `BEAN_NAME` 常量。项目里**正确处理的地方**都用构造器注入并带 `@Qualifier(XxxConnectionManagerConfig.BEAN_NAME)`——
`SceneServerConnector`、`GateServerConnector`、`CentralServerConnector`、`SceneCfgSyncService` 都是这么写的；
字段注入的 `BattleService`、`BattleMessageService`、`GateNettyServer` 也都带了 `@Qualifier`。

全量排查生产代码后，**只有一处漏了 `@Qualifier`**：
`BattleSyncAllBattleInfoService.serverConnectionManager`（`@Autowired(required = false)` 字段注入）。
其余注入点以及所有测试类都不受影响（测试里的同类字段是 mock，不经过 Spring 按类型解析）。

影响：all-in-one 单进程模式（开发调试首选入口）**当前完全起不来**。独立部署各服务时因为只有一个 bean，
不会触发歧义，所以这个问题只在聚合场景暴露——也正因如此它一直没被发现。

## What Changes

- 给 `BattleSyncAllBattleInfoService.serverConnectionManager` 补
  `@Qualifier(SceneConnectionManagerConfig.BEAN_NAME)`，与同模块其它注入点写法保持一致
  （该服务属 scene-server，应使用 `sceneConnectionManager`）。
- 补对应 `import`（`Qualifier` 与 `SceneConnectionManagerConfig`），按规范 2.3 的三组顺序放置。
- **验收方式升级为冒烟启动**：本次改动必须真正拉起 all-in-one 才算完成（编译 + 单测无法覆盖 bean 歧义——
  现有测试没有按类型解析三个 bean 的场景）。若冒烟暴露新的歧义点，在本 change 内一并修复。

**非目标**：

- 不改三个 `@Bean` 的定义与角色语义（各服务用各自的实例是正确设计，不是要合并成一个）。
- 不给三个 bean 加 `@Primary`——那会让其它按类型注入的位置静默取到错误角色的实例，掩盖而非解决问题。
- 不动 `SharedServerConnectionEventLoopGroup` 等其它 bean（除非冒烟暴露新的歧义）。
- 不改任何业务逻辑。

## Capabilities

- **New Capabilities**：无。
- **Modified Capabilities**：无。本 change 是缺陷修复，不引入新的验收口径
  （但会在 spec 中沉淀「聚合场景下同类型多实例必须 `@Qualifier`」的约束，避免再次漏写）。

## Impact

- **代码**：1 个文件加 1 个注解 + 2 个 import。
- **收益**：all-in-one 单进程模式恢复可用（开发调试主入口）。
- **风险**：`@Qualifier` 指向的 bean 名必须与 `SceneConnectionManagerConfig.BEAN_NAME` 一致；
  独立部署 scene-server 时该 bean 唯一，加 `@Qualifier` 不影响启动。以冒烟 + 全模块测试验证。
- **架构原则（A1–A9）**：不涉及 C++ 语义（A6）、消息路由唯一归属（A7）与线格式（A8）；
  仅修正依赖注入的解析方式。
- **后续**：若冒烟暴露更多同类歧义，在本 change 内一并处理；如范围扩大到需要重构配置，另开 change。

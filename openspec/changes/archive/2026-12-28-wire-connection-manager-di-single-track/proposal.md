# Proposal

## Why

里程碑 B / M2-5 第八个子批：3 个 `XxxConnectionManagerConfig` 的
`new ServerConnectionManager(roleName, sharedEventLoopGroup.getGroup())` 是
按服务器角色具名创建的进程级对象，主 spec S14 明确「运行期值（数据源、配置值、
角色专属连接管理器）SHALL 经 `@BindsInstance` 提供」，因此第七批修订 S19 时
已把它们排除在 `RUNTIME_OWNER_CREATIONS` 之外。本批按第六批已验证的
「`@Component.Builder` + `@BindsInstance` + `@Inject` 有参构造 + 配置类 provision 转发」
形态收口，SHALL NOT 混入有限具名例外集合。

## What Changes

- 新建 `common/connection/ConnectionManagerComponent`（`@Singleton @Component`），
  `@Component.Builder` 以 `@BindsInstance` 绑定 `String roleName` 与
  Netty `EventLoopGroup sharedWorkerGroup`，提供静态 `create(roleName, group)` 入口。
- `ServerConnectionManager` 的既有 `(String, EventLoopGroup)` 构造器加 `@Inject`，
  原 `()` 兼容构造与构造逻辑一字不改；构造器参数由图按类型解析，无需 `@Named`。
- 3 个 `XxxConnectionManagerConfig` 改为 `ConnectionManagerComponent.create(...)` 的
  provision 转发；方法签名、`BEAN_NAME` 与角色名 / 共享事件循环组来源保持不变，
  每次调用仍由图构造独立实例（unscoped binding）。
- 基线 59 → 56（26 runtime-owner + 30 assembly），有限具名例外集合 17 条不变。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「角色专属连接管理器 SHALL 经 @BindsInstance 子图构造」Requirement。

## Impact

- 代码：5 个 Java 文件（1 新增 + 4 修改）、基线、主 spec 与子 change 产物；
  各装配入口的 `xxxConnectionManager(...)` 调用链零改动。
- 门禁：第 18 步基线 59 → 56；第 4 步新增 1 个 `@Inject` 构造点与 2 个
  `@BindsInstance` 锚点（`String` / `EventLoopGroup` 按 JDK / 第三方豁免）；其余 17 步保持绿。
- **BREAKING**：新增构造器注解与图组件属 P1 / P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第八个子批，销 3 条（59 → 56）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。

# Proposal

## Why

里程碑 B / M2-5 第十七个子批：剩余 20 条中 assembly 8 条，按第八批与第十一批
已验证的「`@Component.Builder` + `@BindsInstance` + `@Inject` 有参构造 +
provision 转发」形态，先收口 2 条角色专属 / 启动期值构造边，gate 侧清零。

## What Changes

- 新建 `GateConnectorComponent` 与 `SceneCfgSyncComponent` 两个编译期子图，
  以 `@BindsInstance` 绑定角色专属连接管理器与启动期配置值；
  抽 `SceneNettyServerAccess` 窄接口，使 `binds@` 锚点按第 4 步接口豁免合规。
- `GateServerConnector` 构造补 `@Inject`；`SceneCfgSyncService` 构造补 `@Inject`
  与 4 个 `@Named` 限定符；`GateServerConfiguration` 与 `SceneRuntimeBootstrap`
  改为子图 provision 转发，调用链与配置值来源不变。
- 单轨基线销 2 条（20 → 18），gate 侧清零；主 spec 新增 S32 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「角色专属连接器与配置同步服务 SHALL 经 @BindsInstance 子图构造」Requirement 与 S32 Scenario。

## Impact

- 代码：2 个新增 Java 组件 + 1 个新增窄接口 + 5 个生产类 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步新增 2 个 `inject@` 构造点合规；第 18 步 hits 与 allowlist
  同降 2 条；第 3 步 16 条 / 第 13 步 8 条 / 第 14 步 / 第 15、16、17 步保持绿。
- **BREAKING**：新增构造器注解与图组件属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十七个子批，销 2 条（20 → 18）；全 18 步 exit=0
  （hits=18 / allowlist=18）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

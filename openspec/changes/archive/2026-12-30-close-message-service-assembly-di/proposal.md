# Proposal

## Why

里程碑 B / M2-5 第十八个子批：第十七批验证的 `@Component.Builder` +
`@BindsInstance` 形态可继续收口 scene 显式工厂。`SceneServiceConfiguration`
的两个消息相关工厂方法参数已覆盖全部构造依赖且均声明 `Process*` 契约，
是剩余 5 条 assembly 边中形态最干净的 2 条。

## What Changes

- 新建 `BattleMessageServiceComponent` 与
  `BattleMessageRoutingServiceComponent`，逐工厂方法绑定运行期依赖。
- `BattleMessageService` / `BattleMessageRoutingService` 的有参构造补
  `@Inject`，类注释按单轨目标态订正；`SceneServiceConfiguration` 两个方法
  改子图 provision 转发，方法签名与 `SceneRuntimeBootstrap` 调用链零改动。
- 单轨基线销 2 条（18 → 16），主 spec 新增 S33 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「战斗消息服务装配边 SHALL 逐工厂方法经 @BindsInstance 子图构造」Requirement 与 S33 Scenario。

## Impact

- 代码：2 个新增 Java 组件 + 3 个生产类 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步 `points=351 compliant=292 exempt=59 violations=0`；
  第 18 步 hits 与 allowlist 同降 2 条；第 3 步 16 条 /
  第 13 步 8 条 / 第 14 步 / 第 15、16、17 步保持绿。
- **BREAKING**：新增构造器注解与图组件属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十八个子批，销 2 条（18 → 16）；全 18 步 exit=0
  （hits=16 / allowlist=16）、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

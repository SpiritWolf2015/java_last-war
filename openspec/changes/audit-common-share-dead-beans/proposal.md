# Proposal

## Why

`scene-global-actor-and-di-migration` 的 8.2d-2-2 / 1c-B-3 遗留：common 下 9 个类
（`GameService` / `MessageService` / `MessageBus` / `DistributedLock` / `LoadBalancer` /
`ServerRegistry` / `AsyncTaskExecutor` / `PerformanceAspect` / `DataAccessManager`）
曾被判为「零 FQN import / 零短名引用 / 无接口注入」的疑似死代码，按规则 SHALL 另开 change
**依运行时依赖图实证后**再决定清理，SHALL NOT 仅凭零 Java 引用删除。
1c-B-3 启动实证已修正「这些类仍被 Spring 扫描注册并构成运行时 bean 链」，
并已由 8.2c-8b-1d-3 全部按类 `@Import` 给落点（清注解未删）。

本轮按用户裁定「新开变更处理公共剩余类」+「只实证登记不删」，新建本 change
承接该缺口：**先做运行时 bean 图实证并登记结论，不在本轮删除任何类**。

## What Changes

- 用当前 jar 原配置启动，抓专属实证日志，逐个确认 9 类的「是否被 Spring 实例化 /
  条件是否激活 / 有无运行时业务消费者」
- 厘清这 9 类与配套类（`ServerRegistryService` / `PerformanceMonitor` /
  `VirtualThreadManager` / `SQLiteDataAccessService` / `CacheConfig` 等）构成的 bean 注入图
- 修正 follow-up 里「9 个疑似死代码」的笼统判定，按实证分类登记
- 为后续「删 / 留 / 迁移」子批建立可追溯的约束与门槛（spec delta），而非本轮动手删

## Capabilities

### New Capabilities
- `common-share-bean-graph-retirement`: 删除 common.share 下无外部消费者 bean 图前
  SHALL 满足的运行时实证与连带清理约束

### Modified Capabilities
（无）

## Impact

- 本轮**零代码改动**：不改 Java、不改 `@Import` 清单、不删类、不改配置
- 产出：本 change 四件套 + 一份运行时实证结论（design / tasks 内）+ 启动日志证据
- 涉及架构约束：A2（进程级单例由图持有）、A3（VirtualExecutors）、A6（不抄死代码 / 死代码清理）、
  条件 bean 永久例外（`@ConditionalOnClass` / `@ConditionalOnProperty` / `@Aspect`）
- 纯运行时审计，不涉及 C++ 语义移植，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节
  不触发 SceneServerAnalysis 回写
- `scene-global-actor-and-di-migration` 8.2d-2-2 follow-up 的剩余由本 change 承接；
  该 change 文件本轮不改

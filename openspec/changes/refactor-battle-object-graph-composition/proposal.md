## Why

每场战斗当前由 `BattleSession` 用 `new XxxService(this)` 的方式手工装配，约 25 个战斗级 service
全部持有 `BattleSession` 反向引用。把 36 个战斗级节点、约 90 条依赖边建成依赖图后实测：

- 现状图 **224 个环**，**100% 经过 `BattleSession`**；service 与 service 之间 **0 个环**；
- 移除所有指向 `BattleSession` 的边后，**0 个环**，图是 DAG。

结论：装配复杂度不来自 service 互相依赖，而来自「每个 service 都持有整个战斗根对象」这一个反向引用。
这也是 `BattleSession` 上约 106 个单行委托方法与 250 个公开方法的成因——各 service 要调彼此的 API，
却只能绕道 `BattleSession`。

另外实测全库 `session.*` 调用 849 处的分布：静态战斗服务 614 处（72%），
**运行时动态对象 235 处（28%）**——`AIController`（112）、`gameobject/`（22）、`skill/`（49）、
`effect/`（31）、`buff/`（8）、`passive/`（10）、`damage/`（3）。这些对象在单位 / 技能创建时带运行时
参数生成，不在编译期依赖图内，需要单独的创建入口。

## What Changes

- 战斗级 service SHALL 显式声明自己的构造依赖，SHALL NOT 持有战斗根对象引用。
- 战斗对象图的装配完整性 SHALL 在编译期校验：缺依赖或循环依赖 SHALL 导致构建失败，而不是运行时失败。
- 每场战斗 SHALL 拥有独立的对象图实例；跨战斗 SHALL NOT 共享战斗级 service 实例。
- 运行时创建的单位 / AI / 技能 / 效果对象 SHALL 由战斗级工厂创建，工厂依赖由对象图提供；
  这些对象持有的战斗级引用 SHALL 收窄为它们实际需要的窄接口，而不是整个战斗根对象。
- 进程级单例继续由 Spring 容器持有，通过显式桥接进入战斗对象图；SHALL NOT 出现两套单例入口。
- 战斗根对象保留消息路由、线程门禁与生命周期编排，不再承担装配职责。

依赖：`align-cpp-hero-intent-state-ownership`（玩家意图状态归属）先行完成，
它消掉约 100 处经战斗根对象的状态读写，使本 change 的依赖边更少。

## Impact

- 触及的架构原则与约束：**A1**（战斗根对象不再承担装配）、**A2**（进程级单例仍只由 Spring 持有，
  战斗级实例由对象图持有，两套不混）、**DIP**（构造器注入替代 `new` + 反向引用）、
  **ISP**（运行时对象持有窄接口）、**SRP**（装配职责从战斗根对象剥离）。
- **有意偏离说明**：引入编译期依赖注入机制属于机制选择。本 change 不改变 A2 的判定——
  进程级单例仍然是 Spring bean，战斗级实例仍然不是 Spring bean 也不是手写单例，
  只是装配者从「战斗根对象的字段初始化」变成「对象图」。不引入 `getInstance()` 桥接。
- 依赖引入：编译期 DI 注解处理器。已核实 `scene-server` 的 battle / sight / gameobject 目录下
  只有 1 个 model 使用 Lombok 构造器，其余全手写构造器，注解处理器顺序冲突风险低；
  需在 `scene-server/pom.xml` 的 `annotationProcessorPaths` 显式登记。
- 测试影响：现有 `new BattleSession(battleId, name)` 约 203 处 / 74 个测试文件。
  这不是本 change 引入的成本——只要战斗根对象不再自己装配，构造签名必然变化；
  本 change 用一个测试侧统一入口收口这 203 处。
- 无协议 / 线格式变更（A8 不涉及）；无 ID 分配变更（A7 不涉及）；无异步新增（A3 不涉及）。
- 本 change 为纯重构，**不涉及 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  不适用 SceneServerAnalysis 回写，归档说明中注明。


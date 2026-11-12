# Proposal

## Why

场景服务器当前有三条已登记的越界写入路径：CS 建战连接线程在 owner 线程启动后直接写 `BattleInfo`、
`scene-battle-heartbeat` 全局调度线程直接改写阶段状态与截止时间、结束流程在非 owner 线程写终态并清理注册表。
这些路径靠 `ConcurrentHashMap`、散落的 `synchronized` 和进程级 Spring 单例打补丁，与 C++
「主线程只做 IO/路由与回调清理、战斗逻辑全在 actor 线程内由自带定时器驱动」的结构隔离不一致。
同时 Spring DI 的构造器循环要靠 `BattleSessionRuntimeFactory` 的 12 个 setter 绕行，缺失依赖到运行时才暴露，
而战斗内已有的编译期 DI 能在构建期检出。归档审计 `2026-11-01-audit-battle-thread-ownership`
已明确写下「心跳应改为 battle 线程自带定时器」，但当时边界是「只审计、不改运行时行为」，欠账留到现在。

## What Changes

- **BREAKING** 删除 `scene-battle-heartbeat` 独立调度线程与 `BattleHeartbeatManager`；阶段推进、超时判定、
  终态写入改由每场战斗 owner 线程自带定时器驱动。
- **BREAKING** 引入进程全局虚拟线程，独占持有跨战斗注册表（战斗 / 玩家 / netinfo / gate 连接表）并负责
  建战、销毁与消息路由；全局线程与各战斗线程之间仅经双向 command 交互。
- **BREAKING** 业务对象的 DI 由 Spring 容器迁移到战斗内现有的编译期 DI 框架；移除 Spring 桥接模块，
  消息处理器与反序列化器注册改为编译期图提供的显式集合。
  **Spring Boot 保留为启动壳**：继续提供 `application*.yml` / profile 配置加载、Spring Cloud Alibaba
  Nacos 服务发现封装等框架能力（简化开发），但 SHALL NOT 再持有、扫描或注入业务 bean。
- **BREAKING** 新建进程级与 TCP 会话两套四层契约标记接口（`ProcessController/Service/Dao/Pojo`、
  `TcpSessionController/Service/Dao/Pojo`），并配静态门禁；进程级 DI 与每连接会话代码 SHALL
  按 controller→service→dao→pojo 单向分层、恰好实现一个契约、三套作用域互不混用。
- 地图静态阻挡数据在启动期预加载并发布为不可变集合；路径缓存改为每战斗独占，去掉锁与并发容器。
- 删除战斗内冗余的同步原语（受击记录锁、引导规则双重检查锁）与为并发打的容器补丁。
- 同步修订 A2 及其执行点文本：进程级业务单例改由编译期 DI 图持有，Spring Boot 壳不持有业务 bean。
- 线程模型推广到其余服务器（无每战斗线程）：全局虚拟线程 + 每 TCP 连接虚拟线程；
  收敛各服已有的独立调度线程；各服仍保留自己的 Spring Boot 启动壳。
- 收尾按规则回写 `docs/cppToJava/battle/SceneServerAnalysis/` 并归档。

## Capabilities

### New Capabilities

- `process-global-actor`: 进程级全局 actor 线程与跨战斗状态的唯一归属、双向 command 边界、建战/销毁/路由职责。
- `battle-heartbeat-ownership`: 单场战斗的心跳与阶段推进由 owner 线程自带定时器驱动，不存在独立心跳调度线程。
- `battle-cache-ownership`: 静态地图数据不可变、运行时路径缓存按战斗独占，二者均无需锁与并发容器。
- `compile-time-di-graph`: 业务单例由编译期对象图持有，依赖缺失与循环依赖在构建期失败，无容器反射扫描；
  Spring Boot 启动壳只负责进程启动、配置与外部集成，不持有业务 bean。
- `process-layer-contract`: 进程级与 TCP 会话两套四层契约的接口形态、声明唯一、作用域互斥与依赖单向约束。

### Modified Capabilities

- `battle-thread-ownership`: 共享结构并发要求、心跳 command 场景、按地图共享缓存场景、per-battle service 措辞，
  并补充全局 actor 与战斗线程之间的归属边界。
- `virtual-thread-usage`: 框架自身线程模型例外清单加入进程全局 actor 线程。
- `scene-config-spring-beans`: 进程级配置 / 管理器由「Spring 容器管理」改为「编译期对象图管理」；
  Spring 容器专属的 requirement 由 `compile-time-di-graph` 取代，Spring Boot 启动壳本身保留。
- `battle-object-graph-composition`: 去掉「Spring 单例经桥接模块进入战斗图」的绑定，改为进程级单例由图自身提供。

## Impact

- 触及 **A1**（`BattleSession` 仍只承担线程边界、系统装配、单行委托）、**A2（有意偏离）**、
  **A3**（全局 actor 属框架自身长期线程，仍 SHALL 显式命名、异常兜底、提供关闭路径）、
  **A4**（保留 Spring Cloud Alibaba Nacos 封装，但仍 SHALL NOT 加静态兜底或静默降级）、
  **A5**（路由按 `(namespace, msgId)` 唯一归属不变）、**A6**（完整复刻 C++ 主线程 / actor 分工，
  不照抄 C++ 无调用点的死代码）、**A9**（`cpp_lastwar` / `unity_lastwar` 保持只读）。
- **有意偏离 A2（范围已收窄）**：A2 与 `config.yaml` 的 `rules.design` 当前要求「进程级单例只由 Spring 容器持有 /
  singletons must be Spring beans」。本 change 把**业务单例**改由编译期 DI 图持有，
  **Spring Boot 保留为启动壳**（用户决定，目的是继续复用其配置加载与 Nacos 服务发现封装等库）。
  理由：Spring 无编译期循环依赖检查，当前工厂已用 12 个 setter 绕行构造器循环；
  Dagger 2.51.1 已在战斗内使用并在构建期校验依赖完整性与循环依赖。
  偏离不引入手写 `getInstance()`、不从容器反查业务实例、不让容器持有业务 bean，
  因此 A2 的「单一入口、生命周期可观测」意图仍被满足；规则文本修订幅度相应缩小：
  只把「必须由 Spring 容器持有」改为「业务单例由图持有、壳不持有业务 bean」，不再整体禁用
  `@Value` / `@PostConstruct` / `@PreDestroy` 等启动壳能力。
  同步修订 `openspec/architecture-principles.md` A2、`.codebuddy/rules/禁止手写进程级单例.md`、
  `openspec/config.yaml` 的 `context` 与 `rules.design`、`.codebuddy/workflows/change-review.js` 的
  `architecture-principles` 维度、`.codebuddy/agents/architecture-reviewer.md` 检查表。
- **三套四层契约并存**：战斗内 `InBattle*`（scene-server）之外，新增进程级 `Process*` 与
  TCP 会话级 `TcpSession*`（common，跨 9 个模块共用）。批次 1 已提交的 `sceneserver/global/`
  三个类在补充批次 1.5 补标；`common/handler/ServerSession` / `ClientSession` 的 `TcpSession*`
  补标与各服模块静态门禁留到批次 8。三套作用域互斥，SHALL NOT 混用在同一实现类上。
- **壳与图的边界（BREAKING 的核心约束）**：Spring Boot 壳 SHALL 只做启动、配置加载、外部集成
  （Nacos 客户端、数据源等）与调用图入口；它 SHALL NOT `@ComponentScan` 业务包、
  SHALL NOT 向 Dagger 图传入 `ApplicationContext`、SHALL NOT 以 bean 形式持有或注入任何业务对象。
  壳与图之间只经构造期一次性传参（配置值 + Nacos 客户端等普通对象），避免双轨入口回潮。
- **BREAKING 影响面**：`BattleHeartbeatManager`、`BattleMessageService.handleCreateBattle`、
  `EnhancedBattleSessionManager.onHeartbeat/endBattle`、`BattleService.processBattleHeartbeat`、
  `BattlePathCacheService`、`NavMapManager`、`SpringBridgeModule`、`MessageHandlerScanner` 与各
  `*DeserializerConfig`；业务类上的 `@Component / @Service / @Autowired / @Value` 标注点清除，
  `all-in-one` 的 `@ComponentScan` 收窄到启动壳配置包（`@Import` / `@Bean` 保留用于编排图入口），
  `@SpringBootApplication` / 启动壳配置类 / Spring Cloud Nacos 集成 SHALL 保留。
  协议线格式、消息 ID、客户端可见回包内容 SHALL NOT 改变。
- 涉及 C++ 语义移植结论，归档前 SHALL 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  回写 `SceneServerAnalysis`，并在 `openspec validate --changes` 通过后确认文档改动已提交。

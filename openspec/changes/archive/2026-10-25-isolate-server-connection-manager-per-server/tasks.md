## 1. 按角色拆出实例

- [x] 1.1 `ServerConnectionManager` 去掉 `@Component`，新增 `(roleName, sharedWorkerGroup)` 构造器
- [x] 1.2 各模块 `@Bean` 产出带名字的实例：`gateConnectionManager` / `sceneConnectionManager` /
      `centralConnectionManager`（login / balance 没有 `NacosAwareConnector` 子类，不参与）
- [x] 1.3 `NacosAwareConnector` 字段 `@Autowired` 改为 `protected final` + 构造器传入，
      三个子类（Central / Gate / Scene）各拿自己那份
- [x] 1.4 `GateNettyServer` / `BattleService` / `BattleMessageService` / `SceneCfgSyncService`
      按所在模块加 `@Qualifier`
- [x] 1.5 8 处 `getConnectionManager()` 核对：全部经由某个具体 connector
      （central×2、gate×3），自动拿到该角色的实例

## 2. 线程与生命周期（all-in-one 线程数不翻几倍）

- [x] 2.1 新增 `SharedServerConnectionEventLoopGroup`（`@Component`，固定 2 线程），
      各实例构造时注入；拿不到共享组时回退 `new NioEventLoopGroup(1)`
- [x] 2.2 `ServerConnectionManager` 增加 `@PreDestroy -> shutdown()`（现状无人调用，补缺口）
- [x] 2.3 共享组关闭只由持有它的 bean 负责（`ownsWorkerGroup` 区分 ownership）
- [x] 2.4 scheduler 线程名带角色前缀（`gate-server-conn-scheduler` / `scene-server-conn-scheduler` …）
- [x] 2.5 单测 `ServerConnectionManagerIsolationTest`（4 例）：两个实例互不共享消息处理器与角色名、
      共享组时不关共享组、自建时随实例关闭、默认构造可用

## 3. 回归

- [x] 3.1 `mvn -pl common test` 通过（common 54）
- [x] 3.2 全量 `mvn test` BUILD SUCCESS（common 54、scene-server 924、gate-server 2、central-server 97）
- [x] 3.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 3.4 重启 all-in-one：`allow-bean-definition-overriding=false` 下正常启动（无 bean 名冲突）；
      隔离生效——scene 的处理器注册显示 `total=1`（改动前是 `total=2`，说明当时 gate 与 scene
      共用同一份实例）；心跳照常，`No handler found` / `CONFIG ERROR` 均为 0
- [ ] 3.5 线程数核对：共享组由配置注入且单测断言 `ownsWorkerGroup=false`；
      运行时未逐条统计 Netty 线程数，待下次带 `jcmd Thread.print` 基线对比

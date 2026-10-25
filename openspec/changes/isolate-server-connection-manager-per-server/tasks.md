## 1. 按角色拆出实例

- [ ] 1.1 `ServerConnectionManager` 去掉 `@Component`，改为可传入 `EventLoopGroup` 的普通类
- [ ] 1.2 各服务器模块新增 `@Bean`（gate / scene / central / login / balance 各一份），bean 名互不相同
- [ ] 1.3 `NacosAwareConnector` 的字段 `@Autowired` 改为子类构造器传入（`CentralServerConnector` /
      `GateServerConnector` / `SceneServerConnector` 各拿自己那份）
- [ ] 1.4 `GateNettyServer` / `BattleService` / `SceneCfgSyncService` / `BattleMessageService`
      按所在模块加 `@Qualifier` 注入
- [ ] 1.5 逐一核对 8 处 `getConnectionManager()` 调用的归属，必要时下沉到对应角色 connector

## 2. 线程与生命周期（all-in-one 线程数不翻几倍）

- [ ] 2.1 新增进程级共享 `EventLoopGroup` bean；各实例构造时注入，缺失时回退
      `new NioEventLoopGroup(1)`（避免默认 `2 × CPU` × 5 份）
- [ ] 2.2 `ServerConnectionManager` 增加 `@PreDestroy` → `shutdown()`（现状无人调用，补缺口）
- [ ] 2.3 共享 `EventLoopGroup` 的关闭只由持有它的 bean 负责，实例 `shutdown()` 不关共享组
- [ ] 2.4 scheduler 线程名带角色前缀（如 `gate-server-conn-scheduler`），便于日志区分
- [ ] 2.5 单测：多实例共存互不干扰（A 实例注册 handler / 连接配置不出现在 B 实例）；
      `shutdown()` 后 scheduler 与连接池已释放

## 3. 回归

- [ ] 3.1 `mvn -pl common test` 通过
- [ ] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 3.4 重启 all-in-one：无 bean 名冲突（`allow-bean-definition-overriding=false` 下仍能启动）；
      各角色心跳按自己的目标发送，`No handler found` / `CONFIG ERROR` 均为 0
- [ ] 3.5 线程数核对：all-in-one 启动后 Netty `nioEventLoopGroup` 线程总数不随实例数成倍增长

## 1. ServerConnectionManager：归属路由

- [x] 1.1 `ServerMessageHandler` 拆为 `boolean owns(sourceType, msgId)` + `void handle(...)`，Javadoc 写明判据
- [x] 1.2 单槽位字段改为 `Map<ServerType, ServerMessageHandler>`，注释说明 all-in-one 共用实例与连接的原因
- [x] 1.3 `registerServerMessageHandler(ServerType self, handler)`：按本地身份注册，同一身份幂等替换
- [x] 1.4 `routeServerMessage(...)`：收集归属者；唯一归属投递，0 个归属 ERROR，多个归属 ERROR 且拒绝投递

## 2. 两个注册点适配

- [x] 2.1 `GateNettyServer` 以 `GATE_SERVER` 身份注册，`owns()` 查 handler 注册表（去掉 24581/24579 白名单与 8300 兼容分支）
- [x] 2.2 `SceneCfgSyncService` 以 `SCENE_SERVER` 身份注册，新增 `owns()`，`onServerMessage` 只做投递

## 3. 测试

- [x] 3.1 `common` 新增 `ServerMessageRoutingTest`：唯一归属 / 注册顺序无关 / 无归属 / 多归属拒绝 / 重复注册幂等（5 例）
- [x] 3.2 `SceneCfgSyncServiceTest` 改为断言 `owns()`：已注册消息 SHALL 归属，24581 SHALL NOT 归属

## 4. 回归

- [x] 4.1 `mvn -pl common,scene-server -Dtest=ServerMessageRoutingTest,SceneCfgSyncServiceTest test` 通过（10/10）
- [x] 4.2 全量 `mvn test` BUILD SUCCESS（common 44、scene-server 920、gate-server 2、central-server 95）
- [x] 4.3 全量 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 4.4 重启 all-in-one：`Server message handler registered for local server: gate -> GateNettyServer$1 (total=1)`
      与 `scene -> SceneCfgSyncService$1 (total=2)`；CS 配置消息 `Routing server message 164xx (source: central) to scene server`
- [x] 4.5 端到端登录探针（BS 32770 取 token → GS 8193 登录）：`Routing server message 24581 (source: central) to gate server`×3，
      客户端收到 msgId=2（登录结果 Nick_1）、7（HeroList）、221
- [x] 4.6 全程 `No server owns` / `owned by multiple` 计数为 0

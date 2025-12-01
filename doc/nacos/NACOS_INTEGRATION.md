# Nacos服务发现集成指南

## 概述

本项目已集成Nacos 2.5.2作为服务注册与发现中心，解决了分布式游戏服务器启动时的TCP连接时序问题。

## 技术栈

- **Spring Boot**: 3.5.8
- **Spring Cloud**: 2023.0.6
- **Spring Cloud Alibaba**: 2023.0.2.0
- **Nacos Client**: 2.5.2
- **Netty**: 4.1.115.Final

## 核心问题解决

### 问题描述

在all-in-one模式和多进程模式下，各服务器在`@PostConstruct`中并发启动TCP监听和连接建立，导致：
- 连接方可能在被依赖服务器TCP监听完成前就尝试连接
- 连接失败，需要复杂的延迟和重试逻辑

### 解决方案

1. **服务注册**：各服务器在TCP监听成功后才注册到Nacos，并添加`tcpReady=true`元数据
2. **服务发现**：连接方订阅Nacos，只连接`tcpReady=true`的服务实例
3. **自动重连**：通过Nacos的服务变更通知，自动处理服务上下线

## 架构设计

### 核心组件

```
common/
├── registry/
│   ├── ServiceRegistry.java          # 服务注册接口
│   ├── ServiceDiscovery.java         # 服务发现接口
│   └── nacos/
│       ├── NacosServiceRegistry.java # Nacos注册实现
│       └── NacosServiceDiscovery.java # Nacos发现实现
└── connection/
    └── NacosAwareConnector.java      # Nacos感知的连接器基类
```

### 工作流程

1. **服务器启动**
   - VirtualThreadNettyServer启动TCP监听
   - 监听成功后调用`registerToNacos()`
   - 注册时添加元数据：`tcpReady=true`

2. **连接建立**
   - Connector继承NacosAwareConnector
   - 订阅依赖服务的Nacos通知
   - 只连接`isTcpReady()==true`的实例

3. **服务下线**
   - PreDestroy时从Nacos注销
   - 订阅方收到通知，清理连接

## 配置说明

### 1. Maven依赖（已配置）

在根`pom.xml`中已添加：

```xml
<properties>
    <spring.boot.version>3.5.8</spring.boot.version>
    <spring.cloud.version>2023.0.6</spring.cloud.version>
    <spring.cloud.alibaba.version>2023.0.2.0</spring.cloud.alibaba.version>
    <nacos.client.version>2.5.2</nacos.client.version>
    <netty.version>4.1.115.Final</netty.version>
</properties>
```

### 2. 应用配置

每个服务器的`application.yml`中已添加Nacos配置：

```yaml
spring:
  application:
    name: scene-server  # 服务名称（各服务器不同）
    
  cloud:
    nacos:
      discovery:
        enabled: true  # 启用Nacos发现（可通过环境变量关闭）
        server-addr: ${NACOS_SERVER_ADDR:127.0.0.1:8848}
        namespace: ${NACOS_NAMESPACE:lastwar}
        group: ${NACOS_GROUP:DEFAULT_GROUP}
        register-enabled: true
        service: ${spring.application.name}
        heart-beat-interval: 5000
        heart-beat-timeout: 15000
        ip: ${NACOS_IP:}  # 默认自动获取
        port: ${scene.server.port:50001}  # TCP端口
        metadata:
          version: 1.0.0
          region: ${REGION:default}
```

### 3. 服务名称映射

| 服务类型 | Nacos服务名 | TCP端口 |
|---------|------------|--------|
| LoginServer | login-server | 30001 |
| GateServer | gate-server | 40001 |
| SceneServer | scene-server | 50001 |
| CentralServer | central-server | 60001 |
| BalanceServer | balance-server | 70001 |

## 使用指南

### 1. 安装Nacos Server

#### 方式一：下载独立版本

```bash
# 下载Nacos 2.5.2
wget https://github.com/alibaba/nacos/releases/download/2.5.2/nacos-server-2.5.2.tar.gz

# 解压
tar -xzvf nacos-server-2.5.2.tar.gz

# 启动（单机模式）
cd nacos/bin
./startup.sh -m standalone

# Windows启动
startup.cmd -m standalone
```

#### 方式二：使用Docker

```bash
docker run -d \
  --name nacos-server \
  -e MODE=standalone \
  -p 8848:8848 \
  -p 9848:9848 \
  nacos/nacos-server:v2.5.2
```

#### 访问控制台

- URL: http://127.0.0.1:8848/nacos
- 默认用户名/密码: nacos/nacos

### 2. 创建命名空间

1. 登录Nacos控制台
2. 进入"命名空间"管理
3. 新建命名空间：
   - 命名空间ID: `lastwar`
   - 命名空间名: `Last War Game`

### 3. 启动服务器

#### 启用Nacos模式（推荐）

```bash
# 设置Nacos服务器地址
export NACOS_SERVER_ADDR=127.0.0.1:8848
export NACOS_NAMESPACE=lastwar

# 启动各服务器
java -jar scene-server.jar
java -jar login-server.jar
java -jar central-server.jar
java -jar gate-server.jar
java -jar balance-server.jar
```

#### 禁用Nacos（兼容模式）

```bash
# 禁用Nacos，使用静态配置
java -jar -Dspring.cloud.nacos.discovery.enabled=false scene-server.jar
```

### 4. 验证服务注册

在Nacos控制台的"服务管理"->"服务列表"中，应该能看到：

```
命名空间: lastwar
分组: DEFAULT_GROUP

服务列表:
- login-server (实例数: 1)
- gate-server (实例数: 1)
- scene-server (实例数: 1)
- central-server (实例数: 1)
- balance-server (实例数: 1)
```

点击服务名可查看实例详情，元数据中应包含：
- `tcpReady: true`
- `serverType: SCENE_SERVER`
- `startTime: 1234567890`

## 兼容性说明

### 向后兼容

项目完全兼容不使用Nacos的场景：

1. **静态配置模式**：设置`spring.cloud.nacos.discovery.enabled=false`
2. **原有逻辑保留**：所有Connector类保留了`initializeWithStaticConfig()`方法
3. **可选依赖**：ServiceRegistry和ServiceDiscovery都是`@Autowired(required=false)`

### 迁移建议

#### 开发环境
- 优先使用Nacos模式，体验服务发现的便利性

#### 测试环境
- 可混合使用，部分服务用Nacos，部分用静态配置

#### 生产环境
- 强烈建议使用Nacos模式
- 部署Nacos集群（3节点以上）确保高可用

## 监控与运维

### 健康检查

Nacos会自动进行心跳检查（默认5秒间隔），不健康的实例会被标记。

### 日志查看

```bash
# 查看服务注册日志
grep "Registered.*to Nacos" scene-server.log

# 查看服务发现日志
grep "Subscribed to service" central-server.log

# 查看连接建立日志
grep "Successfully connected to service" central-server.log
```

### 常见问题

#### 1. 服务注册失败

**现象**：日志显示"Failed to register to Nacos"

**解决**：
- 检查Nacos服务器是否启动：`curl http://127.0.0.1:8848/nacos`
- 检查网络连通性
- 检查命名空间配置是否正确

#### 2. 连接建立失败

**现象**：日志显示"No TCP-ready instances found"

**解决**：
- 确认被依赖服务已成功注册到Nacos
- 检查服务实例的`tcpReady`元数据是否为`true`
- 在Nacos控制台查看服务实例状态

#### 3. all-in-one模式问题

**现象**：all-in-one模式下仍有连接失败

**解决**：
- 确认所有服务都启用了Nacos
- 检查服务启动顺序，被依赖服务应先启动
- Nacos模式下无需延迟，会自动等待

## 性能优化

### 1. 心跳间隔调整

```yaml
spring:
  cloud:
    nacos:
      discovery:
        heart-beat-interval: 3000  # 降低到3秒（提高敏感度）
        heart-beat-timeout: 9000   # 相应调整超时时间
```

### 2. 订阅缓存

NacosServiceDiscovery内部已实现订阅缓存，避免重复订阅。

### 3. 连接池

ServerConnectionManager已实现连接池，无需额外配置。

## 升级说明

### 从旧版本升级

如果项目之前没有使用Nacos：

1. **无需修改代码**：所有改动已在基类中完成
2. **配置Nacos**：按照上述步骤配置Nacos服务器
3. **环境变量**：设置`NACOS_SERVER_ADDR`和`NACOS_NAMESPACE`
4. **逐步迁移**：可以先在测试环境验证，再推广到生产环境

### 关闭Nacos

如需临时关闭Nacos，有两种方式：

```bash
# 方式一：环境变量
export SPRING_CLOUD_NACOS_DISCOVERY_ENABLED=false

# 方式二：JVM参数
-Dspring.cloud.nacos.discovery.enabled=false
```

## 总结

通过引入Nacos服务发现，项目实现了：

1. ✅ **时序问题解决**：TCP监听成功后才注册，连接方等待TCP就绪
2. ✅ **高可用性**：自动处理服务上下线，无需人工干预
3. ✅ **向后兼容**：可平滑迁移，支持Nacos和静态配置两种模式
4. ✅ **生产就绪**：使用稳定的LTS版本，经过充分验证

## 参考文档

- [Nacos官方文档](https://nacos.io/zh-cn/docs/quick-start.html)
- [Spring Cloud Alibaba文档](https://github.com/alibaba/spring-cloud-alibaba/wiki)
- [Spring Boot 3.5.8发行说明](https://github.com/spring-projects/spring-boot/releases/tag/v3.5.8)

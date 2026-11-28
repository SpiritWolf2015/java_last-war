---
status: current
owner: lastwar-docs
token: docs
updated: 2026-11-28
---

# Nacos服务发现集成指南

> **2026-11-25 现状说明（生效口径以本段为准，本文其余内容为早期形态记录，按只增不改保留）**
> 本工程已去除 Spring Boot（含 Spring Cloud / Spring Cloud Alibaba）依赖，改为「Java 21 + Netty 4.1.115.Final
> + 编译期 Dagger 2.51.1 DI 图 + 原生 Nacos `NamingService`（Nacos-only，无静态兜底）」的目标态；
> 无 Servlet / Tomcat / HTTP 端口。启动配置由 XML 提供：`common/src/main/resources/ServerConfig.xml`
> （由 `common/config/ServerConfigXml` 读取），SHALL NOT 使用 `application*.yml` / `application*.properties`。
> 每个模块由手写 `main()` 完成「读配置 → 显式装配 → 启动 → 关闭」，容器生命周期回调已全库清零。
> 可执行产物为 `<模块>-1.0.0-exec.jar`（maven-shade-plugin，classifier=exec），启动形如
> `java -jar <模块>/target/<模块>-1.0.0-exec.jar --mode=ALL_IN_ONE`；all-in-one 另支持 `--mode=CLUSTER`。
> 端口（`Xxx.server.port` 键）：login 31001 / gate 40001 / scene 50001 / central 60001 / balance 7001。
> 模块固定 8 个：common / scene-server / gate-server / login-server / central-server / balance-server /
> robot-client / all-in-one；`integration-test` 空壳模块已删除，`test-client` 不存在（实际为 robot-client）。
> 换算：`application*.yml` → `ServerConfig.xml`；`mvn spring-boot:run` / `--spring.profiles.active=...`
> → `java -jar <模块>-1.0.0-exec.jar --mode=ALL_IN_ONE`；Spring 容器注解 → 显式工厂 / Dagger 图；
> 8081–8085 → 31001 / 40001 / 50001 / 60001 / 7001。
> 本文早期基于 Spring Boot 的描述已不适用于当前代码；完整生效口径见 `README.md`、`CODEBUDDY.md` 与代码。


## 概述

本项目已集成Nacos 2.5.2作为服务注册与发现中心，解决了分布式游戏服务器启动时的TCP连接时序问题。

## 技术栈

- **Java**: 21（无 Spring Boot）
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
        enabled: true  # 必须启用（本项目不支持关闭 Nacos）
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
| LoginServer | login-server | 31001 |
| GateServer | gate-server | 40001 |
| SceneServer | scene-server | 50001 |
| CentralServer | central-server | 60001 |
| BalanceServer | balance-server | 7001 |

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

## 强制使用 Nacos

项目已统一为 **所有环境必须启用 Nacos**，不再支持静态配置模式/关闭 Nacos 的启动方式。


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

### 关闭 Nacos（不支持）

本项目已统一为 **所有环境必须启用 Nacos**，不再支持关闭 Nacos 的启动方式。


## 总结

通过引入Nacos服务发现，项目实现了：

1. ✅ **时序问题解决**：TCP监听成功后才注册，连接方等待TCP就绪
2. ✅ **高可用性**：自动处理服务上下线，无需人工干预
3. ✅ **统一治理**：所有环境必须启用 Nacos，避免静态配置带来的时序风险
4. ✅ **生产就绪**：使用稳定的LTS版本，经过充分验证

## 参考文档

- [Nacos官方文档](https://nacos.io/zh-cn/docs/quick-start.html)
- [Spring Cloud Alibaba文档](https://github.com/alibaba/spring-cloud-alibaba/wiki)
- [Spring Boot 3.5.8发行说明](https://github.com/spring-projects/spring-boot/releases/tag/v3.5.8)

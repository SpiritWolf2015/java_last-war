# 最后之战游戏服务器 - 架构总览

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


## 系统架构图

```
┌─────────────────────────────────────────────────────────────────────┐
│                          客户端层 (Client Layer)                       │
│                     Unity客户端 / Web客户端                           │
└──────────────────────────┬──────────────────────────────────────────┘
                           │
                    TCP连接 (Netty)
                           │
           ┌───────────────┼───────────────┐
           │               │               │
    ┌──────▼──────┐ ┌─────▼─────┐ ┌──────▼──────┐
    │ GateServer  │ │ LoginServ │ │ SceneServer │
    │  (8080)     │ │  (8001)   │ │  (8002)     │
    │  端口40001  │ │ 端口31001 │ │ 端口50001   │
    └──────┬──────┘ └─────┬─────┘ └──────┬──────┘
           │              │              │
           │         ┌────┴──────────┐   │
           │         │              │   │
    ┌──────▼────────────────────────▼───▼────────────┐
    │        CentralServer (中央服务器)              │
    │           端口: 60001                          │
    │                                               │
    │  ┌───────────────────────────────────────┐   │
    │  │ 核心业务逻辑层                         │   │
    │  │                                       │   │
    │  │ ┌─────────────────────────────────┐  │   │
    │  │ │ 用户管理 (UserService)          │  │   │
    │  │ │ - 登录/注册                      │  │   │
    │  │ │ - 用户状态管理                   │  │   │
    │  │ │ - 排名系统                      │  │   │
    │  │ └─────────────────────────────────┘  │   │
    │  │ ┌─────────────────────────────────┐  │   │
    │  │ │ 角色管理 (CharacterService)     │  │   │
    │  │ │ - 角色创建/删除                  │  │   │
    │  │ │ - 属性管理                      │  │   │
    │  │ │ - 主角色管理                    │  │   │
    │  │ └─────────────────────────────────┘  │   │
    │  │ ┌─────────────────────────────────┐  │   │
    │  │ │ 公会系统 (GuildManager)         │  │   │
    │  │ │ - 公会创建/解散                  │  │   │
    │  │ │ - 成员管理                      │  │   │
    │  │ └─────────────────────────────────┘  │   │
    │  │ ┌─────────────────────────────────┐  │   │
    │  │ │ 背包系统 (InventoryManager)     │  │   │
    │  │ │ - 物品管理                      │  │   │
    │  │ │ - 装备系统                      │  │   │
    │  │ └─────────────────────────────────┘  │   │
    │  │ ┌─────────────────────────────────┐  │   │
    │  │ │ 任务系统 (QuestManager)         │  │   │
    │  │ │ - 任务分配                      │  │   │
    │  │ │ - 进度跟踪                      │  │   │
    │  │ └─────────────────────────────────┘  │   │
    │  └───────────────────────────────────────┘   │
    │                                               │
    │  ┌───────────────────────────────────────┐   │
    │  │ 消息路由层 (MessageRouter)           │   │
    │  │ - 消息路由表管理                     │   │
    │  │ - 消息转发                          │   │
    │  │ - 动态路由（战斗时）                 │   │
    │  └───────────────────────────────────────┘   │
    │                                               │
    │  ┌───────────────────────────────────────┐   │
    │  │ 连接管理层                           │   │
    │  │ (ServerConnectionManager)            │   │
    │  │ - 连接池管理                        │   │
    │  │ - 心跳检测                          │   │
    │  │ - 断线重连                          │   │
    │  └───────────────────────────────────────┘   │
    └───────────────┬──────────────────────────────┘
                    │
        ┌───────────┼───────────┐
        │           │           │
   ┌────▼───┐  ┌───▼────┐  ┌──▼────┐
   │ MySQL  │  │ Redis  │  │Logger │
   │ 数据库 │  │ 缓存   │  │ 系统  │
   └────────┘  └────────┘  └───────┘
```

## 分层架构

### 1. 表现层 (Presentation Layer)
```
HTTP/REST API Controllers
├── UserController
│   ├── /api/user/login
│   ├── /api/user/register
│   ├── /api/user/{userId}
│   └── /api/user/ranking/{limit}
└── CharacterController
    ├── /api/character/create
    ├── /api/character/{userId}
    └── /api/character/{characterId}/exp
```

### 2. 业务逻辑层 (Business Logic Layer)
```
Services (Spring @Service)
├── UserService
│   ├── login()
│   ├── register()
│   ├── updateUserInfo()
│   └── getTopPlayers()
├── CharacterService
│   ├── createCharacter()
│   ├── setMainCharacter()
│   └── addCharacterExp()
├── GuildService
├── InventoryService
└── QuestService
```

### 3. 数据访问层 (Data Access Layer)
```
Repositories (Spring Data JPA)
├── UserRepository
│   ├── findByUsername()
│   ├── findTopRankedUsers()
│   └── findByGuildId()
├── CharacterRepository
│   ├── findByUserId()
│   ├── findStrongestCharacter()
│   └── findByUserIdAndIsMainTrue()
├── GuildRepository
├── InventoryRepository
└── BattleRecordRepository
```

### 4. 数据存储层 (Data Storage Layer)
```
MySQL Database
├── Users Table
├── Characters Table
├── Guilds Table
├── GuildMembers Table
├── BattleRecords Table
├── Inventories Table
├── InventoryItems Table
└── Quests Table

Redis Cache
├── User:<userId>
├── Character:<characterId>
├── Session:<userId>
└── Counters
```

## 网络通信架构

### 客户端 ↔ 网关
```
客户端 → GateServer (Netty TCP Server)
         ├── 接收客户端连接
         ├── 反序列化消息
         ├── 路由到目标服务器
         └── 发送响应给客户端
```

### 服务器间通信
```
GateServer ──→ CentralServer
               ├── 用户请求转发
               ├── 消息路由
               └── 状态同步

SceneServer ──→ CentralServer
               ├── 战斗结果上报
               ├── 用户数据更新
               └── 排名更新

LoginServer ──→ CentralServer
               ├── 认证请求
               └── 用户状态更新
```

## 消息路由流程

### 登录流程
```
1. 客户端 → GateServer (Login请求)
2. GateServer → MessageRouter (检查路由表)
3. MessageRouter → LoginServer (转发)
4. LoginServer → CentralServer (验证用户)
5. CentralServer → LoginServer (返回用户信息)
6. LoginServer → GateServer (返回结果)
7. GateServer → 客户端 (发送登录成功)
```

### 战斗消息流程
```
1. 客户端 → GateServer (攻击命令)
2. GateServer → MessageRouter (直接路由到SceneServer)
3. SceneServer → SceneServer (处理战斗逻辑)
4. SceneServer → GateServer (战斗结果)
5. GateServer → 客户端 (显示战斗结果)
6. SceneServer → CentralServer (上报战斗记录)
```

## 数据流向

### 用户登录数据流
```
┌─────────────┐
│   客户端    │
└──────┬──────┘
       │ 1. 用户名/密码
       ▼
┌─────────────────┐
│  GateServer     │
└──────┬──────────┘
       │ 2. 转发到LoginServer
       ▼
┌──────────────────┐
│  LoginServer     │
└──────┬───────────┘
       │ 3. 验证请求
       ▼
┌──────────────────┐
│ CentralServer    │
│ UserService      │
└──────┬───────────┘
       │ 4. 查询数据库 + 缓存
       ▼
┌──────────────────┐
│  MySQL + Redis   │
└──────┬───────────┘
       │ 5. 返回用户数据
       ▼
┌──────────────────┐
│ CentralServer    │
└──────┬───────────┘
       │ 6. 返回到LoginServer
       ▼
┌──────────────────┐
│  LoginServer     │
└──────┬───────────┘
       │ 7. 返回到GateServer
       ▼
┌─────────────────┐
│  GateServer     │
└──────┬──────────┘
       │ 8. 返回给客户端
       ▼
┌─────────────┐
│   客户端    │ ✓ 登录成功
└─────────────┘
```

## 缓存策略

### 缓存层次
```
Level 1: 本地内存 (ConcurrentHashMap)
         ├─ 在线用户集合
         ├─ 用户会话
         └─ 快速查询

Level 2: Redis分布式缓存
         ├─ 用户信息 (30分钟TTL)
         ├─ 角色信息 (30分钟TTL)
         ├─ 会话信息 (60分钟TTL)
         └─ 统计计数器

Level 3: MySQL数据库
         ├─ 完整用户数据
         ├─ 完整角色数据
         └─ 完整历史记录
```

### 缓存一致性
```
更新流程:
1. 更新数据库 (MySQL)
2. 更新缓存 (Redis)
3. 清除本地缓存 (ConcurrentHashMap)
4. 返回成功

读取流程:
1. 检查本地缓存 (ConcurrentHashMap) → Hit → 返回
2. 检查Redis缓存 → Hit → 更新本地 → 返回
3. 查询数据库 (MySQL) → 更新缓存 → 返回
```

## 扩展性设计

### 水平扩展
```
单服务器部署:
┌────────────────────┐
│ GateServer(#1)     │
│ CentralServer(#1)  │
│ SceneServer(#1)    │
├────────────────────┤
│ MySQL + Redis      │
└────────────────────┘

多服务器部署:
┌──────────────────┐  ┌──────────────────┐  ┌──────────────────┐
│ GateServer(#1)   │  │ GateServer(#2)   │  │ GateServer(#3)   │
└──────────────────┘  └──────────────────┘  └──────────────────┘
          │                    │                    │
          └────────────────────┼────────────────────┘
                               │
                    ┌──────────┼──────────┐
                    ▼          ▼          ▼
           ┌──────────────┐ ┌──────────────┐
           │CentralServer │ │CentralServer │
           │    (#1)      │ │    (#2)      │
           └──────────────┘ └──────────────┘
                    │          │
                    └──────────┬───────────┐
                               │          │
                    ┌──────────┼──────────┬──────────┐
                    ▼          ▼          ▼          ▼
              ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐
              │ MySQL   │ │ Redis   │ │ MySQL   │ │ Redis   │
              │ Primary │ │Cluster  │ │ Replica │ │ Cluster │
              └─────────┘ └─────────┘ └─────────┘ └─────────┘
```

## 性能指标

### 目标指标
| 指标 | 目标值 | 实现方式 |
|------|-------|--------|
| 单机并发用户 | 10000+ | 线程池 + NIO |
| 平均响应时间 | < 100ms | 缓存 + 索引 |
| 缓存命中率 | > 90% | Redis热数据 |
| 数据库连接数 | 20 | 连接池管理 |
| QPS | > 10000 | 异步处理 |

### 性能优化措施
1. **数据库优化**
   - 合理的索引设计
   - 避免N+1查询
   - 使用分批处理

2. **缓存优化**
   - 热数据预加载
   - 合理的TTL设置
   - 缓存穿透保护

3. **网络优化**
   - TCP连接复用
   - 消息批处理
   - 压缩传输

## 安全考虑

### 认证和授权
```
├─ 密码安全
│  ├─ BCrypt加密
│  └─ 力度等级12
├─ 会话管理
│  ├─ SessionId生成
│  └─ 过期自动清理
└─ 权限控制
   ├─ 角色权限
   └─ 操作审计
```

### 数据保护
```
├─ 数据库
│  ├─ 用户隐私保护
│  └─ 操作日志记录
├─ 传输
│  └─ 可选SSL/TLS加密
└─ 应用层
   ├─ 参数验证
   └─ SQL注入防护
```

## 监控和日志

### 关键指标
```
实时监控:
├─ 在线用户数
├─ 消息吞吐量
├─ 数据库连接数
├─ Redis内存使用
└─ 异常错误统计

日志记录:
├─ 用户操作日志
├─ 系统错误日志
├─ 慢查询日志
└─ 审计日志
```

## 部署架构

### 单机部署
```
服务器
├─ JVM进程
│  └─ CentralServer应用
├─ MySQL数据库
├─ Redis缓存
└─ 日志收集
```

### 分布式部署
```
负载均衡器 (Nginx/LB)
│
├─ 应用集群
│  ├─ CentralServer实例1
│  ├─ CentralServer实例2
│  └─ CentralServer实例3
│
├─ 数据库集群
│  ├─ MySQL主
│  └─ MySQL从
│
├─ 缓存集群
│  └─ Redis集群
│
└─ 日志收集
   └─ ELK Stack
```

## 版本演进路线

### v1.0（当前）
- ✅ 用户管理
- ✅ 角色管理
- ✅ 基础认证

### v2.0（规划中）
- 战斗系统
- 公会系统
- 背包系统
- 任务系统

### v3.0（未来）
- 分布式部署
- 服务网格
- 云原生
- 5G优化

---

**文档版本**: 1.0
**更新时间**: 2025-11-22
**维护者**: Development Team

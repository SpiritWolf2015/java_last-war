# Java最后之战游戏服务器 - 快速启动指南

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


## 项目结构

```
java_last-war/
├── common/                      # 公共模块（连接、路由、协议）
├── scene-server/               # 场景服务器（战斗逻辑）
├── gate-server/                # 网关服务器（客户端入口）
├── login-server/               # 登录服务器（认证）
├── central-server/             # 中央服务器（业务逻辑）✅ 新增
├── balance-server/             # 负载均衡服务器
├── test-client/                # 测试客户端
└── doc/
    ├── cppToJava/
    │   ├── NEXT_STEPS_PLAN.md                      # 总体计划
    │   ├── SERVER_CONNECTION_IMPLEMENTATION_REPORT.md  # 阶段1报告
    │   └── PHASE2_IMPLEMENTATION_REPORT.md         # 阶段2报告
    └── QUICK_START_GUIDE.md                        # 本文件
```

## 环境要求

### 软件依赖
- Java 21+ (OpenJDK或KonaJDK)
- Maven 3.8+
- MySQL 8.0+
- Redis 6.0+
- Java 21（无 Spring Boot）

### 开发工具
- IDE：IntelliJ IDEA、VS Code或Eclipse
- 数据库管理：MySQL Workbench或Navicat
- API测试：Postman或Insomnia

## 安装步骤

### 1. 数据库设置

#### 创建数据库
```bash
# 连接到MySQL
mysql -u root -p

# 创建数据库
CREATE DATABASE lastwar_game CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

# 使用数据库
USE lastwar_game;

# 执行初始化脚本
source central-server/src/main/resources/schema.sql;
```

#### 验证表结构
```sql
SHOW TABLES;  -- 应显示10+个表
DESC users;   -- 检查用户表结构
```

### 2. Redis设置

#### Windows启动Redis
```bash
# 如果已安装Redis
redis-server.exe

# 或使用Docker
docker run -d -p 6379:6379 redis:latest
```

#### 验证Redis连接
```bash
redis-cli
ping  # 应返回PONG
```

### 3. 修改配置文件

编辑 `central-server/src/main/resources/application.properties`

```properties
# 数据库配置
spring.datasource.url=jdbc:mysql://localhost:3306/lastwar_game
spring.datasource.username=root
spring.datasource.password=123456  # 改为你的MySQL密码

# Redis配置
spring.redis.host=localhost
spring.redis.port=6379
spring.redis.password=  # 如果Redis有密码，填在这里
```

### 4. 编译项目

```bash
# 进入项目根目录
cd java_last-war

# 编译全项目（跳过central-server和balance-server）
mvn clean install -DskipTests -pl common,scene-server,gate-server,login-server

# 仅编译central-server
cd central-server
mvn clean package -DskipTests
```

## 启动服务器

### 方式1：IDE启动（推荐开发调试）

1. 打开 `CentralServerApplication.java`
2. 右键点击 → Run as → Java Application
3. 或按快捷键运行（IntelliJ: Ctrl+Shift+F10，Eclipse: Alt+Shift+X,J）

### 方式2：命令行启动

```bash
# 方式A: 直接运行jar
cd central-server
java -jar target/central-server-1.0.0.jar

# 方式B: 使用Maven插件
mvn spring-boot:run

# 方式C: 指定配置文件
java -jar central-server-1.0.0.jar --spring.config.location=application.properties
```

### 启动验证

服务器启动成功的标志：
```
2025-11-22 14:30:00.123  INFO ... CentralServerApplication : Starting CentralServerApplication
2025-11-22 14:30:05.456  INFO ... CentralServerApplication : Started CentralServerApplication in 5.333 seconds
2025-11-22 14:30:10.789  INFO ... CentralNettyServer : Netty server started on port 60001
```

## API使用示例

### 用户注册

```bash
curl -X POST http://localhost:8084/api/user/register \
  -H "Content-Type: application/json" \
  -d '{
    "username": "player1",
    "password": "password123",
    "nickname": "玩家1",
    "email": "player1@example.com"
  }'
```

响应：
```json
{
  "success": true,
  "message": "注册成功",
  "userId": 1,
  "user": {
    "userId": 1,
    "username": "player1",
    "nickname": "玩家1",
    "level": 1,
    "gold": 1000,
    "status": "OFFLINE"
  }
}
```

### 用户登录

```bash
curl -X POST http://localhost:8084/api/user/login \
  -H "Content-Type: application/json" \
  -d '{
    "username": "player1",
    "password": "password123",
    "deviceId": "device-123",
    "clientVersion": "1.0.0"
  }'
```

### 获取用户信息

```bash
curl -X GET http://localhost:8084/api/user/1
```

### 获取排名前10

```bash
curl -X GET http://localhost:8084/api/user/ranking/10
```

### 增加用户经验

```bash
curl -X POST "http://localhost:8084/api/user/1/exp?amount=500"
```

## 数据库管理

### 常用查询

```sql
-- 查看所有用户
SELECT * FROM users;

-- 查看在线用户
SELECT * FROM users WHERE status = 'ONLINE';

-- 查看用户排名
SELECT nickname, rank_score, level FROM users ORDER BY rank_score DESC LIMIT 10;

-- 查看特定用户的角色
SELECT * FROM characters WHERE user_id = 1;

-- 查看公会信息
SELECT * FROM guilds;

-- 查看战斗记录
SELECT * FROM battle_records ORDER BY create_time DESC LIMIT 20;
```

### 数据初始化

```sql
-- 添加测试用户
INSERT INTO users (username, password_hash, nickname, gold, create_time)
VALUES ('test_user', '$2a$12$...', 'TestUser', 5000, NOW());

-- 添加测试角色
INSERT INTO characters (user_id, character_name, character_class, level)
VALUES (1, '战士', 1, 1);
```

## Redis管理

### 常用命令

```bash
# 进入Redis CLI
redis-cli

# 查看所有缓存键
KEYS *

# 查看特定用户缓存
GET user:1

# 查看缓存过期时间
TTL user:1

# 清空所有缓存
FLUSHALL

# 查看内存使用
INFO memory
```

## 日志查看

### 日志位置

默认日志输出到控制台，也可配置文件日志：

编辑 `application.properties`：
```properties
logging.file.name=logs/central-server.log
logging.file.max-size=10MB
logging.file.max-history=30
```

### 日志级别调整

```properties
logging.level.com.gzc.just.play.last.war=DEBUG
logging.level.org.springframework.data=DEBUG
logging.level.org.hibernate.SQL=DEBUG
```

## 常见问题排查

### 问题1：无法连接数据库

```
错误: Connection refused: localhost:3306
解决:
1. 检查MySQL是否运行: mysql --version
2. 启动MySQL服务
3. 检查用户名密码是否正确
4. 检查数据库是否存在: CREATE DATABASE IF NOT EXISTS lastwar_game;
```

### 问题2：Redis连接失败

```
错误: Cannot get a resource, pool error
解决:
1. 检查Redis是否运行: redis-cli ping
2. 启动Redis服务
3. 检查host和port配置
4. 检查Redis密码是否正确
```

### 问题3：端口被占用

```
错误: Address already in use: localhost:8084
解决:
1. 查找占用进程: netstat -ano | findstr 8084
2. 修改application.properties中的server.port
3. 杀死占用进程: taskkill /PID {pid} /F
```

### 问题4：Java版本不兼容

```
错误: Unsupported class version
解决:
1. 检查Java版本: java -version
2. 升级到Java 21+
3. 在pom.xml中检查source/target版本
```

## 性能优化建议

### 1. 数据库优化
```sql
-- 创建索引加速查询
CREATE INDEX idx_user_status ON users(status);
CREATE INDEX idx_user_rankScore ON users(rank_score);
CREATE INDEX idx_char_userId ON characters(user_id);
```

### 2. Redis优化
```properties
# 增加Redis缓存大小
spring.redis.jedis.pool.max-active=50

# 调整缓存过期时间
# 在CacheManager中修改常量
USER_CACHE_EXPIRE = 60  # 增加到60分钟
```

### 3. 应用优化
```properties
# 调整线程池
server.tomcat.threads.max=200
server.tomcat.threads.min-spare=10

# 调整Hibernate批处理
spring.jpa.properties.hibernate.jdbc.batch_size=20
```

## 下一步

### 新增功能开发

请参考：`doc/cppToJava/PHASE2_IMPLEMENTATION_REPORT.md`

待实现功能：
1. 战斗系统（BattleManager）
2. 公会系统（GuildManager）
3. 背包系统（InventoryManager）
4. 任务系统（QuestManager）

### 测试

```bash
# 运行单元测试
mvn test

# 运行集成测试
mvn verify

# 运行特定测试
mvn test -Dtest=UserServiceTest
```

### 部署

```bash
# 构建Docker镜像
docker build -t lastwar-central-server:1.0.0 .

# 运行容器
docker run -d \
  -p 8084:8084 \
  -p 60001:60001 \
  -e SPRING_DATASOURCE_URL=jdbc:mysql://mysql:3306/lastwar_game \
  -e SPRING_REDIS_HOST=redis \
  lastwar-central-server:1.0.0
```

## 技术文档

- Java核心模块文档：`doc/cppToJava/PHASE2_IMPLEMENTATION_REPORT.md`
- 网络通信文档：`doc/cppToJava/SERVER_CONNECTION_IMPLEMENTATION_REPORT.md`
- 项目规划文档：`doc/cppToJava/NEXT_STEPS_PLAN.md`

## 获取帮助

- 查看日志了解详细错误信息
- 检查application.properties配置
- 运行测试验证功能
- 参考API文档调用接口

## 相关资源

- Spring Boot官方文档：https://spring.io/projects/spring-boot
- Spring Data JPA：https://spring.io/projects/spring-data-jpa
- Redis官方文档：https://redis.io/documentation
- MySQL官方文档：https://dev.mysql.com/doc/

---

**最后更新**: 2025-11-22
**项目版本**: 1.0.0
**Java版本**: 21+
**JDK 版本**: 21（无 Spring Boot）

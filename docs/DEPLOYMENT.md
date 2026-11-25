# Java Last War 项目部署指南

> **2026-11-25 现状说明（生效口径以本段为准，本文其余内容为早期形态记录，按只增不改保留）**
> 本工程已把运维脚本收敛为单一跨平台入口 `python scripts/lastwar.py <子命令>`，
> 覆盖 build / clean / clean-db / clean-logs / run / run-cluster / start / stop / restart /
> status / logs / test / check / format / docker / doctor / env-check / bench / version / help。
> 全部 `.bat` / `.ps1` / `.sh` 脚本与 `scripts/python/` 下历史一次性修复脚本已删除；
> 进程启动参数由 Picocli 4.7.7 解析（`--mode=ALL_IN_ONE|CLUSTER`、`--help`、`--version`）。
> 本文早期出现的 `scripts/cmd/start-*.bat`、`scripts/shell/start-all.sh`、`run_mvn_*.bat`
> 等命令均已失效；完整生效口径见 `README.md`、`CODEBUDDY.md` 与 `python scripts/lastwar.py --help`。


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
├── pom.xml                 # Maven父项目配置
├── README.md               # 项目说明
├── DEPLOYMENT.md           # 部署指南（本文件）
├── LICENSE                 # 许可证
├── scripts/                # 脚本目录
│   ├── python/             # Python脚本
│   │   ├── fix_encoding.py
│   │   ├── create_main_classes.py
│   │   └── ...            # 其他修复脚本
│   ├── cmd/                # Windows批处理脚本
│   │   ├── start-all.bat
│   │   ├── start-gate-server.bat
│   │   └── ...            # 其他启动脚本
│   ├── shell/              # Linux Shell脚本
│   │   ├── build.sh          # 编译脚本
│   │   ├── start-all.sh      # 启动所有服务脚本
│   │   └── stop-all.sh       # 停止所有服务脚本
│   └── docker/              # Docker配置
│       ├── Dockerfile        # Docker镜像配置
│       └── docker-compose.yml # Docker Compose配置
├── common/                # 通用模块
├── gate-server/            # 网关服务器模块
├── scene-server/            # 场景服务器模块
├── login-server/           # 登录服务器模块
├── central-server/          # 中央服务器模块
├── balance-server/          # 负载均衡服务器模块
├── test-client/            # 测试客户端模块
```

## 本地编译和运行

### 编译项目

1. **Windows环境**：
   ```bash
   mvn clean package -DskipTests
   ```

2. **Linux环境**：
   ```bash
   ./scripts/shell/build.sh
   ```

### 运行服务

1. **Windows环境**：
   ```bash
   # 启动所有服务
   scripts/cmd/start-all.bat
   
   # 启动单个服务（以网关服务器为例）
   scripts/cmd/start-gate-server.bat
   ```

2. **Linux环境**：
   ```bash
   # 启动所有服务
   ./scripts/shell/start-all.sh
   
   # 启动单个服务（以网关服务器为例）
   nohup java -jar gate-server/target/gate-server-1.0.0.jar --spring.profiles.active=dev > logs/gate-server.log 2>&1 &
   
   # 停止所有服务
   ./scripts/shell/stop-all.sh
   ```

## Docker部署

### 构建Docker镜像

```bash
# 使用docker-compose构建并运行所有服务
docker-compose up --build
```

### 单独构建和运行服务

```bash
# 构建镜像
docker build -f scripts/docker/Dockerfile -t java-last-war .

# 运行单个服务（以网关服务器为例）
docker run -d -p 8081:8081 -v $(pwd)/logs:/app/logs java-last-war java -jar gate-server-1.0.0.jar --spring.profiles.active=dev
```

## 端口分配

| 服务 | 端口 | 说明 |
|------|------|------|
| gate-server | 8081 | 网关服务器 |
| scene-server | 8082 | 场景服务器 |
| login-server | 8083 | 登录服务器 |
| central-server | 8084 | 中央服务器 |
| balance-server | 8085 | 负载均衡服务器 |

## 日志

日志文件位于各模块的logs目录中：
- `logs/gate-server.log`
- `logs/scene-server.log`
- `logs/login-server.log`
- `logs/central-server.log`
- `logs/balance-server.log`

## 注意事项

1. 所有服务都已配置为使用dev（开发）配置文件启动
2. 确保服务器环境安装了Java 21或更高版本
3. 如果在生产环境部署，请修改启动脚本中的profile参数为prod
4. 部署前请确保已经成功编译并生成了所有jar包

## 故障排除

### 服务无法启动

1. 检查Java版本：`java -version`
2. 检查端口是否被占用：`netstat -an | grep 808`
3. 查看日志：`tail -f logs/[服务名].log`

### 编译失败

1. 清理Maven缓存：`mvn clean`
2. 重新编译：`mvn package -DskipTests`
3. 如果仍有问题，检查Java版本：`mvn -version`

## 开发指南

### 添加新功能

1. 在对应模块的src/main/java目录下创建Java类
2. 实现所需功能
3. 添加单元测试到src/test/java目录
4. 运行测试：`mvn test`
5. 重新编译：`mvn package`

### 调试模式

添加JVM调试参数：
```bash
java -agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005 -jar [服务名].jar
```

## 贡献

1. Fork项目仓库
2. 创建功能分支：`git checkout -b [功能名]`
3. 实现功能并提交
4. 推送分支并创建拉取请求

## 许可证

本项目遵循LICENSE文件中指定的许可证。
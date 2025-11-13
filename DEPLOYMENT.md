# Java Last War 项目部署指南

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
└── integration-test/         # 集成测试模块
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
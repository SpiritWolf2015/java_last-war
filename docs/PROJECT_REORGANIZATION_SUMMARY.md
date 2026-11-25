# Java Last War 项目重组总结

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


## 完成的任务

### 1. 检查并处理src文件夹内容

✅ **结果**: 发现src文件夹包含scene-server的业务逻辑代码，这些代码已经正确移动到scene-server模块中，空的src目录已保留。

### 2. 整理Python和CMD脚本

✅ **完成**: 创建了scripts目录并按类型分类组织所有脚本：
- `scripts/python/` - 所有Python修复脚本
- `scripts/cmd/` - Windows批处理脚本
- `scripts/shell/` - Linux Shell脚本
- `scripts/docker/` - Docker配置文件

### 3. 添加Linux Shell脚本

✅ **创建的脚本**:
- `scripts/shell/build.sh` - 编译所有模块
- `scripts/shell/start-all.sh` - 启动所有服务器服务
- `scripts/shell/stop-all.sh` - 停止所有服务器服务

### 4. 创建Docker配置

✅ **创建的文件**:
- `scripts/docker/Dockerfile` - Docker镜像配置
- `scripts/docker/docker-compose.yml` - Docker Compose配置

## 最终项目结构

```
java_last-war/
├── pom.xml                 # Maven父项目配置
├── README.md               # 项目说明
├── DEPLOYMENT.md           # 部署指南
├── LICENSE                 # 许可证
├── PROJECT_REORGANIZATION_SUMMARY.md  # 本文件
├── scripts/                # 脚本目录
│   ├── python/             # Python脚本
│   ├── cmd/                # Windows批处理脚本
│   ├── shell/              # Linux Shell脚本
│   └── docker/              # Docker配置
├── common/                # 通用模块
├── gate-server/            # 网关服务器模块
├── scene-server/            # 场景服务器模块
├── login-server/           # 登录服务器模块
├── central-server/          # 中央服务器模块
├── balance-server/          # 负载均衡服务器模块
├── test-client/            # 测试客户端模块
```

## 使用方法

### 编译项目

Windows: `mvn clean package -DskipTests`
Linux: `./scripts/shell/build.sh`

### 运行服务

Windows: `scripts/cmd/start-all.bat`
Linux: `./scripts/shell/start-all.sh`

### Docker部署

```bash
# 构建并运行所有服务
docker-compose up --build
```

## 端口分配

- gate-server: 8081
- scene-server: 8082
- login-server: 8083
- central-server: 8084
- balance-server: 8085

## 注意事项

1. 所有服务都已配置为使用dev（开发）配置文件启动
2. 日志文件位于各模块的logs目录中
3. 在生产环境部署时，请修改启动脚本中的profile参数为prod
4. 部署前请确保已经成功编译并生成了所有jar包

## 完成时间

2025-11-13

所有请求的任务已完成！
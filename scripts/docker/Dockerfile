# 使用 Java 25 作为基础镜像
FROM eclipse-temurin:25-jre

# 设置工作目录
WORKDIR /app

# 创建日志目录
RUN mkdir -p /app/logs

# 创建 SQLite 数据目录
RUN mkdir -p /app/data

# 复制所有可执行 jar（maven-shade-plugin 产物）
COPY gate-server/target/gate-server-1.0.0-exec.jar .
COPY scene-server/target/scene-server-1.0.0-exec.jar .
COPY login-server/target/login-server-1.0.0-exec.jar .
COPY central-server/target/central-server-1.0.0-exec.jar .
COPY balance-server/target/balance-server-1.0.0-exec.jar .

# 暴露端口（与 ServerConfig.xml 的真实 TCP 端口一致）
EXPOSE 31001 40001 50001 60001 7001

# 默认启动命令；docker-compose.yml 的 command 会按服务覆盖
CMD ["java", "-jar", "gate-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

"""重新生成 Docker 部署文件（与 scripts/lastwar.py 的 docker 子命令配套）。

生成器只做一件事：把 Dockerfile 与 docker-compose.yml 写成当前目标态内容。
五个服务各自用 -exec.jar 与显式 --mode=ALL_IN_ONE 启动，SHALL NOT 引用
已删除的 shell 脚本；端口映射与 ServerConfig.xml / 现有 compose 保持一致。
"""

import os

root = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

dockerfile_content = """# 使用 Java 25 作为基础镜像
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
"""

docker_compose_content = """version: '3'

services:
  gate-server:
    build:
      context: ../..
      dockerfile: scripts/docker/Dockerfile
    ports:
      - "40001:40001"
    volumes:
      - ./logs:/app/logs
    environment:
      - NACOS_SERVER_ADDR=nacos:8848
      - NACOS_REGISTER_IP=host.docker.internal
      - SERVER_BIND_HOST=0.0.0.0
    extra_hosts:
      - "host.docker.internal:host-gateway"
    depends_on:
      nacos:
        condition: service_healthy
    command: ["java", "-jar", "gate-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

  scene-server:
    build:
      context: ../..
      dockerfile: scripts/docker/Dockerfile
    ports:
      - "50001:50001"
    volumes:
      - ./logs:/app/logs
    environment:
      - NACOS_SERVER_ADDR=nacos:8848
      - NACOS_REGISTER_IP=host.docker.internal
      - SERVER_BIND_HOST=0.0.0.0
    extra_hosts:
      - "host.docker.internal:host-gateway"
    depends_on:
      nacos:
        condition: service_healthy
    command: ["java", "-jar", "scene-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

  login-server:
    build:
      context: ../..
      dockerfile: scripts/docker/Dockerfile
    ports:
      - "31001:31001"
    volumes:
      - ./logs:/app/logs
    environment:
      - NACOS_SERVER_ADDR=nacos:8848
      - NACOS_REGISTER_IP=host.docker.internal
      - SERVER_BIND_HOST=0.0.0.0
    extra_hosts:
      - "host.docker.internal:host-gateway"
    depends_on:
      nacos:
        condition: service_healthy
    command: ["java", "-jar", "login-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

  central-server:
    build:
      context: ../..
      dockerfile: scripts/docker/Dockerfile
    ports:
      - "60001:60001"
      - "60002:60002"
    volumes:
      - ./logs:/app/logs
      - ../../data:/app/data
    environment:
      - NACOS_SERVER_ADDR=nacos:8848
      - NACOS_REGISTER_IP=host.docker.internal
      - SERVER_BIND_HOST=0.0.0.0
    extra_hosts:
      - "host.docker.internal:host-gateway"
    depends_on:
      nacos:
        condition: service_healthy
    command: ["java", "-jar", "central-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

  balance-server:
    build:
      context: ../..
      dockerfile: scripts/docker/Dockerfile
    ports:
      - "7001:7001"
    volumes:
      - ./logs:/app/logs
    environment:
      - NACOS_SERVER_ADDR=nacos:8848
      - NACOS_REGISTER_IP=host.docker.internal
      - SERVER_BIND_HOST=0.0.0.0
    extra_hosts:
      - "host.docker.internal:host-gateway"
    depends_on:
      nacos:
        condition: service_healthy
    command: ["java", "-jar", "balance-server-1.0.0-exec.jar", "--mode=ALL_IN_ONE"]

  nacos:
    image: nacos/nacos-server:v2.5.2
    environment:
      - MODE=standalone
      - PREFER_HOST_MODE=hostname
    ports:
      - "8848:8848"
      - "9848:9848"
    healthcheck:
      test: ["CMD-SHELL", "curl -fsS http://127.0.0.1:8848/nacos/v1/console/health/readiness > /dev/null || exit 1"]
      interval: 5s
      timeout: 3s
      retries: 30
      start_period: 10s
"""

dockerfile_path = os.path.join(root, "scripts", "docker", "Dockerfile")
with open(dockerfile_path, "w", encoding="utf-8", newline="\n") as f:
    f.write(dockerfile_content)
print("updated: " + dockerfile_path)

docker_compose_path = os.path.join(root, "scripts", "docker", "docker-compose.yml")
with open(docker_compose_path, "w", encoding="utf-8", newline="\n") as f:
    f.write(docker_compose_content)
print("updated: " + docker_compose_path)

print("Docker deployment files regenerated")

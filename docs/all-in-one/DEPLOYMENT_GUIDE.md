# All-in-One 开发模式部署指南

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


## 部署概述

All-in-One 开发模式支持多种部署方式，从本地开发到生产环境部署，提供灵活的配置选项。

## 本地开发部署

### 1. 环境准备

```bash
# 检查Java版本
java -version  # 需要 Java 21+

# 检查Maven版本
mvn -version   # 需要 Maven 3.8+

# 检查Git版本
git --version
```

### 2. 项目初始化

```bash
# 克隆项目（如果适用）
git clone <repository-url>
cd lastwar-server

# 安装依赖
mvn clean install -DskipTests

# 创建数据目录
mkdir -p ./data
```

### 3. 启动开发环境

#### 方式一：Maven插件启动
```bash
# 启动All-in-One开发模式
mvn spring-boot:run -Dspring-boot.run.profiles=dev-all-in-one

# 带调试参数启动
mvn spring-boot:run -Dspring-boot.run.profiles=dev-all-in-one \
  -Dspring-boot.run.jvmArguments="-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005"
```

#### 方式二：Java命令启动
```bash
# 编译打包
mvn clean package -DskipTests

# 启动应用
java -jar target/lastwar-all-in-one-1.0.0-exec.jar \
  --mode=ALL_IN_ONE

# 带JVM参数启动
java -Xmx2g -Xms1g -jar target/lastwar-all-in-one-1.0.0-exec.jar \
  --mode=ALL_IN_ONE \
  --server.port=8080
```

#### 方式三：IDE启动

**IntelliJ IDEA配置：**
1. 打开 "Run/Debug Configurations"
2. 添加 "Spring Boot" 配置
3. 设置主类：`com.gzc.just.play.last.war.AllInOneApplication`
4. VM参数：`--mode=ALL_IN_ONE`
5. 启动配置

**Eclipse配置：**
1. 右键项目 → Run As → Run Configurations
2. 创建新的 Spring Boot App 配置
3. 设置 Profile：`dev-all-in-one`
4. 应用并运行

### 4. 验证部署

```bash
# 检查应用状态
curl http://localhost:8080/api/all-in-one/health

# 检查环境信息
curl http://localhost:8080/api/all-in-one/environment

# 检查数据库连接
curl http://localhost:8080/api/all-in-one/db-info
```

## Docker 容器化部署

### 1. Dockerfile 配置

```dockerfile
FROM openjdk:21-jdk-slim

# 设置工作目录
WORKDIR /app

# 复制JAR文件
COPY target/lastwar-all-in-one-1.0.0-exec.jar app.jar

# 创建数据目录
RUN mkdir -p /app/data

# 设置环境变量
ENV SPRING_PROFILES_ACTIVE=dev-all-in-one
ENV JAVA_OPTS="-Xmx2g -Xms1g"

# 暴露端口
EXPOSE 8080

# 启动应用
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar --spring.profiles.active=$SPRING_PROFILES_ACTIVE"]
```

### 2. Docker Compose 配置

```yaml
version: '3.8'

services:
  lastwar-dev:
    build: .
    ports:
      - "8080:8080"
    volumes:
      - ./data:/app/data
      - ./logs:/app/logs
    environment:
      - SPRING_PROFILES_ACTIVE=dev-all-in-one
      - JAVA_OPTS=-Xmx2g -Xms1g
    restart: unless-stopped
    
  # 可选：数据库管理工具
  adminer:
    image: adminer
    ports:
      - "8081:8080"
    depends_on:
      - lastwar-dev
```

### 3. 构建和运行

```bash
# 构建镜像
docker build -t lastwar/all-in-one:dev .

# 运行容器
docker run -d \
  --name lastwar-dev \
  -p 8080:8080 \
  -v $(pwd)/data:/app/data \
  -e SPRING_PROFILES_ACTIVE=dev-all-in-one \
  lastwar/all-in-one:dev

# 使用Docker Compose
docker-compose up -d
```

## 生产环境部署

### 1. 生产环境配置

#### application-prod.yml
```yaml
spring:
  profiles: prod
  
  # MySQL数据库配置
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://${DB_HOST:localhost}:${DB_PORT:3306}/${DB_NAME:lastwar}
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD:password}
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
      
  # Redis缓存配置
  redis:
    host: ${REDIS_HOST:localhost}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    database: 0
    
  # JPA配置
  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
    
# 服务器配置
server:
  port: 8080
  compression:
    enabled: true
    
# 监控配置
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics
  endpoint:
    health:
      show-details: when_authorized
      
# 安全配置
security:
  basic:
    enabled: true
```

### 2. 环境变量配置

```bash
# 数据库配置
export DB_HOST=mysql.prod.internal
export DB_PORT=3306
export DB_NAME=lastwar
export DB_USERNAME=lastwar_user
export DB_PASSWORD=secure_password

# Redis配置
export REDIS_HOST=redis.prod.internal
export REDIS_PORT=6379
export REDIS_PASSWORD=redis_password

# JVM配置
export JAVA_OPTS="-Xmx4g -Xms2g -XX:+UseG1GC -XX:MaxGCPauseMillis=200"
```

### 3. 生产环境启动

```bash
# 使用环境变量启动
java $JAVA_OPTS -jar lastwar-all-in-one-1.0.0-exec.jar \
  --mode=CLUSTER \
  --server.port=8080

# 使用Docker生产环境
docker run -d \
  --name lastwar-prod \
  -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e DB_HOST=mysql.prod.internal \
  -e DB_PASSWORD=secure_password \
  -e REDIS_HOST=redis.prod.internal \
  -e JAVA_OPTS="-Xmx4g -Xms2g" \
  lastwar/all-in-one:prod
```

## Kubernetes 部署

### 1. Deployment 配置

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: lastwar-all-in-one
  labels:
    app: lastwar
spec:
  replicas: 3
  selector:
    matchLabels:
      app: lastwar
  template:
    metadata:
      labels:
        app: lastwar
    spec:
      containers:
      - name: lastwar
        image: lastwar/all-in-one:prod
        ports:
        - containerPort: 8080
        env:
        - name: SPRING_PROFILES_ACTIVE
          value: "prod"
        - name: DB_HOST
          valueFrom:
            secretKeyRef:
              name: db-secret
              key: host
        - name: DB_PASSWORD
          valueFrom:
            secretKeyRef:
              name: db-secret
              key: password
        resources:
          requests:
            memory: "2Gi"
            cpu: "500m"
          limits:
            memory: "4Gi"
            cpu: "1000m"
        livenessProbe:
          httpGet:
            path: /api/all-in-one/health
            port: 8080
          initialDelaySeconds: 30
          periodSeconds: 10
        readinessProbe:
          httpGet:
            path: /api/all-in-one/health
            port: 8080
          initialDelaySeconds: 5
          periodSeconds: 5
```

### 2. Service 配置

```yaml
apiVersion: v1
kind: Service
metadata:
  name: lastwar-service
spec:
  selector:
    app: lastwar
  ports:
  - port: 80
    targetPort: 8080
  type: LoadBalancer
```

### 3. 应用部署

```bash
# 创建命名空间
kubectl create namespace lastwar

# 部署Secret（包含数据库密码等）
kubectl apply -f k8s/secrets.yaml -n lastwar

# 部署应用
kubectl apply -f k8s/deployment.yaml -n lastwar
kubectl apply -f k8s/service.yaml -n lastwar

# 检查部署状态
kubectl get pods -n lastwar
kubectl get services -n lastwar
```

## 持续集成/持续部署 (CI/CD)

### 1. GitHub Actions 配置

```yaml
name: Build and Deploy

on:
  push:
    branches: [ main ]
  pull_request:
    branches: [ main ]

jobs:
  build:
    runs-on: ubuntu-latest
    
    steps:
    - uses: actions/checkout@v3
    
    - name: Set up JDK 21
      uses: actions/setup-java@v3
      with:
        java-version: '21'
        distribution: 'temurin'
        
    - name: Build with Maven
      run: mvn clean package -DskipTests
      
    - name: Run Tests
      run: mvn test
      
    - name: Build Docker image
      run: docker build -t lastwar/all-in-one:${{ github.sha }} .
      
    - name: Deploy to Kubernetes
      if: github.ref == 'refs/heads/main'
      run: |
        # 部署到K8s集群
        kubectl set image deployment/lastwar-all-in-one \
          lastwar=lastwar/all-in-one:${{ github.sha }} -n lastwar
```

### 2. Jenkins Pipeline

```groovy
pipeline {
    agent any
    
    stages {
        stage('Build') {
            steps {
                sh 'mvn clean package -DskipTests'
            }
        }
        
        stage('Test') {
            steps {
                sh 'mvn test'
            }
        }
        
        stage('Docker Build') {
            steps {
                sh 'docker build -t lastwar/all-in-one:${BUILD_NUMBER} .'
            }
        }
        
        stage('Deploy to Dev') {
            when {
                branch 'develop'
            }
            steps {
                sh 'kubectl set image deployment/lastwar-dev lastwar=lastwar/all-in-one:${BUILD_NUMBER}'
            }
        }
        
        stage('Deploy to Prod') {
            when {
                branch 'main'
            }
            steps {
                input 'Deploy to production?'
                sh 'kubectl set image deployment/lastwar-prod lastwar=lastwar/all-in-one:${BUILD_NUMBER}'
            }
        }
    }
}
```

## 监控和日志

### 1. 应用监控

#### Prometheus 配置
```yaml
# application-prod.yml
management:
  endpoints:
    web:
      exposure:
        include: prometheus
  metrics:
    export:
      prometheus:
        enabled: true
    distribution:
      percentiles-histogram:
        http.server.requests: true
```

#### Grafana 仪表板
```json
{
  "title": "LastWar All-in-One Metrics",
  "panels": [
    {
      "title": "JVM Memory",
      "targets": [
        {
          "expr": "jvm_memory_used_bytes{area=\"heap\"}"
        }
      ]
    }
  ]
}
```

### 2. 日志配置

#### Logback 配置
```xml
<configuration>
    <springProfile name="dev-all-in-one">
        <appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">
            <encoder>
                <pattern>%d{yyyy-MM-dd HH:mm:ss} - %msg%n</pattern>
            </encoder>
        </appender>
        <root level="DEBUG">
            <appender-ref ref="CONSOLE" />
        </root>
    </springProfile>
    
    <springProfile name="prod">
        <appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
            <file>./logs/lastwar.log</file>
            <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
                <fileNamePattern>./logs/lastwar.%d{yyyy-MM-dd}.log</fileNamePattern>
                <maxHistory>30</maxHistory>
            </rollingPolicy>
            <encoder>
                <pattern>%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} - %msg%n</pattern>
            </encoder>
        </appender>
        <root level="INFO">
            <appender-ref ref="FILE" />
        </root>
    </springProfile>
</configuration>
```

## 备份和恢复

### 1. 开发环境备份

```bash
# 备份SQLite数据库
cp ./data/lastwar_dev.db ./backup/lastwar_dev_$(date +%Y%m%d).db

# 备份配置文件
cp -r ./config ./backup/config_$(date +%Y%m%d)
```

### 2. 生产环境备份

```bash
# MySQL数据库备份
mysqldump -h mysql.prod.internal -u lastwar_user -p lastwar > backup/lastwar_$(date +%Y%m%d).sql

# Redis数据备份
redis-cli -h redis.prod.internal BGSAVE
```

## 故障排除

### 1. 常见问题

#### 应用启动失败
```bash
# 检查端口占用
netstat -tulpn | grep 8080

# 检查日志
tail -f ./logs/application.log

# 检查内存使用
jps -l
jstat -gc <pid>
```

#### 数据库连接问题
```bash
# 测试MySQL连接
mysql -h mysql.prod.internal -u lastwar_user -p lastwar

# 测试Redis连接
redis-cli -h redis.prod.internal PING
```

### 2. 性能调优

#### JVM 参数优化
```bash
# 生产环境推荐参数
JAVA_OPTS="-Xmx4g -Xms4g -XX:+UseG1GC 
  -XX:MaxGCPauseMillis=200 
  -XX:ParallelGCThreads=4 
  -XX:ConcGCThreads=2 
  -XX:InitiatingHeapOccupancyPercent=35"
```

#### 数据库连接池优化
```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 20
      minimum-idle: 10
      connection-timeout: 30000
      idle-timeout: 600000
      max-lifetime: 1800000
```

通过以上部署指南，您可以轻松地将All-in-One开发模式部署到各种环境中，从本地开发到生产环境，确保应用的稳定性和性能。
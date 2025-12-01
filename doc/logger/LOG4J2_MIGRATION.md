# 切换到Log4j2的方案

如果Logback版本问题无法解决，可以切换到Log4j2。以下是切换步骤：

## 1. 修改pom.xml

### 1.1 排除默认的Logback依赖
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter</artifactId>
    <exclusions>
        <exclusion>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-logging</artifactId>
        </exclusion>
    </exclusions>
</dependency>

<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-web</artifactId>
    <exclusions>
        <exclusion>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-logging</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

### 1.2 添加Log4j2依赖
```xml
<!-- Log4j2依赖 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-log4j2</artifactId>
</dependency>
```

### 1.3 在dependencyManagement中添加Log4j2版本管理
```xml
<!-- Log4j2版本管理 -->
<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-api</artifactId>
    <version>2.23.1</version>
</dependency>

<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-core</artifactId>
    <version>2.23.1</version>
</dependency>

<dependency>
    <groupId>org.apache.logging.log4j</groupId>
    <artifactId>log4j-slf4j-impl</artifactId>
    <version>2.23.1</version>
</dependency>
```

## 2. 配置文件

### 2.1 创建log4j2.xml配置文件
在`src/main/resources`目录下创建`log4j2.xml`文件：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<Configuration status="WARN">
    <Appenders>
        <!-- 控制台输出 -->
        <Console name="Console" target="SYSTEM_OUT">
            <PatternLayout pattern="%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n"/>
        </Console>
        
        <!-- 文件输出 -->
        <RollingFile name="File" fileName="logs/all-in-one-server.log" 
                     filePattern="logs/all-in-one-server-%d{yyyy-MM-dd}-%i.log">
            <PatternLayout pattern="%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n"/>
            <Policies>
                <TimeBasedTriggeringPolicy interval="1" modulate="true"/>
                <SizeBasedTriggeringPolicy size="10 MB"/>
            </Policies>
            <DefaultRolloverStrategy max="7"/>
        </RollingFile>
    </Appenders>
    
    <Loggers>
        <Root level="info">
            <AppenderRef ref="Console"/>
            <AppenderRef ref="File"/>
        </Root>
        
        <!-- 特定包的日志级别 -->
        <Logger name="com.gzc.just.play.last.war" level="debug" additivity="false">
            <AppenderRef ref="Console"/>
            <AppenderRef ref="File"/>
        </Logger>
        
        <Logger name="org.hibernate.SQL" level="debug" additivity="false">
            <AppenderRef ref="Console"/>
            <AppenderRef ref="File"/>
        </Logger>
    </Loggers>
</Configuration>
```

### 2.2 修改application.yml中的日志配置
将Spring Boot的日志配置部分简化：

```yaml
# 日志配置 - 简化，因为使用log4j2.xml配置
logging:
  config: classpath:log4j2.xml
```

## 3. 优缺点

### 优点：
1. Log4j2是Apache项目，与Spring Boot 3.x兼容性更好
2. 性能通常优于Logback
3. 支持异步日志，性能更高
4. 配置更灵活

### 缺点：
1. 需要修改配置文件格式
2. 需要排除默认的Logback依赖
3. 可能需要调整现有的日志输出格式

## 4. 实施步骤
1. 修改pom.xml，排除Logback，添加Log4j2
2. 创建log4j2.xml配置文件
3. 修改application.yml中的日志配置
4. 重新构建和测试

## 5. 验证
1. 应用启动后检查日志输出
2. 确认日志文件生成在正确位置
3. 确认日志格式符合预期
4. 检查特定包的日志级别是否生效
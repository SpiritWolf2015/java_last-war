# Java项目版本兼容性说明

## 问题分析

在升级过程中遇到了以下主要问题：

1. **Logback版本兼容性问题**
   - 原因：Logback 1.4.11与Spring Boot 3.5.8不兼容
   - 解决：切换到Log4j2日志框架

2. **Bean名称冲突问题**
   - 原因：自定义的NacosServiceDiscovery Bean与Spring Cloud Alibaba自动配置的Bean同名
   - 解决：重命名自定义Bean并启用Bean定义覆盖

3. **Spring Boot与Spring Cloud版本不兼容问题**
   - 原因：Spring Boot 3.5.8与Spring Cloud 2023.0.6不兼容
   - 解决：将Spring Boot降级到3.2.8

## 最终版本配置

### 核心版本
- Spring Boot: 3.2.8
- Spring Cloud: 2023.0.6
- Spring Cloud Alibaba: 2023.0.1.2
- Nacos: 2.5.2
- Log4j2: 2.23.1
- SLF4J: 2.0.12

### 依赖修改
1. 将日志系统从Logback切换到Log4j2
2. 排除了Nacos客户端中的Logback依赖
3. 重命名了自定义的Nacos服务发现和注册Bean
4. 启用了Bean定义覆盖功能

### 启动方式
1. 使用run-all-in-one.bat脚本（推荐）
2. 命令行：`java -jar all-in-one/target/all-in-one-1.0.0.jar --spring.profiles.active=dev-all-in-one`
3. IDE中直接运行AllInOneApplication.main()

## 兼容性说明

根据官方文档，Spring Cloud 2023.0.6系列与Spring Boot 3.2.x系列兼容。

如果需要升级到更新的Spring Boot版本，请参考：
- Spring Cloud 2023.0.x → Spring Boot 3.2.x
- Spring Cloud 2023.1.x → Spring Boot 3.3.x

## 日志配置

项目使用Log4j2作为日志框架，配置文件为：
- 主配置：`all-in-one/src/main/resources/log4j2.xml`
- Spring Boot配置：`application.yml`中的`logging.config: classpath:log4j2.xml`

## 注意事项

1. 如需修改Spring Boot版本，请确保与Spring Cloud版本兼容
2. 修改日志相关配置时，请同时更新log4j2.xml文件
3. 如遇到Bean冲突，可通过以下方式解决：
   - 重命名Bean：`@Component("customName")`
   - 启用覆盖：`spring.main.allow-bean-definition-overriding=true`
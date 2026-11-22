# compile-time-di-graph Specification

## Purpose

约定业务单例与消息处理器由编译期对象图持有与提供：依赖缺失、循环依赖在构建期失败，
运行期 SHALL NOT 依赖容器按类型扫描或反查来取得实例；工程**不依赖 Spring Boot**，启动由各模块
手写 `main()` 承担：读 XML 配置 → 构造显式工厂 → 构建编译期 DI 图 → 启动 Netty → 注册关闭钩子，
SHALL NOT 持有业务 bean，配置只在构造期从 XML 读取一次并经构造器注入。

## Requirements

### Requirement: 进程级单例 SHALL 由编译期对象图持有

进程内只需一份实例的配置管理器、注册表、网关与网络服务 SHALL 由编译期 DI 图的根组件构造并持有，
SHALL NOT 出现第二套单例入口，SHALL NOT 依赖运行时容器按类型查找实例。

#### Scenario: 进程内只有一份
- **WHEN** 图中多处注入同一个进程级类型
- **THEN** SHALL 得到根组件持有的同一实例
- **AND** 该实例 SHALL 在根组件构建期完成加载

#### Scenario: 无第二套入口
- **WHEN** 检查进程级单例的获取方式
- **THEN** SHALL NOT 出现手写静态单例、静态取实例方法或运行时容器反查
- **AND** 加载日志 SHALL 集中在根组件构建阶段

### Requirement: 依赖缺失与循环依赖 SHALL 在构建期失败

进程级对象图中缺少提供者或出现构造器循环 SHALL 使构建失败并指出缺失项或循环路径，
SHALL NOT 以 setter 注入、延迟注入或字段默认值兜底掩盖。

#### Scenario: 缺少提供者
- **WHEN** 图中新增一个依赖而在根组件中无对应提供者
- **THEN** 构建 SHALL 失败并指出缺失的依赖类型

#### Scenario: 构造器循环
- **WHEN** 两个进程级类型互相声明为构造依赖
- **THEN** 构建 SHALL 失败并指出循环路径
- **AND** SHALL NOT 用 setter 注入把循环推迟到运行期

#### Scenario: 无字段兜底
- **WHEN** 某个进程级依赖字段被声明
- **THEN** SHALL 由构造器注入且无字段初始化兜底
- **AND** 依赖缺失时 SHALL 快速失败而非静默使用未加载实例

### Requirement: 消息处理器与反序列化器 SHALL 由编译期图提供显式集合

按服务器类型分发的消息处理器与反序列化器 SHALL 由图以显式集合提供并在启动期注册，
SHALL NOT 依赖运行时容器按类型扫描 bean；未注册的消息 SHALL 显式失败。

#### Scenario: 启动期注册
- **WHEN** 一个服务器实例启动
- **THEN** SHALL 从图中取得本服类型的处理器与反序列化器集合并完成注册
- **AND** 缺失项 SHALL 在启动阶段报出

#### Scenario: 归属歧义显式失败
- **WHEN** 同一命名空间与消息 ID 出现多个候选处理器
- **THEN** SHALL 判定归属歧义并报错
- **AND** SHALL NOT 采用首个认领者

### Requirement: 手写启动壳 SHALL 只负责启动、配置与外部集成

各模块手写 `main()` SHALL 只做进程启动、`ServerConfig.xml` 等 XML 配置读取与 Nacos 等外部集成封装；
它 SHALL NOT 依赖 Spring Boot，SHALL NOT 引入 Spring 容器注解或 `SpringApplication.run`，
SHALL NOT 持有、扫描或注入业务对象，SHALL NOT 向业务对象图传入容器上下文。
业务对象图 SHALL 由启动壳在明确时机构建、启动与关闭；生命周期走显式 `init()` / `close()`。

#### Scenario: 壳与图之间只传配置与外部客户端
- **WHEN** 启动壳构建业务对象图
- **THEN** SHALL 只传入配置值对象与外部客户端对象（如 Nacos 客户端）
- **AND** SHALL NOT 传入容器上下文或让容器持有任何业务 bean

#### Scenario: 绑定成功后注册
- **WHEN** 一个服务器完成 TCP 端口绑定
- **THEN** 壳 SHALL 随后复用 Nacos 客户端注册服务发现并标记就绪
- **AND** SHALL NOT 在绑定前注册就绪状态
- **AND** 服务发现缺依赖时 SHALL 显式失败，SHALL NOT 加本地兜底或静默降级

#### Scenario: 关闭钩子
- **WHEN** JVM 关闭钩子触发（手写 `main()` 注册）
- **THEN** SHALL 经显式 `close()` 回调调用图入口 shutdown，依次停止全局线程、关闭连接与释放资源
- **AND** 关闭后 SHALL 不再接受新任务

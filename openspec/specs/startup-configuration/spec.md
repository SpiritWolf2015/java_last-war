# startup-configuration Specification

## Purpose
服务启动配置与装配的终态约束：启动参数一律由 XML 读取（优先复用与 C++ 原件同构的 XML），
进程级与每 TCP 连接会话的依赖由编译期装配图显式构造，启动入口不依赖 Spring 容器，
部署形态由启动参数或配置显式选择，配置缺失使用显式默认值或使启动失败。

## Requirements

### Requirement: 服务启动 SHALL 由 XML 配置与显式装配驱动且不依赖 Spring 容器
服务器的启动配置 SHALL 从 XML 文件读取，且优先复用与 C++ 原件同构的 XML；
进程级与每 TCP 连接会话的依赖 SHALL 由编译期装配图显式构造；
启动入口 SHALL NOT 依赖 Spring 容器；部署形态 SHALL 由启动参数或配置显式选择，
SHALL NOT 依赖运行时 profile 的隐式切换；配置缺失 SHALL 使用显式默认值或使启动失败，
SHALL NOT 静默兜底。

#### Scenario: S1 XML 配置加载
- **WHEN** 服务以 XML 配置启动
- **THEN** 所有启动配置项 SHALL 从 XML 读取，缺失键 SHALL 使用显式默认值或使启动失败
- **AND** SHALL NOT 从 `application*.yml` 或 Spring 配置源读取启动参数

#### Scenario: S2 部署形态显式选择
- **WHEN** 启动参数选择 all-in-one 单进程形态
- **THEN** SHALL 使用 SQLite + Caffeine 且该形态完整可用
- **AND** 当选择多进程集群形态而其 MySQL + Redis 实现尚未提供时，SHALL 显式报错说明
  该形态待后续实现，SHALL NOT 静默降级到本地实现或返回空实现

#### Scenario: S3 无 Spring 容器启动
- **WHEN** 服务主入口完成「读取配置 → 构建装配图 → 启动 → 关闭」全链路
- **THEN** 全链路 SHALL 不加载 Spring 容器，且运行时依赖 SHALL NOT 包含 Spring Boot
- **AND** 关闭 SHALL 走显式生命周期回调，SHALL NOT 依赖容器销毁事件

### Requirement: 进程启动 SHALL 显式完成完整对象图装配并按序拉起与关闭，关闭 SHALL 逆序执行显式回调

服务主入口 SHALL 从 XML 读取全部启动配置并显式构造进程级依赖，SHALL 构建编译期装配图、按依赖顺序执行初始化回调与网络监听，SHALL 在关闭时逆序执行显式销毁回调，SHALL NOT 依赖任何容器的隐式生命周期事件，SHALL NOT 出现「配置已读但对象图未构建、服务未拉起」的空壳启动，SHALL NOT 出现配置字段仍为默认值 0 或 null 的半成品装配。

#### Scenario: S4 启动链路完整接线
- **WHEN** 在无 Spring 容器的环境下执行服务主入口
- **THEN** 配置读取、进程级对象构造、装配图构建、生命周期初始化、网络监听 SHALL 依次完成
- **AND** 关闭 SHALL 逆序执行各显式回调，SHALL NOT 依赖容器销毁事件

#### Scenario: S5 生命周期回调显式化
- **WHEN** 服务启动与关闭
- **THEN** 所有初始化与销毁 SHALL 由启动壳按确定顺序显式调用
- **AND** 启动链路 SHALL NOT 依赖 `@PostConstruct` / `@PreDestroy` 容器回调触发

#### Scenario: S6 网络监听开关可控
- **WHEN** 配置显式关闭网络自动启动
- **THEN** 对象图装配与生命周期链路 SHALL 仍完整执行且可验证
- **AND** SHALL NOT 绑定 TCP 端口、SHALL NOT 向服务发现注册实例

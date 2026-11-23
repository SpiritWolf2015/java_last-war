## ADDED Requirements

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

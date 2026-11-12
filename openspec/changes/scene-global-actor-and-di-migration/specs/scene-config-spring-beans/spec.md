# Spec Delta

## REMOVED Requirements

### Requirement: scene-server 的进程级配置 / 管理器 SHALL 由 Spring 容器管理
**Reason**: 业务对象的 DI 已按用户决定迁移到编译期对象图，Spring 容器不再持有业务单例（Spring Boot 启动壳本身保留，继续提供配置与 Nacos 封装）；该 requirement 以「SHALL 是 Spring `@Component`」为核心判定，迁移后不再成立。
**Migration**: 由 `compile-time-di-graph` 的「进程级单例 SHALL 由编译期对象图持有」取代，10 个配置管理器改为根组件 `@Singleton` 绑定，仍在启动构建期各创建一次；配置值由 Spring Boot 壳读取后以普通配置对象传入图。

### Requirement: 进程级单例 SHALL 经 BattleSession 传递给每战斗 / 每单位对象
**Reason**: 该要求绑定「由容器注入 `BattleSessionRuntimeFactory`」的传递路径；DI 迁移后进程级单例由编译期图直接提供给战斗级 service 构造器，不再经过容器注入工厂再写入 `BattleSession`。
**Migration**: 由 `battle-object-graph-composition` 的装配契约与 `compile-time-di-graph` 的构造器注入要求取代；每战斗 / 每单位对象仍 SHALL 从自己所属对象图取得配置，SHALL NOT 反向取运行时容器实例。

### Requirement: 调用点 SHALL 通过注入获取，SHALL NOT 保留 getInstance()
**Reason**: 其中「使用方 SHALL 通过注入获取实例」与「SHALL NOT 用 `ApplicationContextProvider.getBean` 桥接」的表述以 Spring 容器管理业务 bean 为前提；改造后业务 bean 由图持有，容器反查桥接不再可用（Spring Boot 启动壳保留但不持有业务 bean）。
**Migration**: 「无手写静态单例、无 `getInstance()`」的禁止项由 `.codebuddy/rules/禁止手写进程级单例.md` 与 `compile-time-di-graph` 的「无第二套入口」承接；实例获取统一改为编译期构造器注入。

### Requirement: 进程级单例的注入字段 SHALL NOT 使用 `new` 兜底初始化
**Reason**: 该要求以 `@Autowired(required = false)` 与「容器里那份 bean」为前提描述两套入口打架；DI 迁移后字段初始化兜底由编译期「依赖缺失即构建失败」直接禁止，无需容器专属措辞。
**Migration**: 由 `compile-time-di-graph` 的「依赖缺失与循环依赖 SHALL 在构建期失败」「无字段兜底」场景取代；配置解析结果与告警文案 SHALL 保持不变。

## MODIFIED Requirements

### Requirement: 配置解析行为 SHALL 保持不变（本次不改）

本次只改生命周期归属与获取方式，SHALL NOT 改变任何类的解析结果、回退顺序或告警文案；
DI 迁移后进程级配置由图根组件在构建期创建，加载与告警日志 SHALL 集中在该构建阶段。

#### Scenario: HeroBirthConfigManager 解析结果不变
- **WHEN** 迁移完成后查询 (1001, 1) 与 (1001, 2)
- **THEN** 出生点与朝向 SHALL 与改造前一致（7069,5971,10018 / 1,0,0；23263,5971,9949 / -1,0,-0.2）

#### Scenario: 解析与告警文案不变
- **WHEN** 迁移完成后触发一次配置加载
- **THEN** 解析结果、回退顺序与告警文案 SHALL 与迁移前一致
- **AND** SHALL NOT 出现重复的加载 / 告警日志

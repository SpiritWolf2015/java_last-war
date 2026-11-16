# common-share-bean-graph-retirement Specification

## Purpose

保证 common.share 下「无外部业务消费者」的 bean 图在被清理前，先经过运行时实例化与
连带依赖图的实证，避免仅凭静态引用缺失就删除仍被 Spring 创建、仍承担 AOP 织入或
初始化副作用的类。

## Requirements

### Requirement: 无外部消费者 bean 图的清理 SHALL 先经运行时实证

对 common 下被判为「疑似死代码」的类，SHALL NOT 仅凭「零 FQN import / 零短名引用 /
无接口注入」的静态结论删除；SHALL 先以运行日志确认每个类是否被 Spring 实例化、
条件是否激活、是否通过 AOP 或初始化回调被框架隐式消费，并据实分类登记。

#### Scenario: 逐个类确认实例化与条件激活状态

- **WHEN** 对目标类集合做运行时实证
- **THEN** 每个类 SHALL 产出「是否被创建单例实例 / 条件评估结论 / 有无运行时业务日志」
  三项证据，SHALL NOT 笼统归为死代码

#### Scenario: 区分条件未激活与被实例化的类

- **WHEN** 目标类带 `@ConditionalOnClass` / `@ConditionalOnProperty` 条件注解
- **THEN** 条件未激活（未实例化）的类 SHALL 与被条件激活（已实例化）的类分开登记，
  SHALL NOT 混为一类处置

### Requirement: 清理 SHALL 连带评估 bean 注入图与框架隐式消费

被实例化的类若通过构造器 / 字段 `@Autowired` 依赖其它配套类，或本身是 `@Aspect` 切面、
或带初始化日志副作用，清理 SHALL 连带评估整张 bean 图，SHALL NOT 只删单个类留下
悬空依赖或丢失 AOP / 初始化行为。

#### Scenario: 构造器注入与 AOP 切面纳入连带评估

- **WHEN** 某目标类通过构造器注入依赖配套类、或带 `@Aspect`、或初始化时产生业务日志
- **THEN** 清理方案 SHALL 列出其依赖的配套类与隐式消费路径，SHALL NOT 单独删除该类

#### Scenario: 清理 SHALL 分批且按实证逐类裁定

- **WHEN** 实证完成后进入清理子批
- **THEN** 清理 SHALL 分批推进、每批只删除当批实证确认「无外部消费者」的类；对由
  `@Import` 清单显式注册的类 SHALL 连带移除其清单项，对不在清单、不带构造型注解、不被实例化的
  纯 DTO / 接口 / 静态注册表闭包 SHALL NOT 改动 `@Import` 清单与覆盖度断言；清理 SHALL 按
  全限定名精确删除目标文件，SHALL NOT 按简单类名批量删除、SHALL NOT 误删简单名相同或近名的
  活跃类；被其它配置链（`DataAccessConfig` / `DevAllInOneAutoConfiguration`）共享的接口与 `@Bean`
  SHALL 保持不动，SHALL NOT 连带删除共享数据源装配链

### Requirement: 按接口注入的活类 SHALL 先裁定形态再决定是否迁移

对 common 下通过接口被 Spring 按类型注入、有真实业务消费者的活类，SHALL 先实证其构造型注解与注册位置、条件与生命周期语义、接口注入消费者、是否受 coverage 语义锁约束，再裁定「保持 Spring bean 永久例外」或「迁移入编译期图」，SHALL NOT 仅凭「应清除业务注解」的目标清注解入图、SHALL NOT 误判为死代码删除。

#### Scenario: 带条件或框架层注入的活类 SHALL 登记为永久例外

- **WHEN** 活类带 `@ConditionalOn*` / `@Primary` 多实现、`@Value` / `@PreDestroy` 生命周期、
  被 common 框架基类 `@Autowired` 注入、或作为「Spring 容器 → 各模块编译期图入口」的接口注入桥梁，
  且其构造型注解被 coverage 语义锁断言保留
- **THEN** 该类 SHALL 保持「Spring bean + 按接口注入」形态并登记为 8.2d 注解清除的永久例外，
  SHALL NOT 清构造型注解、SHALL NOT 改 `@Import` 清单与 coverage 断言、SHALL NOT 迁移入编译期图；
  已完成迁移的单实现 / 无条件 / 无框架层注入者 SHALL 记为样板，SHALL NOT 与永久例外混为一类处置

### Requirement: 同名类 SHALL 按全限定名复核后再登记或清理

对跨模块存在相同简单类名的类，SHALL 先按全限定名区分每一侧实现、核查各侧构造型注解与注册方式（含按类 `@Import` 时 bean 名为 FQN）、真实消费者与 import 归属、条件激活与运行日志实例化状态、bean 名与 `@Entity`/`@Table` 冲突，并据实证订正权威实现清单，SHALL NOT 凭简单类名或零 import 判死代码、SHALL NOT 在 FQN 复核批次顺手删除。

#### Scenario: 同名类的导错包与运行时注册冲突 SHALL 逐项复核

- **WHEN** 一组同名类分布在 common 与业务模块两侧、且被同一进程（all-in-one）同时注册
- **THEN** 复核 SHALL 逐侧登记 FQN / 构造型注解 / 注册 bean 名 / 真实消费者 import 归属，确认零导错包、
  bean 名互异、无 `@Entity`/`@Table` 同表冲突与 `BeanDefinitionOverrideException`；权威实现清单
  与实证不符时 SHALL 订正为当前形态，SHALL NOT 保留过时的注解 / 默认短 bean 名描述

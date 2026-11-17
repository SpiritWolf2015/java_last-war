# common-scaffold-retirement Specification

## Purpose

约束 common 下「被 Spring 实例化、零业务消费者、自成 bean 图」的自造脚手架类在清理前先经四维实证，并连带收敛其装配清单与覆盖度断言，避免仅凭零静态引用删除仍被运行时创建或仍有隐性消费者的类。

## Requirements

### Requirement: 零消费者脚手架的清理 SHALL 先经四维运行时实证

对 common 下带构造型注解、被容器实例化但疑似零业务消费者的自造脚手架类，SHALL NOT 仅凭「零 FQN import / 零短名引用」删除；SHALL 先实证 FQN import 与同包引用、专属业务方法全库调用点、测试与反射配置引用、以及启动日志中的实例化状态与 bean 名，确认自成 bean 图且无外部消费者、C++ 无对应移植语义后方可清理。

#### Scenario: 逐个类产出四维实证证据

- **WHEN** 对一组零消费者候选类做清理前实证
- **THEN** 每类 SHALL 产出「FQN import 与同包引用计数 / 专属业务方法全库调用点计数 / 测试与反射配置引用计数 / 启动日志实例化计数与 bean 名」四项证据，SHALL NOT 笼统归为死代码、SHALL NOT 误删全限定名相同或近名的活跃类

#### Scenario: 两条注册路径同时纳入实证

- **WHEN** 候选类既被 all-in-one 的 `@Import` 清单按类注册、又会被独立部署的 `@ComponentScan` 扫描注册
- **THEN** 实证 SHALL 覆盖两条路径，确认删除后两者都不再注册该 bean、且 SHALL NOT 改动扫描配置或其它共享装配链

### Requirement: 脚手架清理 SHALL 连带收敛装配清单与覆盖度断言

对由 `@Import` 清单按类显式注册的脚手架类，清理 SHALL 连带移除其清单项并同步更新覆盖度门禁的登记数组与项数断言，SHALL NOT 留下悬空的 `Class.forName` 门禁项或与实际清单项数不符的断言。

#### Scenario: 清单与断言随删除同步收敛

- **WHEN** 删除由 `@Import` 清单注册的类
- **THEN** 清单项数 SHALL 相应减少，覆盖度门禁的登记数组 SHALL 移除对应 FQN、项数断言 SHALL 与新清单一致，门禁的构造型注解遍历 SHALL NOT 因已删类抛 `ClassNotFoundException`

#### Scenario: 删类后运行时无悬空依赖

- **WHEN** 用删类后的新构建产物按原配置启动
- **THEN** SHALL 正常启动且五服按序就绪、SHALL NOT 出现 `BeanCreationException` / `NoSuchBeanDefinitionException` / 缺类异常 / `[CONFIG ERROR]`，共享装配链仍注册、被删类在启动日志零残留

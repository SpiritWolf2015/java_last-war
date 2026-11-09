# battle-layer-isolation-gate Specification

## Purpose
约束跨战斗状态隔离的验证深度：req3 的验证 SHALL 同时覆盖四层实现类的静态共享态、全局反查入口与两场战斗实例的真实写入隔离，避免仅依赖契约接口空标记检查或不可变值对象的身份比对。

## Requirements
### Requirement: 跨战斗状态隔离 SHALL 由静态结构与运行时写入双重断言验证
战斗内四层实现类的跨战斗状态隔离 SHALL 同时由静态结构断言与运行时写入断言验证，SHALL NOT 仅依赖契约接口自身的空标记检查或不可变值对象的身份比对。

#### Scenario: 实现类不持有共享运行态
- **WHEN** 四层实现类声明静态字段
- **THEN** SHALL NOT 出现非 final 的可变静态字段或承载战斗运行态的静态容器
- **AND** 确属进程级无状态用途的静态字段 SHALL 显式登记为豁免，豁免项 SHALL 在目标类确有声明

#### Scenario: 实现类不提供全局反查入口
- **WHEN** 四层实现类声明公开静态方法
- **THEN** SHALL NOT 提供按战斗标识反查其它战斗实例的入口
- **AND** 返回自身类型的静态工厂 SHALL NOT 因该断言被否决

#### Scenario: 两场战斗实例写入互不影响
- **WHEN** 两场战斗各自创建可写的同层类实例并写入不同状态
- **THEN** 一场的写入 SHALL NOT 改变另一场实例的状态
- **AND** 原有身份差异断言 SHALL 保留


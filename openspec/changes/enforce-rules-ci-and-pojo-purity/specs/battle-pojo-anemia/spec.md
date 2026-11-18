## ADDED Requirements

### Requirement: pojo 层的业务判定方法 SHALL 迁入 service 层并完成渐进销项
声明为 pojo 层的实现类 SHALL NOT 承载基于自身字段的业务判定方法（如有效性校验）；这类逻辑 SHALL 迁入对应 service 层，pojo 只保留字段、构造器与 Lombok 注解，完成后 SHALL 从已知缺口清单销项并由静态断言确认零手写方法。

#### Scenario: 3.1 业务判定方法迁出 pojo 后销项
- **WHEN** 某个登记的 pojo 类把带判定的方法迁入 service、访问器交给 Lombok、源码零手写方法
- **THEN** SHALL 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删除该类的 FQN 登记
- **AND** `pojoClassesHoldNoHandwrittenMethods` SHALL 确认未登记的该类零手写方法
- **AND** `knownPojoHandwrittenClassesAreStillImpure` stale 校验 SHALL 确认其余登记项仍确有手写方法

#### Scenario: 3.2 逻辑方法回灌 pojo 被拦下
- **WHEN** 把一个已迁出的业务判定方法重新写回 pojo 实现类
- **THEN** 静态断言 SHALL 因「未登记的手写方法」失败
- **AND** 语义锁定测试 SHALL 断言该 pojo 类零手写方法且不持有该判定方法

## ADDED Requirements

### Requirement: 渐进缺口清单 SHALL 随批次收敛，纯 DTO 类完成 Lombok 化后 SHALL 销项
`KNOWN_POJO_HANDWRITTEN_CLASSES` 登记的存量缺口 SHALL 按批次逐类 Lombok 化并同步销项；
纯数据载体类（只有纯访问器与值语义方法）删掉手写方法改由 Lombok 生成后，其 FQN SHALL
从清单删除，且 SHALL 由静态断言确认源码零手写方法、未登记、访问器签名不变。

#### Scenario: 2.1 纯 DTO 类 Lombok 化并销项
- **WHEN** 一个纯 DTO 类把全部手写 getter/setter/equals/hashCode 交给 Lombok 注解，源码不再含手写方法
- **THEN** 其 FQN SHALL 从渐进缺口清单删除
- **AND** `pojoClassesHoldNoHandwrittenMethods` SHALL 确认未登记的该类零手写方法
- **AND** `knownPojoHandwrittenClassesAreStillImpure` SHALL 确认剩余登记项仍确有手写方法
- **AND** 全库调用点 SHALL NOT 因 Lombok 接管而改动（生成的访问器签名与手写一致）

#### Scenario: 2.2 零调用点的自定义展示方法 SHALL 直接删除而非迁移
- **WHEN** 一个 POJO 的 `toString()` 含跨对象取数且全库无调用点
- **THEN** 该方法 SHALL 按「SHALL NOT 迁移死代码」直接删除
- **AND** SHALL NOT 用 `@ToString` 生成语义不同的替代字符串

#### Scenario: 2.3 销项类回灌手写方法被拦下
- **WHEN** 把一个已删除的手写访问器重新写回某个已销项的纯 DTO 类
- **THEN** `pojoClassesHoldNoHandwrittenMethods` SHALL 报出该类名与方法名并失败
- **AND** 语义锁定测试 SHALL 断言该批销项类零手写方法且未登记

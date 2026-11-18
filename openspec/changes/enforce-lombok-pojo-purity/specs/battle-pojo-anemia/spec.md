## ADDED Requirements

### Requirement: pojo 层实现类 SHALL 由 Lombok 生成访问器且源码零手写方法

声明为 pojo 层的实现类 SHALL 用 Lombok 注解生成状态访问器、SHALL NOT 声明任何手写方法（构造器与 record/enum 声明除外）；未能立即迁移的存量类 SHALL 按类显式登记为已知缺口，新增未登记的手写方法 SHALL 被契约静态断言拦下。

#### Scenario: 未登记类出现手写方法

- **WHEN** 某个未登记的 pojo 实现类源码里出现手写方法声明（含 getter/setter/值查询/值对象原语）
- **THEN** 契约静态断言 SHALL 报出该类名与方法名并失败，SHALL NOT 因方法体简单或名字像访问器而放行

#### Scenario: 已登记类完成 Lombok 化

- **WHEN** 某个已登记类用 Lombok 注解替换全部手写访问器、源码不再含手写方法
- **THEN** SHALL 同步从登记清单销项，且登记项的 stale 校验 SHALL 确认每个剩余登记类仍确有手写方法

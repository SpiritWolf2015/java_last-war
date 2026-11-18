## ADDED Requirements

### Requirement: pojo 层的 lambda 事件派发 SHALL 被契约门禁按跨对象特征识别

声明为 pojo 层的实现类 SHALL NOT 新增未经登记的 lambda 事件派发方法；契约静态断言 SHALL 把 `.forEach(` 形式的跨对象调用识别为业务特征，未登记项 SHALL 被 `pojoClassesHaveNoBusinessMethods` 拦下。

#### Scenario: 未登记的事件派发方法

- **WHEN** 某个 pojo 实现类新增含 `.forEach(` 的 listener 事件派发方法且未登记
- **THEN** 契约静态断言 SHALL 报出该未登记方法并失败，SHALL NOT 因方法名或控制流简单而静默放行

#### Scenario: 按 req1 登记的事件通知

- **WHEN** 事件通知方法只做 listener 派发、无时间/随机源、无状态机、无重控制流，且经逐方法论证后按类显式登记
- **THEN** 契约静态断言 SHALL 视为访问器等价形态放行，且登记项 SHALL 在目标类确有声明、SHALL NOT 被访问器前缀白名单覆盖、SHALL NOT 新增未论证项

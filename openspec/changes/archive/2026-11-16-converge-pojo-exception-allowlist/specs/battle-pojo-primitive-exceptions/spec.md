# Spec Delta

## ADDED Requirements

### Requirement: 例外登记项 SHALL 收敛为门禁命中的最小集合
pojo 层例外放行清单 SHALL 仅保留方法体会被贫血化门禁业务特征命中的方法，SHALL NOT 保留本不会命中的冗余登记项；移除冗余登记后门禁 SHALL 仍能拦下这些方法回退为充血形态。

#### Scenario: 冗余登记不降低门禁敏感度
- **WHEN** 一个 pojo 方法的方法体本不会命中业务特征判定
- **THEN** 它 SHALL NOT 被登记为例外放行项

#### Scenario: 移除登记后回退充血被拦下
- **WHEN** 已移除例外登记的方法被加入时间源、跨对象协作或重控制流
- **THEN** 门禁 SHALL 将其报为未登记的 pojo 业务方法

#### Scenario: 真需要登记项保留
- **WHEN** 一个非访问器前缀方法的控制流命中门禁业务特征判定
- **THEN** 它 SHALL 保留在例外放行清单中，且 SHALL 在目标类确有声明

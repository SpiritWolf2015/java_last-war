# Spec Delta

## ADDED Requirements

### Requirement: 零使用跨族字段 SHALL 直接删除而非换型

跨族字段 / 构造参数在持有者源码中无任何调用点时 SHALL 直接删除字段、
构造参数与赋值，SHALL NOT 换成窄接口类型保留空依赖；
其余持有者的实际调用面 SHALL 由无契约窄接口承接并销项。

#### Scenario: S20 死字段删除与入口收口 SHALL 可回归

- **WHEN** 回添已删除的零使用字段 / 构造参数、把窄接口持有者改回跨族具体类型，
  或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  删除与收口形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

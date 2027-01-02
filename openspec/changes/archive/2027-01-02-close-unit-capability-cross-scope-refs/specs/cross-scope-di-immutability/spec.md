# Spec Delta

## ADDED Requirements

### Requirement: 能力域 bundle / provider SHALL 经无契约窄接口互访

战斗能力域集合（bundle）与单位能力域提供者（provider）之间的跨契约族
互访 SHALL 经无契约窄接口；窄接口 SHALL 覆盖持有者实际调用面，构造点与实现类声明保持具体类型；
真实使用的实体构造链 SHALL NOT 误作死字段删除。

#### Scenario: S26 能力域窄接口互访 SHALL 可回归

- **WHEN** 回添任一跨族具体类型字段 / 构造参数、回添死字段，
  或回添已销项的基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

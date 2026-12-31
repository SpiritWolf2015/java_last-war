# Spec Delta

## ADDED Requirements

### Requirement: 调用方自身有 static 方法时 SHALL 先收口再注入

目标类改实例方法前，SHALL 确认调用方调用点不位于 static 方法中；
落入静态上下文 SHALL 回退该批并恢复基线条目，SHALL NOT 用字段注入
绕过静态上下文编译错误。

#### Scenario: S5 静态上下文 SHALL 可回归

- **WHEN** 把任一已销项入口改回静态形式，或让调用方 static 方法直接
  引用注入实例字段
- **THEN** 编译或第 19 步 SHALL FAIL，实例注入形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

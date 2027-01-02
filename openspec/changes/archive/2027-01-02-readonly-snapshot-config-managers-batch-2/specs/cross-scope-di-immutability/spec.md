# Spec Delta

## ADDED Requirements

### Requirement: 多表配置管理器 SHALL 逐层归一化且保持有序语义

持有嵌套集合字段的进程级配置管理器只读快照化时，
SHALL 对每层 `Map` / `List` 分别经 `Map.copyOf` / `List.copyOf`
构造期防御性拷贝，SHALL NOT 只归一化外层；
原依赖有序容器的查询语义 SHALL 由查询逻辑显式保证，
SHALL NOT 因 `Map.copyOf` 不保证迭代顺序而改变 C++ 对齐结论，
SHALL NOT 用 `Collections.unmodifiable*` 只读视图冒充快照。

#### Scenario: S22 多表快照与有序语义 SHALL 可回归

- **WHEN** 去掉任一内层集合的 `copyOf` 归一化、回添 public `register` 写入方法，
  或把有序查询改回依赖容器迭代顺序
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

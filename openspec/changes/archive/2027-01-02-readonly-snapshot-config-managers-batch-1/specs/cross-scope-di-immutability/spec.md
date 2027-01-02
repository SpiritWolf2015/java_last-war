# Spec Delta

## ADDED Requirements

### Requirement: 进程级配置管理器 SHALL 构造期装载为只读快照

被跨契约族以字段 / 构造参数持有的进程级配置管理器 SHALL 为 `final` 类、
全 `final` 字段，SHALL 在构造期以 JDK `Map.copyOf` / `List.copyOf`
对装载结果逐层防御性拷贝，SHALL NOT 暴露 public / protected 写入方法或
`public void` 方法；XML / 回退默认装载 SHALL 只作用于构造期局部可变容器。
达成发布后只读后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项，
其跨族引用由只读豁免覆盖，持有者调用面 SHALL 零改动。

#### Scenario: S21 配置只读快照 SHALL 可回归

- **WHEN** 把任一已快照化目标改回非 `final` 类、回添 public `register` 写入方法、
  去掉构造期 `Map.copyOf` 归一化，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

# Spec Delta

## ADDED Requirements

### Requirement: 其余模块装配期构造边 SHALL 按 M2-4 销项

M2-4 处理的 5 个模块无参构造边 SHALL 由编译期子图的 `@Inject` 构造提供，
装配文件 SHALL 只做 provision 转发；对应只减不增基线条目 SHALL 销项。

#### Scenario: S15 其余模块 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 5 个模块的这些装配文件 SHALL 无手写 `new <契约类型>(`

# Spec Delta

## ADDED Requirements

### Requirement: pojo 构造器 SHALL NOT 触达系统时间或随机源
pojo 层实现类的构造器 SHALL NOT 读取系统时间或随机源作为字段初值；状态时间戳 SHALL 由调用方以参数传入构造器，或由 service 层在业务 tick 中刷新。

#### Scenario: 构造器时间参数化
- **WHEN** pojo 构造器需要初始化时间戳字段
- **THEN** 它 SHALL 接受调用方传入的时间参数，SHALL NOT 自行读取系统时间或随机源

#### Scenario: 派生字段行为不变
- **WHEN** 构造器时间参数由调用方传入
- **THEN** 基于该时间戳派生的字段（如结束时间）SHALL 与参数化前保持一致，且 SHALL NOT 依赖参数绝对值以外的时钟副作用

#### Scenario: 门禁构造器检查仍有效
- **WHEN** pojo 构造器新增基础类型时间参数
- **THEN** 四层契约门禁对构造参数的上层类型检查 SHALL 仍通过，SHALL NOT 因基础类型参数被判为反向依赖

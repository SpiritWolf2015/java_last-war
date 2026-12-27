# Spec Delta

## ADDED Requirements

### Requirement: 三族交叉 pojo 所有权 SHALL 由 dao 独占

dao 层方法签名 SHALL NOT 返回 pojo 类型给上层；controller / service（任意契约族）SHALL NOT 构造 pojo、持有 pojo 字段或对本族 pojo 接收者调用状态变更方法，SHALL NOT 对异族 pojo 接收者调用任何方法或构造异族 pojo；状态读写 SHALL 经 dao 按主键定位的具名增删改查入口，dao 向上层给数据 SHALL 返回基本类型或不可变快照，SHALL NOT 返回 pojo 对象。装配期构造 / 注入与既有框架命令通道骨架按具名例外处理。

#### Scenario: S9 跨族 pojo 所有权 SHALL 可回归

- **WHEN** 全库扫描三族 controller / service / dao 的 pojo 返回签名、构造 / 持有 / 状态变更与跨族调用点，并恢复任一已收口的 service 直接读写 pojo 或 dao 返回 pojo
- **THEN** 第 17 步门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN
- **AND THEN** 其余 16 步门禁与全库测试 SHALL 保持绿

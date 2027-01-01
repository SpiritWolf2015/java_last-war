# Spec Delta

## ADDED Requirements

### Requirement: 跨 scope 能力通道 SHALL 由上下文窄接口统一暴露

@Singleton 调用方访问 @BattleScope 窄接口时 SHALL 经
`BattlePhaseContextAccess` 的统一能力方法，SHALL NOT 每簇新增组件绑定、
能力域 bundle getter 或跨 scope 构造参数；两级工厂链 SHALL 逐级只传字段名。

#### Scenario: S25 统一上下文通道实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让 @Singleton 调用方重新
  直接注入 @BattleScope 绑定，或让工厂创建点重新出现 `new` 三族实例
- **THEN** 第 19 步 / 第 14 步 / 第 18 步 SHALL 报对应违规，
  Dagger SHALL 报跨 scope 绑定错误，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

# Spec Delta

## ADDED Requirements

### Requirement: 配置源 SHALL 由无契约窄源承接且按场隔离

战斗内 L0 承载者 SHALL NOT 以字段 / 构造参数直接持有多个跨族配置管理器；
SHALL 由无契约具名配置源承接，源 SHALL 由编译期图按场提供同一实例，
SHALL NOT 变成跨战斗共享的可变全局入口。委托 getter / setter SHALL 保持
既有配置查询接口签名与装配期回填语义，调用面 SHALL 零改动。

#### Scenario: S24 具名配置源 SHALL 可回归

- **WHEN** 回添任一具体配置管理器字段 / 构造参数、把配置源改成进程级单例，
  或回添已销项的基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `STALE_COUNTS` / `UNDECLARED_CROSS_SCOPE_TARGET`
  并 FAIL，配置源与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

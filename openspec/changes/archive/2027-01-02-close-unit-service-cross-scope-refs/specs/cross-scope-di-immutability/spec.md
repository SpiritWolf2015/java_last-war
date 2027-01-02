# Spec Delta

## ADDED Requirements

### Requirement: 已有能力窄接口的 DI 绑定 SHALL NOT 形成自我注入环

当承载者与被注入目标通过同一既有能力窄接口互相依赖时，
SHALL 以「派生具名窄接口 + 绑定到 service 本体」消除跨族引用，
SHALL NOT 把承载者构造参数直接换成该能力接口形成自我注入环。
派生窄接口 SHALL 零新方法、SHALL NOT 声明三族契约，
既有能力接口绑定与方法体 SHALL 保持不变。

#### Scenario: S19 派生具名窄接口收口 SHALL 可回归

- **WHEN** 回添任一承载者的跨族具体类型字段 / 构造参数、
  把 provider 改回经 gateway 绑定，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  编译期 DI 图 SHALL 无环，派生窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

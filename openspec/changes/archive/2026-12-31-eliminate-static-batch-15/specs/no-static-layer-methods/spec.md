# Spec Delta

## ADDED Requirements

### Requirement: 窄接口 SHALL 按 ISP 只暴露实际调用入口且目标类内部互调整簇改实例

跨族非只读目标收口时，窄接口 SHALL 只声明调用方实际使用的方法，
SHALL NOT 镜像目标类全部入口；目标类内部静态互调（含 `normalized` /
`multiply` / `angleTo` 等派生入口）SHALL 同批改实例方法并由编译期验证，
调用方 SHALL 只持有窄接口，基线类的静态入口可留后续子批逐簇收口。

#### Scenario: S17 窄接口实例入口 SHALL 可回归

- **WHEN** 把 `Vector3Service` 任一入口改回 `static`，或让调用方重新
  持有实现类型，或让窄接口暴露未使用的入口
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

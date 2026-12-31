# Spec Delta

## ADDED Requirements

### Requirement: 同族查询 dao SHALL 经 @Inject 构造注入且创建点 SHALL 全量适配

把 `Process*QueryDao` 的静态具名入口改为实例方法时，调用方 SHALL 用
`@Inject` 构造器持有该 dao；调用方所有 `new <Caller>()` 创建点
（含单测夹具）SHALL 同步补入 dao 实例，SHALL NOT 保留无参构造后
以 null 依赖运行调用路径。

#### Scenario: S7 同族实例入口 SHALL 可回归

- **WHEN** 把 `ProcessDamageResultQueryDao` 任一入口改回 `static`，
  或让 `DamageService` 调用点回退为 `ClassName.method(...)` 形式
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` 或
  `STATIC_METHODS_INCREASE`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

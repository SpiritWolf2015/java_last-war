# battle-pojo-primitive-exceptions Specification

## Purpose
约束 pojo 贫血化例外的登记与判定：允许保留的访问器等价原语 SHALL 由契约静态断言按类显式登记、确有声明且不冗余，登记名单 SHALL NOT 放宽；未登记方法仍按业务方法判定并迁出，既有迁移结论保持不变。

## Requirements
### Requirement: pojo 原语例外 SHALL 由契约静态断言显式登记且不放宽
pojo 层允许保留的访问器等价原语 SHALL 由契约静态断言按类显式登记，登记名单 SHALL NOT 放宽或新增未经论证的项。

#### Scenario: 登记项确有声明且不冗余
- **WHEN** 一个原语被登记为 pojo 允许保留的方法
- **THEN** 它 SHALL 在目标类确有声明，且 SHALL NOT 与访问器前缀白名单重复

#### Scenario: 未登记方法仍按业务方法判定
- **WHEN** 一个 pojo 层方法未被登记且不属于访问器前缀白名单
- **THEN** 它 SHALL 按业务方法判定，SHALL NOT 因「逻辑简单」被放行

#### Scenario: 例外不改变迁移结论
- **WHEN** 贫血化改造判定某方法是否迁出
- **THEN** 已登记原语 SHALL NOT 计入迁出范围
- **AND** 既有 requirement 与 scenario 的判定结论 SHALL 保持不变


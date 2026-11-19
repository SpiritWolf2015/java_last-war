# battle-pojo-primitive-exceptions Specification

## Purpose
约束 pojo 贫血化例外的登记与判定：允许保留的访问器等价原语 SHALL 由契约静态断言按类显式登记、确有声明且不冗余，登记名单 SHALL NOT 放宽；未登记方法仍按业务方法判定并迁出，既有迁移结论保持不变。

## Requirements
### Requirement: pojo 原语例外 SHALL 由契约静态断言显式登记且不放宽
pojo 层允许保留的访问器等价原语 SHALL 由契约静态断言按类显式登记，登记名单 SHALL NOT 放宽或新增未经论证的项。
枚举查找（`fromCode`/`fromName`/`fromValue`/`getByPropertyName`）、实例谓词（`isRunning`/`canBeInterrupted`/
`isDOT`/`canBeDefended`）与状态变更逻辑（`update`/`deactivate`）SHALL NOT 登记为原语例外——它们 SHALL 迁入
就近 `InBattleService` 静态判定 service，字段访问器交由 Lombok 生成、零调用死代码直接删除；本批 B 档 9 类
（`AttributeType`/`BattleState`/`DamageType`/`GameObjectCamp`/`GameObjectType`/`GameUnitType`/
`PassiveSkillTriggerType`/`SkillState`/`AttributeModifier`）完成后 SHALL 从渐进缺口清单销项。
值对象原语（`add`/`subtract`/`dot`/`cross`/`scale`/`normalized`/`distance`/`directionTo`/`isWithinRange` 等）
与派生计算（`getFinalValue`/`getTotalBonus`/`clampPermille`/`clone`/`toString` 等）同样 SHALL NOT 登记为
原语例外，按用户裁定一律迁出到就近 service；C 档 17 类完成后 SHALL 从渐进缺口清单销项（21→4）。
既有 `D1_ALLOWED_METHODS` 中 `GameUnit` 的事件通知登记属另一批、SHALL 保持不变。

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

#### Scenario: 枚举查找与谓词不登记例外
- **WHEN** 枚举或带状态 POJO 的查找 / 谓词 / 状态逻辑需要迁出
- **THEN** SHALL 迁入就近静态 service，SHALL NOT 通过扩充原语例外登记名单保留在 pojo 内
- **AND** 迁出后该类 SHALL 从渐进缺口清单销项，门禁判据代码 SHALL NOT 改动

#### Scenario: 值对象原语不登记例外
- **WHEN** 值对象或 DTO 的原语 / 派生计算需要迁出
- **THEN** SHALL 迁入就近静态 service，SHALL NOT 通过扩充原语例外登记名单保留在 pojo 内
- **AND** 迁出后该类 SHALL 从渐进缺口清单销项，门禁判据代码 SHALL NOT 改动

### Requirement: 例外登记项 SHALL 收敛为门禁命中的最小集合
pojo 层例外放行清单 SHALL 仅保留方法体会被贫血化门禁业务特征命中的方法，SHALL NOT 保留本不会命中的冗余登记项；移除冗余登记后门禁 SHALL 仍能拦下这些方法回退为充血形态。

#### Scenario: 冗余登记不降低门禁敏感度
- **WHEN** 一个 pojo 方法的方法体本不会命中业务特征判定
- **THEN** 它 SHALL NOT 被登记为例外放行项

#### Scenario: 移除登记后回退充血被拦下
- **WHEN** 已移除例外登记的方法被加入时间源、跨对象协作或重控制流
- **THEN** 门禁 SHALL 将其报为未登记的 pojo 业务方法

#### Scenario: 真需要登记项保留
- **WHEN** 一个非访问器前缀方法的控制流命中门禁业务特征判定
- **THEN** 它 SHALL 保留在例外放行清单中，且 SHALL 在目标类确有声明

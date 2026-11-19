## MODIFIED Requirements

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

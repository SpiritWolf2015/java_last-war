## ADDED Requirements

### Requirement: 枚举与带状态 POJO 的查找、谓词、状态逻辑 SHALL 迁入就近 service 并销项
声明为 pojo 层的枚举或含可变状态的类，其静态查找（`fromCode`/`fromName`/`fromValue`/`getByPropertyName`）、
实例谓词（`isRunning`/`canBeInterrupted`/`isDOT`/`canBeDefended`）与状态变更逻辑
（`update`/`deactivate`）SHALL 迁入就近的 `InBattleService` 静态判定 service；字段访问器 SHALL 交由
Lombok 生成；零调用死代码 SHALL 直接删除而非迁移；完成后 SHALL 从渐进缺口清单销项，且门禁判据代码
SHALL NOT 因本批销项而改动。

#### Scenario: 4.1 逻辑迁就近 service、访问器交 Lombok
- **WHEN** 一个枚举/带状态 POJO 把查找、谓词、状态逻辑迁入就近静态 service、getter/setter 交 Lombok、零调用死代码删除
- **THEN** 其源码 SHALL 只保留常量 / 字段 / 构造器 / Lombok 注解
- **AND** 全库生产与测试调用点 SHALL 改调 service 且行为不变
- **AND** `SHALL NOT` 迁移零调用死代码到 service

#### Scenario: 4.2 销项后门禁自然放行、判据代码不改
- **WHEN** 一批 POJO 完成 Lombok 化并从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销项
- **THEN** `pojoClassesHoldNoHandwrittenMethods` SHALL 确认未登记的这些类零手写方法
- **AND** `knownPojoHandwrittenClassesAreStillImpure` SHALL 确认剩余登记项仍确有手写方法
- **AND** 门禁判据源码 SHALL NOT 因本批销项而新增豁免或改动

#### Scenario: 4.3 销项类回灌手写方法被拦下
- **WHEN** 把一个已迁出的查找或谓词方法重新写回某个已销项的枚举
- **THEN** `pojoClassesHoldNoHandwrittenMethods` SHALL 报出该类名与方法名并失败
- **AND** 语义锁定测试 SHALL 断言该批销项类零手写方法且未登记

#### Scenario: 4.4 同名方法甄别
- **WHEN** 迁移 `SkillState.isRunning()` 时全库存在 `Skill` / `BattleActorRuntime` 等同名方法
- **THEN** SHALL 只改接收者为 `SkillState` 的调用点，SHALL NOT 误改其它类的同名方法

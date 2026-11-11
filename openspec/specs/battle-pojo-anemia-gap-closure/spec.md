# battle-pojo-anemia-gap-closure Specification

## Purpose
pojo 贫血化差距治理的验收契约：验收 SHALL 按方法体特征（时间/随机源、读方法副作用、同步块、跨对象协作、重控制流）而非 get/set/is/has/can 名字前缀判定访问器；确定性违规 SHALL 全部报出并显式登记，枚举查表、语言结构、多字段 setter 与纯字段分发等误报 SHALL NOT 被计入；迁移 SHALL 保持战斗语义、协议、数值与 C++ 对齐结论不变，调用方 SHALL 经 service 访问。

## Requirements

### Requirement: pojo 贫血化验收 SHALL 按方法体特征而非名字前缀
pojo 层实现类的贫血化验收 SHALL 依据方法体特征判定，SHALL NOT 仅以 `get` / `set` / `is` / `has` / `can` 等名字前缀把方法判为状态访问器。

#### Scenario: 名字前缀不足以判定访问器
- **WHEN** 一个方法名以访问器前缀开头，但方法体触达时间或随机源、写入自身状态、使用同步块、跨对象协作或含重控制流
- **THEN** 它 SHALL NOT 被判为状态访问器，SHALL 作为业务方法登记并迁出

#### Scenario: 验收覆盖确定性违规
- **WHEN** 一次贫血化差距盘点执行完成
- **THEN** 触达时间/随机源、读方法带状态副作用、同步块、C++ 对齐分支与重控制流的方法 SHALL 全部被报出
- **AND** 枚举静态查表、语言结构、多字段直写 setter 与纯字段分发 SHALL NOT 被误报为业务方法

#### Scenario: 缺口显式登记
- **WHEN** 发现既往 change 记为完成但实际仍有充血方法
- **THEN** SHALL 另开 change 登记盘点结论与分批方案，SHALL NOT 以「候选清单已做完」宣称目标闭环

#### Scenario: 迁移不改变行为
- **WHEN** 一组业务方法由 pojo 迁入 service
- **THEN** 战斗语义、协议、数值与 C++ 对齐结论 SHALL 与该批次前一致
- **AND** 方法调用点 SHALL 经 service 访问，SHALL NOT 直接调用 pojo 上的等价实现

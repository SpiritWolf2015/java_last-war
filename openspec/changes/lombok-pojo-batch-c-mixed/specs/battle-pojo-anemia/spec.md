## ADDED Requirements

### Requirement: 值对象值语义、派生计算与协议转换逻辑 SHALL 迁入就近 service 并销项
声明为 pojo 层的类，其值对象原语（`add`/`subtract`/`dot`/`cross`/`normalized`/`distance` 等）、
基于自身字段的派生计算（`getFinalValue`/`getTotalBonus`/`isSuccess`/`isEmpty` 等）与协议转换
（`fromProto`/`toProto`/`fromCode`/`toRobotAiType` 等）SHALL 迁入就近 `InBattleService` 静态判定
service；字段访问器 SHALL 交由 Lombok 生成；零调用死代码 SHALL 直接删除而非迁移；完成后 SHALL
从渐进缺口清单销项，且门禁判据代码 SHALL NOT 因本批销项而改动。

#### Scenario: 5.1 值对象原语迁就近 service
- **WHEN** 一个 pojo 值对象把向量/坐标原语迁入就近静态 service、getter/setter 交 Lombok
- **THEN** 其源码 SHALL 只保留字段 / 构造器 / Lombok 注解
- **AND** 全库生产与测试调用点 SHALL 改调 service 且行为不变

#### Scenario: 5.2 协议转换逻辑迁出 pojo
- **WHEN** 一个 pojo 承担 protobuf 与领域对象之间的转换
- **THEN** 该转换 SHALL 迁入 service 层，pojo SHALL NOT 残留 `fromProto`/`toProto` 等协议方法
- **AND** 协议字段编号与默认值 SHALL 保持不变

#### Scenario: 5.3 零调用派生方法直接删除
- **WHEN** 某个派生计算或查找方法全库零调用
- **THEN** 它 SHALL 按「SHALL NOT 迁移死代码」直接删除，SHALL NOT 迁入 service

#### Scenario: 5.4 分 5 批销项且门禁不改
- **WHEN** C1~C5 逐批完成 Lombok 化
- **THEN** 每批 SHALL 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销项并补语义锁定测试
- **AND** 门禁判据源码 SHALL NOT 新增豁免或改动
- **AND** 每批 SHALL 独立跑定向回归并单独本地 commit

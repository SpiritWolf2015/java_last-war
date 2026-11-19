## ADDED Requirements

### Requirement: 继承体系 pojo SHALL 按父类到子类分批 Lombok 化并保留 Serializable 形状
声明为 pojo 层的继承体系类（`GameObject` / `GameUnit` / `Hero` / `NPC`）SHALL 按父类到子类
分 4 批 Lombok 化；纯访问器 SHALL 交由 Lombok 生成且与手写签名一致、派生与联动逻辑 SHALL 迁入
就近 `InBattleService` 静态 service；`Serializable` 与 `serialVersionUID` SHALL 保持，
父类 SHALL NOT 生成 equals/hashCode/toString 以避免子类 callSuper 语义歧义；
构造器时间或随机源既存缺口 SHALL 另开 change 参数化、不在本批牵动构造链。

#### Scenario: D1.1 纯访问器交 Lombok、派生迁 service
- **WHEN** 父类 pojo 把 34 个纯访问器交给 Lombok、8 个派生方法迁入就近静态 service
- **THEN** 其源码 SHALL 只保留字段 / 构造器 / `serialVersionUID` / Lombok 注解
- **AND** 继承链上子类经 getter 访问父类字段的调用点 SHALL 零改动

#### Scenario: D1.2 Serializable 形状不变
- **WHEN** 继承体系 pojo 完成 Lombok 化
- **THEN** `implements Serializable` 与 `serialVersionUID` SHALL 保留
- **AND** SHALL NOT 新增 equals/hashCode/toString 改变父类值语义或子类 callSuper 行为

#### Scenario: D1.3 构造器时间源既存缺口另开 change
- **WHEN** 父类构造器含系统时间或随机源读取
- **THEN** 该缺口 SHALL 登记为后续 change 参数化，SHALL NOT 在本批牵动 215 处构造链调用点

#### Scenario: D1.4 分 4 批销项且门禁判据分治
- **WHEN** D1~D4 逐批完成 Lombok 化
- **THEN** 每批 SHALL 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销 1 个 FQN（4→0）并补语义锁定测试
- **AND** `D1_ALLOWED_METHODS` 判据 SHALL 仅在 GameUnit 销项批次同步改造
- **AND** 每批 SHALL 独立跑定向回归并单独本地 commit

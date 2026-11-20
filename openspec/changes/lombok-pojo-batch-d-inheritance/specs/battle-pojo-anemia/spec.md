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
- **AND** `D1_ALLOWED_METHODS` 判据 SHALL 在 D2a-1 随 8 项迁出清空（见 D2a.1）
- **AND** 每批 SHALL 独立跑定向回归并单独本地 commit

#### Scenario: D2a.1 判据 8 项先于 GameUnit 销项迁出
- **WHEN** `D1_ALLOWED_METHODS` 登记的 8 项（7 个 notify 与 `normalizePermille`）迁入就近静态 service
- **THEN** 登记名单 SHALL 清空、`pojoClassesHaveNoBusinessMethods` SHALL 对全部 pojo 方法按方法体特征扫描
- **AND** `GameUnit` SHALL NOT 再声明这 8 项，归一化与事件派发语义 SHALL 由 service 语义锁定测试覆盖
- **AND** `KNOWN_POJO_HANDWRITTEN_CLASSES` 对 GameUnit 的登记 SHALL 保持有效（仍有手写方法）

#### Scenario: D2a.2 约束 setter 的边界语义 SHALL 由 service 承接
- **WHEN** 单字段 clamp setter（约束组 A）迁入就近静态 service 且 pojo 仍保留手写方法
- **THEN** service SHALL 自行完成边界约束后经 pojo 实例 setter 写入，pojo 删去手写方法后语义不丢
- **AND** 误改到非 GameUnit 接收者的调用点 SHALL 由 service 首参类型在编译期报错拦下
- **AND** clamp 边界与 long 型入参 SHALL 由语义锁定测试覆盖

#### Scenario: D2a.3 委托形态的二次改造路径 SHALL 显式登记
- **WHEN** 无裸 setter 的联动 / 双字段 setter 在 D2a 阶段以薄转发迁入 service
- **THEN** 该批 SHALL 在 tasks 与 design 登记其 D2b 二次改造（加 @Setter 后改造成写 Lombok 裸 setter）
- **AND** 误改到非 GameUnit 接收者的调用点 SHALL 由 service 首参类型在编译期报错拦下
- **AND** movement 公共字段写入与委托语义 SHALL 由语义锁定测试覆盖

#### Scenario: D2a.4 剩余委托方法 SHALL 薄转发迁入且改造清单逐方法可追溯
- **WHEN** B2b 5 个 CC 状态 setter 在 D2a 阶段以薄转发迁入 service
- **THEN** 7 个委托方法的 D2b 目标形态、12 字段清单与 Lombok 顺序前提 SHALL 逐方法登记到 design 与 tasks
- **AND** 委托参数与接收者 SHALL 由语义锁定测试覆盖
- **AND** FQN SHALL 保持有效直到 D2b 销项

#### Scenario: D2a.5 工具与真逻辑 SHALL 按可写途径分形态迁入且死代码直接删
- **WHEN** 纯函数工具与无独立访问器的真逻辑在 D2a 阶段迁入 service
- **THEN** 纯函数工具 SHALL self-contained、其余 SHALL 薄转发并登记 D2b 二次改造
- **AND** 零调用死代码与零格式断言的 toString SHALL 直接删除、SHALL NOT 迁 service
- **AND** 薄转发 SHALL 保持 Mockito 值 stub 命中，非 GameUnit 同名方法 SHALL 由编译期类型拦下
- **AND** 调用点替换 SHALL 收窄到 scene-server 模块，其它模块的同名方法 SHALL NOT 被误改或引入跨模块依赖

#### Scenario: D2a.6 movement 派生 getter SHALL 薄转发迁入且 D2b 自包含改造可追溯
- **WHEN** 读 `UnitMovementState` 公共字段的 movement 派生 getter 在 D2a 阶段迁入 service
- **THEN** 10 个 getter SHALL 薄转发 `return unit.getXxx()` 以保持 Mockito 值 stub 命中
- **AND** 非 GameUnit 同名方法接收者 SHALL 由编译期首参类型拦下，误改 SHALL 精确回退
- **AND** 因字段不在 GameUnit 自身、Lombok `@Getter` 不生成这些访问器，其 D2b 二次改造 SHALL 登记为 self-contained 读 `unit.getMovement().<field>`，二次改造范围 SHALL 由 18 订正为 28
- **AND** 薄转发语义 SHALL 由 service 方法声明与 mock/verify 语义锁定测试覆盖

#### Scenario: D2a.7 逻辑型派生 getter SHALL 薄转发迁入且带参与同名方法可甄别
- **WHEN** 含 NaN 兜底 / switch / 工具调用 / 时间计算的派生 getter 在 D2a 阶段迁入 service
- **THEN** 8 个 getter SHALL 薄转发 `return unit.getXxx(...)`，带参方法 SHALL 透传参数与返回值
- **AND** Mockito 值 stub SHALL 保持命中，非 GameUnit 同名方法（`HeroAttribute` / XML `Element`）与其它模块的同名方法 SHALL NOT 被误改
- **AND** 因字段在 GameUnit 自身且 Lombok 生成不同名裸 getter，其 D2b 二次改造 SHALL 登记为改调裸 getter 并保留计算逻辑，二次改造范围 SHALL 由 28 订正为 36
- **AND** 薄转发与带参语义 SHALL 由 service 方法声明与 mock stub 语义锁定测试覆盖

#### Scenario: D2a.8 坐标 getter SHALL 逐处甄别后薄转发迁入
- **WHEN** 委托父类 Lombok getter 的 getX/getY/getZ 在 D2a 阶段迁入 service
- **THEN** 3 个 getter SHALL 薄转发 `return unit.getXxx()`，仅 42 处 GameUnit 接收者 SHALL 被替换
- **AND** 同一行混合接收者与跨作用域同名变量（Position / GameUnit）SHALL 按行号与行内接收者逐处甄别，非 GameUnit 同名方法 SHALL 保留
- **AND** 因 getPosX 为父类生成的不同名 getter，其 D2b 二次改造 SHALL 登记为 self-contained 读 getPosX，二次改造范围 SHALL 由 36 订正为 39
- **AND** 薄转发语义 SHALL 由 service 方法声明与 mock stub 语义锁定测试覆盖

#### Scenario: D2a.9 组件访问器 SHALL 薄转发迁入且值 stub 命中
- **WHEN** 返回接口且方法体含 getSession() 兜底 + new XxxService() 的 *Access getter 在 D2a 阶段迁入 service
- **THEN** 2 个 getter SHALL 薄转发 `return unit.getXxxAccess()`，152 处 GameUnit 链式调用 SHALL 被替换、31 处值 stub SHALL 保留
- **AND** 因 stub 直接 stub POJO 方法，self-contained SHALL NOT 采用，否则 stub 失效
- **AND** 因 Lombok 不生成同名 getter，其 D2b 二次改造 SHALL 登记为 self-contained 复刻依赖查找与兜底构造，二次改造范围 SHALL 由 39 订正为 41
- **AND** 薄转发语义 SHALL 由 service 方法声明与 mock verify 语义锁定测试覆盖

#### Scenario: D2a.10 最后一个组件访问器 SHALL 薄转发迁入且 D2a 收尾
- **WHEN** getCombatAccess 在 2.5b 作为 D2a 最后一个方法迁入 service
- **THEN** 417 处 GameUnit 链式调用 SHALL 被替换、1 处值 stub SHALL 保留、注释中的同名引用 SHALL NOT 被误改
- **AND** self-contained SHALL NOT 采用（stub 约束），其 D2b 二次改造 SHALL 登记为复刻依赖查找与兜底构造，二次改造范围 SHALL 由 41 订正为 42
- **AND** 全部 3 个 *Access getter 迁出后 D2a 阶段 SHALL 收尾，剩余手写方法统一留 D2b
- **AND** 薄转发语义 SHALL 由 service 方法声明与 mock verify 语义锁定测试覆盖

#### Scenario: D2b.1 未迁非标准方法 SHALL 先铺路且 POJO 形状不变
- **WHEN** D2b 按两阶段推进且本轮为 D2b-1 铺路
- **THEN** 13 个未迁非标准方法 SHALL 薄转发迁入 service，197 处 GameUnit 调用点 SHALL 被替换、116 处值 stub SHALL 保留、同名方法（`SightContext.getSession` / `BuffManager.hasBuffType` / `NpcAiKindService.isSoldier`）与注释中的同名引用 SHALL 保留
- **AND** POJO 的 216 个手写方法 SHALL 全部保留、SHALL NOT 在本批加 @Getter/@Setter 或删除手写方法
- **AND** 因 Lombok 生成不同名访问器，其阶段 2 二次改造 SHALL 登记为 self-contained，二次改造范围 SHALL 由 42 订正为 54
- **AND** 阶段 2 SHALL 同一批先删手写方法再加 @Getter/@Setter，SHALL NOT 颠倒顺序
- **AND** 薄转发与带参语义 SHALL 由 service 方法声明与 mock verify 语义锁定测试覆盖

#### Scenario: D2b.2 A 组标准方法 SHALL 交 Lombok 且带逻辑方法须甄别
- **WHEN** 两阶段第 1 批给 GameUnit 加 @Getter/@Setter 并删 A 组标准命名手写方法
- **THEN** 145 个纯访问器 SHALL 删除并由 Lombok 同名补回，service 调用点 SHALL 零改动
- **AND** 方法体含 clamp / 联动 / 归一化的方法 SHALL 按 service 承接形态甄别：clamp 已在 service 的 22 个可删，薄转发委托与无 service 入口的 5 个 SHALL 保留并登记阶段 2
- **AND** enum / interface / 构造器 / serialVersionUID / final 字段 / Serializable 形状 SHALL 完好，FQN SHALL 保持登记直到阶段 2 销项
- **AND** 11 个语义锁定测试 SHALL 仍命中 Lombok 生成方法，全部回归 SHALL 通过
- **AND** 阶段 2 二次改造范围 SHALL 由 54 订正为 55（含新发现的 setLockedTargetObjGuid）

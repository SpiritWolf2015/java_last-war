# battle-pojo-anemia Specification

## Purpose

pojo 层贫血化契约：实现类只承载数据与访问器、业务逻辑迁入 service 且行为不变、
贫血化分批验证且不迁移死代码。`GameObject` 继承体系（`GameObject` / `GameUnit` /
`Hero` / `NPC`）与 `BattleInfo` 完全贫血后真实声明 `InBattlePojo`，由
`BattleLayerContractTest` 的层次声明与「无业务方法」静态断言守卫。

## Requirements

### Requirement: pojo 层实现类 SHALL 只承载数据与访问器

声明为 pojo 层的实现类 SHALL 只保留字段、构造器、状态访问器与基于自身字段的只读值查询，SHALL NOT 承载会修改状态、跨对象协作、触达时间或随机源、日志输出、消息广播或调用其它业务方法的逻辑；按类显式登记且由契约静态断言守卫的状态刷新、事件通知、容器增删、值对象原语与对象复制 SHALL 视为访问器等价形态，SHALL NOT 因前述禁止项被判为业务方法；该登记名单 SHALL 为经逐方法论证的最小集合，SHALL NOT 用于放行跨对象协作、触达时间或随机源、重控制流或状态机业务方法，SHALL NOT 新增未论证项。

#### Scenario: 贫血化改造后无业务方法残留

- **WHEN** 一个 pojo 层实现类完成贫血化改造
- **THEN** 该类的公开方法 SHALL 全是状态访问器或纯值计算，且 SHALL NOT 保留被迁出方法的等价实现

#### Scenario: 简单状态变更也计入业务逻辑

- **WHEN** 一个 pojo 层类包含计数器自增之类的状态变更方法
- **THEN** 该方法 SHALL 一并迁出，且 SHALL NOT 以「逻辑简单」为由保留

#### Scenario: 未贫血完成的类不提前声明层次

- **WHEN** 一个 pojo 候选类仍残留任一业务方法
- **THEN** 它 SHALL NOT 声明为 pojo 层，且契约静态检查 SHALL NOT 把它计入已贫血清单

#### Scenario: 显式登记的访问器等价原语不视为业务方法残留

- **WHEN** 一个 pojo 层方法属于状态刷新、事件通知、容器增删、值对象原语或对象复制，且已按类显式登记
- **THEN** 它 SHALL 由契约静态断言按登记清单放行，SHALL NOT 因「修改状态」或「跨对象协作」被判为业务方法残留
- **AND** 登记项 SHALL 在目标类确有声明、SHALL NOT 与访问器前缀白名单重复，登记名单 SHALL NOT 新增未论证项

### Requirement: 业务逻辑 SHALL 迁入 service 层且行为不变

从 pojo 层迁出的业务逻辑 SHALL 由 service 层承接，调用方 SHALL 经 dao 层以主键定位的具名更新入口访问状态变更，且迁移前后运行期行为 SHALL 保持一致。

#### Scenario: 调用方经 service 访问状态变更

- **WHEN** 一个调用方需要变更 pojo 层对象持有的状态
- **THEN** 它 SHALL 经 service 调用以主键定位的 dao 具名更新入口，且 SHALL NOT 直接调用 pojo 上的业务方法或状态写入方法

#### Scenario: 迁移前后计数与联动结果一致

- **WHEN** 一组状态统计逻辑由 pojo 迁入 service、状态写入改经 dao 收口入口
- **THEN** 相同输入下统计结果与相关对象联动 SHALL 与迁移前一致

#### Scenario: service 经访问器操作状态

- **WHEN** service 承接原本长在 pojo 上的状态变更并经 dao 具名更新入口落状态
- **THEN** 该入口 SHALL 经对象的公开访问器读写状态，且 SHALL NOT 因此新增跨战斗的全局反查入口
### Requirement: 贫血化 SHALL 分批验证且 SHALL NOT 迁移死代码

贫血化 SHALL 按内聚的方法组分批实施，每批 SHALL 独立跑定向回归；零调用点的代码 SHALL NOT 被当作迁移对象。

#### Scenario: 每批独立回归

- **WHEN** 一个批次完成剥离、承接与调用点改造
- **THEN** 该批次 SHALL 跑对应模块的定向测试，且 SHALL 在通过后才能进入下一批

#### Scenario: 零调用项登记而不迁移

- **WHEN** 某个候选业务方法或它的唯一调用方在全库无生产调用点
- **THEN** 它 SHALL 被登记为死代码待清理，且 SHALL NOT 计入本轮迁移范围

#### Scenario: 分批不改变战斗行为

- **WHEN** 任一批次完成
- **THEN** 战斗语义、协议、数值与 C++ 对齐结论 SHALL 与该批次前一致

### Requirement: pojo 构造器 SHALL NOT 触达系统时间或随机源
pojo 层实现类的构造器 SHALL NOT 读取系统时间或随机源作为字段初值；状态时间戳 SHALL 由调用方以参数传入构造器，或由 service 层在业务 tick 中刷新。

#### Scenario: 构造器时间参数化
- **WHEN** pojo 构造器需要初始化时间戳字段
- **THEN** 它 SHALL 接受调用方传入的时间参数，SHALL NOT 自行读取系统时间或随机源

#### Scenario: 派生字段行为不变
- **WHEN** 构造器时间参数由调用方传入
- **THEN** 基于该时间戳派生的字段（如结束时间）SHALL 与参数化前保持一致，且 SHALL NOT 依赖参数绝对值以外的时钟副作用

#### Scenario: 门禁构造器检查仍有效
- **WHEN** pojo 构造器新增基础类型时间参数
- **THEN** 四层契约门禁对构造参数的上层类型检查 SHALL 仍通过，SHALL NOT 因基础类型参数被判为反向依赖

### Requirement: pojo 层的 lambda 事件派发 SHALL 被契约门禁按跨对象特征识别

声明为 pojo 层的实现类 SHALL NOT 新增未经登记的 lambda 事件派发方法；契约静态断言 SHALL 把 `.forEach(` 形式的跨对象调用识别为业务特征，未登记项 SHALL 被 `pojoClassesHaveNoBusinessMethods` 拦下。

#### Scenario: 未登记的事件派发方法

- **WHEN** 某个 pojo 实现类新增含 `.forEach(` 的 listener 事件派发方法且未登记
- **THEN** 契约静态断言 SHALL 报出该未登记方法并失败，SHALL NOT 因方法名或控制流简单而静默放行

#### Scenario: 按 req1 登记的事件通知

- **WHEN** 事件通知方法只做 listener 派发、无时间/随机源、无状态机、无重控制流，且经逐方法论证后按类显式登记
- **THEN** 契约静态断言 SHALL 视为访问器等价形态放行，且登记项 SHALL 在目标类确有声明、SHALL NOT 被访问器前缀白名单覆盖、SHALL NOT 新增未论证项

### Requirement: pojo 层实现类 SHALL 由 Lombok 生成访问器且源码零手写方法

声明为 pojo 层的实现类 SHALL 用 Lombok 注解生成状态访问器、SHALL NOT 声明任何手写方法（构造器与 record/enum 声明除外）；未能立即迁移的存量类 SHALL 按类显式登记为已知缺口，新增未登记的手写方法 SHALL 被契约静态断言拦下。

#### Scenario: 未登记类出现手写方法

- **WHEN** 某个未登记的 pojo 实现类源码里出现手写方法声明（含 getter/setter/值查询/值对象原语）
- **THEN** 契约静态断言 SHALL 报出该类名与方法名并失败，SHALL NOT 因方法体简单或名字像访问器而放行

#### Scenario: 已登记类完成 Lombok 化

- **WHEN** 某个已登记类用 Lombok 注解替换全部手写访问器、源码不再含手写方法
- **THEN** SHALL 同步从登记清单销项，且登记项的 stale 校验 SHALL 确认每个剩余登记类仍确有手写方法

### Requirement: pojo 层的业务判定方法 SHALL 迁入 service 层并完成渐进销项
声明为 pojo 层的实现类 SHALL NOT 承载基于自身字段的业务判定方法（如有效性校验）；这类逻辑 SHALL 迁入对应 service 层，pojo 只保留字段、构造器与 Lombok 注解，完成后 SHALL 从已知缺口清单销项并由静态断言确认零手写方法。

#### Scenario: 3.1 业务判定方法迁出 pojo 后销项
- **WHEN** 某个登记的 pojo 类把带判定的方法迁入 service、访问器交给 Lombok、源码零手写方法
- **THEN** SHALL 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删除该类的 FQN 登记
- **AND** `pojoClassesHoldNoHandwrittenMethods` SHALL 确认未登记的该类零手写方法
- **AND** `knownPojoHandwrittenClassesAreStillImpure` stale 校验 SHALL 确认其余登记项仍确有手写方法

#### Scenario: 3.2 逻辑方法回灌 pojo 被拦下
- **WHEN** 把一个已迁出的业务判定方法重新写回 pojo 实现类
- **THEN** 静态断言 SHALL 因「未登记的手写方法」失败
- **AND** 语义锁定测试 SHALL 断言该 pojo 类零手写方法且不持有该判定方法

### Requirement: 渐进缺口清单 SHALL 随批次收敛，纯 DTO 类完成 Lombok 化后 SHALL 销项
`KNOWN_POJO_HANDWRITTEN_CLASSES` 登记的存量缺口 SHALL 按批次逐类 Lombok 化并同步销项；
纯数据载体类（只有纯访问器与值语义方法）删掉手写方法改由 Lombok 生成后，其 FQN SHALL
从清单删除，且 SHALL 由静态断言确认源码零手写方法、未登记、访问器签名不变。

#### Scenario: 2.1 纯 DTO 类 Lombok 化并销项
- **WHEN** 一个纯 DTO 类把全部手写 getter/setter/equals/hashCode 交给 Lombok 注解，源码不再含手写方法
- **THEN** 其 FQN SHALL 从渐进缺口清单删除
- **AND** `pojoClassesHoldNoHandwrittenMethods` SHALL 确认未登记的该类零手写方法
- **AND** `knownPojoHandwrittenClassesAreStillImpure` SHALL 确认剩余登记项仍确有手写方法
- **AND** 全库调用点 SHALL NOT 因 Lombok 接管而改动（生成的访问器签名与手写一致）

#### Scenario: 2.2 零调用点的自定义展示方法 SHALL 直接删除而非迁移
- **WHEN** 一个 POJO 的 `toString()` 含跨对象取数且全库无调用点
- **THEN** 该方法 SHALL 按「SHALL NOT 迁移死代码」直接删除
- **AND** SHALL NOT 用 `@ToString` 生成语义不同的替代字符串

#### Scenario: 2.3 销项类回灌手写方法被拦下
- **WHEN** 把一个已删除的手写访问器重新写回某个已销项的纯 DTO 类
- **THEN** `pojoClassesHoldNoHandwrittenMethods` SHALL 报出该类名与方法名并失败
- **AND** 语义锁定测试 SHALL 断言该批销项类零手写方法且未登记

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

### Requirement: 继承体系 pojo SHALL 按父类到子类分批 Lombok 化并完成渐进销项

`GameObject` / `GameUnit` / `Hero` / `NPC` 继承体系 SHALL 按父类到子类分 4 批 Lombok 化；
纯访问器 SHALL 交由 Lombok 生成、派生与联动逻辑 SHALL 迁入就近静态工具类（`XxxUtils`），
字段一律经 Lombok 裸访问器读写；每完成一类 SHALL 从 `KNOWN_POJO_HANDWRITTEN_CLASSES`
销 1 个 FQN 并由契约静态断言确认源码零手写方法；与 Lombok 裸访问器同名的带逻辑方法
（clamp、防御性拷贝、状态联动）SHALL 把全库调用点改走 Utils，SHALL NOT 依赖同名裸方法
造成静默降级；`Serializable` 与 `serialVersionUID` SHALL NOT 保留（JDK 对象序列化在本工程
无使用点）；`toString` 调试展示串 SHALL 迁 `XxxUtils.toDebugString`，并以
`@Getter`/`@Setter`/`@EqualsAndHashCode` 避免 Lombok 自动生成覆盖。

#### Scenario: D 档 4 类分批销项 4→0
- **WHEN** D1~D4 逐批完成 Lombok 化、调用点迁移与销项
- **THEN** 每批 SHALL 独立跑定向回归并单独本地 commit
- **AND** 全部完成后 `KNOWN_POJO_HANDWRITTEN_CLASSES` SHALL 为空集且四类源码零手写方法

#### Scenario: 全量门禁随轮次升级
- **WHEN** 本契约跨轮次收尾
- **THEN** `check_all.py` SHALL 为 11 步且第 5 步 hotswap 形态门禁 SHALL 为 `--all` 全量硬门禁，第 11 步 SHALL 为 layer hygiene 四项判据（J1~J4）的全量硬门禁
- **AND** 新写代码 SHALL NOT 引入 lambda / 匿名类 / 嵌套类型 / switch 语法

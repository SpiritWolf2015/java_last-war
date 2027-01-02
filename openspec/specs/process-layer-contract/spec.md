# process-layer-contract Specification

## Purpose

约定进程级与 TCP 会话两套四层契约：接口为空标记接口，实现类恰好声明一个契约、
依赖单向、三套作用域互不混用，并由静态门禁自动检查，新增类声明契约即自动纳入。

## Requirements

### Requirement: 两套四层契约 SHALL 是空标记接口且互不继承

进程级 `ProcessController` / `ProcessService` / `ProcessDao` / `ProcessPojo` 与
TCP 会话级 `TcpSessionController` / `TcpSessionService` / `TcpSessionDao` / `TcpSessionPojo`
SHALL 是接口，SHALL NOT 声明任何方法或字段，SHALL NOT 继承其它契约接口。
层间能力方法由角色子接口承载，SHALL NOT 填充进标记接口。

#### Scenario: 契约形态被静态门禁校验
- **WHEN** 静态门禁扫描八个契约接口
- **THEN** 每个 SHALL 是接口且声明方法数与字段数均为 0
- **AND** 每个 SHALL NOT 声明父接口

### Requirement: 实现类 SHALL 恰好声明一个层次契约

声明进程级或 TCP 会话级契约的类 SHALL 只实现所属四层中的一个契约接口，
SHALL NOT 同时实现两个及以上层次契约。

#### Scenario: 新增类声明契约后自动纳入检查
- **WHEN** 新增一个类并实现某个 `Process*` 或 `TcpSession*` 契约
- **THEN** 静态门禁 SHALL 通过扫描自动发现该类，SHALL NOT 依赖手工登记清单
- **AND** 该类实现的契约数 SHALL 恰好为 1

### Requirement: 三套四层契约作用域 SHALL 互不混用

战斗内 `InBattle*`、进程级 `Process*`、TCP 会话级 `TcpSession*` 三套契约
SHALL 分别对应各自的生命周期作用域；同一个实现类 SHALL NOT 同时声明两套及以上契约。

#### Scenario: 进程级类混入 TCP 会话契约
- **WHEN** 一个进程级类同时实现 `ProcessDao` 与 `TcpSessionDao`
- **THEN** 静态门禁 SHALL 判定作用域混用并报错
- **AND** 该类 SHALL 改为只声明其所属作用域的一个契约

### Requirement: 层间依赖 SHALL 单向 controller → service → dao → pojo

实现类的字段、构造参数与方法签名 SHALL NOT 引用比自身层次更上层的契约实现类型；
同层与更下层依赖允许，反向依赖 SHALL 被静态门禁拦下。

#### Scenario: 下层反向引用上层
- **WHEN** 一个 `ProcessDao` 实现类的字段或方法签名引用 `ProcessController` 的实现类型
- **THEN** 静态门禁 SHALL 判定为反向依赖并报错
- **AND** 该依赖 SHALL 改为经窄接口下沉，SHALL NOT 直接持有上层实现

### Requirement: 静态门禁 SHALL 覆盖契约形态、声明唯一、作用域互斥与依赖单向

每个模块 SHALL 提供扫描本模块与 common 包的静态门禁测试，声明契约即自动纳入；
门禁 SHALL NOT 因未登记清单而漏检新增类。

#### Scenario: 门禁四项检查齐备
- **WHEN** 运行模块内的契约门禁测试
- **THEN** SHALL 覆盖空标记接口形态、恰好一个契约、作用域互斥、依赖单向四项
- **AND** 门禁未通过的改动 SHALL NOT 被提交

### Requirement: 进程级四层 SHALL 具备调用级单向与类 DB 增删改查访问模式

进程级 controller / service / dao / pojo 的依赖 SHALL 沿 controller → service → dao → pojo 单向；controller SHALL NOT 在运行期调用 dao 的业务方法，service SHALL NOT 反向依赖 controller，dao SHALL NOT 依赖上层。pojo SHALL 只允许由 dao 以按主键定位的具名增删改查入口访问，controller / service 源码 SHALL NOT 对 pojo 类型接收者调用状态变更方法，pojo 的状态访问器 SHALL 由编译期生成、源码只保留字段、构造器与注解。装配期由手写启动壳显式构造并注入 dao SHALL 视为合法装配，SHALL NOT 被误判为越层。

#### Scenario: S6 调用级单向与 pojo 访问收口 SHALL 可回归

- **WHEN** 全库扫描 Process* 四层实现类的调用点、pojo 状态变更调用、pojo 手写方法与 dao 函数式参数，并恢复任一已收口的越层调用或 pojo setter
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN；装配期构造与注入 SHALL 判为合法
- **AND THEN** 其余 14 步门禁、第 15 步纯全量硬门禁与全库测试 SHALL 保持绿

### Requirement: record 形态 SHALL 作为 P3 合规例外

`ProcessPojo` 的 Java `record` SHALL 与 enum 同属语言级不可变载体形态，
SHALL NOT 因缺少 Lombok 注解被 P3 误报；但 record 源码
SHALL NOT 声明手写方法，命中即报 P3。该形态 SHALL 由
`P3_RECORD_GREEN` / `P3_RECORD_HANDWRITTEN_TRUE_RED` 具名真红、
语义锁用例清单与规则 / 评审 / 产物注入文字共同锁定。

#### Scenario: S7 record 形态 SHALL 可回归

- **WHEN** 把无 Lombok 注解且零手写方法的 `ProcessPojo` record 判为 P3 违规，
  或让带手写方法的 record 逃过 P3，或删掉任一具名真红
- **THEN** 第 15 步 / 语义锁 / `--self-test` SHALL FAIL，形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 进程级 dao 具名入口 SHALL 为语句式命名

具名入口承载类（`/process/dao/` 下声明 `ProcessDao` 的类，以及由
`MIGRATED_QUERY_DAOS` 有限具名登记的、已迁移到 `battle/world/` 且声明
`InBattleDao` 的承载者）其 `public` 方法名 SHALL 以 `query` / `update` /
`insert` / `delete` / `create` 开头；构造器、私有辅助方法与接口声明不纳入判定面。
判据 SHALL NOT 检查方法体。由 `scripts/ci/check_dao_statement_naming.py`
（`check_all.py` 第 20 步）以纯全量硬门禁强制：无基线文件、无基线读取、
无销项分支，形态由 `DaoStatementNamingContractTest` 与 `--self-test` 具名真红共同锁定。
`MIGRATED_QUERY_DAOS` SHALL 为有限具名集合，每批增补 SHALL 同步语义锁计数锁，
SHALL NOT 变成可扩充豁免清单。

#### Scenario: S28 语句式命名 SHALL 可回归

- **WHEN** 运行第 20 步门禁并制造一处 `getXxx(pojo)` 形态的承载者方法
- **THEN** 门禁 SHALL 报 `VIOLATION` 并以非零码阻断，`STATEMENT_NAMING_TRUE_RED` 具名真红用例 SHALL 通过

#### Scenario: S29 语句式入口形态 SHALL 无基线

- **WHEN** 人为回添基线文件或基线读取分支
- **THEN** 第 20 步与 `DaoStatementNamingContractTest` SHALL 同时 FAIL，恢复后 GREEN

#### Scenario: S30 迁移承载者 SHALL 仍在判据面内

- **WHEN** 已迁移到 `battle/world/` 的具名入口承载者出现非语句式方法名
- **THEN** 第 20 步 SHALL 报 `VIOLATION`，`MIGRATED_QUERY_DAOS` 真红用例 SHALL 通过

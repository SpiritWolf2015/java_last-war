# battle-context-implementation-segregation Specification

## Purpose
把 14 个战斗上下文窄接口的实现从 `BattleSession` 拆到无反向依赖的承载对象后，保证编译期 DI 图仍无环、对外 facade 行为不变、运行时动态对象不被迫依赖聚合契约。

## Requirements

### Requirement: 战斗对象图 SHALL 在窄接口实现拆分后保持编译期无循环依赖

编译期 DI 图构建 SHALL 成功，且以窄接口实现者为起点的依赖边 SHALL NOT 回到任何依赖该窄接口的战斗级 service；聚合战斗上下文契约的实现者 SHALL NOT 被其自身依赖的实现者反向引用。环 SHALL 在编译期被发现，SHALL NOT 以运行时懒加载、Provider 延迟解析或容器反查绕过。

#### Scenario: 直接搬实现会产生环

- **WHEN** 把某个窄接口实现搬到一个转发到 `BattleUnitCombatService` 的新类，而该 service 的构造器又依赖另一个窄接口
- **THEN** Dagger 编译期报循环依赖，构建失败
- **AND THEN** 按解环方案让实现类只依赖叶子状态 / 配置管理器 / 出站通道后，图恢复为 DAG，编译通过

#### Scenario: 聚合契约不构成第二个环源

- **WHEN** 运行时动态对象经工厂创建并持有聚合战斗上下文契约
- **THEN** 聚合契约的实现者 SHALL NOT 反向依赖任何以它为构造参数的工厂或运行时对象
- **AND THEN** 编译期图构建成功，多场战斗对象图隔离断言（跨场互不共享、同场复用同一战斗作用域实例）保持通过

### Requirement: BattleSession SHALL 在拆分后保持对外 facade 行为不变

`BattleSession` 的全部对外方法签名、线程门禁语义与窄接口能力 SHALL 逐字保持；迁移只允许把方法体改为单行委托，SHALL NOT 改变调用顺序、返回值、异常路径、广播时机或战斗作用域装配时序。

#### Scenario: 拆分前后行为等价

- **WHEN** 把某个 `@Override` 方法的实现从 `BattleSession` 迁到独立实现类
- **THEN** 该方法仍以相同签名对外可用，`BattleSession` 只保留参数校验、线程门禁与单行委托
- **AND THEN** `scene-server` 定向回归与全量 `mvn test` 通过，无协议 / 数值 / 时序变化

#### Scenario: 线程门禁不扩散

- **WHEN** 新增实现类承接窄接口能力
- **THEN** 实现类 SHALL NOT 复制 `shouldEnqueueToBattleThread()` 与 `submitCommand(...)` 模板，跨线程写仍经统一 helper 投递到 owner 线程
- **AND THEN** `scripts/ci/check_thread_ownership_no_lock.py`（`check_all.py` 第 3 步）零违规

### Requirement: 运行时动态对象 SHALL NOT 依赖聚合战斗上下文契约

`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` 等运行时动态对象 SHALL 只持有其实际需要的窄接口，SHALL NOT 被迫看到 13 个能力域方法的聚合契约。

#### Scenario: 运行时对象按能力收窄

- **WHEN** 某个运行时动态对象只用到单位表与通知两类能力
- **THEN** 它的字段 / 构造参数 SHALL 声明为对应两个窄接口，SHALL NOT 声明为聚合契约
- **AND THEN** 编译通过且原调用点行为不变

#### Scenario: 聚合契约退化为纯委托门面

- **WHEN** 仍有调用方需要一次性取得全部能力
- **THEN** 聚合契约的实现者 SHALL 无运行态字段、只做单行委托，且 SHALL NOT 被其委托的实现者反向依赖
- **AND THEN** 编译期图保持 DAG，多场战斗对象图隔离断言不回退

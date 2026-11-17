# Spec Delta

## MODIFIED Requirements

### Requirement: 每场战斗 SHALL 拥有独立的对象图，跨战斗 SHALL NOT 共享战斗级实例

每场战斗 SHALL 构造一套独立的战斗级对象；两场战斗之间 SHALL NOT 共享任何持有战斗内状态的实例。
战斗结束时丢弃整张图，随 GC 回收。

#### Scenario: 两场战斗同时运行

- **WHEN** 同一进程内同时存在两场战斗
- **THEN** 两场战斗各自的战斗级 service SHALL 是不同实例
- **AND** 任一场战斗内状态的变更 SHALL NOT 影响另一场

#### Scenario: 战斗结束

- **WHEN** 一场战斗结束且不再有引用指向其对象图
- **THEN** 图内对象 SHALL 可被 GC 回收
- **AND** SHALL NOT 在任何进程级结构中残留注册

#### Scenario: 并发创建多场战斗

- **WHEN** 同一进程内并发创建多场战斗
- **THEN** 每场 SHALL 获得互不共享的战斗根对象与战斗级对象
- **AND** 进程级配置 SHALL 仍由编译期图的根组件以同一实例共享，SHALL NOT 依赖运行时容器桥接

### Requirement: 战斗对象图 SHALL 由编译期 DI 组件按每场战斗装配
进程级单例 SHALL 由编译期 DI 图的根组件直接构造并持有；每场战斗 SHALL 由子组件工厂用本场入参派生独立组件，战斗根对象 SHALL 是该子组件的唯一出口；战斗级工厂 SHALL 退化为持有图工厂的薄壳，SHALL NOT 持有进程级单例字段。SHALL NOT 存在把另一套运行时容器实例转发进图的桥接模块。

#### Scenario: Spring 单例进入战斗图
- **WHEN** 进程级根组件构建
- **THEN** SHALL 由图自身构造并持有进程级单例，战斗级 service 经构造器注入取得
- **AND** SHALL NOT 出现第二套单例入口或从 Spring 启动壳按类型反查取得实例
- **AND** 原「Spring 单例经桥接模块进入」的语义 SHALL 由编译期图直接提供取代（启动壳本身保留）

#### Scenario: 每场战斗派生独立组件
- **WHEN** 工厂为两场战斗分别调用子组件工厂
- **THEN** SHALL 得到两个独立的战斗根对象
- **AND** SHALL NOT 跨战斗共享战斗级实例

#### Scenario: 每场入参由创建时绑定
- **WHEN** 创建一场战斗
- **THEN** SHALL 把本场入参打包为每场入参对象，一次性绑定到子组件
- **AND** 战斗根对象 SHALL 由子组件按入参创建

### Requirement: 战斗级对象装配 SHALL 由 BattleComponent 的 provider 驱动
战斗级 service 与进程级配置的创建 SHALL 集中在 BattleComponent 的装配模块内，由 Dagger 编译期校验注入参数；BattleSession SHALL 只接收装配结果，SHALL NOT 自行 new 战斗级 service 或为进程级配置提供 new 兜底。

#### Scenario: 每场战斗组件装配
- **WHEN** BattleComponent 创建一场战斗
- **THEN** SHALL 由装配模块按声明顺序创建全部战斗级对象并注入战斗根对象
- **AND** SHALL NOT 在 BattleSession 字段初始化器中出现 new 战斗级 service

#### Scenario: 配置由容器注入
- **WHEN** 装配模块需要进程级配置
- **THEN** SHALL 由编译期图的根组件绑定注入，缺失时构建失败
- **AND** SHALL NOT 在 BattleSession 中以 new XxxConfigManager() 兜底
- **AND** SHALL NOT 经运行时容器桥接模块转发实例

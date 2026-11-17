# battle-object-graph-composition Specification

## Purpose

约定每场战斗级对象图的装配契约：战斗级 service SHALL 显式声明构造依赖并收窄为窄接口、SHALL NOT 持有战斗根对象引用；对象图 SHALL 由编译期 DI 按每场战斗装配、跨战斗实例隔离、装配完整性在编译期校验；运行时动态对象与线程上下文 / tick 分发 / 生命周期状态 SHALL 由独立对象及战斗级工厂承接；出站 / 通知能力 SHALL 经窄接口注入。

## Requirements

### Requirement: 战斗级 service SHALL 显式声明构造依赖，SHALL NOT 持有战斗根对象引用

战斗级 service SHALL 通过构造器声明它实际使用的其它战斗级 service 与进程级单例，
SHALL NOT 接收或持有战斗根对象的引用并从中反向取依赖。战斗根对象 SHALL NOT 承担装配职责。

#### Scenario: service 需要另一个 service 的能力

- **WHEN** 某战斗级 service 需要调用另一个战斗级 service 的能力
- **THEN** SHALL 在构造器中声明该依赖
- **AND** SHALL NOT 通过持有战斗根对象间接获取

#### Scenario: service 需要进程级配置

- **WHEN** 某战斗级 service 需要进程级配置单例
- **THEN** SHALL 在构造器中声明该依赖
- **AND** SHALL NOT 用「字段默认值 + 事后 setter 覆盖」的方式获取
- **AND** 依赖缺失 SHALL 导致装配失败，SHALL NOT 静默使用未加载的配置实例

### Requirement: 战斗对象图的装配完整性 SHALL 在编译期校验

战斗对象图中缺失的依赖与循环依赖 SHALL 在编译期被检出并使构建失败，
SHALL NOT 等到运行时才暴露。

#### Scenario: 新增战斗级 service 但未提供依赖

- **WHEN** 战斗图中新增一个类而其依赖在图中无提供者
- **THEN** 构建 SHALL 失败并指出缺失的依赖

#### Scenario: 引入循环依赖

- **WHEN** 战斗图中两个类互相声明为构造依赖
- **THEN** 构建 SHALL 失败并指出循环路径
- **AND** SHALL NOT 用延迟注入掩盖循环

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

### Requirement: 运行时创建的战斗对象 SHALL 由战斗级工厂创建，其持有的战斗级引用 SHALL 收窄

在运行时带参数创建的单位、AI 组件、技能与效果对象 SHALL 由战斗级工厂创建，
工厂的依赖由战斗对象图提供。这些对象持有的战斗级引用 SHALL 限于它们实际需要的那组能力，
SHALL NOT 是完整的战斗根对象。

#### Scenario: 创建单位

- **WHEN** 战斗中创建一个单位（英雄 / 小兵 / 野怪）
- **THEN** SHALL 经由战斗级工厂创建，运行时参数由调用方传入
- **AND** 该单位持有的战斗级引用 SHALL 是它实际需要的窄接口

#### Scenario: 单位读取战斗能力

- **WHEN** 单位需要发通知、查空间、查单位表或查被动
- **THEN** SHALL 经由其持有的窄接口
- **AND** SHALL NOT 访问与自身无关战斗能力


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

### Requirement: 战斗级线程上下文 / tick 分发 / 生命周期状态 SHALL 由独立对象承接
这三个对象 SHALL 由每场战斗各持一份；battle 线程门禁、主循环 tick 分发与生命周期运行态 SHALL 经这些对象收口，回调战斗根对象的类 SHALL NOT 再自行复制线程判定逻辑或以字段形式持有战斗根对象。

#### Scenario: 线程门禁共享同一上下文
- **WHEN** 门禁模板与战斗根对象判定是否入队
- **THEN** SHALL 读取同一个 BattleThreadContext 的状态
- **AND** SHALL NOT 各自复制判定逻辑

#### Scenario: 每场战斗独立 tick 分发
- **WHEN** 主循环驱动一帧 tick
- **THEN** SHALL 经 BattleTickDispatcher 按固定顺序调用各 phase 系统
- **AND** 生命周期运行态 SHALL 由 BattleLifecycleState 持有

#### Scenario: 运行时编排对象不再持有战斗根对象字段
- **WHEN** 移动编排服务或效果链 facade 处理一次写入
- **THEN** SHALL 经线程上下文投递命令
- **AND** SHALL NOT 以字段形式持有 BattleSession

### Requirement: 出站/通知能力 SHALL 经窄接口注入
战斗级通知服务 SHALL 依赖 BattleOutboundGateway 窄接口完成对外下发，SHALL NOT 以字段形式持有战斗根对象；出站回调 SHALL 由装配方在战斗创建时注入，跨战斗 SHALL NOT 共享。

#### Scenario: 通知服务下发消息
- **WHEN** 视野通知服务或战斗协议通知服务构造
- **THEN** SHALL 接收 BattleOutboundGateway 与其所需的独立对象作为构造参数
- **AND** SHALL NOT 声明 BattleSession 类型字段

#### Scenario: 出站回调按战斗隔离
- **WHEN** 为两场战斗分别装配通知服务
- **THEN** SHALL 各自使用本场注入的出站回调
- **AND** SHALL NOT 复用另一场战斗的回调实例

### Requirement: 运行时动态对象持有的战斗级引用 SHALL 收窄为窄接口
对齐 design D5 与 C++ CSSGameUnit 构造器带 CSSBattle*：单位持有战斗级引用是 C++ 原生形态，SHALL NOT 消除；但其类型 SHALL 收窄为 BattleContextView，SHALL NOT 依赖具体战斗根类。

#### Scenario: 运行时对象取用战斗能力
- **WHEN** effect / passive / skill / AI 节点经 GameUnit.getSession() 取用战斗能力
- **THEN** SHALL 只依赖 BattleContextView 声明的方法
- **AND** SHALL NOT 声明 BattleSession 类型字段或局部变量

#### Scenario: 战斗根对象实现窄接口
- **WHEN** BattleSession 装配
- **THEN** SHALL 实现 BattleContextView 并满足其全部方法
- **AND** 每场战斗 SHALL 使用同一份实例

### Requirement: 运行时动态对象 SHALL 由战斗级工厂创建
GameUnit / AIController / Skill / 各 effect 等带运行时参数的对象 SHALL 由按领域划分的 per-battle 工厂创建；工厂依赖 SHALL 由装配方注入，调用方 SHALL NOT 直接 new 并把战斗根对象传入。

#### Scenario: 创建单位
- **WHEN** 创建 Hero / NPC 单位
- **THEN** SHALL 经 BattleUnitFactory 的创建方法
- **AND** SHALL NOT 由调用方直接 new 单位并传入战斗根对象

#### Scenario: 每场战斗独立工厂
- **WHEN** 创建一场战斗
- **THEN** SHALL 为它装配一份独立的 BattleUnitFactory
- **AND** SHALL NOT 跨战斗共享工厂实例
#### Scenario: 创建 AI 控制器
- **WHEN** 为 NPC 单位装配 AI 控制器
- **THEN** SHALL 经 BattleAiFactory 按 NPC 类型选择 AIConfig 完成创建
- **AND** SHALL NOT 由 AIController 静态入口直接创建
#### Scenario: 创建技能与效果
- **WHEN** 创建 Skill / 各 effect / PassiveSkillInstance
- **THEN** SHALL 经 BattleSkillFactory 或 BattleEffectFactory 的创建方法
- **AND** SHALL NOT 由调用方直接 new（剩余调用点由 5.4 收口）
#### Scenario: 调用点统一经工厂
- **WHEN** 运行时对象（effect / Buff / Passive / Skill / NPC / AI）需要创建
- **THEN** SHALL 经对应的 Battle*Factory 实例方法
- **AND** SHALL NOT 直接 new 或调用静态工厂入口，SHALL NOT 传入战斗根对象

### Requirement: 战斗级 service SHALL 依赖窄接口而非战斗根对象
战斗级 service 的字段与构造参数 SHALL 声明为 BattleContextView 等窄接口，SHALL NOT 声明为 BattleSession 具体类型；BattleSession 实现这些契约并提供统一能力入口。

#### Scenario: service 取用战斗能力
- **WHEN** 战斗级 service 需要读写战斗状态或对外下发
- **THEN** SHALL 经窄接口契约完成
- **AND** SHALL NOT 以字段形式持有 BattleSession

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

### Requirement: 测试侧 SHALL 经统一入口创建战斗根对象
单元测试 SHALL 经 BattleSessions 统一入口创建战斗根对象，入口 SHALL 由 BattleComponent 装配，SHALL NOT 在各测试文件里直接 new BattleSession。

#### Scenario: 测试创建战斗根对象
- **WHEN** 单元测试需要一场战斗的战斗根对象
- **THEN** SHALL 调用 BattleSessions.create 或 createGuide
- **AND** 返回对象 SHALL 与生产路径一样由组件装配

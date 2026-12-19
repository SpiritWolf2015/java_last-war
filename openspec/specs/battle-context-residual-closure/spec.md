# battle-context-residual-closure Specification

## Purpose

战斗上下文聚合契约 `BattleContextView` 的引用边界闭环：只有架构上必须提供全能力视图的位置（契约本身、`BattleSession`、`GameUnit.getSession()`、`SightContext` 等 `getSession()` 提供者、`sessionOf` 来源、效果基类绑定契约）SHALL 引用聚合契约；其余战斗级 service、运行时对象与继承体系 SHALL 只依赖其实际使用的能力域窄接口。收窄 SHALL 按方法组分批逐段验证，SHALL NOT 改变战斗语义、协议、数值与 C++ 对齐结论。

## Requirements

### Requirement: 战斗上下文聚合契约 SHALL 只被架构上必须的全能力视图引用

本 requirement 由 `break-battle-session-facade-chain` 演进：冗余聚合层 `BattleContextView` 被删除，
`BattleSession` SHALL NOT 再实现它；`BattleUnitContext` 作为 `GameUnitUtils` 单字段句柄模型所必需的
能力源接口 SHALL 保留并改由 `BattleUnitCapabilitySource` 实现。战斗级 service 的构造参数 SHALL
声明为其实际使用的能力域窄接口，注入源 SHALL 是 `BattleUnitCapabilitySource`，SHALL NOT 是委派回
根对象的万能门面或 `BattleSession` 本身。`BattleSession` 的 209 个 public 方法 SHALL 逐字保留
（方法体瘦身在行为等价约束下不可达，见 design v3 D6；新增 1 个 `getCapabilitySource()` 接线 getter
属装配成本，SHALL NOT 记为契约方法增删）。换源 SHALL 按批逐段验证，
SHALL NOT 改变战斗语义、协议、数值与 C++ 对齐结论。

#### Scenario: 消费方声明依赖

- **WHEN** 一个战斗级 service、运行时对象或效果子类需要战斗上下文能力
- **THEN** 其构造参数与方法参数 SHALL 声明为对应的能力域窄接口，注入源为 `BattleUnitCapabilitySource`
- **AND** SHALL NOT 注入 `BattleResidualCapabilityFacade` 或 `BattleSession` 作为能力源
- **AND** 单位单字段句柄（`GameUnit#battleSession`）作为 `GameUnitUtils` typed getter 所必需，
  SHALL 保留 `BattleUnitContext` 类型但由 `BattleUnitCapabilitySource` 提供

#### Scenario: 全能力视图的合法保留

- **WHEN** 某处原本被登记为「必须对外提供全部能力」的永久保留点（单位单字段句柄）
- **THEN** 该保留点 SHALL 改为注入 `BattleUnitCapabilitySource`，
  SHALL NOT 再注入 `BattleSession` 或引用万能门面
- **AND** 契约测试 SHALL 改为锁定「`BattleSession` 不声明聚合契约、万能门面不存在、
  单位句柄由具名承载者提供」，SHALL NOT 再断言「聚合契约由根对象实现」

#### Scenario: 继承体系拆分不改变绑定语义

- **WHEN** 单位句柄的实现者由 `BattleSession` 换为 `BattleUnitCapabilitySource`
- **THEN** `GameUnitUtils` typed getter 的显式绑定与 `unit.getBattleSession()` 回退 SHALL 保持原有行为
- **AND** 效果子类的战斗表现与 `bindBattleContext` 注入的能力视图 SHALL 与换源前一致

### Requirement: 收窄 SHALL 分批验证且 SHALL NOT 改变战斗行为

断链 SHALL 按 L1~L4 四批换注入源并逐段跑回归；任何批次 SHALL NOT 改动战斗语义、协议、数值与
C++ 对齐结论。每批 SHALL 独立跑定向回归、全量 `mvn test` 与 `check_all.py` 12 步，并单独本地
commit（不 push）。`BattleSession` 的方法数 SHALL NOT 因本 change 减少（D6 合法终态）。

#### Scenario: 大文件逐段替换

- **WHEN** 由 `@BattleScope` 编译期图构造的战斗级对象图含 24 处 facade 注入点与 18 处 session 能力源注入点
- **THEN** 它 SHALL 按批次逐段换源并逐批跑定向测试
- **AND** SHALL NOT 一次性全量改写后统一验证

#### Scenario: 分组切换不改变战斗行为

- **WHEN** 任一调用方由万能门面切换到 `BattleUnitCapabilitySource`
- **THEN** 战斗行为、协议与数值 SHALL 与切换前一致
- **AND** 源码锁测试 SHALL 以真红验证断链后的终态，且等价性回归 SHALL 全绿

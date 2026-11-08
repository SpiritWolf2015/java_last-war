# battle-context-residual-closure Specification

## Purpose

战斗上下文聚合契约 `BattleContextView` 的引用边界闭环：只有架构上必须提供全能力视图的位置（契约本身、`BattleSession`、`GameUnit.getSession()`、`SightContext` 等 `getSession()` 提供者、`sessionOf` 来源、效果基类绑定契约）SHALL 引用聚合契约；其余战斗级 service、运行时对象与继承体系 SHALL 只依赖其实际使用的能力域窄接口。收窄 SHALL 按方法组分批逐段验证，SHALL NOT 改变战斗语义、协议、数值与 C++ 对齐结论。

## Requirements
### Requirement: 战斗上下文聚合契约 SHALL 只被架构上必须的全能力视图引用
只有契约本身、唯一实现类、单位与视野的 `getSession()` 提供者、全库 session 来源与效果基类绑定契约 SHALL 引用聚合契约；其余消费方、运行时对象与继承体系 SHALL 只依赖其实际使用的能力域窄接口。

#### Scenario: 消费方声明依赖
- **WHEN** 一个战斗级 service、运行时对象或效果子类需要战斗上下文能力
- **THEN** 其字段、构造参数与方法参数 SHALL 声明为对应的能力域窄接口
- **AND** SHALL NOT 声明为聚合全部能力的宽契约

#### Scenario: 全能力视图的合法保留
- **WHEN** 某处必须对外提供「全部能力」的类型视图（`getSession()` 返回类型、`sessionOf` 来源、效果基类绑定契约）
- **THEN** 该处 SHALL 使用聚合契约，且 SHALL 在设计文档中登记为永久保留点
- **AND** 消费方 SHALL NOT 借该视图绕过窄接口依赖

#### Scenario: 继承体系拆分不改变绑定语义
- **WHEN** 效果子类的会话字段由宽契约收窄为窄接口组合
- **THEN** 基类的显式绑定与 `caster.getSession()` 回退 SHALL 保持原有行为
- **AND** 8 个效果子类的战斗表现 SHALL 与收窄前一致

### Requirement: 收窄 SHALL 分批验证且 SHALL NOT 改变战斗行为
大文件的收窄 SHALL 按方法组逐段替换并逐段跑回归；任何批次 SHALL NOT 改动战斗语义、协议、数值与 C++ 对齐结论。

#### Scenario: 大文件逐段替换
- **WHEN** 一个文件含 30 处以上能力域调用或 20 处以上测试构造
- **THEN** 它 SHALL 逐段替换并逐段跑定向测试
- **AND** SHALL NOT 一次性全量改写后统一验证

#### Scenario: 分组切换不改变战斗行为
- **WHEN** 任一调用方由宽契约切换到能力域窄接口
- **THEN** 战斗行为、协议与数值 SHALL 与切换前一致
- **AND** 契约测试 SHALL 继续锁定聚合契约继承的全部窄接口


# Spec Delta

## MODIFIED Requirements

### Requirement: 战斗上下文聚合契约 SHALL 只被架构上必须的全能力视图引用

本 requirement 由 `break-battle-session-facade-chain` 演进：聚合契约 `BattleContextView` /
`BattleUnitContext` 被删除后，不再有「全能力视图」这一合法保留点。改为——只有具名承载者
SHALL 提供窄接口能力；任何战斗级 service、运行时对象与继承体系 SHALL 只依赖其实际使用的
能力域窄接口，SHALL NOT 依赖任何聚合全部能力的宽契约或委派回根对象的万能门面。
收窄 SHALL 按层分批逐段验证，SHALL NOT 改变战斗语义、协议、数值与 C++ 对齐结论。

#### Scenario: 消费方声明依赖

- **WHEN** 一个战斗级 service、运行时对象或效果子类需要战斗上下文能力
- **THEN** 其字段、构造参数与方法参数 SHALL 声明为对应的能力域窄接口
- **AND** SHALL NOT 声明为聚合全部能力的宽契约或万能门面

#### Scenario: 全能力视图的合法保留

- **WHEN** 某处原本被登记为「必须对外提供全部能力」的永久保留点
- **THEN** 聚合契约退场后该保留点 SHALL 改为按所需窄接口组合注入具名承载者，
  SHALL NOT 再引用聚合契约或万能门面
- **AND** 契约测试 SHALL 改为锁定「`BattleSession` 不声明聚合契约、万能门面不存在」，
  SHALL NOT 再断言「聚合契约继承的全部窄接口」

#### Scenario: 继承体系拆分不改变绑定语义

- **WHEN** 效果子类的会话字段由宽契约收窄为窄接口组合
- **THEN** 基类的显式绑定与 `caster.getSession()` 回退 SHALL 保持原有行为
- **AND** 效果子类的战斗表现 SHALL 与收窄前一致

### Requirement: 收窄 SHALL 分批验证且 SHALL NOT 改变战斗行为

断链 SHALL 按 5 层分批逐段替换并逐段跑回归；任何批次 SHALL NOT 改动战斗语义、协议、数值与
C++ 对齐结论。每批 SHALL 独立跑定向回归、全量 `mvn test` 与 `check_all.py` 12 步，并单独本地
commit（不 push）。

#### Scenario: 大文件逐段替换

- **WHEN** 一个文件含 30 处以上能力域调用或 20 处以上测试构造
- **THEN** 它 SHALL 逐段替换并逐段跑定向测试
- **AND** SHALL NOT 一次性全量改写后统一验证

#### Scenario: 分组切换不改变战斗行为

- **WHEN** 任一调用方由万能门面切换到具名承载者
- **THEN** 战斗行为、协议与数值 SHALL 与切换前一致
- **AND** 源码锁测试 SHALL 以真红验证断链后的终态，且等价性回归 SHALL 全绿

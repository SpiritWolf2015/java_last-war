# battle-layer-contract Specification

## Purpose
战斗内 controller / service / dao / pojo 四层组织契约。类 SHALL 显式声明唯一所属层次，层间依赖沿 controller → service → dao → pojo 单向，层次契约接口不引入跨战斗共享状态或全局反查入口。

## Requirements
### Requirement: 战斗内类 SHALL 显式声明其所属层次

每个战斗内新增或重构触及的类 SHALL 声明其属于 controller / service / dao / pojo 中的唯一一层，且只声明一层。

#### Scenario: 消息入口类声明为 controller 层

- **WHEN** 新建一个战斗内消息入口或分发类
- **THEN** 该类 SHALL 声明为 controller 层，且 SHALL NOT 同时声明为其它层

#### Scenario: 重构触及的类补齐层次声明

- **WHEN** 一次重构改动了某个战斗内类
- **THEN** 该类 SHALL 在此次改动中补齐所属层次声明

#### Scenario: 层次契约接口为空时仍可声明

- **WHEN** 所属层次的契约接口尚未声明任何方法
- **THEN** 类 SHALL 仍能声明该层次，且 SHALL NOT 因接口为空而被跳过

### Requirement: 层次间依赖 SHALL 单向

战斗内类之间的依赖 SHALL 沿 controller → service → dao → pojo 单向，SHALL NOT 出现反向依赖或跨层穿透。依赖方向 SHALL 按被引用类型的实际层次归属判定：经未声明层次契约的层间窄接口间接引用上层实现类，SHALL 与直接引用上层实现类同等判定，SHALL NOT 以接口未带契约标记为由放行。

#### Scenario: 底层类不反向依赖上层

- **WHEN** pojo 层或 dao 层的类以字段、构造参数或方法签名引用其它层次
- **THEN** 它 SHALL NOT 引用 controller 层或 service 层的类
- **AND THEN** 它 SHALL NOT 引用由 controller 层或 service 层实现类承担的层间窄接口

#### Scenario: 上层经下层契约访问状态

- **WHEN** controller 层的处理器需要读写战斗状态
- **THEN** 它 SHALL 经 service 层 / dao 层的契约访问，SHALL NOT 直接持有或穿透其它战斗的状态容器

#### Scenario: 单位数据载体不持有能力域句柄

- **WHEN** 编译战斗内单位数据载体及其移动状态载体
- **THEN** 它们 SHALL NOT 声明能力域窄接口字段；唯一保留的聚合句柄 SHALL 由构造期注入且不重复持有同一实例
- **AND THEN** 静态门禁 SHALL 以真红验证「回添任一能力域字段即失败」

### Requirement: 层次契约 SHALL NOT 引入跨战斗共享状态

四层契约本身 SHALL NOT 持有跨战斗共享的运行态数据，各场战斗的类实例与状态 SHALL 保持隔离。

#### Scenario: 两场战斗的同层类实例互不影响

- **WHEN** 两场战斗各自创建同层的类实例
- **THEN** 它们 SHALL 不共享运行态状态，一场的写入 SHALL NOT 影响另一场

#### Scenario: 契约不成为全局反查入口

- **WHEN** 任一类通过层次契约获取依赖
- **THEN** 该契约 SHALL NOT 提供跨战斗的全局实例查找能力，依赖 SHALL 由本场战斗的对象图提供

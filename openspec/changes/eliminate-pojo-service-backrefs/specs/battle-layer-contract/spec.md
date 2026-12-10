# Spec Delta

## MODIFIED Requirements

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

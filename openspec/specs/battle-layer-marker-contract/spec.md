# battle-layer-marker-contract Specification

## Purpose

约定四层层次契约接口的空标记约束：接口 SHALL 只标识战斗内类的层次归属、SHALL NOT 声明方法或字段，层间能力方法 SHALL 由角色子接口或能力域窄接口承载，SHALL NOT 以「渐进填充」为由上提到层次契约接口。

## Requirements

### Requirement: 四层层次契约接口 SHALL 永久保持为空标记接口
四个层次契约接口 SHALL 只用于标识战斗内类的层次归属，SHALL NOT 声明任何方法或字段；层间能力方法 SHALL 由角色子接口或能力域窄接口承载，SHALL NOT 上提到层次契约接口。

#### Scenario: 向层次契约接口添加方法
- **WHEN** 有人试图给 controller / service / dao / pojo 任一层次契约接口添加方法或字段
- **THEN** 该改动 SHALL 被拒绝，SHALL NOT 以「渐进填充」或「重构完成后补方法」为由引入
- **AND** 静态检查 SHALL 继续锁定四个接口零方法、零字段

#### Scenario: 角色子接口承载能力方法
- **WHEN** 某一层需要对外暴露统一的能力方法
- **THEN** SHALL 由继承该层次契约的角色子接口或能力域窄接口声明该方法
- **AND** 只有真正需要该能力的实现类 SHALL 实现该子接口，SHALL NOT 强迫全部同层类实现


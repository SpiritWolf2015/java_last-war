# hidden-layer-dependency-gate Specification

## Purpose

把四层依赖门禁从「只认空标记契约」扩展到「识别层间窄接口背后实现类的层次归属」，使 pojo / dao 经无契约接口间接引用 service / controller 的隐性反向依赖可被静态检出、阻断并长期回归，而不是靠单点豁免放行。

## Requirements

### Requirement: 门禁 SHALL 解析窄接口背后实现类的契约层次

静态门禁 SHALL 对每个未声明层次契约的接口，沿 `implements` 关系解析其全部实现类（含继承链）的契约层次，并把该接口视为这些层次中最高的一层参与依赖方向判定。

#### Scenario: 隐性反向依赖真红

- **WHEN** 一个 pojo 或 dao 层的类以字段、构造参数或方法签名引用某接口，且该接口的实现类声明了 service 或 controller 层契约
- **THEN** 门禁 SHALL 报违规并阻断，SHALL NOT 因接口本身未声明契约而放行

#### Scenario: 同层或下层窄接口放行

- **WHEN** 被引用的接口其实现类全部为 pojo 层，或接口无任何实现类
- **THEN** 门禁 SHALL 放行，且 SHALL NOT 把无实现类接口误判为上层依赖

#### Scenario: 判据演进有真红自测与执行点

- **WHEN** 修改门禁脚本或其自测用例
- **THEN** 自测 SHALL 至少含「pojo 持有 service 实现的窄接口报红」「同层窄接口报绿」两组真红断言
- **AND THEN** 门禁 SHALL 接入统一检查总入口并随变更文件生效，新增代码即被判定

### Requirement: 存量违规 SHALL 由只减不增的临时基线登记并逐批销项

门禁 SHALL NOT 以逐点豁免掩盖隐性反向依赖；已知存量 SHALL 登记在临时基线中，且基线 SHALL 只减不增、改动过的文件不放行、已消除的条目报 STALE 强制销项。

#### Scenario: 移除既有豁免后仍保持绿灯

- **WHEN** 删除针对某个能力域聚合类型的显式豁免
- **THEN** 既有代码 SHALL 因不再持有该类型而保持合规，门禁 SHALL NOT 需要新增豁免项才能通过

#### Scenario: 新写代码无豁免可扩

- **WHEN** 新增代码试图通过给文件加基线或给接口改后缀来规避判据
- **THEN** 门禁 SHALL 仍按实现类层次判定并阻断；登记过的文件一旦被改动 SHALL NOT 再靠基线放行
- **AND THEN** 基线中已消除违规的条目 SHALL 报 STALE 并阻断，直至销项

# battle-session-facade-slimming Specification

## Purpose
TBD - created by archiving change 2026-12-03-shrink-battle-session-facade. Update Purpose after archive.

## Requirements

### Requirement: BattleSession SHALL 收敛为核心职责并释放 facade 方法

`BattleSession` SHALL 仅承担线程边界、系统装配、phase 编排 facade 与少量兼容桥接，
其 219 个 plain facade 方法 SHALL 按能力域拆分到具名能力对象，
不再由 `BattleSession` 直接持有全部对外 API。

#### Scenario: 方法迁出后原类零残留

- **WHEN** 某一能力域的 plain facade 方法完成迁移
- **THEN** `BattleSession` 源码中 SHALL NOT 保留该方法声明或实现体
- **AND THEN** 能力对象 SHALL 提供同签名方法且行为等价
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添方法到 BattleSession 即失败」

#### Scenario: 调用方按能力域注入而非依赖根对象

- **WHEN** 消费点调用已迁移的能力方法
- **THEN** 消费点 SHALL 通过对应窄接口声明注入能力对象
- **AND THEN** 运行时注入实例 SHALL NOT 是 `BattleSession` 具体类型
- **AND THEN** 编译期 Dagger 图 SHALL 保持 DAG，零环

### Requirement: 拆分 SHALL 保持行为与语义等价

能力对象迁移 SHALL NOT 改变任何战斗语义、协议字段、线格式、数值或 C++ 对齐结论。

#### Scenario: 等价性回归覆盖每批

- **WHEN** 任一批次完成方法迁移
- **THEN** 现有等价性测试（`BattleFacadeBehaviorParityTest` 等）SHALL 全绿
- **AND THEN** 全量 `mvn test` 与 `check_all.py` 12 步 SHALL 通过
- **AND THEN** `BattleSession` 有效行与物理行 SHALL 逐批下降

### Requirement: 能力对象 SHALL 遵守既有架构与并发约束

拆分出的能力对象 SHALL 实现且只实现一个 `InBattle*` 契约，按目录落点维护四层卫生，
且不引入额外加锁或并发容器。

#### Scenario: 能力对象合规

- **WHEN** 新增一个能力对象承载迁出的方法
- **THEN** 该类 SHALL 实现恰好一个 `InBattle*` 层次契约并满足 J1~J4 卫生判据
- **AND THEN** 该类 SHALL NOT 出现锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / switch
- **AND THEN** 该类 SHALL 保持一文件一主体、纯 CRLF、UTF-8 无 BOM

### Requirement: 对外签名保持的承诺 SHALL 演进为按能力域重新声明依赖

能力对象 SHALL 承载原方法签名，消费点 SHALL 按窄接口注入能力对象。
前一个 change 的「对外签名逐字保持 / 调用方零改动」承诺据此演进为
「按能力域重新声明依赖」。

#### Scenario: 签名保持但依赖源变更

- **WHEN** 消费点从 `BattleSession` 改用能力对象
- **THEN** 方法签名 SHALL 逐字保持（参数、返回值、异常语义不变）
- **AND THEN** 消费点的静态声明 SHALL 是对应能力域窄接口
- **AND THEN** 运行时行为 SHALL 与迁移前等价

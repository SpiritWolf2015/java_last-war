# battle-residual-business-migration Specification

## Purpose
TBD - created by archiving change 2026-12-03-migrate-residual-battle-business. Update Purpose after archive.

## Requirements

### Requirement: BattleSession SHALL 迁出残留业务实现体并只保留 A1 白名单职责

`BattleSession` SHALL 将实测识别的残留业务实现体（`addAllPlayersToSight` /
`addUserToSightForReconnect` / `addHeroAssist`）迁到具名承载者，
根对象只保留线程边界、系统装配、phase 编排 facade、对外 API facade 与多态必需逻辑。

#### Scenario: 残留业务方法迁出后根对象零实现体

- **WHEN** 一个残留业务方法完成迁移
- **THEN** `BattleSession` 源码中 SHALL NOT 保留该方法的方法体（仅允许单行委托）
- **AND THEN** 承载者 SHALL 提供同签名方法且行为等价
- **AND THEN** 源码锁 SHALL 以真红验证「回添实现体到 BattleSession 即失败」

#### Scenario: 多态必需逻辑保留在根对象

- **WHEN** 一个方法依赖 `getClass()` 子类覆写检测或 `supportsGuideBattleSpecialization()` 多态判断
- **THEN** 该方法 SHALL 保留在 `BattleSession` 或 `GuideBattleSession`
- **AND THEN** 承载者 SHALL NOT 承载该多态逻辑（避免语义丢失）

### Requirement: 迁移 SHALL 保持行为与 C++ 对齐语义等价

业务实现体迁移 SHALL NOT 改变视野注册顺序、助攻计算、协议字段或下发时机。

#### Scenario: 等价性回归覆盖每批

- **WHEN** 任一批次完成迁移
- **THEN** 全量 `mvn test` 与 `check_all.py` 12 步 SHALL 通过
- **AND THEN** 编译期 Dagger 图 SHALL 保持 DAG，零环

### Requirement: 承载者 SHALL 遵守架构与并发约束

新增承载者 SHALL 实现且只实现一个 `InBattle*` 契约，且不引入额外加锁或并发容器。

#### Scenario: 承载者合规

- **WHEN** 新增一个承载者承载迁出的业务方法
- **THEN** 该类 SHALL 实现恰好一个 `InBattle*` 层次契约并满足 J1~J4 卫生判据
- **AND THEN** 该类 SHALL NOT 出现锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / switch
- **AND THEN** 该类 SHALL 保持一文件一主体、纯 CRLF、UTF-8 无 BOM

# single-track-di-closure Specification

## Purpose

锁定三族 controller/service/dao 由编译期 Dagger 图单轨构造的目标态，
使里程碑 `milestone-process-tcpsession-single-track-di` 的收口结论有主 spec 承载。

## Requirements

### Requirement: 三族 controller/service/dao SHALL 由编译期 DI 图构造

`Process*` 与 `TcpSession*` 的 controller / service / dao 实例 SHALL 由编译期
Dagger 图经 `@Inject` 构造器或 `@Provides` 构造并构造器注入，SHALL NOT 由
`new` 产生、SHALL NOT 经手写装配器构造；每 TCP 会话或每战斗动态创建的实例
SHALL 由具名 owner 承载者按主键创建并登记为有限具名例外，SHALL NOT 扩成
可扩充豁免清单。零契约业务类 SHALL 按职责声明恰好一个作用域契约并纳入
DI 覆盖率门禁。

#### Scenario: S10 三族 DI 单轨 SHALL 可回归

- **WHEN** 全库扫描三类契约族实现类的手写 new 构造点与 DI 图构造点，
  并恢复任一已收口的手写 new
- **THEN** 第 4 步 `--enforce-no-new` 门禁 SHALL 报 `VIOLATION` 并 FAIL，
  字节级恢复后 GREEN；具名例外 SHALL 判为合法
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

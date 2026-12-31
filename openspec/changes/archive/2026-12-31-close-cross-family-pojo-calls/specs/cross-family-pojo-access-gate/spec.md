# Spec Delta

## ADDED Requirements

### Requirement: 契约对齐前 SHALL 先按 dao 具名入口预收口异族调用

`Process*` / `InBattle*` pojo 的跨族方法调用 SHALL 经 `Process*QueryDao` /
`Process*WriteDao` 的静态具名入口收口，上层 controller/service 源码 SHALL NOT
出现 pojo 接收者的方法调用；dao 创建入口所属契约族 SHALL 与 pojo 契约族一致，
SHALL NOT 出现 dao 对外方法返回异族 pojo。契约作用域对齐 SHALL 在
第 17 步零违规的可达路径就绪后方可执行。

#### Scenario: S21 预收口 SHALL 可回归

- **WHEN** 把任一已收口调用改回 `pojo.getXxx()`，或把工厂入口放回
  与 pojo 异族的 dao
- **THEN** 第 17 步 SHALL 报 X3 / X1 并 FAIL，dao 具名入口恢复后 GREEN
- **AND THEN** 临时把待对齐 pojo 改为目标契约族时第 17 步 SHALL 仍零违规，
  其余 17 步门禁与全库测试 SHALL 保持绿

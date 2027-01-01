# Spec Delta

## ADDED Requirements

### Requirement: 干净同族查询 dao SHALL 多调用方一并注入且跨族只读目标 SHALL 结构只读

把 `Process*QueryDao` 的静态具名入口改为实例方法时，全部调用方 SHALL 经
构造器持有该 dao 实例，所有 `new <Caller>(...)` 创建点（含单测夹具与图装配夹具）
SHALL 同步补入 dao 实例；`InBattle*` 调用方持有 `ProcessDao` 形成跨族引用时，
该目标 SHALL `final` 化且无字段 / 无写入方法以满足第 14 步发布后只读豁免，
SHALL NOT 抬高 `cross_scope_dependency_allowlist.txt` 计数或追加具名例外。

#### Scenario: S9 干净同族三类实例入口 SHALL 可回归

- **WHEN** 把任一已销项 dao 入口改回 `static`，或让调用方调用点回退为
  `ClassName.method(...)` 形式，或让跨族目标重新带上写入方法
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE`，第 14 步 SHALL 报
  `UNDECLARED_CROSS_SCOPE_TARGET`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

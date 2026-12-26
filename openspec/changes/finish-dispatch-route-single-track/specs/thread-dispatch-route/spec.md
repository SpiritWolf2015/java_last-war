# Spec Delta

## ADDED Requirements

### Requirement: 投递 API SHALL 单轨且旧重载 SHALL 退场

每一个跨线程投递 API SHALL 只保留一个带方向实参的签名，旧的无方向重载 SHALL 删除；JDK 框架接口强制的方法 SHALL 保留为注明兼容桥接的单行委托，业务代码 SHALL NOT 直接调用。删除重载 SHALL 不改变命令实现类、消息 ID 与协议线格式。

#### Scenario: S5 双轨退场 SHALL 可回归

- **WHEN** 全库复核投递 API 的签名集合与投递点实参，并删除任一仍被业务代码直接调用的旧重载
- **THEN** 每个自造投递 API SHALL 只有带方向签名，24 处存量投递点 SHALL 携方向实参；删除仍被调用的重载 SHALL 令编译或源码语义锁 FAIL，恢复后 GREEN
- **AND THEN** 第 13 步门禁与 8 条投递基线计数 SHALL 保持不变，`check_all.py` 全 14 步 SHALL 通过

# Spec Delta

## ADDED Requirements

### Requirement: 存量销项 SHALL 按类分批并逐批验证可达性

四层类 static 方法销项 SHALL 按类分批，每批 SHALL 实证 Dagger scope、
跨族引用、构造器与创建处可达性后再改代码；SHALL NOT 靠一次性全量改写
或改判据绕过。销项 SHALL 同步语义锁与字段初始化顺序。

#### Scenario: S4 分批销项 SHALL 可回归

- **WHEN** 回添任一已销项 static 方法或让语义锁计数与实测不符
- **THEN** 第 19 步 / 语义锁 SHALL FAIL，实例方法 + DI 注入形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

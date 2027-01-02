# Spec Delta

## ADDED Requirements

### Requirement: 下发型配置管理器 SHALL 以最小只读查询面跨族共享

仍有 CS 消息下发装载的进程级配置管理器 SHALL NOT 向跨契约族持有者暴露
装载 / 注册方法；跨族共享 SHALL 经只包含实际查询方法的最小无契约窄接口，
下发装载 SHALL 留在同族 handler。达成无跨族引用后 SHALL 销项，
SHALL NOT 靠改名或扩基线放行。

#### Scenario: S25 下发型最小查询面 SHALL 可回归

- **WHEN** 回添任一持有者的具体配置管理器字段 / 构造参数，
  或把装载方法加入窄接口 / 回添基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  最小查询面与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

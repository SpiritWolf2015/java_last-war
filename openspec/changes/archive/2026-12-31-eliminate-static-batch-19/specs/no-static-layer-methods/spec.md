# Spec Delta

## ADDED Requirements

### Requirement: 已实现窄接口的实例再注入同族 dao SHALL 无额外门禁成本

已由 `@Provides` 绑定窄接口的 @BattleScope 实例，注入同族 dao 时
SHALL 直接经 `@Inject` 构造持有，SHALL NOT 新增第 14 步跨族引用或
第 18 步构造边；创建点与 import SHALL 由词法工具一次性补齐。

#### Scenario: S21 同族收尾实例入口 SHALL 可回归

- **WHEN** 把任一已销项 dao 入口改回 `static`，或让调用点回退为
  `ClassName.method(...)` 形式
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE` / `STALE`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

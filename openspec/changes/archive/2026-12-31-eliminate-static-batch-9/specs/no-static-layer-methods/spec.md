# Spec Delta

## ADDED Requirements

### Requirement: 静态调用簇 SHALL 整簇改实例方法并沿调用链逐层注入

静态纯函数 service 与其 dao 具名入口互相静态调用时，SHALL 同批把
service 与 dao 改为实例方法：service 经 `@Inject` 构造持有 dao，
簇外调用方经构造持有 service，SHALL NOT 只改 dao 后在 static 上下文里
反向取实例。同族簇 SHALL 优先于跨族簇收口，SHALL NOT 新增第 14 步跨族引用。

#### Scenario: S11 簇整体实例入口 SHALL 可回归

- **WHEN** 把簇内任一入口改回 `static`，或让簇外调用点回退为
  `ClassName.method(...)` 形式
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE` / `STALE`，第 14 步 SHALL 保持零违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

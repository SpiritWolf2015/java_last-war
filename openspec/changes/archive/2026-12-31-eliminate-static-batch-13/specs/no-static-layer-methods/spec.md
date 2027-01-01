# Spec Delta

## ADDED Requirements

### Requirement: 非四层调用方 SHALL NOT 为注入破坏框架无参构造

`ServiceLoader` 等框架要求无参构造的非四层调用方，收口时 SHALL 保留无参构造，
改由方法参数接收由图构造的目标实例；SHALL NOT 为构造器注入而破坏框架实例化，
SHALL NOT 在 main 里 `new` 三族实例。`static final` 集合常量由 J1 管，
SHALL NOT 因去 `static` 方法而被误改。

#### Scenario: S15 非四层调用方实例入口 SHALL 可回归

- **WHEN** 把 `MessageDeserializerRegistry` 任一入口改回 `static`，
  或让 `MessageDeserializerFactory` 重新以 `ClassName.method(...)` 形式调用
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE` / `STALE`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

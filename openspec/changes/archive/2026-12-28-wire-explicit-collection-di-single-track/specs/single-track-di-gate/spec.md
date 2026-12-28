# Spec Delta

## ADDED Requirements

### Requirement: 装配期显式集合入口 SHALL 由 @BindsInstance 子图构造

`ExplicitCollectionConfig` 的 `MessageHandlerRegistry` / `MessageDeserializerScanner` SHALL 由 `@Component.Builder` 的 `@BindsInstance` 绑定构造期集合值对象，经编译期子图 provision 取得；两个注册表 SHALL 保持 final 字段与发布后只读语义，原 `Collection` 构造器 SHALL 保留供历史调用点使用；唯一显式装配点与每次调用返回独立实例的语义 SHALL NOT 变化。

#### Scenario: S21 显式集合子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一显式集合手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN

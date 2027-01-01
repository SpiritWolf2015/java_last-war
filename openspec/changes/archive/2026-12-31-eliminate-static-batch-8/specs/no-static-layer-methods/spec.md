# Spec Delta

## ADDED Requirements

### Requirement: 零调用点四层类 SHALL 整类改实例方法且不改调用方构造签名

四层类的 static 方法若只在类内部互相调用或全库零调用，SHALL 按
`check_static_layer_methods.py` 的 `STATIC_METHOD_RE` 口径整类去 `static`，
类内调用形式保持不变；SHALL NOT 为此给调用方新增构造参数，
`static final` 常量与嵌套类型 SHALL NOT 被误改。仅测试里的静态调用面
SHALL 改由测试字段持有实例。

#### Scenario: S10 零调用点类批量实例入口 SHALL 可回归

- **WHEN** 把任一已销项类的入口改回 `static`，或让测试调用点回退为
  `ClassName.method(...)` 形式
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE` / `STALE`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

# Spec Delta

## ADDED Requirements

### Requirement: 里程碑收官 SHALL 锁定四层禁 static 与逐批销项结论

`InBattle*` / `Process*` / `TcpSession*` 的 controller / service / dao 类
SHALL NOT 声明 `static` 方法；作用域内实例 SHALL 由编译期 DI 图构造并经
构造器注入，调用方 SHALL 持有注入的实例。存量 SHALL 由
`check_static_layer_methods.py`（`check_all.py` 第 19 步）的只减不增基线
逐批销项，SHALL NOT 追加新文件、抬高计数或改判据放行。

#### Scenario: S1 四层禁 static 方法 SHALL 可回归

- **WHEN** 回添任一已销项的 static 方法、新增未登记四层类的 static 方法，
  或抬高基线的登记计数
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` /
  `STATIC_METHODS_INCREASE` / `STALE_COUNTS` / `STALE` 并 FAIL，
  实例方法 + DI 注入形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

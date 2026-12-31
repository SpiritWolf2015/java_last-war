# Spec Delta

## ADDED Requirements

### Requirement: 门禁 SHALL 逐批锁定四层类的 static 方法存量

`check_static_layer_methods.py` SHALL 以只减不增基线登记存量，
新写四层类或抬高计数 SHALL 阻断；`--self-test` 与
`StaticLayerMethodContractTest` SHALL 锁定判据与第 19 步执行点。

#### Scenario: S2 门禁形态 SHALL 可回归

- **WHEN** 删除任一判据、回添未登记 static 方法或抬高基线计数
- **THEN** 第 19 步 / 语义锁 / `--self-test` SHALL FAIL，恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

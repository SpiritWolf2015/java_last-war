# Spec Delta

## ADDED Requirements

### Requirement: record 形态 SHALL 作为 P3 合规例外

`ProcessPojo` 的 Java `record` SHALL 与 enum 同属语言级不可变载体形态，
SHALL NOT 因缺少 Lombok 注解被 P3 误报；但 record 源码
SHALL NOT 声明手写方法，命中即报 P3。该形态 SHALL 由
`P3_RECORD_GREEN` / `P3_RECORD_HANDWRITTEN_TRUE_RED` 具名真红、
语义锁用例清单与规则 / 评审 / 产物注入文字共同锁定。

#### Scenario: S7 record 形态 SHALL 可回归

- **WHEN** 把无 Lombok 注解且零手写方法的 `ProcessPojo` record 判为 P3 违规，
  或让带手写方法的 record 逃过 P3，或删掉任一具名真红
- **THEN** 第 15 步 / 语义锁 / `--self-test` SHALL FAIL，形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

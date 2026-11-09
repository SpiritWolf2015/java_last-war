# battle-test-naming-consistency Specification

## Purpose
约束战斗内测试类名的语义一致性：类名 SHALL 反映实际被测的能力域或场景主题，SHALL NOT 沿用已删除的生产类型名；覆盖多个类型的测试 SHALL 用场景主题命名，历史文档中的旧类名按快照保留并显式登记。

## Requirements
### Requirement: 测试类名 SHALL 反映其实际被测对象
战斗内测试类名 SHALL 反映其实际测的能力域或场景主题，SHALL NOT 沿用已删除或已改名的生产类型名。

#### Scenario: 生产类型删除后测试类名同步
- **WHEN** 一个生产类型被删除或改名，而某测试类名仍沿用其旧名
- **THEN** 该测试类名 SHALL 同步为与当前被测对象一致的名称
- **AND** SHALL NOT 改动测试断言、用例或覆盖语义

#### Scenario: 名称不误导被测范围
- **WHEN** 一个测试覆盖多个被测类型
- **THEN** 它的类名 SHALL 使用场景主题，SHALL NOT 绑定单一类型名造成误导

#### Scenario: 历史文档按快照保留并显式登记
- **WHEN** 带日期的历史叙述或已归档文档引用了旧测试类名
- **THEN** SHALL 保持原样作为当时的历史记录
- **AND** 该类残留 SHALL 被显式登记，SHALL NOT 为「全库归零」而回改历史文档


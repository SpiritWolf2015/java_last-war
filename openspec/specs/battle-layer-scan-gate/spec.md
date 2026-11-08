# battle-layer-scan-gate Specification

## Purpose

约定四层声明门禁的全库扫描约束：实现（含继承）任一层次契约的 public 类 SHALL 被四层声明清单登记，扫描 SHALL 覆盖新增类且不因清单未维护而静默漏检，接口 / 注解 / 内部类 / package-private 类按既有定稿排除。

## Requirements

### Requirement: 实现任一层次契约的战斗内 public 类 SHALL 被四层声明清单登记
四层声明门禁 SHALL 通过全库扫描发现所有实现（含继承）controller / service / dao / pojo 任一层次契约的 public 类，且这些类 SHALL 全部登记在四层声明清单中，SHALL NOT 因类为新增或清单未及时维护而静默漏检。

#### Scenario: 新增类声明契约但未登记
- **WHEN** 战斗内新增一个 public 类并声明（或经继承获得）任一层次契约，但未加入四层声明清单
- **THEN** 门禁 SHALL 失败并列出该类的全限定名
- **AND** SHALL NOT 因静态清单未维护而静默通过

#### Scenario: package-private 继承覆盖类按既有定稿豁免
- **WHEN** 一个类为 package-private 且仅经继承获得层次契约（跨包测试清单无法 import）
- **THEN** 按既有设计定稿不纳入跨包登记要求
- **AND** 该类 SHALL 在 design 文档中显式登记，SHALL NOT 静默放过

#### Scenario: 扫描口径不误报且不吞加载失败
- **WHEN** 扫描遇到接口 / 注解 / 内部类 / 未声明层次契约的战斗根对象
- **THEN** 它们 SHALL NOT 被计入「应登记」集合
- **AND** 类路径根不可遍历或类无法加载时 SHALL 计入失败而非静默跳过


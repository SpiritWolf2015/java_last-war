# battle-layer-scan-driven-gate Specification

## Purpose
约束四层声明门禁的分类来源：类层次 SHALL 由全库扫描按契约自动生成，不依赖需随新增类手工维护的清单；扫描口径可判定且非空、接口与非 public 类按边界排除，切换后的分类结果 SHALL 与既有清单完全一致，恒真的一致性断言 SHALL 移除。

## Requirements
### Requirement: 四层分类 SHALL 由全库扫描生成而非手写清单
战斗内类的层次分类 SHALL 由 classpath 全库扫描按层次契约自动生成，SHALL NOT 依赖需要随新增类手工维护的静态清单。

#### Scenario: 新增类自动纳入
- **WHEN** 新增一个声明了层次契约的战斗内类
- **THEN** 它 SHALL 由扫描自动归入对应层次，SHALL NOT 需要手工登记或补 import

#### Scenario: 扫描口径可判定且非空
- **WHEN** 一次扫描执行完成
- **THEN** 结果 SHALL 非空，加载失败的类与 classpath 根 SHALL 被显式报告而非静默跳过
- **AND** 接口与非 public 类 SHALL 按既定边界排除

#### Scenario: 重构不改变分类结果
- **WHEN** 分类来源由静态清单切换为扫描
- **THEN** 各层次的类集合 SHALL 与原清单完全一致
- **AND** 唯一层次声明、依赖单向、跨战斗状态隔离等既有断言结论 SHALL 保持不变

#### Scenario: 冗余一致性检查移除
- **WHEN** 分类结果直接由扫描生成
- **THEN** 「扫描结果必须登记在清单」这类一致性断言 SHALL 被移除，SHALL NOT 以恒真断言充数


# battle-naming-consistency Specification

## Purpose
约束战斗内类型改名后的命名一致性：Javadoc 与实现注释 SHALL 同步新语义、注释中的类型归属 SHALL 指向真实声明该成员的类型，同形异义的自然语言措辞与已归档文档 SHALL NOT 因全库归零被批量误改。

## Requirements
### Requirement: 类型改名后 SHALL 同步注释措辞与类型归属
战斗内类型改名后，其 Javadoc 与实现注释 SHALL 同步为与新类型名一致的措辞，注释中的类型归属 SHALL 指向实际声明该成员的类型，SHALL NOT 保留指向不存在成员的描述。

#### Scenario: 注释归属指向真实成员
- **WHEN** 一处注释引用某类型的方法或字段
- **THEN** 该类型 SHALL 确有该成员的声明，或注释 SHALL 改指实际承载该成员的类型 / 方法

#### Scenario: 中文描述与新类型语义一致
- **WHEN** 类型名由表示一种概念的词改为语义不同的词
- **THEN** 描述该类型的中文自然语言 SHALL 同步为新语义，SHALL NOT 沿用旧名的字面

#### Scenario: 不误改同形异义措辞
- **WHEN** 某处自然语言描述的是独立的同名概念（框架上下文、通道上下文、专门的上下文类）
- **THEN** 它 SHALL NOT 因本次改名被批量替换

#### Scenario: 归档文档按历史快照保留
- **WHEN** 已归档 change 的文档引用了旧类型名或旧测试类名
- **THEN** SHALL 保持原样作为当时的历史记录
- **AND** SHALL NOT 为「全库归零」而回改归档文档

